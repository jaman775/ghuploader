package com.gituploader.data

import com.gituploader.utils.Redact
import com.gituploader.utils.clockTime
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

enum class Status { SUCCESS, WARN, ERROR, INFO }

data class ActivityEntry(
    val id: Long,
    val time: Long,
    val event: String,
    val status: Status,
    val message: String
)

/** In-memory activity history, newest first. Every message is passed through [Redact] so no secret can enter it. */
class ActivityLog {
    private val _entries = MutableStateFlow<List<ActivityEntry>>(emptyList())
    val entries: StateFlow<List<ActivityEntry>> = _entries.asStateFlow()
    private var seq = 0L

    @Synchronized
    fun add(status: Status, event: String, message: String) {
        val e = ActivityEntry(++seq, System.currentTimeMillis(), event, status, Redact.clean(message))
        _entries.update { (listOf(e) + it).take(300) }
    }

    fun clear() {
        _entries.value = emptyList()
    }

    fun asText(): String = _entries.value.reversed().joinToString("\n") {
        "${clockTime(it.time)}  [${it.status}]  ${it.event}: ${it.message}"
    }
}
