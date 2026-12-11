package com.gituploader.ui

import android.app.Application
import android.net.Uri
import androidx.compose.runtime.*
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.gituploader.data.*
import com.gituploader.ui.components.CommitMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class AppViewModel(app: Application) : AndroidViewModel(app) {
    private val store = TokenStore(app)
    val api = GitHubApi { store.token }

    var signedIn by mutableStateOf(store.token != null); private set
    var user by mutableStateOf<User?>(null); private set
    var loginLoading by mutableStateOf(false); private set
    var loginError by mutableStateOf<String?>(null); private set
    var repos by mutableStateOf(Load<List<Repo>>()); private set
    var refreshing by mutableStateOf(false); private set
    var refreshTick by mutableIntStateOf(0); private set
    val rows = mutableStateMapOf<String, Load<List<FeedItem>>>()

    init { if (signedIn) refresh() }

    fun signIn(token: String) {
        val t = token.trim()
        if (t.isEmpty()) { loginError = "Paste your GitHub token first."; return }
        viewModelScope.launch {
            loginLoading = true; loginError = null
            try {
                user = api.validate(t); store.token = t; signedIn = true; loadRepos()
            } catch (e: Exception) { loginError = e.message ?: "Sign in failed." }
            loginLoading = false
        }
    }

    fun signOut() {
        store.clear(); signedIn = false; user = null; repos = Load(); rows.clear(); upload = UploadState(); items = emptyList()
    }

    fun refresh() {
        viewModelScope.launch {
            refreshing = true
            try { user = api.me() } catch (e: Exception) { if ((e as? GitHubException)?.code == 401) signOut() }
            loadRepos()
            rows.clear(); refreshTick++
            refreshing = false
        }
    }

    private suspend fun loadRepos() {
        repos = Load(loading = true, data = repos.data)
        repos = try { Load(data = api.repos()) } catch (e: Exception) { Load(error = e.message ?: "Could not load repositories.") }
    }

    fun loadRows(key: String, force: Boolean = false, block: suspend () -> List<FeedItem>) {
        if (!force && rows[key]?.data != null) return
        rows[key] = Load(loading = true, data = rows[key]?.data)
        viewModelScope.launch {
            rows[key] = try { Load(data = block()) } catch (e: Exception) { Load(error = e.message ?: "Something went wrong.") }
        }
    }

    fun loadTab(repo: Repo, tab: String, force: Boolean = false) =
        loadRows("${repo.fullName}/$tab", force) {
            val (o, r) = repo.owner to repo.name
            when (tab) {
                "Branches" -> api.branches(o, r); "Commits" -> api.commits(o, r); "Issues" -> api.issues(o, r)
                "Pull requests" -> api.pulls(o, r); "Actions" -> api.runs(o, r); else -> api.releases(o, r)
            }
        }

    fun loadEvents(force: Boolean = false) { user?.let { u -> loadRows("events", force) { api.events(u.login) } } }
    fun loadOrgs() = loadRows("orgs") { api.orgs() }
    fun loadNotifications() = loadRows("notifications") { api.notifications() }

    // ---- upload ----
    var items by mutableStateOf<List<UploadItem>>(emptyList()); private set
    var sourceLabel by mutableStateOf(""); private set
    var upload by mutableStateOf(UploadState()); private set

    private fun pick(label: String, build: () -> List<UploadItem>) {
        viewModelScope.launch {
            try {
                val list = withContext(Dispatchers.IO) { build() }
                items = list; sourceLabel = label; upload = if (list.isEmpty()) UploadState(error = "Nothing to upload in that selection.") else UploadState()
            } catch (e: Exception) { upload = UploadState(error = e.message ?: "Could not read the selection.") }
        }
    }
    private val ctx get() = getApplication<Application>()
    fun pickFiles(uris: List<Uri>) = pick("${uris.size} file(s)") { UploadSources.files(ctx, uris) }
    fun pickFolder(uri: Uri) = pick("Folder") { UploadSources.tree(ctx, uri) }
    fun pickZip(uri: Uri) = pick("ZIP archive") { UploadSources.zip(ctx, uri) }

    fun startUpload(repo: Repo, mode: CommitMode, branchName: String, message: String, destDir: String) {
        if (upload.running || items.isEmpty()) return
        viewModelScope.launch {
            upload = UploadState(running = true)
            try {
                val (o, r) = repo.owner to repo.name
                val base = repo.defaultBranch
                var target = base
                if (mode != CommitMode.Direct) {
                    target = branchName.trim().ifBlank { "git-uploader-${System.currentTimeMillis() / 1000}" }
                    api.createBranch(o, r, target, api.branchSha(o, r, base))
                }
                val dir = destDir.trim().trim('/')
                val failed = mutableListOf<String>()
                var ok = 0
                items.forEachIndexed { i, item ->
                    upload = upload.copy(current = item.path, progress = i / items.size.toFloat())
                    try {
                        if (item.size > UploadSources.MAX_BYTES) error("Larger than 50 MB")
                        val bytes = withContext(Dispatchers.IO) { item.read() }
                        api.putFile(o, r, target, if (dir.isEmpty()) item.path else "$dir/${item.path}", bytes, message)
                        ok++
                    } catch (e: Exception) { failed += "${item.path}: ${e.message}" }
                }
                val pr = if (mode == CommitMode.PullRequest && ok > 0) api.createPullRequest(o, r, message, target, base) else null
                upload = UploadState(done = ok > 0, progress = 1f, uploaded = ok, failed = failed, resultUrl = pr,
                    error = if (ok == 0) "No files were uploaded." else null)
                if (ok > 0) rows.keys.filter { it.startsWith(repo.fullName) }.forEach { rows.remove(it) }
            } catch (e: Exception) { upload = UploadState(error = e.message ?: "Upload failed.") }
        }
    }
    fun resetUpload() { upload = UploadState(); items = emptyList(); sourceLabel = "" }

    // ---- create issue / pull request / release ----
    var create by mutableStateOf(CreateState()); private set
    fun resetCreate() { create = CreateState() }

    private fun submit(repo: Repo, tab: String, block: suspend () -> String) {
        if (create.running) return
        viewModelScope.launch {
            create = CreateState(running = true)
            create = try {
                val url = block()
                loadTab(repo, tab, force = true)
                CreateState(doneUrl = url)
            } catch (e: Exception) { CreateState(error = e.message ?: "Could not create it.") }
        }
    }

    fun createIssue(repo: Repo, title: String, body: String) =
        submit(repo, "Issues") { api.createIssue(repo.owner, repo.name, title.trim(), body) }

    fun createPullRequest(repo: Repo, title: String, body: String, head: String, base: String, draft: Boolean) =
        submit(repo, "Pull requests") { api.createPullRequest(repo.owner, repo.name, title.trim(), head, base, body, draft) }

    fun createRelease(repo: Repo, tag: String, name: String, body: String, target: String,
                      prerelease: Boolean, draft: Boolean, generateNotes: Boolean) =
        submit(repo, "Releases") {
            api.createRelease(repo.owner, repo.name, tag.trim(), name.trim(), body, target.trim(), prerelease, draft, generateNotes)
        }
}

data class CreateState(val running: Boolean = false, val error: String? = null, val doneUrl: String? = null)
