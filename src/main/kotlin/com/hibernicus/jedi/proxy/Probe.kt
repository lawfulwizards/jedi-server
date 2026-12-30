package com.hibernicus.jedi.proxy

fun main() {
    println("os.name=" + System.getProperty("os.name"))
    println("WSL_DISTRO_NAME=" + (System.getenv("WSL_DISTRO_NAME") ?: "<null>"))
    println("JEDI_ROOT=" + (System.getenv("JEDI_ROOT") ?: "<null>"))
    println("JEDI_PKI=" + (System.getenv("JEDI_PKI") ?: "<null>"))
    val root = System.getenv("JEDI_ROOT") ?: "<null>"
    try {
        val p = java.nio.file.Paths.get(root)
        println("Paths.get(JEDI_ROOT)=" + p)
        println("isDirectory=" + java.nio.file.Files.isDirectory(p))
    } catch (e: Exception) {
        println("Paths.get err: " + e.message)
    }
}
