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

    private val COMMON get() = "${Config.module}/src/commonMain"
    private val WORLD get() = Config.tuneFile

    /**
     * Always exposed, whatever the profile. Everything not listed here is
     * project-specific and appears only when a profile names it in `tools=`.
     */
    private val CORE = setOf(
        "git_status", "git_diff", "git_commit_intent", "gradle_task", "run_task"
    )

    /** Every *Main source set except commonMain. */
    private fun platformDirs(): List<String> {
        val src = Config.resolveInside("${Config.module}/src")
        if (!Files.exists(src)) return emptyList()
        return Files.list(src).use { s ->
            s.filter { Files.isDirectory(it) }
                .map { it.fileName.toString() }
                .filter { it.endsWith("Main") && it != "commonMain" }
                .sorted()
                .toList()
        }
    }

    val all: List<Tool> = listOf(

        Tool(
            "tune_constant",
            "Rewrite a source constant, validated against tuneParams.",
            true,
            schema(mapOf("param" to str(), "value" to num()), listOf("param", "value"))
        ) { a ->
            val param = a["param"]!!.jsonPrimitive.content
            val value = a["value"]!!.jsonPrimitive.float

            val range = Config.tuneParams[param]
                ?: return@Tool if (Config.tuneParams.isEmpty())
                    "no tuneParams configured"
                else
                    "unknown param: $param (known: ${Config.tuneParams.keys.joinToString()})"

            if (value !in range) return@Tool "$param must be ${range.start}..${range.endInclusive}"

            val f = Config.resolveInside(WORLD)
            if (!Files.exists(f)) return@Tool "missing $WORLD"

            val re = Regex("""const val $param = [\d.]+f""")
            val text = Files.readString(f)
            if (!re.containsMatchIn(text)) return@Tool "no declaration for $param"

            Files.writeString(f, re.replaceFirst(text, "const val $param = ${value}f"))
            "ok: $param -> $value"
        },

        Tool(
            "platform_leak_check",
            "Platform-only imports that leaked into commonMain.",
            false,
            schema(emptyMap(), emptyList())
        ) {
            val dir = Config.resolveInside(COMMON)
            if (!Files.exists(dir)) return@Tool "missing $COMMON"

            val bad = listOf(
                "import android.",
                "import androidx.activity",
                "import platform.UIKit",
                "import platform.Foundation"
            )
            val hits = mutableListOf<String>()
            Files.walk(dir).use { s ->
                s.filter { Files.isRegularFile(it) && it.toString().endsWith(".kt") }.forEach { p ->
                    Files.readAllLines(p).forEachIndexed { i, l ->
                        val t = l.trim()
                        if (bad.any { t.startsWith(it) }) {
                            hits += "${Config.root.relativize(p)}:${i + 1}: $t"
                        }
                    }
                }
            }
            if (hits.isEmpty()) "clean" else hits.joinToString("\n")
        },

        Tool(
            "expect_actual_completeness",
            "expect declarations missing an actual on any target.",
            false,
            schema(emptyMap(), emptyList())
        ) {
            val re = Regex("""^\s*expect\s+(fun|class|object|val|var)\s+(\w+)""", RegexOption.MULTILINE)
            val found = mutableListOf<Pair<String, String>>()
            val dir = Config.resolveInside(COMMON)
            if (!Files.exists(dir)) return@Tool "missing $COMMON"

            Files.walk(dir).use { s ->
                s.filter { Files.isRegularFile(it) && it.toString().endsWith(".kt") }.forEach { p ->
                    re.findAll(Files.readString(p)).forEach {
                        found += it.groupValues[2] to Config.root.relativize(p).toString()
                    }
                }
            }
            if (found.isEmpty()) return@Tool "no expects"

            fun has(base: String, n: String): Boolean {
                val d = Config.resolveInside(base)
                if (!Files.exists(d)) return false
                val r = Regex("""actual\s+(fun|class|object|val|var)\s+$n\b""")
                var hit = false
                Files.walk(d).use { s ->
                    s.filter { Files.isRegularFile(it) && it.toString().endsWith(".kt") }
                        .forEach { if (!hit) hit = r.containsMatchIn(Files.readString(it)) }
                }
                return hit
            }

            val targets = platformDirs()
            if (targets.isEmpty()) return@Tool "no platform source sets in ${Config.module}"

            val missing = found
                .filter { (n, _) -> targets.any { !has(it, n) } }
                .map { (n, f) -> "$n ($f)" }

            if (missing.isEmpty()) "complete: ${found.size} expects" else "MISSING:\n" + missing.joinToString("\n")
        },

        Tool("git_status", "Porcelain status.", false, schema(emptyMap(), emptyList())) {
            Proc.run(listOf("git", "status", "--porcelain=v1", "--branch"))
        },

        Tool(
            "git_diff",
            "Diff. full=true returns the patch, else a stat summary.",
            false,
            schema(mapOf("full" to bool()), emptyList())
        ) { a ->
            val full = a["full"]?.jsonPrimitive?.booleanOrNull ?: false
            Proc.run(if (full) listOf("git", "diff") else listOf("git", "diff", "--stat"))
        },

        Tool(
            "git_commit_intent",
            "Stage the named paths and commit. Never pushes.",
            true,
            schema(
                mapOf(
                    "paths" to buildJsonObject {
                        put("type", "array"); putJsonObject("items") { put("type", "string") }
                    },
                    "message" to str()
                ),
                listOf("paths", "message")
            )
        ) { a ->
            val paths = a["paths"]!!.jsonArray.map { it.jsonPrimitive.content }
            if (paths.isEmpty()) return@Tool "no paths given"
            paths.forEach { Config.resolveInside(it) }

            val add = Proc.run(listOf("git", "add", "--") + paths)
            val commit = Proc.run(listOf("git", "commit", "-m", a["message"]!!.jsonPrimitive.content))
            "add:\n$add\n\ncommit:\n$commit"
        },

        Tool(
            "gradle_task",
            "Run an allowlisted Gradle task.",
            false,
            schema(mapOf("task" to enumOf("shadowJar", "build", "test")), listOf("task"))
        ) { a ->
            Proc.run(listOf("./gradlew", a["task"]!!.jsonPrimitive.content, "--console=plain"), timeoutSec = 600)
        },

        Tool(
            "run_task",
            "Run a project task declared in the active profile.",
            true,
            schema(mapOf("task" to enumOf(*Config.tasks.keys.toTypedArray())), listOf("task"))
        ) { a ->
            val name = a["task"]!!.jsonPrimitive.content
            val cmd = Config.tasks[name] ?: return@Tool "unknown task: $name"
            Proc.run(listOf("sh", "-c", cmd), timeoutSec = 900)
        }
    ).filter { it.name in CORE || it.name in Config.enabledTools }

    fun byName(n: String) = all.firstOrNull { it.name == n }
}