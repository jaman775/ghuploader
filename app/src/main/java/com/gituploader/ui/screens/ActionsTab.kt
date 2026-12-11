package com.gituploader.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gituploader.model.ArtifactInfo
import com.gituploader.model.JobInfo
import com.gituploader.model.RunInfo
import com.gituploader.ui.DetailViewModel
import com.gituploader.ui.LogUi
import com.gituploader.ui.RunDetail
import com.gituploader.ui.components.*
import com.gituploader.ui.theme.Gh
import com.gituploader.utils.durationText
import com.gituploader.utils.formatSize
import com.gituploader.utils.timeAgo
import kotlinx.coroutines.flow.first

@Composable
fun ActionsTab(vm: DetailViewModel) {
    val st by vm.actions.collectAsStateWithLifecycle()
    val logUi by vm.logView.collectAsStateWithLifecycle()
    val downloading by vm.downloading.collectAsStateWithLifecycle()
    var pending by remember { mutableStateOf<ArtifactInfo?>(null) }

    val saver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        val a = pending
        if (uri != null && a != null) vm.saveArtifact(a, uri)
        pending = null
    }
    LaunchedEffect(Unit) { vm.loadRunsIfNeeded() }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Workflow runs", color = Gh.Text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            IconButton(onClick = vm::loadRuns) { RefreshIcon(st.loading) }
        }
        HorizontalDivider(color = Gh.Border)
        when {
            st.loading && st.runs.isEmpty() -> SpinnerCentered()
            st.error != null && st.runs.isEmpty() -> Box(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                StateMessage("Couldn't load workflow runs", st.error!!, GhIcons.Warning, Gh.Red, "Retry", vm::loadRuns)
            }
            st.loaded && st.runs.isEmpty() -> Box(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                StateMessage(
                    "No workflow runs", "This repository hasn't run any GitHub Actions workflows yet.",
                    GhIcons.Branch, actionText = "Refresh", onAction = vm::loadRuns
                )
            }
            else -> LazyColumn(Modifier.fillMaxSize(), contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                items(st.runs, key = { it.id }) { run ->
                    RunCard(
                        run = run,
                        expanded = st.expanded == run.id,
                        detail = st.details[run.id],
                        downloadingId = downloading,
                        onToggle = { vm.toggleRun(run.id) },
                        onLogs = vm::viewLogs,
                        onRetryDetail = { vm.reloadDetail(run.id) },
                        onDownload = { a ->
                            pending = a
                            saver.launch("${a.name}.zip")
                        }
                    )
                }
                item { Box(Modifier.navigationBarsPadding().height(8.dp)) }
            }
        }
    }
    logUi?.let { LogDialog(it, onClose = vm::closeLogs) }
}

// ------------------------------------------------------------------------------ status

@Composable
private fun StatusIcon(status: String, conclusion: String?, size: Dp = 20.dp) {
    when {
        status == "in_progress" -> CircularProgressIndicator(Modifier.size(size - 2.dp), color = Gh.Yellow, strokeWidth = 2.dp)
        status != "completed" -> Box(Modifier.size(size - 8.dp).clip(RoundedCornerShape(50)).background(Gh.Muted)) // queued / waiting / pending
        else -> when (conclusion) {
            "success" -> GhIcon(GhIcons.Check, Gh.GreenHover, size)
            "failure", "timed_out", "startup_failure" -> GhIcon(GhIcons.Close, Gh.Red, size)
            "action_required" -> GhIcon(GhIcons.Warning, Gh.Yellow, size)
            else -> GhIcon(GhIcons.Dash, Gh.Muted, size) // cancelled, skipped, neutral
        }
    }
}

private fun statusLabel(status: String, conclusion: String?): String = when {
    status == "completed" -> (conclusion ?: "completed").replace('_', ' ')
    else -> status.replace('_', ' ')
}

// ------------------------------------------------------------------------------ run card

@Composable
private fun RunCard(
    run: RunInfo,
    expanded: Boolean,
    detail: RunDetail?,
    downloadingId: Long?,
    onToggle: () -> Unit,
    onLogs: (JobInfo) -> Unit,
    onRetryDetail: () -> Unit,
    onDownload: (ArtifactInfo) -> Unit
) {
    val uri = LocalUriHandler.current
    GhCard(Modifier.pressClickable(onClick = onToggle)) {
        Row(verticalAlignment = Alignment.Top) {
            Box(Modifier.size(24.dp).padding(top = 2.dp), contentAlignment = Alignment.Center) { StatusIcon(run.status, run.conclusion) }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("${run.name} #${run.runNumber}", color = Gh.Text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (run.title.isNotBlank()) {
                    Text(run.title, color = Gh.TextSecondary, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    GhBadge(run.branch.ifBlank { "—" }, GhIcons.Branch)
                    Spacer(Modifier.width(8.dp))
                    Text(run.event, color = Gh.Muted, fontSize = 12.sp)
                }
                Spacer(Modifier.height(6.dp))
                val parts = listOfNotNull(
                    statusLabel(run.status, run.conclusion),
                    timeAgo(run.startedAt).ifEmpty { null },
                    durationText(run.startedAt, if (run.status == "completed") run.updatedAt else null).ifEmpty { null }
                )
                Text(parts.joinToString("  ·  "), color = Gh.Muted, fontSize = 12.sp)
            }
            GhIcon(GhIcons.ChevronDown, Gh.Muted, 18.dp)
        }
        AnimatedVisibility(expanded, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
            Column {
                Spacer(Modifier.height(12.dp))
                HorizontalDivider(color = Gh.Border)
                Spacer(Modifier.height(12.dp))
                when {
                    detail == null || detail.loading -> Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(Modifier.size(16.dp), color = Gh.Green, strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                        Text("Loading details…", color = Gh.TextSecondary, fontSize = 13.sp)
                    }
                    else -> {
                        SectionLabel("Jobs")
                        when {
                            detail.jobsError != null -> Text(detail.jobsError, color = Gh.Red, fontSize = 13.sp)
                            detail.jobs.isEmpty() -> Text("No jobs reported for this run.", color = Gh.Muted, fontSize = 13.sp)
                            else -> detail.jobs.forEach { JobBlock(it, onLogs) }
                        }
                        Spacer(Modifier.height(12.dp))
                        SectionLabel("Build artifacts")
                        when {
                            detail.artifactsError != null -> Text(detail.artifactsError, color = Gh.Red, fontSize = 13.sp)
                            detail.artifacts.isEmpty() -> Text("No build artifacts for this run.", color = Gh.Muted, fontSize = 13.sp)
                            else -> detail.artifacts.forEach { ArtifactRow(it, downloadingId, onDownload) }
                        }
                        Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TextButton(onClick = onRetryDetail) { Text("Reload", color = Gh.Blue) }
                            run.htmlUrl?.let { url -> TextButton(onClick = { uri.openUri(url) }) { Text("Open on GitHub", color = Gh.Blue) } }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(text.uppercase(), color = Gh.Muted, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.sp, modifier = Modifier.padding(bottom = 6.dp))
}

@Composable
private fun JobBlock(job: JobInfo, onLogs: (JobInfo) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(20.dp), contentAlignment = Alignment.Center) { StatusIcon(job.status, job.conclusion, 16.dp) }
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                Text(job.name, color = Gh.Text, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val d = durationText(job.startedAt, job.completedAt)
                if (d.isNotEmpty()) Text(d, color = Gh.Muted, fontSize = 11.sp)
            }
            TextButton(onClick = { onLogs(job) }) { Text("View logs", color = Gh.Blue, fontSize = 13.sp) }
        }
        job.steps.forEach { s ->
            Row(Modifier.padding(start = 28.dp, top = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(16.dp), contentAlignment = Alignment.Center) { StatusIcon(s.status, s.conclusion, 12.dp) }
                Spacer(Modifier.width(8.dp))
                Text(s.name, color = Gh.TextSecondary, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun ArtifactRow(a: ArtifactInfo, downloadingId: Long?, onDownload: (ArtifactInfo) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(a.name, color = Gh.Text, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                if (a.expired) "Expired · ${formatSize(a.sizeBytes)}" else formatSize(a.sizeBytes),
                color = if (a.expired) Gh.Yellow else Gh.Muted, fontSize = 11.sp
            )
        }
        when {
            downloadingId == a.id -> CircularProgressIndicator(Modifier.size(20.dp), color = Gh.Green, strokeWidth = 2.dp)
            a.expired -> Text("Unavailable", color = Gh.Muted, fontSize = 12.sp)
            else -> GhButton(
                "Download", onClick = { onDownload(a) }, icon = GhIcons.Download,
                enabled = downloadingId == null, outlined = true, modifier = Modifier.height(36.dp)
            )
        }
    }
}

// ------------------------------------------------------------------------------ log viewer

@Composable
private fun LogDialog(log: LogUi, onClose: () -> Unit) {
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            Modifier.fillMaxSize().padding(12.dp),
            shape = RoundedCornerShape(14.dp), color = Gh.Bg, border = androidx.compose.foundation.BorderStroke(1.dp, Gh.Border)
        ) {
            Column(Modifier.fillMaxSize()) {
                Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(log.title, color = Gh.Text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    IconButton(onClick = onClose) { GhIcon(GhIcons.Close, Gh.Text, 20.dp) }
                }
                HorizontalDivider(color = Gh.Border)
                when {
                    log.loading -> SpinnerCentered()
                    log.error != null -> Box(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                        StateMessage("Couldn't load logs", log.error, GhIcons.Warning, Gh.Red)
                    }
                    else -> {
                        val scroll = rememberScrollState()
                        LaunchedEffect(log.text) {
                            snapshotFlow { scroll.maxValue }.first { it > 0 }
                            scroll.scrollTo(scroll.maxValue)
                        }
                        SelectionContainer {
                            Text(
                                log.text.orEmpty(), color = Gh.TextSecondary, fontSize = 11.sp, lineHeight = 15.sp,
                                fontFamily = FontFamily.Monospace,
                                modifier = Modifier.fillMaxSize().verticalScroll(scroll).padding(12.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
