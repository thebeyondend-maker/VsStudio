package com.mobileide.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.mobileide.core.Runner
import com.mobileide.core.Toolchain
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** Runs Python, Lua, C or C++ and shows output and errors. */
@Composable
fun ConsoleDialog(file: File, done: () -> Unit) {
    val context = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    var input by rememberSaveable { mutableStateOf("") }
    var output by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var stops by rememberSaveable { mutableStateOf("") }

    Dialog(onDismissRequest = done, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.systemBarsPadding().imePadding().padding(8.dp)) {
                Row {
                    TextButton(onClick = done) { Text("✕ Close") }
                    val external = file.extension.lowercase() in Toolchain.externalTypes
                    if (external && Toolchain.isTermuxInstalled(context)) {
                        TextButton(onClick = {
                            val launched = Toolchain.runInTermux(context, file, input)
                            output = if (launched) "Launched in Termux. Keep the project open and synchronize changes before running." else "Cannot launch Termux."
                        }) { Text("Termux") }
                    } else if (external) {
                        TextButton(onClick = { Toolchain.openTermuxStore(context) }) { Text("Get Termux") }
                    }
                    if (!external) {
                        Button(enabled = !busy, onClick = {
                            busy = true
                            output = "Running… (the first C/C++ run unpacks Clang, please wait)"
                            scope.launch {
                                output = withContext(Dispatchers.IO) {
                                    runCatching { Runner.run(context, file, input, stops) }.getOrElse { "Error: ${it.message}" }
                                }
                                busy = false
                            }
                        }) { Text("▶ Run " + file.name) }
                    }
                }
                if (file.extension.lowercase() == "py") OutlinedTextField(stops, { stops = it }, Modifier.fillMaxWidth(),
                    label = { Text("Breakpoints (lines), e.g. 3, 7") }, singleLine = true)
                OutlinedTextField(input, { input = it }, Modifier.fillMaxWidth(), label = { Text("Input (stdin)") }, maxLines = 3)
                SelectionContainer(Modifier.weight(1f)) {
                    Text(output, Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                        fontFamily = FontFamily.Monospace, fontSize = 13.sp)
                }
            }
        }
    }
}
