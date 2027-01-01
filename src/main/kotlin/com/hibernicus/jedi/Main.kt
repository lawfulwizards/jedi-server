package com.hibernicus.jedi

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import com.hibernicus.jedi.proxy.Certs
import com.hibernicus.jedi.proxy.ProxyServer
import kotlinx.serialization.json.*
import java.net.InetSocketAddress
import java.util.concurrent.Executors

private const val PROTOCOL = "2025-06-18"

private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

fun main(args: Array<String>) {
    if (args.any { it == "--stdio" }) return runStdio()
    runCatching { Config.validate() }.onFailure {
        System.err.println(it.message)
        return
    }
    if (Config.proxyEnabled) {
        Certs.init("${Config.pki}/jedi-ca.key", "${Config.pki}/jedi-ca.pem")
        ProxyServer.start(Config.proxyPort)
    }
    val server = HttpServer.create(InetSocketAddress("127.0.0.1", Config.port), 0)
    server.executor = Executors.newFixedThreadPool(4)
    server.createContext("/mcp") { ex ->
        runCatching { handle(ex) }.onFailure { respond(ex, 500, """{"error":"${it.message}"}""") }
    }

    Stats.start()
    server.start()
    println("listening http://127.0.0.1:${Config.port}/mcp")
    println("root      : ${Config.root}")
    println("read-only : ${Config.readOnly}")
    println("token     : ${Config.token}")

}

/**
 * JSON-RPC over stdin/stdout. No bind, no bearer: a stdio child is already
 * private to its parent. stdout carries protocol only, so startup goes to
 * stderr.
 */
private fun runStdio() {
    System.err.println("jedi-server stdio")
    System.err.println("root      : ${Config.root}")
    System.err.println("read-only : ${Config.readOnly}")
    while (true) {
        val line = readlnOrNull() ?: break
        if (line.isBlank()) continue
        val req = runCatching { json.parseToJsonElement(line).jsonObject }.getOrNull()
        if (req == null) {
            println("""{"jsonrpc":"2.0","id":null,"error":{"code":-32700,"message":"parse error"}}""")
            System.out.flush()
            continue
        }
        dispatch(req)?.let { println(it.toString()) }
        System.out.flush()
    }
}

private fun handle(ex: HttpExchange) {
    if (ex.requestMethod == "OPTIONS") {
        ex.responseHeaders.add("Access-Control-Allow-Origin", "*")
        ex.responseHeaders.add("Access-Control-Allow-Headers", "authorization, content-type")
        ex.responseHeaders.add("Access-Control-Allow-Methods", "POST, OPTIONS")
        ex.sendResponseHeaders(204, -1)
        ex.close()
        return
    }
    if (ex.requestHeaders.getFirst("Authorization") != "Bearer ${Config.token}") {
        respond(ex, 401, """{"error":"unauthorized"}"""); return
    }
    if (ex.requestMethod != "POST") { respond(ex, 405, """{"error":"POST only"}"""); return }

    val req = runCatching { Json.parseToJsonElement(ex.requestBody.readBytes().decodeToString()).jsonObject }.getOrNull()
        ?: return respond(ex, 400, """{"jsonrpc":"2.0","id":null,"error":{"code":-32700,"message":"parse error"}}""")
    val reply = dispatch(req)
    if (reply == null) respond(ex, 202, "") else respond(ex, 200, reply.toString())
}

private fun dispatch(req: JsonObject): JsonElement? {
    val id = req["id"] ?: return null
    val method = req["method"]?.jsonPrimitive?.contentOrNull ?: return null
    val params = req["params"]?.jsonObject ?: JsonObject(emptyMap())

    fun ok(r: JsonElement) = JsonObject(mapOf("jsonrpc" to JsonPrimitive("2.0"), "id" to id, "result" to r))
    fun err(c: Int, m: String) = JsonObject(mapOf(
        "jsonrpc" to JsonPrimitive("2.0"), "id" to id,
        "error" to buildJsonObject { put("code", c); put("message", m) }
    ))

    return when (method) {
        "initialize" -> ok(buildJsonObject {
            put("protocolVersion", PROTOCOL)
            putJsonObject("capabilities") {
                putJsonObject("tools") {} }
            putJsonObject("serverInfo") {
                put("name", "jedi-server"); put("version", "0.1.0") }
        })
        "ping" -> ok(JsonObject(emptyMap()))
        "tools/list" -> ok(buildJsonObject {
            putJsonArray("tools") {
                Tools.all.forEach { t ->
                    add(buildJsonObject {
                        put("name", t.name)
                        put("description", t.description)
                        put("inputSchema", t.schema) })
                }
            }
        })
        "tools/call" -> {
            val name = params["name"]?.jsonPrimitive?.contentOrNull
                ?: return err(-32602, "missing tool name")
            val tool = Tools.byName(name) ?: return err(-32602, "unknown tool: $name")
            if (tool.mutates && Config.readOnly) {
                return ok(buildJsonObject {
                    put("isError", true)
                    putJsonArray("content") {
                        add(text("read-only mode: $name cannot run"))
                    }
                })
            }
            val args = params["arguments"]?.jsonObject ?: JsonObject(emptyMap())
            val t0 = System.currentTimeMillis()
            Stats.begin(name)
            val out = runCatching { tool.handler(args) }
            val failed = out.isFailure
            Stats.end(System.currentTimeMillis() - t0, failed)
            ok(buildJsonObject {
                put("isError", failed)
                putJsonArray("content") {
                    add(text(out.getOrElse { "error: ${it.message}" }))
                }
            })
        }
        else -> err(-32601, "no method: $method")
    }
}

private fun text(s: String) = buildJsonObject { put("type", "text"); put("text", s) }

private fun respond(ex: HttpExchange, code: Int, body: String) {
    val b = body.toByteArray()
    ex.responseHeaders.add("Access-Control-Allow-Origin", "*")
    ex.responseHeaders.add("Content-Type", "application/json")
    ex.sendResponseHeaders(code, if (b.isEmpty()) -1 else b.size.toLong())
    if (b.isNotEmpty()) ex.responseBody.use { it.write(b) }
    ex.close()
}
