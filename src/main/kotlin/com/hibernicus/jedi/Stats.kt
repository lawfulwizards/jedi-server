
package com.hibernicus.jedi

import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import kotlin.concurrent.thread

/** Live single-line status, refreshed on a daemon thread. Set JEDI_STATS=false to disable. */
object Stats {

    private val enabled = (System.getenv("JEDI_STATS") ?: "true").toBoolean()
    private val startedAt = System.currentTimeMillis()
    private val requests = AtomicLong()
    private val errors = AtomicLong()
    private val inflight = AtomicInteger()

    @Volatile private var lastTool: String? = null
    @Volatile private var lastMs: Long = -1

    fun begin(tool: String?) {
        if (!enabled) return
        requests.incrementAndGet()
        inflight.incrementAndGet()
        lastTool = tool
    }

    fun end(ms: Long, failed: Boolean) {
        if (!enabled) return
        inflight.decrementAndGet()
        lastMs = ms
        if (failed) errors.incrementAndGet()
    }

    fun start(intervalMs: Long = 2000) {
        if (!enabled) return
        thread(isDaemon = true, name = "jedi-stats") {
            val spin = charArrayOf('|', '/', '-', '\\')
            var i = 0
            while (true) {
                Thread.sleep(intervalMs)
                val up = (System.currentTimeMillis() - startedAt) / 1000
                val rt = Runtime.getRuntime()
                val used = (rt.totalMemory() - rt.freeMemory()) / 1_048_576
                val max = rt.maxMemory() / 1_048_576
                val line = buildString {
                    append(spin[i++ % spin.size])
                    append(' ')
                    append("%02d:%02d:%02d".format(up / 3600, (up / 60) % 60, up % 60))
                    append(" | req ").append(requests.get())
                    append(" | live ").append(inflight.get())
                    append(" | err ").append(errors.get())
                    append(" | heap ").append(used).append('/').append(max).append("MB")
                    append(" | ").append(if (Config.readOnly) "ro" else "rw")
                    lastTool?.let { t ->
                        append(" | last ").append(t)
                        if (lastMs >= 0) append(' ').append(lastMs).append("ms")
                    }
                }
                System.out.print("\r" + line + "\u001B[K")
                System.out.flush()
            }
        }
    }
}