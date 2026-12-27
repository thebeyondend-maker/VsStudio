package com.mobileide.core

import android.content.Context
import com.chaquo.python.PyObject
import com.chaquo.python.Python
import com.chaquo.python.android.AndroidPlatform
import org.luaj.vm2.lib.jse.JsePlatform
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.PrintStream
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException

/** Local language runtimes. Nothing leaves the phone. */
object Runner {
    val consoleTypes = setOf("py", "lua", "c", "cpp")
    val browserTypes = setOf("html", "htm", "js", "mjs", "css")
    val types = consoleTypes + browserTypes

    fun run(context: Context, file: File, stdin: String, breakpoints: String): String =
        when (file.extension.lowercase()) {
            "lua" -> lua(file, stdin)
            "c", "cpp" -> Toolchain.run(context, file, stdin)
            else -> python(context).callAttr("run", file.path, stdin, breakpoints).toString()
        }

    fun checkPython(context: Context, code: String): String =
        python(context).callAttr("check", code).toString()

    fun extend(context: Context, script: File, text: String): String =
        python(context).callAttr("extend", script.path, text).toString()

    private fun lua(file: File, stdin: String): String {
        val bytes = ByteArrayOutputStream()
        val executor: ExecutorService = Executors.newSingleThreadExecutor()
        return try {
            val task = executor.submit<String> {
                val globals = JsePlatform.standardGlobals()
                globals.STDOUT = PrintStream(bytes, true)
                globals.STDERR = globals.STDOUT
                globals.STDIN = stdin.byteInputStream()
                globals.get("package").set("path", "${file.parent}/?.lua")
                globals.load(
                    "debug.sethook(function() error(\"Stopped after 10 seconds\") end, \"l\", 1000000)"
                ).call()
                globals.loadfile(file.path).call()
                bytes.toString()
            }
            try {
                task.get(10, TimeUnit.SECONDS)
            } catch (_: TimeoutException) {
                task.cancel(true)
                bytes.toString() + "\n[stopped after 10 s]"
            }
        } catch (e: Exception) {
            bytes.toString() + "\n" + (e.cause?.message ?: e.message ?: e.toString())
        } finally {
            executor.shutdownNow()
        }
    }

    @Synchronized
    private fun python(context: Context): PyObject {
        if (!Python.isStarted()) Python.start(AndroidPlatform(context.applicationContext))
        return Python.getInstance().getModule("runner")
    }
}
