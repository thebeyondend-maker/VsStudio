package com.mobileide.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.platform.LocalContext
import com.mobileide.core.Native
import com.mobileide.core.Toolchain
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** Android shell inside the project folder. */
@Composable
fun TerminalDialog(start: File, done: () -> Unit) {
    var folder by remember { mutableStateOf(start.path) }
    var command by remember { mutableStateOf("") }
    var log by remember { mutableStateOf("Try: ls, cat, grep, mkdir, cp, mv, clang, c++") }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current.applicationContext
    val scroll = rememberScrollState()
    LaunchedEffect(log, scroll.maxValue) { scroll.scrollTo(scroll.maxValue) }

    fun send() {
        val line = command
        if (busy || line.isBlank()) return
        command = ""
        busy = true
        scope.launch {
            val out = withContext(Dispatchers.IO) {
                runCatching { Native.shell(folder.encodeToByteArray(), (Toolchain.shellSetup(context) + line).encodeToByteArray()).decodeToString() }
                    .getOrElse { it.message.orEmpty() }
            }
            val mark = out.lastIndexOf('\u0001')
            log = (log + "\n$ " + line + "\n" + if (mark >= 0) out.take(mark) else "$out\n[stopped]").takeLast(30_000)
            if (mark >= 0) folder = out.substring(mark + 1)
            busy = false
        }
    }

    Dialog(onDismissRequest = done, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = Color(0xFF0C0C0C), contentColor = Color(0xFFB8F5B0)) {
            Column(Modifier.systemBarsPadding().imePadding().padding(8.dp)) {
                TextButton(onClick = done) { Text("✕ " + folder.substringAfterLast('/')) }
                Text(log, Modifier.weight(1f).fillMaxWidth().verticalScroll(scroll),
                    fontFamily = FontFamily.Monospace, fontSize = 13.sp)
                OutlinedTextField(
                    command, { command = it }, Modifier.fillMaxWidth(), singleLine = true,
                    label = { Text(if (busy) "Running…" else "Command") },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None,
                        autoCorrectEnabled = false, imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = { send() }),
                )
            }
        }
    }
}
