package com.mobileide

import android.app.Application
import android.net.Uri
import androidx.compose.ui.text.TextRange
import androidx.documentfile.provider.DocumentFile
import androidx.lifecycle.viewModelScope
import com.mobileide.core.Native
import com.mobileide.core.Runner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.runtime.*
import androidx.compose.ui.text.input.TextFieldValue
import androidx.lifecycle.AndroidViewModel
import com.mobileide.core.Engine
import com.mobileide.core.Node
import com.mobileide.core.Template
import com.mobileide.ui.AppTheme
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class IdeViewModel(app: Application) : AndroidViewModel(app) {
    private val root = File(app.filesDir, "projects").apply { mkdirs() }
    private val engine = Engine(root)
    private val prefs = app.getSharedPreferences("ide", 0)

    var theme by mutableStateOf(AppTheme.entries.find { it.name == prefs.getString("theme", null) } ?: AppTheme.DARK)
        private set
    var projects by mutableStateOf(engine.projects()); private set
    var project by mutableStateOf<File?>(null); private set
    var tree by mutableStateOf(emptyList<Node>()); private set
    var file by mutableStateOf<File?>(null); private set
    var value by mutableStateOf(TextFieldValue()); private set
    var dirty by mutableStateOf(false); private set
    var results by mutableStateOf(emptyList<String>()); private set
    var error by mutableStateOf<String?>(null); private set

    private val extensionDir = File(root, "Extensions")

    init {
        if (!extensionDir.exists()) safe {
            engine.create(extensionDir.name, Template.EMPTY)
            engine.write(File(extensionDir, "trim_spaces.py"),
                "def run(text):\n    return \"\\n\".join(line.rstrip() for line in text.split(\"\\n\"))\n")
            projects = engine.projects()
        }
    }

    fun extensions(): List<File> =
        extensionDir.listFiles { f -> f.extension == "py" }.orEmpty().sortedBy { it.name }

    fun applyExtension(script: File) {
        val target = file ?: return
        val text = value.text
        viewModelScope.launch {
            runCatching { withContext(Dispatchers.IO) { Runner.extend(getApplication(), script, text) } }
                .onSuccess {
                    if (file == target && value.text == text && it != text) {
                        value = TextFieldValue(it)
                        dirty = true
                    }
                }
                .onFailure { error = it.message }
        }
    }

    fun pickTheme(t: AppTheme) {
        theme = t
        prefs.edit().putString("theme", t.name).apply()
    }

    fun createProject(name: String, template: Template) = safe {
        val dir = engine.create(name.trim(), template)
        projects = engine.projects()
        show(dir)
    }

    fun open(dir: File) = safe { show(dir) }
    fun openFile(target: File) = safe { write(); load(target) }

    fun createFile(path: String) = safe {
        val dir = project ?: return@safe
        write()
        val created = engine.createFile(dir, path.trim())
        tree = engine.tree(dir)
        load(created)
    }

    var fontSize by mutableStateOf(prefs.getInt("font", 14)); private set
    var dividers by mutableStateOf(prefs.getBoolean("dividers", true)); private set
    var pinned by mutableStateOf<File?>(null); private set
    var pinnedText by mutableStateOf(""); private set

    fun changeFont(step: Int) {
        fontSize = (fontSize + step).coerceIn(10, 24)
        prefs.edit().putInt("font", fontSize).apply()
    }

    fun toggleDividers() {
        dividers = !dividers
        prefs.edit().putBoolean("dividers", dividers).apply()
    }

    fun pin(target: File?) = safe {
        write()
        pinnedText = target?.let { engine.read(it) }.orEmpty()
        pinned = target
    }

    fun delete(target: File) = safe {
        forget(target)
        engine.remove(project ?: root, target)
        refresh()
    }

    fun rename(target: File, name: String) = safe {
        write()
        engine.rename(project ?: root, target, name.trim())
        forget(target)
        refresh()
    }

    // Close panes that show a deleted or renamed item
    private fun forget(target: File) {
        if (file?.toPath()?.startsWith(target.toPath()) == true) {
            file = null
            dirty = false
        }
        if (pinned?.toPath()?.startsWith(target.toPath()) == true) pinned = null
    }

    // Pick up changes made in the terminal
    fun reload() = safe {
        refresh()
        file?.let { if (it.exists()) load(it) else file = null }
    }

    fun exportZip(uri: Uri) {
        val dir = project ?: return
        safe { write() }
        if (dirty) return
        viewModelScope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    val out = getApplication<Application>().contentResolver.openOutputStream(uri, "wt")
                        ?: error("Cannot write file")
                    ZipOutputStream(out).use { zip ->
                        dir.walk().filter { it.isFile }.forEach { f ->
                            zip.putNextEntry(ZipEntry(dir.name + "/" + f.relativeTo(dir).path))
                            f.inputStream().use { it.copyTo(zip) }
                        }
                    }
                }
            }.onSuccess { error = "Exported" }.onFailure { error = it.message }
        }
    }

    private fun refresh() {
        project?.let { tree = engine.tree(it) }
        projects = engine.projects()
    }

    // Writes project files into a device folder, replacing files with the same names
    fun exportProject(uri: Uri) {
        val dir = project ?: return
        safe { write() }
        if (dirty) return
        viewModelScope.launch {
            runCatching {
                withContext(Dispatchers.IO) { export(dir, DocumentFile.fromTreeUri(getApplication(), uri)!!) }
            }.onSuccess { error = "Exported" }.onFailure { error = it.message ?: it.toString() }
        }
    }

    private fun export(from: File, to: DocumentFile) {
        from.listFiles().orEmpty().forEach { f ->
            val old = to.findFile(f.name)
            if (f.isDirectory) {
                export(f, old ?: to.createDirectory(f.name) ?: error("Cannot create ${f.name}"))
            } else {
                val doc = old ?: to.createFile("application/octet-stream", f.name) ?: error("Cannot create ${f.name}")
                val out = getApplication<Application>().contentResolver.openOutputStream(doc.uri, "wt")
                    ?: error("Cannot write ${f.name}")
                out.use { o -> f.inputStream().use { it.copyTo(o) } }
            }
        }
    }

    fun search(query: String) = safe { write(); results = project?.let { engine.search(it, query) }.orEmpty() }
    fun openResult(line: String) = project?.let { openFile(File(it, line.substringBefore(':'))) }

    fun edit(new: TextFieldValue) {
        val result = smart(new)
        if (result.text != value.text) dirty = true
        value = result
    }

    // One typed character -> ask the C++ engine for indent or bracket pair
    private fun smart(new: TextFieldValue): TextFieldValue {
        val c = new.selection.start
        val t = new.text
        if (!new.selection.collapsed || t.length != value.text.length + 1 || c < 1 ||
            t.removeRange(c - 1, c) != value.text) return new
        val r = Native.smartEdit(t, c, file?.extension == "py")
        return when {
            r.isEmpty() -> new
            r == "\u0001" -> TextFieldValue(t.removeRange(c, c + 1), TextRange(c))
            else -> {
                val (before, after) = r.split('\u0000')
                TextFieldValue(t.substring(0, c) + before + after + t.substring(c), TextRange(c + before.length))
            }
        }
    }

    // Copies a device folder into a new project
    fun importFolder(uri: Uri) {
        viewModelScope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    val source = DocumentFile.fromTreeUri(getApplication(), uri)!!
                    copy(source, engine.create(source.name ?: "imported", Template.EMPTY))
                }
            }.onFailure { error = it.message ?: it.toString() }
            projects = engine.projects()
        }
    }

    private fun copy(from: DocumentFile, to: File) {
        to.mkdirs()
        from.listFiles().forEach { doc ->
            val name = doc.name ?: return@forEach
            if ('/' in name || name == "." || name == "..") return@forEach
            val target = File(to, name)
            if (doc.isDirectory) copy(doc, target)
            else getApplication<Application>().contentResolver.openInputStream(doc.uri)?.use { input ->
                target.outputStream().use { input.copyTo(it) }
            }
        }
    }

    fun save() = safe { write() }

    fun close() = safe {
        write()
        project = null
        file = null
        pinned = null
        results = emptyList()
    }

    fun clearError() { error = null }

    private fun show(dir: File) {
        tree = engine.tree(dir)
        project = dir
    }

    private fun load(target: File) {
        value = TextFieldValue(engine.read(target))
        file = target
        dirty = false
    }

    private fun write() {
        val target = file ?: return
        if (!dirty) return
        engine.write(target, value.text)
        if (target == pinned) pinnedText = value.text
        dirty = false
    }

    private inline fun safe(block: () -> Unit) {
        runCatching(block).onFailure { error = it.message ?: it.toString() }
    }
}
