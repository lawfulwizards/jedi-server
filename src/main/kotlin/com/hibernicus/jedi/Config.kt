package com.hibernicus.jedi

import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths
import java.security.SecureRandom

object Config {

    private val file: Path = Paths.get(System.getenv("JEDI_CONFIG") ?: "jedi.properties")
        .toAbsolutePath().normalize()

    private val raw: Map<String, String> = run {
        if (!Files.exists(file)) return@run emptyMap()
        Files.readAllLines(file)
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("#") }
            .mapNotNull { line ->
                val i = line.indexOf('=')
                if (i <= 0) null else line.substring(0, i).trim() to line.substring(i + 1).trim()
            }
            .toMap()
    }

    private fun v(envKey: String, fileKey: String): String? =
        System.getenv(envKey)?.takeIf { it.isNotBlank() }
            ?: raw[fileKey]?.takeIf { it.isNotBlank() }

    private fun isWsl(): Boolean =
        System.getenv("WSL_DISTRO_NAME") != null ||
                runCatching { Files.readString(Paths.get("/proc/version")) }
                    .getOrDefault("").contains("microsoft", true)

    /**
     * True when the running JVM is a Windows `java.exe` (cannot read /mnt/c paths).
     * Under WSL interop, `WSL_DISTRO_NAME` is force-injected into every child,
     * including the Windows JVM, so `isWsl()` alone is not a reliable signal for
     * whether to translate `C:/...` to `/mnt/c/...`. Only a Linux JVM inside WSL
     * benefits from that translation; a Windows JVM must keep the drive letter.
     */
    private fun isWindowsJvm(): Boolean =
        System.getProperty("os.name").startsWith("Windows", ignoreCase = true)

    private fun normalizePath(input: String): String {
        var s = input.trim().trim('"', '\'').replace('\\', '/')
        if (isWsl() && !isWindowsJvm() && Regex("^[A-Za-z]:/").containsMatchIn(s)) {
            s = "/mnt/${s[0].lowercaseChar()}" + s.substring(2)
        }
        val home = System.getProperty("user.home")
        s = when {
            s == "~" -> home
            s.startsWith("~/") -> home + s.substring(1)
            else -> s
        }
        return s.trimEnd('/')
    }

    val root: Path = run {
        val c = v("JEDI_ROOT", "root") ?: throw IllegalStateException(
            "no root configured. copy jedi.properties.example to jedi.properties"
        )
        Paths.get(normalizePath(c)).toAbsolutePath().normalize()
    }

    val module: String = v("JEDI_MODULE", "module") ?: "app"
    val pkg: String = v("JEDI_PACKAGE", "package") ?: "com.hibernicus.saber"
    val pkgPath: String = pkg.replace('.', '/')

    val tuneFile: String = v("JEDI_TUNE_FILE", "tuneFile")
        ?: "$module/src/commonMain/kotlin/$pkgPath/SaberWorld.kt"

    val tuneParams: Map<String, ClosedFloatingPointRange<Float>> get() = run {
        val spec = profileProps["tuneParams"] ?: v("JEDI_TUNE_PARAMS", "tuneParams") ?: ""
        spec.split(',').mapNotNull { part ->
            val bits = part.split(':')
            if (bits.size != 3) return@mapNotNull null
            val lo = bits[1].toFloatOrNull() ?: return@mapNotNull null
            val hi = bits[2].toFloatOrNull() ?: return@mapNotNull null
            bits[0].trim() to lo..hi
        }.toMap()
    }

    val port: Int = v("JEDI_PORT", "port")?.toIntOrNull() ?: 8777
    val readOnly: Boolean = v("JEDI_READ_ONLY", "readOnly")?.toBoolean() ?: false
    val token: String = v("JEDI_TOKEN", "token") ?: generateAndPersist()
    /** Venice API key, env only, never persisted. */
    val veniceKey: String? = System.getenv("JEDI_VENICE_KEY")?.takeIf { it.isNotBlank() }

    /** Absolute path to the CA directory, Windows forward-slash form. */
    val pki: String = v("JEDI_PKI", "pki") ?: "C:/Users/lawfu/jedi/pki"
    val proxyEnabled: Boolean = v("JEDI_PROXY_ENABLED", "proxyEnabled")?.toBoolean() ?: true
    val proxyPort: Int = v("JEDI_PROXY_PORT", "proxyPort")?.toIntOrNull() ?: 8747

    /**
     * Project profile name, read from `profiles/<name>.properties` beside this
     * config. Empty or missing means core tools only — the server stays usable
     * for git and Gradle without knowing anything about the project.
     */
    val profile: String? = v("JEDI_PROFILE", "profile")

    private val profileProps: Map<String, String> = run {
        val name = profile ?: return@run emptyMap()
        val dir = file.parent?.resolve("profiles") ?: Paths.get("profiles")
        val f = dir.resolve("$name.properties")
        if (!Files.exists(f)) return@run emptyMap()
        Files.readAllLines(f)
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("#") }
            .mapNotNull { line ->
                val i = line.indexOf('=')
                if (i <= 0) null else line.substring(0, i).trim() to line.substring(i + 1).trim()
            }
            .toMap()
    }

    /** Extra tools enabled by the profile, on top of the always-on core set. */
    val enabledTools: Set<String> = (profileProps["tools"] ?: "")
        .split(',')
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .toSet()

    /** Named commands the `run_task` tool may execute. */
    val tasks: Map<String, String> = profileProps
        .filterKeys { it.startsWith("task.") }
        .mapKeys { it.key.removePrefix("task.") }

    private fun generateAndPersist(): String {
        val t = ByteArray(24).also { SecureRandom().nextBytes(it) }.joinToString("") { "%02x".format(it) }
        if (Files.exists(file)) {
            val text = Files.readString(file)
            if (!Regex("""(?m)^\s*token\s*=""").containsMatchIn(text)) {
                Files.writeString(file, text.trimEnd() + "\ntoken=$t\n")
            }
        }
        return t
    }

    fun resolveInside(rel: String): Path {
        val p = root.resolve(rel).normalize()
        require(p.startsWith(root)) { "escapes root: $rel" }
        return p
    }

    /** Root is mandatory; a missing module only warns. */
    fun validate() {
        if (!Files.isDirectory(root)) {
            throw IllegalStateException("root=$root is not a directory")
        }
        if (!Files.isDirectory(root.resolve(module))) {
            println("warning: $module/ not present - module tools will report missing")
        }
    }
}