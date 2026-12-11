package com.gituploader.ui

import android.graphics.BitmapFactory
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gituploader.Graph
import com.gituploader.data.Status
import com.gituploader.model.Banner
import com.gituploader.model.GhUser
import com.gituploader.model.Repo
import com.gituploader.network.ApiException
import com.gituploader.repository.SessionRepository
import com.gituploader.utils.userMessage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.URL

data class RepoListState(
    val items: List<Repo> = emptyList(),
    val loading: Boolean = false,
    val refreshing: Boolean = false,
    val loadingMore: Boolean = false,
    val hasMore: Boolean = false,
    val error: String? = null
)

data class AuthState(val loading: Boolean = false, val error: String? = null)
data class CreateState(val loading: Boolean = false, val error: String? = null)

/** Session + repository list. The single source of truth for navigation between the three screens. */
class AppViewModel : ViewModel() {

    sealed interface Screen {
        data object Login : Screen
        data object Repos : Screen
        data class Detail(val repo: Repo) : Screen
    }

    private val store = Graph.store
    private val api = Graph.api
    private val log = Graph.log

    private val _screen = MutableStateFlow<Screen>(if (store.token != null) Screen.Repos else Screen.Login)
    val screen: StateFlow<Screen> = _screen.asStateFlow()

    private val _user = MutableStateFlow(store.cachedUser())
    val user: StateFlow<GhUser?> = _user.asStateFlow()

    private val _avatar = MutableStateFlow<ImageBitmap?>(null)
    val avatar: StateFlow<ImageBitmap?> = _avatar.asStateFlow()

    private val _auth = MutableStateFlow(AuthState())
    val auth: StateFlow<AuthState> = _auth.asStateFlow()

    private val _repos = MutableStateFlow(RepoListState())
    val repos: StateFlow<RepoListState> = _repos.asStateFlow()

    private val _create = MutableStateFlow(CreateState())
    val create: StateFlow<CreateState> = _create.asStateFlow()

    private var page = 1
    private var loadJob: Job? = null

    init {
        if (store.token != null) {
            refresh(initial = true)
            loadAvatar()
            // Re-validate the stored token quietly so scopes are known and an expired token is caught early.
            viewModelScope.launch {
                try {
                    val fresh = api.getUser(store.token ?: return@launch)
                    _user.value = fresh
                } catch (e: ApiException) {
                    if (e.kind == ApiException.Kind.AUTH) signOut("Your session expired. Please sign in again.")
                } catch (_: Exception) {
                }
            }
        }
    }

    // ------------------------------------------------------------------ auth

    fun signIn(token: String) {
        if (_auth.value.loading) return
        _auth.value = AuthState(loading = true)
        viewModelScope.launch {
            try {
                val u = SessionRepository.signIn(token)
                _user.value = u
                _auth.value = AuthState()
                _repos.value = RepoListState()
                _screen.value = Screen.Repos
                loadAvatar()
                refresh(initial = true)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _auth.value = AuthState(error = e.userMessage())
            }
        }
    }

    fun signOut(message: String? = null) {
        loadJob?.cancel()
        SessionRepository.signOut()
        _user.value = null
        _avatar.value = null
        _repos.value = RepoListState()
        _auth.value = AuthState()
        _screen.value = Screen.Login
        if (message != null) Graph.banner(message, Banner.Kind.INFO)
    }

    private fun loadAvatar() {
        val url = _user.value?.avatarUrl ?: return
        viewModelScope.launch {
            try {
                val bmp = withContext(Dispatchers.IO) {
                    val u = URL(url + (if ('?' in url) "&" else "?") + "s=96")
                    require(u.protocol == "https" && u.host.endsWith("githubusercontent.com"))
                    u.openStream().use { BitmapFactory.decodeStream(it) }
                }
                _avatar.value = bmp?.asImageBitmap()
            } catch (_: Exception) {
                // Initial letter fallback is shown instead.
            }
        }
    }

    // ------------------------------------------------------------------ navigation

    fun openRepo(repo: Repo) {
        _screen.value = Screen.Detail(repo)
    }

    fun back() {
        if (_screen.value is Screen.Detail) _screen.value = Screen.Repos
    }

    // ------------------------------------------------------------------ repository list

    fun refresh(initial: Boolean = false) {
        if (loadJob?.isActive == true) return // one request at a time
        loadJob = viewModelScope.launch {
            _repos.update {
                it.copy(loading = it.items.isEmpty(), refreshing = !initial || it.items.isNotEmpty(), error = null)
            }
            try {
                val p = api.listRepos(1)
                page = 1
                _repos.value = RepoListState(items = p.items, hasMore = p.hasNext)
                log.add(Status.SUCCESS, "Repositories", "Loaded ${p.items.size} repositories")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                handleListError(e)
            }
        }
    }

    fun loadMore() {
        val s = _repos.value
        if (!s.hasMore || loadJob?.isActive == true) return
        loadJob = viewModelScope.launch {
            _repos.update { it.copy(loadingMore = true) }
            try {
                val p = api.listRepos(page + 1)
                page += 1
                _repos.update { cur ->
                    val known = cur.items.map { it.id }.toHashSet()
                    cur.copy(items = cur.items + p.items.filter { it.id !in known }, hasMore = p.hasNext, loadingMore = false)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                handleListError(e)
            }
        }
    }

    private fun handleListError(e: Exception) {
        val msg = e.userMessage()
        log.add(Status.ERROR, "Repositories", msg)
        if (e is ApiException && e.kind == ApiException.Kind.AUTH) {
            signOut("Your session expired. Please sign in again.")
            return
        }
        val hadItems = _repos.value.items.isNotEmpty()
        _repos.update {
            it.copy(loading = false, refreshing = false, loadingMore = false, error = if (hadItems) null else msg)
        }
        if (hadItems) Graph.banner(msg, Banner.Kind.ERROR)
    }

    // ------------------------------------------------------------------ create repository

    fun createRepo(name: String, description: String, isPrivate: Boolean, onSuccess: () -> Unit) {
        if (_create.value.loading) return
        _create.value = CreateState(loading = true)
        viewModelScope.launch {
            try {
                api.createRepo(name.trim(), description.trim(), isPrivate)
                log.add(Status.SUCCESS, "Repository", "Created ${name.trim()}")
                _create.value = CreateState()
                onSuccess()
                Graph.banner("Repository '${name.trim()}' created")
                loadJob?.cancel()
                refresh()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                log.add(Status.ERROR, "Repository", e.userMessage())
                _create.value = CreateState(error = e.userMessage())
            }
        }
    }

    fun resetCreate() {
        _create.value = CreateState()
    }
}
