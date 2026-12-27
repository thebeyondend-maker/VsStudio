package com.mobileide.core

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import java.io.File
import java.io.FileNotFoundException
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

/** Local Clang: unpacked on first use, then compiles and runs one C/C++ file. */
object Toolchain {
    val externalTypes = setOf(
        "kt", "kts", "java", "rs", "go", "ts", "tsx",
        "sh", "bash", "rb", "php", "swift", "r", "cs",
    )

    // Named "usr" so that --sysroot=filesDir finds headers
    private fun usr(context: Context) = File(context.filesDir, "usr")
    private fun flags(context: Context) =
        "--sysroot=${context.filesDir} --target=aarch64-linux-android24 -B${usr(context)}/lib -L${usr(context)}/lib -fuse-ld=lld"

    @Synchronized
    private fun install(context: Context): File {
        val usr = usr(context)
        val ready = File(usr, ".ready")
        val clang = File(usr, "bin/clang")
        val lld = listOf(File(usr, "bin/ld.lld"), File(usr, "bin/lld")).firstOrNull { it.exists() }
        if (ready.exists() && clang.exists() && lld != null) return usr
        ready.delete()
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
        val program = cachedProgram(context, file)
        if (!program.exists()) {
            val command = listOf("$usr/bin/$compiler") + flags(context).split(" ") +
                listOf("-Wall", "-Wextra", language, file.path, "-o", program.path)
            val (built, messages) = exec(context, file.parentFile!!, "", 90, *command.toTypedArray())
            if (built != 0) return "$messages\n[compile error]"
        }
        val (code, output) = exec(context, file.parentFile!!, stdin, 10, program.path)
        return "$output\n[exit $code]"
    }

    private fun cachedProgram(context: Context, file: File): File {
        val digest = MessageDigest.getInstance("SHA-256")
        digest.update(file.extension.lowercase().encodeToByteArray())
        digest.update(flags(context).encodeToByteArray())
        File(usr(context), ".ready").takeIf { it.exists() }?.let { digest.update(it.readBytes()) }
        digest.update(file.readBytes())
        file.parentFile?.listFiles()?.filter { candidate ->
            candidate.isFile && candidate.extension.lowercase() in setOf("h", "hh", "hpp", "hxx", "c", "cc", "cpp", "cxx")
        }?.sortedBy { it.path }?.forEach { candidate ->
            digest.update(candidate.path.encodeToByteArray())
            digest.update(candidate.readBytes())
        }
        val hash = digest.digest().joinToString("") { "%02x".format(it) }.take(20)
        return File(context.cacheDir, "program-$hash")
    }

    fun isTermuxInstalled(context: Context): Boolean =
        runCatching {
            context.packageManager.getPackageInfo("com.termux", 0)
            true
        }.getOrDefault(false)

    fun openTermuxStore(context: Context) {
        runCatching {
            context.startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse("https://f-droid.org/packages/com.termux/"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }
    }

    fun runInTermux(context: Context, file: File, stdin: String): Boolean {
        if (!isTermuxInstalled(context)) return false
        val extension = file.extension.lowercase()
        val terminalCommand = when (extension) {
            "kt" -> "kotlinc ${shellQuote(file.path)} -include-runtime -d /tmp/mobileide.jar && java -jar /tmp/mobileide.jar"
            "kts" -> "kotlinc -script ${shellQuote(file.path)}"
            "java" -> {
                val source = file.readText()
                val packageName = Regex("""(?m)^\s*package\s+([A-Za-z_][\w.]*)\s*;""")
                    .find(source)?.groupValues?.get(1)
                val className = Regex("""(?m)\b(?:public\s+)?class\s+([A-Za-z_][\w]*)""")
                    .find(source)?.groupValues?.get(1) ?: file.nameWithoutExtension
                val qualifiedName = if (packageName.isNullOrBlank()) className else "$packageName.$className"
                "javac ${shellQuote(file.path)} && cd ${shellQuote(file.parent)} && java ${shellQuote(qualifiedName)}"
            }
            "rs" -> "rustc ${shellQuote(file.path)} -o /tmp/mobileide-rust && /tmp/mobileide-rust"
            "go" -> "go run ${shellQuote(file.path)}"
            "ts", "tsx" -> "npx ts-node ${shellQuote(file.path)}"
            "js", "mjs" -> "node ${shellQuote(file.path)}"
            "sh", "bash" -> "bash ${shellQuote(file.path)}"
            "rb" -> "ruby ${shellQuote(file.path)}"
            "php" -> "php ${shellQuote(file.path)}"
            "swift" -> "swift ${shellQuote(file.path)}"
            "r" -> "Rscript ${shellQuote(file.path)}"
            "cs" -> "dotnet script ${shellQuote(file.path)}"
            else -> "bash ${shellQuote(file.path)}"
        }
        val script = buildString {
            append("cd ")
            append(shellQuote(file.parent))
            append(" && ")
            append(terminalCommand)
        }
        val finalScript = if (stdin.isNotEmpty()) {
            "printf %s ${shellQuote(stdin)} | sh -c ${shellQuote(script)}"
        } else {
            script
        }
        val intent = Intent("com.termux.RUN_COMMAND").apply {
            setClassName("com.termux", "com.termux.app.RunCommandService")
            putExtra("com.termux.RUN_COMMAND_PATH", "/data/data/com.termux/files/usr/bin/bash")
            putExtra("com.termux.RUN_COMMAND_ARGUMENTS", arrayOf("-lc", finalScript))
            putExtra("com.termux.RUN_COMMAND_WORKDIR", file.parent)
            putExtra("com.termux.RUN_COMMAND_SESSION_ACTION", 0)
        }
        return runCatching {
            context.startService(intent)
            true
        }.getOrElse {
            runCatching {
                context.sendBroadcast(intent)
                true
            }.getOrDefault(false)
        }
    }

    private fun shellQuote(value: String): String {
        val quoted = buildString {
            append('\'')
            for (character in value) {
                if (character == '\'') append("'\\''") else append(character)
            }
            append('\'')
        }
        return quoted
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
