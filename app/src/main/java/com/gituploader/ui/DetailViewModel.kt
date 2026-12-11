package com.gituploader.ui

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.gituploader.Graph
import com.gituploader.data.Status
import com.gituploader.model.*
import com.gituploader.network.ApiException
import com.gituploader.upload.ProjectScanner
import com.gituploader.utils.formatSize
import com.gituploader.utils.userMessage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException

enum class Busy { None, Uploading, Deleting }

data class UploadUi(
    val selection: ProjectSelection? = null,
    val scanning: Boolean = false,
    val scanError: String? = null,
    val mode: CommitMode = CommitMode.ADD_UPDATE,
    val message: String = "Upload project via Git Uploader",
    val busy: Busy = Busy.None,
    val progress: UploadProgress? = null
)

data class RunDetail(
    val loading: Boolean = true,
    val jobsError: String? = null,
    val artifactsError: String? = null,
    val jobs: List<JobInfo> = emptyList(),
    val artifacts: List<ArtifactInfo> = emptyList()
)

data class ActionsUi(
    val runs: List<RunInfo> = emptyList(),
    val loading: Boolean = false,
    val loaded: Boolean = false,
    val error: String? = null,
    val expanded: Long? = null,
    val details: Map<Long, RunDetail> = emptyMap()
)

data class LogUi(val title: String, val loading: Boolean, val text: String?, val error: String?)

class DetailViewModel(val repo: Repo) : ViewModel() {

    class Factory(private val repo: Repo) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = DetailViewModel(repo) as T
    }

    private val api = Graph.api
    private val log = Graph.log
    val branch: String = repo.defaultBranch.ifBlank { "main" }

    private val _ui = MutableStateFlow(UploadUi())
    val ui: StateFlow<UploadUi> = _ui.asStateFlow()

    private val _actions = MutableStateFlow(ActionsUi())
    val actions: StateFlow<ActionsUi> = _actions.asStateFlow()

    private val _logView = MutableStateFlow<LogUi?>(null)
    val logView: StateFlow<LogUi?> = _logView.asStateFlow()

    private val _downloading = MutableStateFlow<Long?>(null)
    val downloading: StateFlow<Long?> = _downloading.asStateFlow()

    private var scanJob: Job? = null
    private var workJob: Job? = null
    private var runsJob: Job? = null
    private var logJob: Job? = null

    init {
        log.add(Status.INFO, "Repository", "Opened ${repo.fullName} (branch $branch)")
    }

    // ------------------------------------------------------------------ selection

    fun pickZip(uri: Uri) = scan("ZIP") { ProjectScanner.scanZip(Graph.app, uri) }
    fun pickFolder(uri: Uri) = scan("Folder") { ProjectScanner.scanTree(Graph.app, uri) }

    private fun scan(kind: String, block: () -> ProjectSelection) {
        if (_ui.value.busy != Busy.None) return
        scanJob?.cancel()
        _ui.value.selection?.close()
        _ui.update { it.copy(selection = null, scanning = true, scanError = null) }
        log.add(Status.INFO, "$kind selected", "Scanning…")
        scanJob = viewModelScope.launch {
            try {
                val sel = withContext(Dispatchers.IO) { block() }
                _ui.update { it.copy(selection = sel, scanning = false) }
                log.add(Status.SUCCESS, "Files scanned", "${sel.files.size} files, ${formatSize(sel.totalBytes)}")
                if (sel.skipped > 0) log.add(Status.WARN, "Excluded files", "${sel.skipped} items skipped by the exclusion rules")
                if (sel.files.isEmpty()) {
                    _ui.update { it.copy(scanError = "No uploadable files were found in this selection.") }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val msg = e.userMessage()
                log.add(Status.ERROR, "Scan failed", msg)
                _ui.update { it.copy(scanning = false, scanError = msg) }
            }
        }
    }

    fun clearSelection() {
        if (_ui.value.busy != Busy.None) return
        scanJob?.cancel()
        _ui.value.selection?.close()
        _ui.update { it.copy(selection = null, scanning = false, scanError = null) }
    }

    fun setMode(m: CommitMode) = _ui.update { it.copy(mode = m) }
    fun setMessage(m: String) = _ui.update { it.copy(message = m) }

    /** Called when the screen is left. Frees the temp ZIP unless an operation is still running. */
    fun release() {
        if (_ui.value.busy == Busy.None) {
            scanJob?.cancel()
            _ui.value.selection?.close()
            _ui.update { it.copy(selection = null, scanning = false, scanError = null) }
        }
    }

    // ------------------------------------------------------------------ upload

    fun validationError(): String? {
        val s = _ui.value
        return when {
            s.busy != Busy.None -> "An operation is already running."
            s.selection == null || s.selection.files.isEmpty() -> "Select a ZIP or folder with files first."
            s.message.isBlank() -> "Enter a commit message."
            branch.isBlank() -> "No branch to commit to."
            !repo.canPush -> "You don't have write access to this repository."
            else -> null
        }
    }

    fun startUpload() {
        val s = _ui.value
        if (workJob?.isActive == true) return // blocks duplicate commits from repeated taps
        validationError()?.let {
            Graph.banner(it, Banner.Kind.ERROR)
            return
        }
        val sel = s.selection!!
        _ui.update { it.copy(busy = Busy.Uploading, progress = UploadProgress("Preparing", 0, sel.files.size)) }
        workJob = viewModelScope.launch(Dispatchers.IO) {
            try {
                val res = Graph.engine.upload(
                    repo.owner, repo.name, branch, sel.files, s.mode, s.message.trim()
                ) { p -> _ui.update { it.copy(progress = p) } }
                if (res.unchanged) {
                    Graph.banner("No changes: the repository already matches your files.", Banner.Kind.INFO)
                } else {
                    Graph.banner("Committed ${res.fileCount} files · ${res.commitSha?.take(7)}")
                    withContext(Dispatchers.Main) { clearSelectionAfterSuccess() }
                }
            } catch (e: CancellationException) {
                log.add(Status.WARN, "Upload cancelled", "Stopped before the branch was updated; no commit was published.")
                Graph.banner("Upload cancelled", Banner.Kind.INFO)
                throw e
            } catch (e: Exception) {
                val msg = e.userMessage()
                log.add(Status.ERROR, "Upload failed", msg)
                Graph.banner(msg, Banner.Kind.ERROR)
            } finally {
                _ui.update { it.copy(busy = Busy.None, progress = null) }
            }
        }
    }

    private fun clearSelectionAfterSuccess() {
        _ui.value.selection?.close()
        _ui.update { it.copy(selection = null) }
    }

    fun cancelWork() {
        workJob?.cancel()
    }

    fun deleteAll() {
        if (workJob?.isActive == true || _ui.value.busy != Busy.None) return
        if (!repo.canPush) {
            Graph.banner("You don't have write access to this repository.", Banner.Kind.ERROR)
            return
        }
        _ui.update { it.copy(busy = Busy.Deleting, progress = UploadProgress("Preparing", 0, 0)) }
        workJob = viewModelScope.launch(Dispatchers.IO) {
            try {
                val res = Graph.engine.deleteAll(repo.owner, repo.name, branch) { p -> _ui.update { it.copy(progress = p) } }
                if (res.unchanged) Graph.banner("Repository is already empty.", Banner.Kind.INFO)
                else Graph.banner("Deleted ${res.fileCount} files · ${res.commitSha?.take(7)}")
            } catch (e: CancellationException) {
                log.add(Status.WARN, "Delete cancelled", "Stopped before the branch was updated.")
                throw e
            } catch (e: Exception) {
                val msg = e.userMessage()
                log.add(Status.ERROR, "Delete failed", msg)
                Graph.banner(msg, Banner.Kind.ERROR)
            } finally {
                _ui.update { it.copy(busy = Busy.None, progress = null) }
            }
        }
    }

    // ------------------------------------------------------------------ Actions feed

    fun loadRunsIfNeeded() {
        val a = _actions.value
        if (!a.loaded && !a.loading) loadRuns()
    }

    fun loadRuns() {
        if (runsJob?.isActive == true) return
        runsJob = viewModelScope.launch {
            _actions.update { it.copy(loading = true, error = null) }
            try {
                val runs = api.listRuns(repo.owner, repo.name)
                _actions.update { it.copy(runs = runs, loading = false, loaded = true) }
                log.add(Status.INFO, "Actions", "Loaded ${runs.size} workflow runs")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val msg = e.userMessage()
                log.add(Status.ERROR, "Actions", msg)
                _actions.update { it.copy(loading = false, loaded = true, error = msg) }
            }
        }
    }

    fun toggleRun(runId: Long) {
        val open = _actions.value.expanded == runId
        _actions.update { it.copy(expanded = if (open) null else runId) }
        if (!open && _actions.value.details[runId] == null) loadDetail(runId)
    }

    fun reloadDetail(runId: Long) = loadDetail(runId)

    private fun loadDetail(runId: Long) {
        _actions.update { it.copy(details = it.details + (runId to RunDetail(loading = true))) }
        viewModelScope.launch {
            val d = coroutineScope {
                val jobs = async { runCatching { api.listJobs(repo.owner, repo.name, runId) } }
                val arts = async { runCatching { api.listArtifacts(repo.owner, repo.name, runId) } }
                val j = jobs.await()
                val a = arts.await()
                RunDetail(
                    loading = false,
                    jobs = j.getOrDefault(emptyList()),
                    jobsError = j.exceptionOrNull()?.userMessage(),
                    artifacts = a.getOrDefault(emptyList()),
                    artifactsError = a.exceptionOrNull()?.userMessage()
                )
            }
            _actions.update { it.copy(details = it.details + (runId to d)) }
        }
    }

    private val ansi = Regex("\u001B\\[[;\\d]*[A-Za-z]")

    fun viewLogs(job: JobInfo) {
        logJob?.cancel()
        _logView.value = LogUi(job.name, loading = true, text = null, error = null)
        logJob = viewModelScope.launch {
            try {
                val raw = api.jobLogTail(repo.owner, repo.name, job.id)
                _logView.value = LogUi(job.name, false, ansi.replace(raw, "").ifBlank { "(log is empty)" }, null)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val msg = if (e is ApiException && e.kind == ApiException.Kind.NOT_FOUND)
                    "Logs aren't available. They may have expired, or the token lacks access."
                else e.userMessage()
                _logView.value = LogUi(job.name, false, null, msg)
            }
        }
    }

    fun closeLogs() {
        logJob?.cancel()
        _logView.value = null
    }

    fun saveArtifact(artifact: ArtifactInfo, target: Uri) {
        if (_downloading.value != null) return
        if (artifact.expired) {
            Graph.banner("This artifact has expired.", Banner.Kind.ERROR)
            return
        }
        _downloading.value = artifact.id
        log.add(Status.INFO, "Artifact", "Downloading ${artifact.name} (${formatSize(artifact.sizeBytes)})")
        viewModelScope.launch(Dispatchers.IO) {
            try {
                api.downloadArtifact(repo.owner, repo.name, artifact.id) { input, _ ->
                    val out = Graph.app.contentResolver.openOutputStream(target, "wt")
                        ?: throw IOException("Cannot write to the chosen location.")
                    out.use { input.copyTo(it) }
                }
                log.add(Status.SUCCESS, "Artifact", "Saved ${artifact.name}.zip")
                Graph.banner("Saved ${artifact.name}.zip")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val msg = e.userMessage()
                log.add(Status.ERROR, "Artifact", msg)
                Graph.banner(msg, Banner.Kind.ERROR)
            } finally {
                _downloading.value = null
            }
        }
    }
}
