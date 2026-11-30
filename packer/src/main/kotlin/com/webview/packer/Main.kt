package com.webview.packer

import java.io.File
import kotlin.system.exitProcess

//========== COMMAND LINE ==========
// Run by tool/build_apk.py in the project folder:
//   java -jar template/packer.jar --app apps/google --number 5 --output dist/google-v1.0.0-build5.apk
//
// Paths are relative to the working directory on purpose: Windows passes
// arguments to Java in the system code page, which can't hold every folder name.
//
// Prints "STEP <text>" lines as progress; on failure "ERROR: <text>" and exit code 1.

fun main(args: Array<String>) {
    System.setProperty("java.awt.headless", "true")
    try {
        val options = parse(args)
        fun option(name: String) = requireNotNull(options[name]) { "Missing option --$name" }
        val number = requireNotNull(option("number").toIntOrNull()?.takeIf { it > 0 }) {
            "The build number must be a whole number from 1 to ${Int.MAX_VALUE}"
        }
        val root = File("").absoluteFile
        Packer.build(
            template = Template.load(File(root, options["template"] ?: "template")),
            app = AppSettings.load(File(root, option("app"))),
            key = SigningKey.load(root),
            number = number,
            output = File(root, option("output")),
            step = { println("STEP $it") },
        )
    } catch (e: Throwable) {
        // Expected problems (wrong settings, wrong password) explain themselves; others need the trace.
        println("ERROR: ${e.message?.takeIf { it.isNotBlank() } ?: e.javaClass.simpleName}")
        if (e !is IllegalArgumentException) e.printStackTrace(System.out)
        exitProcess(1)
    }
}

private fun parse(args: Array<String>): Map<String, String> {
    require(args.size % 2 == 0 && args.filterIndexed { i, _ -> i % 2 == 0 }.all { it.startsWith("--") }) {
        "Usage: --app <folder> --number <n> --output <file.apk> [--template <folder>]"
    }
    return args.toList().chunked(2).associate { (name, value) -> name.removePrefix("--") to value }
}
