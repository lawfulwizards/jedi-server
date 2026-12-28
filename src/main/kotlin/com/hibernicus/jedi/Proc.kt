package com.hibernicus.jedi

import java.util.concurrent.TimeUnit

object Proc {
    fun run(cmd: List<String>, timeoutSec: Long = 120, maxBytes: Int = 200_000): String {
        val p = ProcessBuilder(cmd)
            .directory(Config.root.toFile())
            .redirectErrorStream(true)
            .start()
        val buf = StringBuilder()
        val reader = Thread {
            p.inputStream.bufferedReader().use { r ->
                val chunk = CharArray(4096)
                while (true) {
                    val n = r.read(chunk)
                    if (n < 0) break
                    if (buf.length < maxBytes) buf.appendRange(chunk, 0, n)
                }
            }
        }.apply { isDaemon = true; start() }

        if (!p.waitFor(timeoutSec, TimeUnit.SECONDS)) {
            p.destroyForcibly()
            return "TIMEOUT after ${timeoutSec}s\n$buf"
        }
        reader.join(2000)
        val out = buf.toString()
        return if (p.exitValue() == 0) out.ifBlank { "(no output)" } else "exit ${p.exitValue()}\n$out"
    }
}
