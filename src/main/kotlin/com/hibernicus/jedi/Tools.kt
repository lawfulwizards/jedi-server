package com.hibernicus.jedi

import kotlinx.serialization.json.*
import java.nio.file.Files

data class Tool(
    val name: String,
    val description: String,
    val mutates: Boolean,
    val schema: JsonObject,
    val handler: (JsonObject) -> String
)

private fun str() = buildJsonObject { put("type", "string") }
private fun num() = buildJsonObject { put("type", "number") }
private fun bool() = buildJsonObject { put("type", "boolean") }
private fun enumOf(vararg v: String) = buildJsonObject {
    put("type", "string"); putJsonArray("enum") { v.forEach { add(it) } }
}
private fun schema(props: Map<String, JsonObject>, required: List<String>) = buildJsonObject {
    put("type", "object")
    putJsonObject("properties") { props.forEach { (k, v) -> put(k, v) } }
    putJsonArray("required") { required.forEach { add(it) } }
}

object Tools {

    private val TUNE = mapOf(
        "STIFF" to 50f..600f,
        "DAMP" to 4f..40f,
        "REVERSE_SPEED" to 0.5f..12f,
        "CLASH_JERK" to 4f..60f
    )

    private val COMMON get() = "${Config.module}/src/commonMain"
    private val ANDROID get() = "${Config.module}/src/androidMain"
    private val IOS get() = "${Config.module}/src/iosMain"
    private val WORLD get() = "$COMMON/kotlin/${Config.pkgPath}/SaberWorld.kt"

    val all: List<Tool> = listOf(

        Tool("saber_tune", "Rewrite a SaberWorld constant, range validated.", true,
            schema(mapOf("param" to enumOf(*TUNE.keys.toTypedArray()), "value" to num()), listOf("param", "value"))
        ) { a ->
            val param = a["param"]!!.jsonPrimitive.content
            val value = a["value"]!!.jsonPrimitive.float
            val range = TUNE[param] ?: return@Tool "unknown param: $param"
            if (value !in range) return@Tool "$param must be ${range.start}..${range.endInclusive}"
            val f = Config.resolveInside(WORLD)
            if (!Files.exists(f)) return@Tool "missing $WORLD"
            val re = Regex("""const val $param = [\d.]+f""")
            val text = Files.readString(f)
            if (!re.containsMatchIn(text)) return@Tool "no declaration for $param"
            Files.writeString(f, re.replaceFirst(text, "const val $param = ${value}f"))
            "ok: $param -> $value"
        },

        Tool("common_main_leak_check", "Platform imports leaked into commonMain.", false,
            schema(emptyMap(), emptyList())
        ) {
            val dir = Config.resolveInside(COMMON)
            if (!Files.exists(dir)) return@Tool "missing $COMMON"
            val bad = listOf("import android.", "import androidx.activity", "import platform.UIKit", "import platform.Foundation")
            val hits = mutableListOf<String>()
            Files.walk(dir).use { s ->
                s.filter { Files.isRegularFile(it) && it.toString().endsWith(".kt") }.forEach { p ->
                    Files.readAllLines(p).forEachIndexed { i, l ->
                        val t = l.trim()
                        if (bad.any { t.startsWith(it) }) hits += "${Config.root.relativize(p)}:${i + 1}: $t"
                    }
                }
            }
            if (hits.isEmpty()) "clean" else hits.joinToString("\n")
        },

        Tool("expect_actual_completeness", "expects missing an actual on a target.", false,
            schema(emptyMap(), emptyList())
        ) {
            val re = Regex("""^\s*expect\s+(fun|class|object|val|var)\s+(\w+)""", RegexOption.MULTILINE)
            val found = mutableListOf<Pair<String, String>>()
            val dir = Config.resolveInside(COMMON)
            if (!Files.exists(dir)) return@Tool "missing $COMMON"
            Files.walk(dir).use { s ->
                s.filter { Files.isRegularFile(it) && it.toString().endsWith(".kt") }.forEach { p ->
                    re.findAll(Files.readString(p)).forEach { found += it.groupValues[2] to Config.root.relativize(p).toString() }
                }
            }
            if (found.isEmpty()) return@Tool "no expects"
            fun has(base: String, n: String): Boolean {
                val d = Config.resolveInside(base)
                if (!Files.exists(d)) return false
                val r = Regex("""actual\s+(fun|class|object|val|var)\s+$n\b""")
                var hit = false
                Files.walk(d).use { s -> s.filter { Files.isRegularFile(it) && it.toString().endsWith(".kt") }.forEach { if (!hit) hit = r.containsMatchIn(Files.readString(it)) } }
                return hit
            }
            val missing = found.filter { (n, _) -> !has(ANDROID, n) || !has(IOS, n) }.map { (n, f) -> "$n ($f)" }
            if (missing.isEmpty()) "complete: ${found.size} expects" else "MISSING:\n" + missing.joinToString("\n")
        },

        Tool("git_status", "Porcelain status.", false, schema(emptyMap(), emptyList())) {
            Proc.run(listOf("git", "status", "--porcelain=v1", "--branch"))
        },

        Tool("git_diff", "Diff. full=true for the patch.", false, schema(mapOf("full" to bool()), emptyList())) { a ->
            val full = a["full"]?.jsonPrimitive?.booleanOrNull ?: false
            Proc.run(if (full) listOf("git", "diff") else listOf("git", "diff", "--stat"))
        },

        Tool("git_commit_intent", "Stage named paths and commit. No push.", true,
            schema(mapOf("paths" to buildJsonObject { put("type", "array"); putJsonObject("items") { put("type", "string") } }, "message" to str()), listOf("paths", "message"))
        ) { a ->
            val paths = a["paths"]!!.jsonArray.map { it.jsonPrimitive.content }
            if (paths.isEmpty()) return@Tool "no paths"
            paths.forEach { Config.resolveInside(it) }
            val add = Proc.run(listOf("git", "add", "--") + paths)
            val commit = Proc.run(listOf("git", "commit", "-m", a["message"]!!.jsonPrimitive.content))
            "add:\n$add\n\ncommit:\n$commit"
        },

        Tool("gradle_task", "Allowlisted Gradle task.", false,
            schema(mapOf("task" to enumOf("shadowJar", "build", "test")), listOf("task"))
        ) { a ->
            Proc.run(listOf("./gradlew", a["task"]!!.jsonPrimitive.content, "--console=plain"), timeoutSec = 600)
        }
    )

    fun byName(n: String) = all.firstOrNull { it.name == n }
}
