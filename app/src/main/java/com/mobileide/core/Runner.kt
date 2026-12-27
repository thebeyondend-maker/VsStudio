package com.mobileide.core

import android.content.Context
import com.chaquo.python.PyObject
import com.chaquo.python.Python
import com.chaquo.python.android.AndroidPlatform
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/** Python runs on the phone; C and C++ are compiled by wandbox.org. */
object Runner {
    val types = setOf("py", "c", "cpp")

    fun run(context: Context, file: File, stdin: String): String = when (file.extension.lowercase()) {
        "py" -> python(context).callAttr("run", file.path, stdin).toString()
        "c" -> remote(file.readText(), "gcc-head-c", stdin)
        else -> remote(file.readText(), "gcc-head", stdin)
    }

    fun extend(context: Context, script: File, text: String): String =
        python(context).callAttr("extend", script.path, text).toString()

    private fun python(context: Context): PyObject {
        if (!Python.isStarted()) Python.start(AndroidPlatform(context.applicationContext))
        return Python.getInstance().getModule("runner")
    }

    private fun remote(code: String, compiler: String, stdin: String): String {
        val body = JSONObject().put("compiler", compiler).put("code", code)
            .put("stdin", stdin).put("options", "warning")
        val http = URL("https://wandbox.org/api/compile.json").openConnection() as HttpURLConnection
        try {
            http.connectTimeout = 15_000
            http.readTimeout = 60_000
            http.doOutput = true
            http.setRequestProperty("Content-Type", "application/json")
            http.outputStream.use { it.write(body.toString().toByteArray()) }
            check(http.responseCode == 200) { "Compiler server error ${http.responseCode}" }
            val r = JSONObject(http.inputStream.bufferedReader().readText())
            return listOf("compiler_error", "program_output", "program_error", "signal")
                .joinToString("") { r.optString(it) } + "\n[exit ${r.optString("status")}]"
        } finally {
            http.disconnect()
        }
    }
}
