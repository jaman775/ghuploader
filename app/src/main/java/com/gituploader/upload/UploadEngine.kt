package com.gituploader.upload

import com.gituploader.data.ActivityLog
import com.gituploader.data.Status
import com.gituploader.model.CommitMode
import com.gituploader.model.TreeEntry
import com.gituploader.model.UploadFile
import com.gituploader.model.UploadProgress
import com.gituploader.network.ApiException
import com.gituploader.network.GitHubApi
import com.gituploader.network.SourceReadException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.util.concurrent.atomic.AtomicInteger

class UploadResult(val commitSha: String?, val fileCount: Int, val unchanged: Boolean = false)

/**
 * Git Data API pipeline: ref -> commit -> blobs (4 at a time) -> tree -> ONE commit -> fast-forward ref update.
 */
class UploadEngine(private val api: GitHubApi, private val log: ActivityLog) {

    private val gitkeepBlobOpen = { ByteArrayInputStream(ByteArray(0)) }

    /** Resolves the branch head. For a repository with no commits, creates the first commit so the Git Data API becomes usable. */
    private suspend fun headOrInit(owner: String, repo: String, branch: String, initIfEmpty: Boolean): String? {
        api.getBranchHead(owner, repo, branch)?.let { return it }
        if (!api.isRepoEmpty(owner, repo)) {
            throw ApiException(404, ApiException.Kind.NOT_FOUND, "Branch '$branch' was not found in this repository.")
        }
        if (!initIfEmpty) return null
        log.add(Status.INFO, "Empty repository", "No commits yet; creating the initial commit on '$branch'.")
        val sha = api.initEmptyRepo(owner, repo, branch)
        log.add(Status.SUCCESS, "Initial commit", "Created .gitkeep and branch '$branch'.")
        return sha
    }

    suspend fun upload(
        owner: String,
        repo: String,
        branch: String,
        files: List<UploadFile>,
        mode: CommitMode,
        message: String,
        progress: (UploadProgress) -> Unit
    ): UploadResult {
        progress(UploadProgress("Reading branch", 0, files.size))
        val head = headOrInit(owner, repo, branch, initIfEmpty = true)!!
        val baseTree = api.getCommitTree(owner, repo, head)
        log.add(Status.INFO, "Branch", "'$branch' at ${head.take(7)}")

        // ---- blobs, bounded to four concurrent requests
        val shas = arrayOfNulls<String>(files.size)
        val done = AtomicInteger(0)
        val gate = Semaphore(4)
        progress(UploadProgress("Uploading files", 0, files.size))
        coroutineScope {
            files.forEachIndexed { i, f ->
                launch {
                    gate.withPermit {
                        shas[i] = try {
                            api.createBlob(owner, repo, f.open)
                        } catch (e: SourceReadException) {
                            throw ApiException(0, ApiException.Kind.OTHER, "Couldn't read '${f.path}': ${e.message}")
                        }
                        progress(UploadProgress("Uploading files", done.incrementAndGet(), files.size))
                    }
                }
            }
        }
        log.add(Status.SUCCESS, "Blobs", "Created ${files.size} blobs")

        // ---- tree
        progress(UploadProgress("Building tree", files.size, files.size))
        val entries = files.mapIndexed { i, f -> TreeEntry(f.path, "100644", "blob", shas[i]!!) }
        val base = if (mode == CommitMode.ADD_UPDATE) baseTree else null
        val tree = api.createTree(owner, repo, base, entries)
        log.add(Status.SUCCESS, "Tree", "Created tree ${tree.take(7)} (${if (base != null) "merged into existing" else "replaces existing"})")

        if (tree == baseTree) {
            log.add(Status.WARN, "No changes", "Selected files are identical to the repository; no commit was created.")
            return UploadResult(null, files.size, unchanged = true)
        }

        // ---- ONE commit, then a fast-forward-only ref update (not cancellable half-way)
        progress(UploadProgress("Creating commit", files.size, files.size))
        val commit = api.createCommit(owner, repo, message, tree, listOf(head))
        log.add(Status.SUCCESS, "Commit", "Created commit ${commit.take(7)}")
        progress(UploadProgress("Updating branch", files.size, files.size))
        withContext(NonCancellable) { api.updateRef(owner, repo, branch, commit) }
        log.add(Status.SUCCESS, "Branch update", "'$branch' -> ${commit.take(7)}")
        return UploadResult(commit, files.size)
    }

    /** Removes every tracked file in one commit, keeping a single .gitkeep so the repository stays usable. */
    suspend fun deleteAll(owner: String, repo: String, branch: String, progress: (UploadProgress) -> Unit): UploadResult {
        progress(UploadProgress("Reading repository", 0, 0))
        val head = headOrInit(owner, repo, branch, initIfEmpty = false)
        if (head == null) {
            log.add(Status.INFO, "Delete", "Repository has no commits; nothing to delete.")
            return UploadResult(null, 0, unchanged = true)
        }
        val treeSha = api.getCommitTree(owner, repo, head)
        val tree = api.getTreeRecursive(owner, repo, treeSha)
        if (tree.truncated) {
            throw ApiException(0, ApiException.Kind.OTHER, "This repository is too large to clear in one commit via the API.")
        }
        val tracked = tree.entries.filter { it.type == "blob" || it.type == "commit" }
        val hasKeep = tree.entries.any { it.path == ".gitkeep" && it.type == "blob" }
        val toDelete = tracked.filter { it.path != ".gitkeep" }
        if (toDelete.isEmpty() && hasKeep) {
            log.add(Status.INFO, "Delete", "Repository is already empty (only .gitkeep).")
            return UploadResult(null, 0, unchanged = true)
        }
        log.add(Status.INFO, "Delete", "Removing ${toDelete.size} files")

        val entries = ArrayList<TreeEntry>()
        for (e in toDelete) entries += TreeEntry(e.path, e.mode.ifEmpty { "100644" }, e.type, null)
        if (!hasKeep) {
            val keep = api.createBlob(owner, repo, gitkeepBlobOpen)
            entries += TreeEntry(".gitkeep", "100644", "blob", keep)
        }
        progress(UploadProgress("Building tree", 0, 0))
        val newTree = api.createTree(owner, repo, treeSha, entries)
        log.add(Status.SUCCESS, "Tree", "Created deletion tree ${newTree.take(7)}")
        progress(UploadProgress("Creating commit", 0, 0))
        val commit = api.createCommit(owner, repo, "Delete all files via Git Uploader", newTree, listOf(head))
        log.add(Status.SUCCESS, "Commit", "Created commit ${commit.take(7)}")
        progress(UploadProgress("Updating branch", 0, 0))
        withContext(NonCancellable) { api.updateRef(owner, repo, branch, commit) }
        log.add(Status.SUCCESS, "Branch update", "'$branch' -> ${commit.take(7)}")
        return UploadResult(commit, toDelete.size)
    }
}
