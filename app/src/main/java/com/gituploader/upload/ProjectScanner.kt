package com.gituploader.upload

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import com.gituploader.model.ProjectSelection
import com.gituploader.model.SourceType
import com.gituploader.model.UploadFile
import java.io.File
import java.io.IOException
import java.util.zip.ZipFile

class ZipParseException(cause: Throwable) : Exception("This ZIP file couldn't be read: ${cause.message ?: "invalid archive"}", cause)

/**
 * Turns a ZIP or a SAF folder into a list of uploadable files, applying the exclusion rules and
 * path-safety checks to both. Nothing is extracted permanently: ZIP content is streamed on demand.
 * Blocking; call from Dispatchers.IO.
 */
object ProjectScanner {
    const val MAX_FILE_BYTES = 40L * 1024 * 1024
    private val EXCLUDED_DIRS = setOf(".git", ".gradle", ".idea", "node_modules", "__MACOSX")

    private class Candidate(val path: String, val size: Long, val open: () -> java.io.InputStream)

    fun cleanCache(context: Context) {
        context.cacheDir.listFiles { f -> f.name.startsWith("selected-") && f.name.endsWith(".zip") }
            ?.forEach { it.delete() }
    }

    // ------------------------------------------------------------------ path safety

    /** Returns a clean relative path, or null if the path is absolute, contains "..", control chars, or is empty. */
    fun normalize(raw: String): String? {
        val p = raw.replace('\\', '/')
        if (p.startsWith("/")) return null
        if (p.length >= 2 && p[1] == ':') return null // Windows drive letter
        val out = ArrayList<String>()
        for (seg in p.split('/')) {
            if (seg.isEmpty() || seg == ".") continue
            if (seg == "..") return null
            if (seg.any { it.code < 32 }) return null
            out += seg
        }
        return if (out.isEmpty()) null else out.joinToString("/")
    }

    // ------------------------------------------------------------------ ZIP

    fun scanZip(context: Context, uri: Uri): ProjectSelection {
        val tmp = File(context.cacheDir, "selected-${System.nanoTime()}.zip")
        try {
            val input = context.contentResolver.openInputStream(uri) ?: throw IOException("Unable to open the selected file.")
            input.use { i -> tmp.outputStream().use { o -> i.copyTo(o) } }
        } catch (e: IOException) {
            tmp.delete()
            throw e
        }
        val zip = try {
            ZipFile(tmp)
        } catch (e: Exception) {
            tmp.delete()
            throw ZipParseException(e)
        }
        try {
            val cands = ArrayList<Candidate>()
            var invalid = 0
            val entries = zip.entries()
            while (entries.hasMoreElements()) {
                val e = entries.nextElement()
                if (e.isDirectory) continue
                val p = normalize(e.name)
                if (p == null) {
                    invalid++
                    continue
                }
                cands += Candidate(p, e.size.coerceAtLeast(0)) { zip.getInputStream(e) }
            }
            val (files, skipped) = filter(cands, invalid)
            return ProjectSelection(
                SourceType.ZIP, displayName(context, uri) ?: "archive.zip",
                files, files.sumOf { it.size }, skipped
            ) {
                try { zip.close() } catch (_: Exception) {}
                tmp.delete()
            }
        } catch (e: Exception) {
            try { zip.close() } catch (_: Exception) {}
            tmp.delete()
            throw if (e is IOException) ZipParseException(e) else e
        }
    }

    // ------------------------------------------------------------------ folder (SAF)

    fun scanTree(context: Context, treeUri: Uri): ProjectSelection {
        val resolver = context.applicationContext.contentResolver
        val rootId = DocumentsContract.getTreeDocumentId(treeUri)
        val cands = ArrayList<Candidate>()
        var skipped = 0
        val stack = ArrayList<Pair<String, String>>() // documentId, relative prefix
        stack += rootId to ""
        val cols = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_SIZE,
            DocumentsContract.Document.COLUMN_FLAGS
        )
        while (stack.isNotEmpty()) {
            val (docId, prefix) = stack.removeAt(stack.lastIndex)
            val children = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, docId)
            val cursor = try {
                resolver.query(children, cols, null, null, null)
            } catch (e: Exception) {
                null
            } ?: continue
            cursor.use { c ->
                while (c.moveToNext()) {
                    val id = c.getString(0) ?: continue
                    val name = c.getString(1) ?: continue
                    val mime = c.getString(2)
                    val size = if (c.isNull(3)) 0L else c.getLong(3)
                    val flags = c.getInt(4)
                    if (flags and DocumentsContract.Document.FLAG_VIRTUAL_DOCUMENT != 0) {
                        skipped++ // unsupported entry (e.g. cloud-only Google Docs)
                        continue
                    }
                    if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                        if (name in EXCLUDED_DIRS) skipped++ // whole directory skipped without walking it
                        else stack += id to "$prefix$name/"
                    } else {
                        val path = normalize("$prefix$name")
                        if (path == null) {
                            skipped++
                            continue
                        }
                        val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, id)
                        cands += Candidate(path, size) {
                            resolver.openInputStream(docUri) ?: throw IOException("Cannot open $path")
                        }
                    }
                }
            }
        }
        val (files, skippedByRules) = filter(cands, skipped)
        val rootName = try {
            val rootDoc = DocumentsContract.buildDocumentUriUsingTree(treeUri, rootId)
            resolver.query(rootDoc, arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME), null, null, null)
                ?.use { if (it.moveToFirst()) it.getString(0) else null }
        } catch (e: Exception) {
            null
        } ?: "Folder"
        return ProjectSelection(SourceType.FOLDER, rootName, files, files.sumOf { it.size }, skippedByRules) {}
    }

    // ------------------------------------------------------------------ rules

    private fun filter(cands: List<Candidate>, alreadySkipped: Int): Pair<List<UploadFile>, Int> {
        var skipped = alreadySkipped

        // 1) name/directory exclusions
        val pass1 = ArrayList<Candidate>()
        for (c in cands) {
            val segs = c.path.split('/')
            val dirs = segs.subList(0, segs.size - 1)
            val file = segs.last()
            if (dirs.any { it in EXCLUDED_DIRS } || file in EXCLUDED_DIRS || file == "local.properties") skipped++
            else pass1 += c
        }

        // 2) build/ directories that sit next to a build.gradle(.kts)
        val gradleDirs = HashSet<String>()
        for (c in pass1) {
            val last = c.path.substringAfterLast('/')
            if (last == "build.gradle" || last == "build.gradle.kts") {
                gradleDirs += if ('/' in c.path) c.path.substringBeforeLast('/') else ""
            }
        }
        val pass2 = ArrayList<Candidate>()
        for (c in pass1) {
            val segs = c.path.split('/')
            var inBuild = false
            for (i in 0 until segs.size - 1) {
                if (segs[i] == "build") {
                    val parent = segs.subList(0, i).joinToString("/")
                    if (parent in gradleDirs) {
                        inBuild = true
                        break
                    }
                }
            }
            if (inBuild) skipped++ else pass2 += c
        }

        // 3) oversize and duplicate paths
        val seen = HashSet<String>()
        val files = ArrayList<UploadFile>()
        for (c in pass2) {
            when {
                c.size > MAX_FILE_BYTES -> skipped++
                !seen.add(c.path) -> skipped++
                else -> files += UploadFile(c.path, c.size, c.open)
            }
        }
        return files to skipped
    }

    private fun displayName(context: Context, uri: Uri): String? = try {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { if (it.moveToFirst()) it.getString(0) else null }
    } catch (e: Exception) {
        null
    }
}
