package com.gituploader.data

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.documentfile.provider.DocumentFile
import java.util.zip.ZipInputStream

/** Turns picked files, folders and ZIP archives into a flat list of repo-relative paths. */
object UploadSources {
    const val MAX_BYTES = 50L * 1024 * 1024

    /** Normalises a path and rejects "..", so nothing can escape the destination folder. */
    fun clean(p: String): String? {
        val parts = p.replace('\\', '/').split('/').filter { it.isNotEmpty() && it != "." }
        return if (parts.isEmpty() || parts.any { it == ".." }) null else parts.joinToString("/")
    }

    private fun meta(ctx: Context, uri: Uri): Pair<String?, Long> =
        ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)
            ?.use { c -> if (c.moveToFirst()) c.getString(0) to (if (c.isNull(1)) 0L else c.getLong(1)) else null to 0L }
            ?: (null to 0L)

    fun files(ctx: Context, uris: List<Uri>): List<UploadItem> = uris.mapNotNull { uri ->
        val (name, size) = meta(ctx, uri)
        val path = clean(name ?: uri.lastPathSegment ?: return@mapNotNull null) ?: return@mapNotNull null
        UploadItem(path, size) { ctx.contentResolver.openInputStream(uri)!!.use { it.readBytes() } }
    }

    fun tree(ctx: Context, uri: Uri): List<UploadItem> {
        val root = DocumentFile.fromTreeUri(ctx, uri) ?: return emptyList()
        val out = mutableListOf<UploadItem>()
        fun walk(dir: DocumentFile, prefix: String) {
            for (f in dir.listFiles()) {
                val n = f.name ?: continue
                if (f.isDirectory) { if (n != ".git") walk(f, "$prefix$n/") }
                else clean("$prefix$n")?.let { p ->
                    out += UploadItem(p, f.length()) { ctx.contentResolver.openInputStream(f.uri)!!.use { it.readBytes() } }
                }
            }
        }
        walk(root, "${root.name ?: "folder"}/")
        return out
    }

    /** Extracts the archive and returns each file inside it. */
    fun zip(ctx: Context, uri: Uri): List<UploadItem> {
        val out = mutableListOf<UploadItem>()
        ctx.contentResolver.openInputStream(uri)!!.use { ins ->
            ZipInputStream(ins).use { z ->
                var e = z.nextEntry
                while (e != null) {
                    if (!e.isDirectory && !e.name.startsWith("__MACOSX")) {
                        val bytes = z.readBytes()
                        clean(e.name)?.let { p -> out += UploadItem(p, bytes.size.toLong()) { bytes } }
                    }
                    e = z.nextEntry
                }
            }
        }
        return out
    }
}
