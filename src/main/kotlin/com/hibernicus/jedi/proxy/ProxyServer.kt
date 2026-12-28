package com.hibernicus.jedi.proxy

import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import javax.net.ssl.SNIHostName
import javax.net.ssl.SSLParameters
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory

/**
 * Raw CONNECT proxy. Uses a plain [ServerSocket] because CONNECT does not fit an
 * HTTP server's request model — the client speaks TLS straight through after the
 * 200, so we must own the socket from the first byte.
 *
 * venice.ai / *.venice.ai: terminate TLS with a leaf minted from the Jedi CA
 * (see [Certs]), then relay. Everything else: blind tunnel with the upstream
 * doing real TLS against the system trust store.
 */
object ProxyServer {

    /** Start the listener on [port], loopback only. Returns immediately. */
    fun start(port: Int) {
        val server = ServerSocket(port, 50, InetAddress.getLoopbackAddress())
        val acceptThread = Thread({ acceptLoop(server) }, "proxy-accept")
        acceptThread.isDaemon = true
        acceptThread.start()
        println("proxy     : listening on 127.0.0.1:$port (venice.ai intercept, else blind tunnel)")
    }

    private fun acceptLoop(server: ServerSocket) {
        while (!server.isClosed) {
            val client = try {
                server.accept()
            } catch (_: Throwable) {
                if (server.isClosed) break
                continue
            }
            val t = Thread({ handle(client) }, "proxy-conn")
            t.isDaemon = true
            t.start()
        }
    }

    private fun handle(client: Socket) {
        try {
            client.soTimeout = 10_000
            val reader = BufferedReader(InputStreamReader(client.getInputStream(), Charsets.ISO_8859_1), 8 * 1024)
            val requestLine = reader.readLine() ?: return
            val headers = StringBuilder()
            var total = 0
            while (true) {
                val line = reader.readLine() ?: break
                headers.append(line).append('\r').append('\n')
                total += line.length + 2
                if (total > 8 * 1024) return
                if (line.isEmpty()) break
            }

            if (!requestLine.startsWith("CONNECT")) {
                respond404(client)
                return
            }

            // CONNECT host:port HTTP/1.1
            val target = requestLine.split(' ')
            if (target.size < 2) return
            val hp = target[1]
            val colon = hp.lastIndexOf(':')
            val host = if (colon > 0) hp.substring(0, colon) else hp
            val port = if (colon > 0) hp.substring(colon + 1).toIntOrNull() ?: 443 else 443

            // 200 Connection established — the client switches to TLS.
            val ack = "HTTP/1.1 200 Connection established\r\n\r\n".toByteArray(Charsets.ISO_8859_1)
            client.getOutputStream().write(ack)
            client.getOutputStream().flush()

            // Stop reading the request header; the relay owns the socket now.
            client.soTimeout = 0

            if (Certs.isVeniceHost(host)) {
                terminateVenice(client, host, port)
            } else {
                blindTunnel(client, host, port)
            }
        } catch (_: Throwable) {
            runCatching { client.close() }
        }
    }

    /** Terminate TLS with a leaf minted from the Jedi CA, server-mode SSLSocket. */
    private fun terminateVenice(client: Socket, host: String, port: Int) {
        val context = Certs.contextFor(host)
        val upstream = context.socketFactory.createSocket(client, host, port, true) as SSLSocket
        upstream.useClientMode = false
        val params = SSLParameters()
        params.applicationProtocols = arrayOf("http/1.1")
        upstream.sslParameters = params
        upstream.startHandshake()
        Tunnel.pump(client, upstream)
    }

    /** Blind tunnel: connect to the real upstream with client-mode TLS and relay. */
    private fun blindTunnel(client: Socket, host: String, port: Int) {
        val raw = Socket()
        raw.connect(InetSocketAddress(host, port), 10_000)
        val factory = SSLSocketFactory.getDefault() as SSLSocketFactory
        val up = factory.createSocket(raw, host, port, true) as SSLSocket
        up.useClientMode = true
        val params = up.sslParameters
        params.applicationProtocols = arrayOf("http/1.1")
        params.serverNames = listOf(SNIHostName(host))
        up.sslParameters = params
        up.startHandshake()
        Tunnel.pump(client, up)
    }

    private fun respond404(client: Socket) {
        client.soTimeout = 10_000
        val body = "404 Not Found\n".toByteArray(Charsets.ISO_8859_1)
        val head = StringBuilder()
            .append("HTTP/1.1 404 Not Found\r\n")
            .append("Content-Type: text/plain\r\n")
            .append("Content-Length: ").append(body.size).append("\r\n")
            .append("Connection: close\r\n")
            .append("\r\n")
            .toString()
            .toByteArray(Charsets.ISO_8859_1)
        try {
            client.getOutputStream().write(head)
            client.getOutputStream().write(body)
            client.getOutputStream().flush()
        } finally {
            runCatching { client.close() }
        }
    }
}
