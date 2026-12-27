@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)

package com.mobileide.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.*
import androidx.compose.ui.text.input.*
import com.mobileide.core.Native
import com.mobileide.core.Runner
import com.mobileide.core.Toolchain
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mobileide.IdeViewModel
import com.mobileide.core.Template
import kotlinx.coroutines.launch

@Composable
fun IdeApp(vm: IdeViewModel) {
    if (vm.project == null) ProjectsScreen(vm) else EditorScreen(vm)

    vm.error?.let {
        AlertDialog(
            onDismissRequest = vm::clearError,
            confirmButton = { TextButton(onClick = vm::clearError) { Text("OK") } },
            text = { Text(it) },
        )
    }
}

@Composable
private fun ProjectsScreen(vm: IdeViewModel) {
    var creating by rememberSaveable { mutableStateOf(false) }
    var template by rememberSaveable { mutableStateOf(Template.WEB) }

    var doomed by remember { mutableStateOf<java.io.File?>(null) }
    doomed?.let { ConfirmDelete(vm, it) { doomed = null } }

    Scaffold(
        topBar = { TopAppBar(title = { Text("Projects") }, actions = {
            val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
                uri?.let(vm::importFolder)
            }
            TextButton(onClick = { picker.launch(null) }) { Text("Open folder") }
            ThemeMenu(vm)
        }) },
        floatingActionButton = {
            ExtendedFloatingActionButton(onClick = { creating = true }) { Text("+ New project") }
        },
    ) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding)) {
            items(vm.projects, key = { it.name }) { dir ->
                ListItem(
                    headlineContent = { Text(dir.name) },
                    modifier = Modifier.combinedClickable(onClick = { vm.open(dir) }, onLongClick = { doomed = dir }),
                )
            }
        }
    }

    if (creating) NameDialog(
        title = "New project",
        onDismiss = { creating = false },
        onConfirm = { creating = false; vm.createProject(it, template) },
    ) {
        Row(Modifier.horizontalScroll(rememberScrollState())) {
            Template.entries.forEach {
                FilterChip(
                    selected = it == template,
                    onClick = { template = it },
                    label = { Text(it.title) },
                    modifier = Modifier.padding(end = 8.dp),
                )
            }
        }
    }
}

@Composable
private fun EditorScreen(vm: IdeViewModel) {
    val drawer = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    var creating by rememberSaveable { mutableStateOf(false) }
    var searching by rememberSaveable { mutableStateOf(false) }
    var doomed by remember { mutableStateOf<java.io.File?>(null) }
    doomed?.let { ConfirmDelete(vm, it) { doomed = null } }
    if (searching) SearchDialog(vm) { opened ->
        searching = false
        if (opened) scope.launch { drawer.close() }
    }

    val exporter = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        uri?.let(vm::exportProject)
    }

    val zipper = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        uri?.let(vm::exportZip)
    }
    var terminal by remember { mutableStateOf(false) }
    if (terminal) vm.project?.let { TerminalDialog(it) { terminal = false; vm.reload() } }

    BackHandler { if (drawer.isOpen) scope.launch { drawer.close() } else vm.close() }

    ModalNavigationDrawer(
        drawerState = drawer,
        gesturesEnabled = drawer.isOpen,
        drawerContent = {
            ModalDrawerSheet {
                var collapsed by remember { mutableStateOf(emptySet<String>()) }
                Row {
                    TextButton(onClick = { creating = true }) { Text("+ New file") }
                    TextButton(onClick = { searching = true }) { Text("Search") }
                    TextButton(onClick = { exporter.launch(null) }) { Text("Export") }
                }
                Row {
                    TextButton(onClick = { vm.save(); terminal = true }) { Text("Terminal") }
                    TextButton(onClick = { zipper.launch(vm.project?.name + ".zip") }) { Text("Save ZIP") }
                }
                Text("EXPLORER · " + vm.project?.name.orEmpty(), Modifier.padding(16.dp), style = MaterialTheme.typography.labelMedium)
                val visible = vm.tree.filter { n -> collapsed.none { n.file.path.startsWith("$it/") } }
                LazyColumn {
                    items(visible, key = { it.file.path }) { node ->
                        val path = node.file.path
                        val isDir = node.file.isDirectory
                        val mark = if (!isDir) "   " else if (path in collapsed) "▸  " else "▾  "
                        Text(
                            text = mark + node.file.name,
                            fontSize = 14.sp,
                            color = if (node.file == vm.file) MaterialTheme.colorScheme.primary else Color.Unspecified,
                            modifier = Modifier
                                .fillMaxWidth()
                                .combinedClickable(
                                    onClick = {
                                        if (isDir) {
                                            collapsed = if (path in collapsed) collapsed - path else collapsed + path
                                        } else {
                                            vm.openFile(node.file)
                                            scope.launch { drawer.close() }
                                        }
                                    },
                                    onLongClick = { doomed = node.file },
                                )
                                .padding(start = (12 + node.depth * 14).dp, top = 8.dp, bottom = 8.dp),
                        )
                    }
                }
            }
        },
    ) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text((vm.file?.name ?: vm.project?.name.orEmpty()) + if (vm.dirty) " •" else "") },
                    navigationIcon = { TextButton(onClick = { scope.launch { drawer.open() } }) { Text("☰") } },
                    actions = {
                        var running by remember { mutableStateOf<java.io.File?>(null) }
                        running?.let {
                            val extension = it.extension.lowercase()
                            if (extension in Runner.consoleTypes || extension in Toolchain.externalTypes) ConsoleDialog(it) { running = null }
                            else RunDialog(it) { running = null }
                        }
                        val page = vm.file?.takeIf {
                            it.extension.lowercase() in Runner.types || it.extension.lowercase() in Toolchain.externalTypes
                        }
                            ?: vm.project?.resolve("index.html")?.takeIf { it.exists() }
                        TextButton(onClick = { vm.save(); running = page }, enabled = page != null) { Text("▶") }
                        TextButton(onClick = { vm.save() }, enabled = vm.dirty) { Text("Save") }
                        ThemeMenu(vm)
                        TextButton(onClick = { vm.close() }) { Text("✕") }
                    },
                )
            },
        ) { padding ->
            val modifier = Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding).imePadding()
            val file = vm.file
            if (file == null) {
                Box(modifier, Alignment.Center) { Text("Open a file from ☰") }
            } else {
                Column(modifier) {
                    vm.pinned?.let {
                        ReferencePane(vm, it, Modifier.weight(1f))
                        HorizontalDivider(thickness = 2.dp)
                    }
                    key(file.path) { CodeEditor(vm, file.extension.lowercase(), Modifier.weight(1f).fillMaxWidth()) }
                }
            }
        }
    }

    if (creating) NameDialog(
        title = "New file (e.g. src/util.cpp)",
        onDismiss = { creating = false },
        onConfirm = {
            creating = false
            vm.createFile(it)
            scope.launch { drawer.close() }
        },
    )
}

@Composable
private fun CodeEditor(vm: IdeViewModel, ext: String, modifier: Modifier) {
    val value = vm.value
    val text = value.text
    val hash = ext == "py"
    val code = ext in codeTypes
    val style = TextStyle(fontFamily = FontFamily.Monospace, fontSize = vm.fontSize.sp, lineHeight = (vm.fontSize + 6).sp,
        color = MaterialTheme.colorScheme.onSurface,
        lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None))
    val lineHeight = with(LocalDensity.current) { kotlin.math.ceil((vm.fontSize + 6).sp.toPx()) }
    val divider = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
    val lines = remember(text) { text.count { it == '\n' } + 1 }
    val numbers = remember(lines) { (1..lines).joinToString("\n") }
    val brackets = remember(text) { if (code) Native.check(text.encodeToByteArray(), hash).decodeToString() else "" }
    val context = LocalContext.current.applicationContext
    var pyError by remember { mutableStateOf("") }
    LaunchedEffect(text) {
        if (ext == "py") {
            delay(600)
            pyError = withContext(Dispatchers.IO) { runCatching { Runner.checkPython(context, text) }.getOrDefault("") }
        }
    }
    val problem = pyError.ifEmpty { brackets }
    val badLine = Regex("Line (\\d+)").find(problem)?.groupValues?.get(1)?.toInt()
    val colors = remember(code, hash, value.selection.start) { highlighter(code, hash, value.selection.start) }
    val cursor = value.selection.start
    val before = text.take(cursor)

    Column(modifier) {
        Row(Modifier.weight(1f).verticalScroll(rememberScrollState()).drawBehind {
            badLine?.let { drawRect(Color(0x40FF4444), Offset(0f, (it - 1) * lineHeight), Size(size.width, lineHeight)) }
            if (vm.dividers) for (i in 1..lines) drawLine(divider, Offset(0f, i * lineHeight), Offset(size.width, i * lineHeight))
        }) {
            Text(numbers, style = style.copy(color = MaterialTheme.colorScheme.outline, textAlign = TextAlign.End),
                modifier = Modifier.padding(horizontal = 8.dp))
            Box(Modifier.weight(1f).horizontalScroll(rememberScrollState())) {
                BasicTextField(
                    value = value,
                    onValueChange = vm::edit,
                    textStyle = style,
                    visualTransformation = colors,
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None, autoCorrectEnabled = false),
                    modifier = Modifier.defaultMinSize(minWidth = 280.dp, minHeight = 400.dp).padding(end = 24.dp),
                )
            }
        }
        Text(
            "Ln ${before.count { it == '\n' } + 1}, Col ${cursor - before.lastIndexOf('\n')}   " +
                problem.ifEmpty { if (code) "✓ Brackets OK" else "" },
            color = if (problem.isEmpty()) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.padding(horizontal = 8.dp),
        )
        listOf("Tab", "{", "}", "(", ")", "[", "]", ";", "\"", "'", "=", "<", ">", "/", "#", ":", "+", "-", "*", "&", "|", "!", "_", "\\").chunked(12).forEach { keys ->
          Row(Modifier.horizontalScroll(rememberScrollState())) {
            keys.forEach { key ->
                TextButton(onClick = {
                    val insert = if (key == "Tab") "    " else key
                    val s = value.selection
                    vm.edit(TextFieldValue(text.replaceRange(s.min, s.max, insert), TextRange(s.min + insert.length)))
                }) { Text(key, fontFamily = FontFamily.Monospace) }
            }
          }
        }
    }
}

private val syntax = listOf(Color(0xFF3B82D6), Color(0xFFC0704A), Color(0xFF5F9148), Color(0xFF8A9E5C),
    Color(0xFFD4A017), Color(0xFFC060C0), Color(0xFF179FFF))

private fun highlighter(code: Boolean, hash: Boolean, cursor: Int) = VisualTransformation { source ->
    val out = AnnotatedString.Builder(source)
    if (code && source.length < 100_000) {
        val spans = Native.highlight(source.text, hash, cursor)
        for (i in spans.indices step 3) {
            val kind = spans[i + 2]
            val look = if (kind == 7) SpanStyle(background = Color(0x333B82D6)) else SpanStyle(color = syntax[kind])
            out.addStyle(look, spans[i], spans[i + 1])
        }
    }
    TransformedText(out.toAnnotatedString(), OffsetMapping.Identity)
}

@Composable
private fun ThemeMenu(vm: IdeViewModel) {
    var open by remember { mutableStateOf(false) }
    Box {
        TextButton(onClick = { open = true }) { Text("⚙") }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            AppTheme.entries.forEach {
                DropdownMenuItem(text = { Text(it.title) }, onClick = { vm.pickTheme(it); open = false })
            }
            HorizontalDivider()
            DropdownMenuItem(text = { Text("Font bigger") }, onClick = { vm.changeFont(1) })
            DropdownMenuItem(text = { Text("Font smaller") }, onClick = { vm.changeFont(-1) })
            DropdownMenuItem(text = { Text(if (vm.dividers) "✓ Line dividers" else "Line dividers") }, onClick = { vm.toggleDividers() })
            if (vm.file != null) DropdownMenuItem(text = { Text("Pin to split view") }, onClick = { vm.pin(vm.file); open = false })
            if (vm.file != null) vm.extensions().forEach { script ->
                DropdownMenuItem(text = { Text("Ext: " + script.nameWithoutExtension) }, onClick = { vm.applyExtension(script); open = false })
            }
        }
    }
}

@Composable
private fun ConfirmDelete(vm: IdeViewModel, target: java.io.File, done: () -> Unit) {
    var name by remember { mutableStateOf(target.name) }
    AlertDialog(
        onDismissRequest = done,
        title = { Text(target.name) },
        text = {
            Column {
                OutlinedTextField(name, { name = it }, singleLine = true)
                Text("Delete cannot be undone.")
            }
        },
        confirmButton = {
            TextButton(onClick = { vm.rename(target, name); done() }, enabled = name.isNotBlank() && name != target.name) { Text("Rename") }
        },
        dismissButton = {
            Row {
                TextButton(onClick = { vm.delete(target); done() }) { Text("Delete") }
                TextButton(onClick = done) { Text("Cancel") }
            }
        },
    )
}

private val codeTypes = setOf(
    "c", "h", "cpp", "hpp", "cc", "cxx",
    "kt", "kts", "java",
    "js", "mjs", "ts", "tsx", "json",
    "css", "html", "htm",
    "py", "lua",
    "rs", "go", "sh", "bash", "rb", "php", "swift", "r", "cs",
)

@Composable
private fun ReferencePane(vm: IdeViewModel, file: java.io.File, modifier: Modifier) {
    val ext = file.extension.lowercase()
    val shown = if (file == vm.file) vm.value.text else vm.pinnedText
    val colored = remember(shown, ext) { highlighter(ext in codeTypes, ext == "py", -1).filter(AnnotatedString(shown)).text }
    Column(modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(file.name + " (read-only)", Modifier.weight(1f).padding(horizontal = 8.dp))
            TextButton(onClick = { vm.pin(null) }) { Text("✕") }
        }
        Text(
            colored,
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).horizontalScroll(rememberScrollState())
                .padding(horizontal = 8.dp),
            fontFamily = FontFamily.Monospace,
            fontSize = vm.fontSize.sp,
        )
    }
}

@Composable
private fun SearchDialog(vm: IdeViewModel, done: (opened: Boolean) -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = { done(false) },
        title = { Text("Search in project") },
        text = {
            Column {
                OutlinedTextField(query, { query = it }, singleLine = true)
                LazyColumn(Modifier.heightIn(max = 300.dp)) {
                    items(vm.results) { line ->
                        Text(line, Modifier.fillMaxWidth().clickable { vm.openResult(line); done(true) }.padding(vertical = 8.dp),
                            maxLines = 2, fontSize = 12.sp)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { vm.search(query) }) { Text("Find") } },
        dismissButton = { TextButton(onClick = { done(false) }) { Text("Close") } },
    )
}

@Composable
private fun NameDialog(
    title: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
    extra: @Composable () -> Unit = {},
) {
    var name by rememberSaveable { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                OutlinedTextField(name, { name = it }, singleLine = true, label = { Text("Name") })
                extra()
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(name) }, enabled = name.isNotBlank()) { Text("Create") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
