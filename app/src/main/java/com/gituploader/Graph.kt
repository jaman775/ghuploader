package com.gituploader

import android.app.Application
import com.gituploader.data.ActivityLog
import com.gituploader.data.Status
import com.gituploader.model.Banner
import com.gituploader.network.GitHubApi
import com.gituploader.storage.SecureStore
import com.gituploader.upload.ProjectScanner
import com.gituploader.upload.UploadEngine
import com.gituploader.utils.Redact
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Tiny service locator: one store, one API client, one log, one banner channel. */
object Graph {
    lateinit var app: Application
        private set

    val store: SecureStore by lazy { SecureStore(app) }
    val log = ActivityLog()
    val api: GitHubApi by lazy {
        GitHubApi { store.token }.also { it.onRetry = { m -> log.add(Status.WARN, "Retry", m) } }
    }
    val engine: UploadEngine by lazy { UploadEngine(api, log) }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val _banner = MutableStateFlow<Banner?>(null)
    val banner: StateFlow<Banner?> = _banner.asStateFlow()
    private var bannerJob: Job? = null
    private var bannerSeq = 0L

    fun init(application: Application) {
        app = application
        Redact.secret = store.token
        ProjectScanner.cleanCache(application)
    }

    fun banner(text: String, kind: Banner.Kind = Banner.Kind.SUCCESS) {
        val b = Banner(++bannerSeq, Redact.clean(text), kind)
        _banner.value = b
        bannerJob?.cancel()
        bannerJob = scope.launch {
            delay(if (kind == Banner.Kind.ERROR) 6000 else 4000)
            if (_banner.value?.id == b.id) _banner.value = null
        }
    }

    fun dismissBanner() {
        _banner.value = null
    }
}
