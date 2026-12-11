package com.gituploader.utils

import com.gituploader.network.ApiException
import com.gituploader.upload.ZipParseException
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

/** Turns any failure into a message that is safe (no secrets) and meaningful to show the person. */
fun Throwable.userMessage(): String = Redact.clean(
    when (this) {
        is ApiException -> message ?: "GitHub request failed."
        is ZipParseException -> message ?: "ZIP parsing failed."
        is UnknownHostException, is ConnectException, is SocketTimeoutException ->
            "Network unavailable or timed out. Check your connection and try again."
        is IOException -> "I/O error: ${message ?: "unknown"}"
        else -> "Something went wrong: ${message ?: javaClass.simpleName}"
    }
)
