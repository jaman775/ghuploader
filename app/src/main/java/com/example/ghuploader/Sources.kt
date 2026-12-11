package com.example.ghuploader

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import java.io.File
import java.util.zip.ZipFile

class LocalFile(val path: String, val size: Long, val read: () -> ByteArray)

private class Child(val id: String, val name: String, val isDir: Boolean, val size: Long)

object Sources {
    const val MAX_SIZE = 40L * 1024 * 1024

    private val SKIP_DIRS = setOf(".git", ".gradle", ".idea", "__MACOSX", "node_modules")

    private fun skip(path: String): Boolean {
        val parts = path.split('/')
        return parts.dropLast(1).any { it in SKIP_DIRS } ||
            parts.any { it == ".." } ||
            parts.last() == ".DS_Store" ||
            path == "local.properties"
    }

    private fun commonRoot(paths: List<String>): String {
        if (paths.isEmpty() || paths.any { !it.contains('/') }) return ""
        val first = paths.first().substringBefore('/')
        return if (paths.all { it.substringBefore('/') == first }) "$first/" else ""
    }

    /** build.gradle-এর পাশের `build/` ফোল্ডার (তৈরি হওয়া ফাইল) বাদ। */
    private fun buildPrefixes(paths: List<String>): List<String> =
        paths.filter { it == "build.gradle" || it == "build.gradle.kts" ||
            it.endsWith("/build.gradle") || it.endsWith("/build.gradle.kts") }
            .map { it.substringBeforeLast('/', "") }
            .toSet()
            .map { if (it.isEmpty()) "build/" else "$it/build/" }

    fun fromZip(ctx: Context, uri: Uri): List<LocalFile> {
        val tmp = File.createTempFile("picked-", ".zip", ctx.cacheDir)
        ctx.contentResolver.openInputStream(uri)!!.use { i -> tmp.outputStream().use { o -> i.copyTo(o) } }
        val zip = ZipFile(tmp)
        val raw = try {
            zip.entries().toList()
                .filter { !it.isDirectory }
                .map { it.name.replace('\\', '/') to it.name }
                .filter { (path, _) -> !path.startsWith("/") && !skip(path) }
        } finally { zip.close() }
        val strip = commonRoot(raw.map { it.first })
        val all = raw.map { (p, entryName) -> p.removePrefix(strip) to entryName }
        val prefixes = buildPrefixes(all.map { it.first })
        return all
            .filter { (p, _) -> prefixes.none { p.startsWith(it) } }
            .map { (p, entryName) ->
                val size = ZipFile(tmp).use { z -> z.getEntry(entryName)?.size ?: 0L }
                LocalFile(p, size) {
                    ZipFile(tmp).use { z ->
                        val entry = z.getEntry(entryName) ?: error("ZIP entry missing: $entryName")
                        z.getInputStream(entry).use { it.readBytes() }
                    }
                }
            }
    }

    fun fromFolder(ctx: Context, treeUri: Uri): List<LocalFile> {
        val out = mutableListOf<LocalFile>()
        val cols = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_SIZE
        )

        fun walk(docId: String, prefix: String) {
            val kids = mutableListOf<Child>()
            val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, docId)
            ctx.contentResolver.query(childrenUri, cols, null, null, null)?.use { c ->
                while (c.moveToNext()) {
                    val name = c.getString(1) ?: continue
                    val isDir = c.getString(2) == DocumentsContract.Document.MIME_TYPE_DIR
                    val size = if (c.isNull(3)) 0L else c.getLong(3)
                    kids += Child(c.getString(0), name, isDir, size)
                }
            }
            val hasGradle = kids.any { !it.isDir && (it.name == "build.gradle" || it.name == "build.gradle.kts") }
            for (k in kids) {
                val path = prefix + k.name
                if (k.isDir) {
                    if (k.name in SKIP_DIRS) continue
                    if (k.name == "build" && hasGradle) continue
                    walk(k.id, "$path/")
                } else if (!skip(path)) {
                    val u = DocumentsContract.buildDocumentUriUsingTree(treeUri, k.id)
                    out += LocalFile(path, k.size) { ctx.contentResolver.openInputStream(u)!!.use { it.readBytes() } }
                }
            }
        }

        walk(DocumentsContract.getTreeDocumentId(treeUri), "")
        return out
    }
}
