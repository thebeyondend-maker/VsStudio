package com.mobileide

import android.app.Application
import androidx.compose.runtime.*
import androidx.compose.ui.text.input.TextFieldValue
import androidx.lifecycle.AndroidViewModel
import com.mobileide.core.Engine
import com.mobileide.core.Node
import com.mobileide.core.Template
import com.mobileide.ui.AppTheme
import java.io.File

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

    fun delete(target: File) = safe {
        val current = file
        if (current != null && current.toPath().startsWith(target.toPath())) {
            file = null
            dirty = false
        }
        engine.remove(project ?: root, target)
        project?.let { tree = engine.tree(it) }
        projects = engine.projects()
    }

    fun search(query: String) = safe { write(); results = project?.let { engine.search(it, query) }.orEmpty() }
    fun openResult(line: String) = project?.let { openFile(File(it, line.substringBefore(':'))) }

    fun edit(new: TextFieldValue) {
        if (new.text != value.text) dirty = true
        value = new
    }

    fun save() = safe { write() }

    fun close() = safe {
        write()
        project = null
        file = null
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
        dirty = false
    }

    private inline fun safe(block: () -> Unit) {
        runCatching(block).onFailure { error = it.message ?: it.toString() }
    }
}
