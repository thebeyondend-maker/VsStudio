@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)

package com.mobileide.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.*
import androidx.compose.ui.text.input.*
import com.mobileide.core.Native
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
        topBar = { TopAppBar(title = { Text("Projects") }, actions = { ThemeMenu(vm) }) },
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
                key(file.path) { CodeEditor(vm, file.extension.lowercase(), modifier) }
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
    val code = ext in setOf("c", "h", "cpp", "hpp", "kt", "java", "js", "json", "css", "py")
    val style = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 14.sp, lineHeight = 20.sp,
        color = MaterialTheme.colorScheme.onSurface)
    val lines = remember(text) { text.count { it == '\n' } + 1 }
    val numbers = remember(lines) { (1..lines).joinToString("\n") }
    val problem = remember(text) { if (code) Native.check(text.encodeToByteArray(), hash).decodeToString() else "" }
    val colors = remember(code, hash) { highlighter(code, hash) }
    val cursor = value.selection.start
    val before = text.take(cursor)

    Column(modifier) {
        Row(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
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
        Row(Modifier.horizontalScroll(rememberScrollState())) {
            listOf("Tab", "{", "}", "(", ")", "[", "]", ";", "\"", "'", "=", "<", ">", "/", "#", ":").forEach { key ->
                TextButton(onClick = {
                    val insert = if (key == "Tab") "    " else key
                    val s = value.selection
                    vm.edit(TextFieldValue(text.replaceRange(s.min, s.max, insert), TextRange(s.min + insert.length)))
                }) { Text(key, fontFamily = FontFamily.Monospace) }
            }
        }
    }
}

private val syntax = listOf(Color(0xFF3B82D6), Color(0xFFC0704A), Color(0xFF5F9148), Color(0xFF8A9E5C))

private fun highlighter(code: Boolean, hash: Boolean) = VisualTransformation { source ->
    val out = AnnotatedString.Builder(source)
    if (code && source.length < 100_000) {
        val spans = Native.highlight(source.text, hash)
        for (i in spans.indices step 3) out.addStyle(SpanStyle(color = syntax[spans[i + 2]]), spans[i], spans[i + 1])
    }
    TransformedText(out.toAnnotatedString(), OffsetMapping.Identity)
}

@Composable
private fun ThemeMenu(vm: IdeViewModel) {
    var open by remember { mutableStateOf(false) }
    Box {
        TextButton(onClick = { open = true }) { Text("Theme") }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            AppTheme.entries.forEach {
                DropdownMenuItem(text = { Text(it.title) }, onClick = { vm.pickTheme(it); open = false })
            }
        }
    }
}

@Composable
private fun ConfirmDelete(vm: IdeViewModel, target: java.io.File, done: () -> Unit) {
    AlertDialog(
        onDismissRequest = done,
        text = { Text("Delete ${target.name}? This cannot be undone.") },
        confirmButton = { TextButton(onClick = { vm.delete(target); done() }) { Text("Delete") } },
        dismissButton = { TextButton(onClick = done) { Text("Cancel") } },
    )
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
