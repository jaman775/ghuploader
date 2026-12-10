package com.example.ghuploader

import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import java.io.File
import java.util.zip.ZipFile

class LocalFile(val path: String, val size: Long, val read: () -> ByteArray)

object Sources {
    const val MAX_SIZE = 40L * 1024 * 1024

    private fun skip(path: String): Boolean {
        val parts = path.split('/')
        return parts.any { it == ".git" || it == "__MACOSX" || it == ".." } || path.endsWith(".DS_Store")
    }

    private fun commonRoot(paths: List<String>): String {
        if (paths.isEmpty() || paths.any { !it.contains('/') }) return ""
        val first = paths.first().substringBefore('/')
        return if (paths.all { it.substringBefore('/') == first }) "$first/" else ""
    }

    fun fromZip(ctx: Context, uri: Uri): List<LocalFile> {
        val tmp = File(ctx.cacheDir, "picked.zip")
        ctx.contentResolver.openInputStream(uri)!!.use { i -> tmp.outputStream().use { o -> i.copyTo(o) } }
        val zip = ZipFile(tmp)
        val entries = zip.entries().toList()
            .filter { !it.isDirectory }
            .map { it.name.replace('\\', '/').trimStart('/') to it }
            .filter { !skip(it.first) }
        val strip = commonRoot(entries.map { it.first })
        return entries.map { (p, e) ->
            LocalFile(p.removePrefix(strip), e.size) { zip.getInputStream(e).use { it.readBytes() } }
        }
    }

    fun fromFolder(ctx: Context, uri: Uri): List<LocalFile> {
        val root = DocumentFile.fromTreeUri(ctx, uri) ?: error("ফোল্ডার খোলা যায়নি")
        val out = mutableListOf<LocalFile>()
        fun walk(dir: DocumentFile, prefix: String) {
            for (f in dir.listFiles()) {
                val name = f.name ?: continue
                val p = prefix + name
                if (f.isDirectory) {
                    if (name != ".git") walk(f, "$p/")
                } else if (!skip(p)) {
                    out += LocalFile(p, f.length()) {
                        ctx.contentResolver.openInputStream(f.uri)!!.use { it.readBytes() }
                    }
                }
            }
        }
        walk(root, "")
        return out
    }
}
