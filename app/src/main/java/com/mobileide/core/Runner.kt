package com.mobileide.core

import android.content.Context
import com.chaquo.python.PyObject
import com.chaquo.python.Python
import com.chaquo.python.android.AndroidPlatform
import org.luaj.vm2.lib.jse.JsePlatform
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.PrintStream

/** Local language runtimes. Nothing leaves the phone. */
object Runner {
    val types = setOf("py", "lua", "c", "cpp")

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
        val globals = JsePlatform.standardGlobals()
        globals.STDOUT = PrintStream(bytes, true)
        globals.STDERR = globals.STDOUT
        globals.STDIN = stdin.byteInputStream()
        globals.get("package").set("path", "${file.parent}/?.lua")
        return try {
            globals.loadfile(file.path).call()
            bytes.toString()
        } catch (e: Exception) {
            bytes.toString() + e.message
        }
    }

    @Synchronized
    private fun python(context: Context): PyObject {
        if (!Python.isStarted()) Python.start(AndroidPlatform(context.applicationContext))
        return Python.getInstance().getModule("runner")
    }
}
