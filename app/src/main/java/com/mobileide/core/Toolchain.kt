package com.mobileide.core

import android.content.Context
import android.os.Build
import java.io.File
import java.io.FileNotFoundException
import java.util.concurrent.TimeUnit

/** Local Clang: unpacked on first use, then compiles and runs one C/C++ file. */
object Toolchain {
    // Named "usr" so that --sysroot=filesDir finds headers
    private fun usr(context: Context) = File(context.filesDir, "usr")
    private fun flags(context: Context) =
        "--sysroot=${context.filesDir} --target=aarch64-linux-android24 -B${usr(context)}/lib -L${usr(context)}/lib -fuse-ld=lld"

    @Synchronized
    private fun install(context: Context): File {
        val usr = usr(context)
        val ready = File(usr, ".ready")
        if (ready.exists()) return usr
        check("arm64-v8a" in Build.SUPPORTED_ABIS) { "C/C++ needs an arm64 phone" }
        val archive = File(context.cacheDir, "toolchain.tgz")
        try {
            context.assets.open("toolchain.tgz").use { input -> archive.outputStream().use { input.copyTo(it) } }
        } catch (e: FileNotFoundException) {
            error("Clang is not in this build. Check the 'toolchain' lines in the GitHub Actions log.")
        }
        usr.mkdirs()
        val (code, log) = exec(context, usr, "", 600, "/system/bin/tar", "-xzf", archive.path, "-C", usr.path)
        archive.delete()
        check(code == 0) { "Cannot unpack Clang:\n$log" }
        ready.createNewFile()
        return usr
    }

    fun run(context: Context, file: File, stdin: String): String {
        val usr = install(context)
        val extension = file.extension.lowercase()
        val compiler = if (extension == "c") "clang" else "clang++"
        val language = if (extension == "c") "-std=c17" else "-std=c++17"
        val program = File(context.cacheDir, "program")
        program.delete()
        val command = listOf("$usr/bin/$compiler") + flags(context).split(" ") +
            listOf("-Wall", "-Wextra", language, file.path, "-o", program.path)
        val (built, messages) = exec(context, file.parentFile!!, "", 90, *command.toTypedArray())
        if (built != 0) return "$messages\n[compile error]"
        val (code, output) = exec(context, file.parentFile!!, stdin, 10, program.path)
        return "$messages$output\n[exit $code]"
    }

    /** Terminal compiler commands, once unpacked. */
    fun shellSetup(context: Context): String {
        val usr = usr(context)
        if (!File(usr, ".ready").exists()) return ""
        fun command(name: String, bin: String) =
            "$name() { LD_LIBRARY_PATH=$usr/lib TMPDIR=${context.cacheDir} $usr/bin/$bin ${flags(context)} \"\$@\"; }; "
        return command("clang", "clang") +
            command("cc", "clang") +
            command("cxx", "clang++") +
            command("c++", "clang++") +
            command("g++", "clang++") +
            command("gcc", "clang")
    }

    private fun exec(context: Context, folder: File, input: String, seconds: Long, vararg command: String): Pair<Int, String> {
        val log = File.createTempFile("run", ".log", context.cacheDir)
        try {
            val builder = ProcessBuilder(*command).directory(folder).redirectErrorStream(true).redirectOutput(log)
            builder.environment()["LD_LIBRARY_PATH"] = "${usr(context)}/lib"
            builder.environment()["TMPDIR"] = context.cacheDir.path
            val process = builder.start()
            runCatching { process.outputStream.use { it.write(input.toByteArray()) } }
            val done = process.waitFor(seconds, TimeUnit.SECONDS)
            if (!done) process.destroyForcibly()
            val text = log.inputStream().use {
                it.skip(maxOf(0L, log.length() - 20_000))
                it.readBytes().decodeToString()
            }
            return if (done) process.exitValue() to text else -1 to "$text\n[stopped after $seconds s]"
        } finally {
            log.delete()
        }
    }
}
