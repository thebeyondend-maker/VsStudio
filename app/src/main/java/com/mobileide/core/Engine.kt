package com.mobileide.core

import java.io.File

enum class Template(val title: String) {
    EMPTY("Empty"),
    WEB("Web"),
    LUA("Lua"),
    PYTHON("Python"),
    C("C"),
    CPP("C++"),
    KOTLIN("Kotlin"),
    JAVA("Java"),
    JAVASCRIPT("JavaScript"),
    TYPESCRIPT("TypeScript"),
    RUST("Rust"),
    GO("Go"),
    SHELL("Shell"),
    RUBY("Ruby"),
    PHP("PHP"),
    SWIFT("Swift"),
    R("R"),
    CSHARP("C#"),
}

data class Node(val file: File, val depth: Int)

internal object Native {
    init { System.loadLibrary("engine") }
    external fun createProject(root: ByteArray, name: ByteArray, template: Int)
    external fun createFile(project: ByteArray, path: ByteArray)
    external fun tree(dir: ByteArray, recursive: Boolean): ByteArray
    external fun remove(base: ByteArray, path: ByteArray)
    external fun rename(base: ByteArray, path: ByteArray, name: ByteArray)
    external fun shell(dir: ByteArray, command: ByteArray): ByteArray
    external fun search(dir: ByteArray, query: ByteArray): ByteArray
    external fun check(code: ByteArray, hashComments: Boolean): ByteArray
    external fun highlight(code: String, hashComments: Boolean, cursor: Int): IntArray
    external fun smartEdit(code: String, cursor: Int, python: Boolean): String
    external fun read(file: ByteArray): ByteArray
    external fun write(file: ByteArray, data: ByteArray)
}

/** Thin wrapper over the C++ engine. */
class Engine(private val root: File) {
    private val File.utf8 get() = path.encodeToByteArray()

    fun projects(): List<File> = list(root, false).map { it.file }.filter { it.isDirectory }

    fun create(name: String, template: Template): File {
        Native.createProject(root.utf8, name.encodeToByteArray(), template.ordinal)
        return File(root, name)
    }

    fun createFile(project: File, path: String): File {
        Native.createFile(project.utf8, path.encodeToByteArray())
        return File(project, path)
    }

    fun remove(base: File, target: File) =
        Native.remove(base.utf8, target.relativeTo(base).path.encodeToByteArray())

    fun rename(base: File, target: File, name: String) =
        Native.rename(base.utf8, target.relativeTo(base).path.encodeToByteArray(), name.encodeToByteArray())

    fun search(dir: File, query: String): List<String> =
        Native.search(dir.utf8, query.encodeToByteArray()).decodeToString().lines().filter { it.isNotEmpty() }

    fun tree(dir: File): List<Node> = list(dir, true)

    fun read(file: File): String = Native.read(file.utf8).decodeToString()

    fun write(file: File, text: String) = Native.write(file.utf8, text.encodeToByteArray())

    private fun list(dir: File, recursive: Boolean) =
        Native.tree(dir.utf8, recursive).decodeToString()
            .split('\u0000')
            .filter { it.isNotEmpty() }
            .map { Node(File(dir, it.substringAfter('\t')), it.substringBefore('\t').toInt()) }
}
