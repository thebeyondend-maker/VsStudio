@file:OptIn(ExperimentalMaterial3Api::class)

package com.mobileide.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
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

    Scaffold(
        topBar = { TopAppBar(title = { Text("Мої проєкти") }) },
        floatingActionButton = {
            ExtendedFloatingActionButton(onClick = { creating = true }) { Text("+ Проєкт") }
        },
    ) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding)) {
            items(vm.projects, key = { it.name }) { dir ->
                ListItem(
                    headlineContent = { Text(dir.name) },
                    modifier = Modifier.clickable { vm.open(dir) },
                )
            }
        }
    }

    if (creating) NameDialog(
        title = "Новий проєкт",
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

    BackHandler { if (drawer.isOpen) scope.launch { drawer.close() } else vm.close() }

    ModalNavigationDrawer(
        drawerState = drawer,
        gesturesEnabled = drawer.isOpen, // щоб не заважати горизонтальному скролу коду
        drawerContent = {
            ModalDrawerSheet {
                TextButton(onClick = { creating = true }) { Text("+ Файл") }
                LazyColumn {
                    items(vm.tree, key = { it.file.path }) { node ->
                        val isDir = node.file.isDirectory
                        Text(
                            text = (if (isDir) "▾ " else "") + node.file.name,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(enabled = !isDir) {
                                    vm.openFile(node.file)
                                    scope.launch { drawer.close() }
                                }
                                .padding(start = (16 + node.depth * 16).dp, top = 12.dp, bottom = 12.dp),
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
                        TextButton(onClick = { vm.save() }, enabled = vm.dirty) { Text("Зберегти") }
                        TextButton(onClick = { vm.close() }) { Text("✕") }
                    },
                )
            },
        ) { padding ->
            val modifier = Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding).imePadding()
            val file = vm.file
            if (file == null) {
                Box(modifier, Alignment.Center) { Text("Відкрийте файл через ☰") }
            } else {
                key(file.path) { CodeEditor(vm.text, vm::edit, modifier) }
            }
        }
    }

    if (creating) NameDialog(
        title = "Новий файл (напр. src/util.kt)",
        onDismiss = { creating = false },
        onConfirm = {
            creating = false
            vm.createFile(it)
            scope.launch { drawer.close() }
        },
    )
}

@Composable
private fun CodeEditor(text: String, onChange: (String) -> Unit, modifier: Modifier) {
    val style = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        color = MaterialTheme.colorScheme.onSurface,
    )
    val numbers = remember(text.count { it == '\n' }) {
        (1..text.count { it == '\n' } + 1).joinToString("\n")
    }

    Row(modifier.verticalScroll(rememberScrollState())) {
        Text(
            numbers,
            style = style.copy(color = MaterialTheme.colorScheme.outline, textAlign = TextAlign.End),
            modifier = Modifier.padding(horizontal = 8.dp),
        )
        Box(Modifier.weight(1f).horizontalScroll(rememberScrollState())) {
            BasicTextField(
                value = text,
                onValueChange = onChange,
                textStyle = style,
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.None,
                    autoCorrectEnabled = false,
                ),
                modifier = Modifier.defaultMinSize(minWidth = 280.dp, minHeight = 400.dp).padding(end = 24.dp),
            )
        }
    }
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
                OutlinedTextField(name, { name = it }, singleLine = true, label = { Text("Назва") })
                extra()
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(name) }, enabled = name.isNotBlank()) { Text("Створити") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Скасувати") } },
    )
}
