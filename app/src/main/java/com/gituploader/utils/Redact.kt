package com.gituploader.utils

/** Strips anything that looks like a GitHub token (and the live token itself) from text before it is logged or shown. */
object Redact {
    private val pattern = Regex("(gh[pousr]_[A-Za-z0-9]{20,}|github_pat_[A-Za-z0-9_]{20,})")

    @Volatile
    var secret: String? = null

    fun clean(text: String): String {
        var out = pattern.replace(text, "***")
        val s = secret
        if (s != null && s.length >= 8) out = out.replace(s, "***")
        return out
    }
}
