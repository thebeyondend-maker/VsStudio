package com.mobileide.ui

import android.net.Uri
import android.webkit.ConsoleMessage
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import java.io.File

/** Runs an HTML/JS page and shows its console and errors. */
@Composable
fun RunDialog(page: File, done: () -> Unit) {
    val logs = remember { mutableStateListOf<Pair<Boolean, String>>() }
    var full by remember { mutableStateOf(false) }
    Dialog(onDismissRequest = done, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.systemBarsPadding()) {
                Row {
                    TextButton(onClick = done) { Text("✕ Stop") }
                    TextButton(onClick = { full = !full }) { Text(if (full) "Show console" else "Full screen") }
                }
                AndroidView(
                    factory = { context ->
                        WebView(context).apply {
                            settings.javaScriptEnabled = true
                            settings.allowFileAccess = true
                            settings.allowFileAccessFromFileURLs = true
                            settings.domStorageEnabled = true
                            webChromeClient = object : WebChromeClient() {
                                override fun onConsoleMessage(m: ConsoleMessage): Boolean {
                                    val failed = m.messageLevel() == ConsoleMessage.MessageLevel.ERROR
                                    logs.add(failed to "${m.sourceId().substringAfterLast('/')}:${m.lineNumber()}  ${m.message()}")
                                    return true
                                }
                            }
                            webViewClient = object : WebViewClient() {
                                override fun onReceivedError(
                                    view: WebView,
                                    request: android.webkit.WebResourceRequest,
                                    error: android.webkit.WebResourceError,
                                ) {
                                    logs.add(true to "${error.description} (${error.errorCode})")
                                }
                            }
                            val url = Uri.fromFile(page).toString()
                            val extension = page.extension.lowercase()
                            if (extension == "js" || extension == "mjs") {
                                if (extension == "mjs") {
                                    val script = runCatching { page.readText()
                                        .replace("</", "<\\/") }.getOrElse { "console.error('Cannot read module')" }
                                    loadDataWithBaseURL(url, "<script type=\"module\">$script</script>", "text/html", "utf-8", null)
                                } else {
                                    loadDataWithBaseURL(url, "<script src=\"$url\"></script>", "text/html", "utf-8", null)
                                }
                            } else if (extension == "css") {
                                loadDataWithBaseURL(url, "<style>@import url('$url');</style>", "text/html", "utf-8", null)
                            } else loadUrl(url)
                        }
                    },
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    onRelease = { it.destroy() },
                )
                if (!full) Text("CONSOLE", Modifier.padding(8.dp), style = MaterialTheme.typography.labelMedium)
                if (!full) LazyColumn(Modifier.height(180.dp).fillMaxWidth().padding(horizontal = 8.dp)) {
                    items(logs) { (failed, line) ->
                        Text(line, fontFamily = FontFamily.Monospace, fontSize = 12.sp,
                            color = if (failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface)
                    }
                }
            }
        }
    }
}
