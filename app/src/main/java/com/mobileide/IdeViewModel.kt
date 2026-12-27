package com.mobileide

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import com.mobileide.core.Node
import com.mobileide.core.Engine
import com.mobileide.core.Template
import java.io.File

class IdeViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = Engine(File(app.filesDir, "projects").apply { mkdirs() })

    var projects by mutableStateOf(repo.projects()); private set
    var project by mutableStateOf<File?>(null); private set
    var tree by mutableStateOf(emptyList<Node>()); private set
    var file by mutableStateOf<File?>(null); private set
    var text by mutableStateOf(""); private set
    var dirty by mutableStateOf(false); private set
    var error by mutableStateOf<String?>(null); private set

    fun createProject(name: String, template: Template) = safe {
        val dir = repo.create(name.trim(), template)
        projects = repo.projects()
        show(dir)
    }

    fun open(dir: File) = safe { show(dir) }

    fun openFile(target: File) = safe { write(); load(target) }

    fun createFile(path: String) = safe {
        val dir = project ?: return@safe
        write()
        val created = repo.createFile(dir, path.trim())
        tree = repo.tree(dir)
        load(created)
    }

    fun edit(value: String) {
        if (value != text) { text = value; dirty = true }
    }

    fun save() = safe { write() }

    fun close() = safe {
        write()
        project = null
        file = null
        text = ""
    }

    fun clearError() { error = null }

    private fun show(dir: File) {
        tree = repo.tree(dir)
        project = dir
    }

    private fun load(target: File) {
        text = repo.read(target)
        file = target
        dirty = false
    }

    private fun write() {
        val target = file ?: return
        if (!dirty) return
        repo.write(target, text)
        dirty = false
    }

    private inline fun safe(block: () -> Unit) {
        runCatching(block).onFailure { error = it.message ?: it.toString() }
    }
}
