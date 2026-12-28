package com.hibernicus.jedi.proxy

import java.io.InputStream
import java.io.OutputStream
import java.net.Socket
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Bidirectional byte pump between two sockets, run on two daemon threads.
 *
 * The client→upstream leg calls [onClientBytes] for each chunk before forwarding,
 * which is the hook the Stage 5 tee will use to log the request. The upstream→client
 * leg is a plain relay. On EOF or any exception on either leg, both sockets are
 * closed and both threads exit.
 */
object Tunnel {

    private const val BUF = 16 * 1024

    /**
     * Per-connection callback invoked for each chunk read from the client before it
     * is forwarded upstream. Default is a no-op; Stage 5 overrides it. The buffer
     * is the live read buffer; consumers must copy if they need the bytes past the
     * callback return.
     */
    var onClientBytes: (buffer: ByteArray, count: Int) -> Unit = { _, _ -> }

    fun pump(client: Socket, upstream: Socket) {
        val closed = AtomicBoolean(false)
        val closeBoth = {
            if (closed.compareAndSet(false, true)) {
                runCatching { client.close() }
                runCatching { upstream.close() }
            }
        }

        fun leg(from: InputStream, to: OutputStream, isClientLeg: Boolean) {
            val buf = ByteArray(BUF)
            try {
                while (true) {
                    val n = from.read(buf)
                    if (n < 0) break
                    if (isClientLeg) onClientBytes(buf, n)
                    to.write(buf, 0, n)
                    to.flush()
                }
            } catch (_: Throwable) {
                // EOF or broken pipe — either way, the relay is done.
            } finally {
                closeBoth()
            }
        }

        val ct = Thread({ leg(client.getInputStream(), upstream.getOutputStream(), true) }, "tunnel-c2u")
        val ut = Thread({ leg(upstream.getInputStream(), client.getOutputStream(), false) }, "tunnel-u2c")
        ct.isDaemon = true
        ut.isDaemon = true
        ct.start()
        ut.start()
    }
}
