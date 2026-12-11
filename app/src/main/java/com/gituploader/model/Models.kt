package com.gituploader.model

import java.io.InputStream

data class GhUser(
    val login: String,
    val name: String?,
    val avatarUrl: String?,
    val publicRepos: Int,
    val privateRepos: Int,
    val scopes: String? = null
)

data class Repo(
    val id: Long,
    val name: String,
    val owner: String,
    val description: String?,
    val isPrivate: Boolean,
    val defaultBranch: String,
    val updatedAt: String?,
    val canPush: Boolean
) {
    val fullName: String get() = "$owner/$name"
}

enum class CommitMode { ADD_UPDATE, REPLACE }
enum class SourceType { ZIP, FOLDER }

/** A file that is ready to upload. [open] returns a fresh stream each time it is called. */
class UploadFile(val path: String, val size: Long, val open: () -> InputStream)

class ProjectSelection(
    val type: SourceType,
    val name: String,
    val files: List<UploadFile>,
    val totalBytes: Long,
    val skipped: Int,
    private val onClose: () -> Unit
) {
    fun close() = onClose()
}

data class TreeEntry(val path: String, val mode: String, val type: String, val sha: String?)

data class UploadProgress(val phase: String, val done: Int, val total: Int)

data class RunInfo(
    val id: Long,
    val name: String,
    val runNumber: Int,
    val branch: String,
    val title: String,
    val event: String,
    val status: String,
    val conclusion: String?,
    val startedAt: String?,
    val updatedAt: String?,
    val htmlUrl: String?
)

data class StepInfo(val number: Int, val name: String, val status: String, val conclusion: String?)

data class JobInfo(
    val id: Long,
    val name: String,
    val status: String,
    val conclusion: String?,
    val startedAt: String?,
    val completedAt: String?,
    val steps: List<StepInfo>
)

data class ArtifactInfo(
    val id: Long,
    val name: String,
    val sizeBytes: Long,
    val expired: Boolean,
    val expiresAt: String?
)

data class Banner(val id: Long, val text: String, val kind: Kind) {
    enum class Kind { SUCCESS, ERROR, INFO }
}
