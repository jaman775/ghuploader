package com.gituploader.utils

import java.text.SimpleDateFormat
import java.time.Duration
import java.time.Instant
import java.util.Date
import java.util.Locale

fun formatSize(bytes: Long): String {
    if (bytes < 1024) return "$bytes B"
    val units = arrayOf("KB", "MB", "GB", "TB")
    var v = bytes.toDouble()
    var i = -1
    while (v >= 1024 && i < units.lastIndex) {
        v /= 1024
        i++
    }
    return String.format(Locale.US, "%.1f %s", v, units[i])
}

private fun parse(iso: String?): Instant? = try {
    if (iso.isNullOrBlank()) null else Instant.parse(iso)
} catch (e: Exception) {
    null
}

fun timeAgo(iso: String?): String {
    val t = parse(iso) ?: return ""
    val s = Duration.between(t, Instant.now()).seconds.coerceAtLeast(0)
    return when {
        s < 60 -> "just now"
        s < 3600 -> "${s / 60}m ago"
        s < 86400 -> "${s / 3600}h ago"
        s < 86400 * 30 -> "${s / 86400}d ago"
        s < 86400 * 365 -> "${s / (86400 * 30)}mo ago"
        else -> "${s / (86400 * 365)}y ago"
    }
}

/** Duration between two ISO timestamps; if [end] is null the run is still going, so it measures up to now. */
fun durationText(start: String?, end: String?): String {
    val a = parse(start) ?: return ""
    val b = if (end == null) Instant.now() else (parse(end) ?: return "")
    val s = Duration.between(a, b).seconds.coerceAtLeast(0)
    return when {
        s < 60 -> "${s}s"
        s < 3600 -> "${s / 60}m ${s % 60}s"
        else -> "${s / 3600}h ${(s % 3600) / 60}m"
    }
}

fun clockTime(millis: Long): String = SimpleDateFormat("HH:mm:ss", Locale.US).format(Date(millis))

private val repoNameRx = Regex("^[A-Za-z0-9._-]{1,100}$")

/** Returns an error message, or null when the name is acceptable to GitHub. */
fun validateRepoName(name: String): String? = when {
    name.isBlank() -> "Enter a repository name."
    !repoNameRx.matches(name) -> "Use only letters, numbers, '.', '-' and '_' (max 100 characters)."
    name == "." || name == ".." -> "That name is reserved."
    name.endsWith(".git", ignoreCase = true) -> "Name can't end with .git."
    else -> null
}
