package com.gituploader.data

data class User(val login: String, val name: String?, val bio: String?, val publicRepos: Int, val followers: Int)

data class Repo(
    val name: String, val owner: String, val description: String?, val isPrivate: Boolean,
    val defaultBranch: String, val stars: Int, val language: String?, val updated: String,
) { val fullName get() = "$owner/$name" }

/** Generic list row used by branches, commits, issues, PRs, runs, releases, events, orgs, notifications. */
data class FeedItem(val title: String, val subtitle: String = "", val badge: String? = null, val url: String? = null)

data class Load<T>(val loading: Boolean = false, val error: String? = null, val data: T? = null)

class GitHubException(message: String, val code: Int = 0) : Exception(message)

class UploadItem(val path: String, val size: Long, val read: () -> ByteArray)

data class UploadState(
    val running: Boolean = false, val progress: Float = 0f, val current: String = "",
    val done: Boolean = false, val uploaded: Int = 0, val failed: List<String> = emptyList(),
    val resultUrl: String? = null, val error: String? = null,
)
