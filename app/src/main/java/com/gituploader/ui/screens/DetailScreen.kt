package com.gituploader.ui.screens

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.gituploader.Graph
import com.gituploader.data.ActivityEntry
import com.gituploader.data.Status
import com.gituploader.model.Banner
import com.gituploader.model.CommitMode
import com.gituploader.model.Repo
import com.gituploader.model.SourceType
import com.gituploader.ui.Busy
import com.gituploader.ui.DetailViewModel
import com.gituploader.ui.components.*
import com.gituploader.ui.theme.Gh
import com.gituploader.utils.clockTime
import com.gituploader.utils.formatSize

@Composable
fun DetailScreen(repo: Repo, onBack: () -> Unit) {
    val vm: DetailViewModel = viewModel(key = repo.fullName, factory = DetailViewModel.Factory(repo))
    var tab by remember { mutableIntStateOf(0) }
    BackHandler(onBack = onBack)
    DisposableEffect(Unit) { onDispose { vm.release() } }

    Column(Modifier.fillMaxSize().background(Gh.Bg).statusBarsPadding()) {
        // ---- top bar
        Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 16.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { GhIcon(GhIcons.Back, Gh.Text, 22.dp) }
            Column(Modifier.weight(1f)) {
                Text(repo.name, color = Gh.Text, fontSize = 18.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    GhIcon(GhIcons.Branch, Gh.Muted, 13.dp)
                    Spacer(Modifier.width(4.dp))
                    Text(vm.branch, color = Gh.TextSecondary, fontSize = 12.sp)
                }
            }
            Spacer(Modifier.width(8.dp))
            if (repo.isPrivate) GhBadge("Private", GhIcons.Lock) else GhBadge("Public", GhIcons.Globe, Gh.Blue)
        }
        SlidingSegmented(listOf("Upload", "Actions"), tab, { tab = it }, Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
        if (tab == 0) UploadTab(vm, repo) else ActionsTab(vm)
    }
}

@Composable
private fun UploadTab(vm: DetailViewModel, repo: Repo) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    var confirmReplace by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    val working = ui.busy != Busy.None

    val zipPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) vm.pickZip(uri) }
    val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri -> if (uri != null) vm.pickFolder(uri) }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).imePadding().padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // ---------------------------------------------------------------- A. picker
        GhCard {
            Text("Select Project Files", color = Gh.Text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                GhButton(
                    "Select ZIP",
                    onClick = { zipPicker.launch(arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream")) },
                    icon = GhIcons.Zip, outlined = true, enabled = !working, modifier = Modifier.weight(1f)
                )
                GhButton(
                    "Select Folder",
                    onClick = { folderPicker.launch(null) },
                    icon = GhIcons.Folder, outlined = true, enabled = !working, modifier = Modifier.weight(1f)
                )
            }
            val sel = ui.selection
            when {
                ui.scanning -> {
                    Spacer(Modifier.height(16.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        androidx.compose.material3.CircularProgressIndicator(Modifier.height(20.dp).width(20.dp), color = Gh.Green, strokeWidth = 2.dp)
                        Spacer(Modifier.width(12.dp))
                        Text("Scanning files…", color = Gh.TextSecondary, fontSize = 14.sp)
                    }
                }
                sel != null -> {
                    Spacer(Modifier.height(16.dp))
                    HorizontalDivider(color = Gh.Border)
                    Spacer(Modifier.height(16.dp))
                    Row(Modifier.fillMaxWidth()) {
                        Stat(countUp(sel.files.size.toLong()).toString(), "FILES READY", Modifier.weight(1f))
                        Stat(formatSize(countUp(sel.totalBytes)), "TOTAL SIZE", Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        GhIcon(if (sel.type == SourceType.ZIP) GhIcons.Zip else GhIcons.Folder, Gh.TextSecondary, 16.dp)
                        Spacer(Modifier.width(6.dp))
                        Text(
                            "${if (sel.type == SourceType.ZIP) "ZIP" else "Folder"}: ${sel.name}",
                            color = Gh.TextSecondary, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = vm::clearSelection, enabled = !working) { Text("Clear", color = Gh.Blue) }
                    }
                    Text(
                        "${sel.skipped} skipped (excluded folders, build output, files over 40 MB)",
                        color = if (sel.skipped > 0) Gh.Yellow else Gh.Muted, fontSize = 12.sp
                    )
                }
                else -> {
                    Spacer(Modifier.height(8.dp))
                    StateMessage(
                        "No project selected",
                        ui.scanError ?: "Pick a ZIP archive or a folder to upload.",
                        GhIcons.Upload,
                        tint = if (ui.scanError != null) Gh.Red else Gh.TextSecondary
                    )
                }
            }
            if (sel != null && ui.scanError != null) {
                Text(ui.scanError!!, color = Gh.Red, fontSize = 12.sp)
            }
        }

        // ---------------------------------------------------------------- C. commit mode
        GhCard {
            Text("Commit mode", color = Gh.Text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(12.dp))
            SlidingSegmented(
                listOf("ADD / UPDATE", "REPLACE"),
                if (ui.mode == CommitMode.ADD_UPDATE) 0 else 1,
                { if (!working) vm.setMode(if (it == 0) CommitMode.ADD_UPDATE else CommitMode.REPLACE) }
            )
            Spacer(Modifier.height(12.dp))
            Text(
                if (ui.mode == CommitMode.ADD_UPDATE) "Add new files and update existing files. Keep all other repository files."
                else "Replace the repository contents with the selected project.",
                color = Gh.TextSecondary, fontSize = 13.sp, lineHeight = 19.sp
            )
            AnimatedVisibility(ui.mode == CommitMode.REPLACE, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
                Row(
                    Modifier.padding(top = 12.dp).fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp)).background(Gh.Yellow.copy(alpha = 0.12f))
                        .border(1.dp, Gh.Yellow, RoundedCornerShape(8.dp)).padding(12.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    GhIcon(GhIcons.Warning, Gh.Yellow, 18.dp)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "Existing repository files that are not in your selection will be removed in the new commit. You'll be asked to confirm.",
                        color = Gh.Text, fontSize = 13.sp, lineHeight = 18.sp
                    )
                }
            }
        }

        // ---------------------------------------------------------------- D. message
        OutlinedTextField(
            value = ui.message,
            onValueChange = vm::setMessage,
            label = { Text("Commit message") },
            isError = ui.message.isBlank(),
            supportingText = if (ui.message.isBlank()) ({ Text("Commit message can't be empty", color = Gh.Red) }) else null,
            enabled = !working,
            shape = RoundedCornerShape(8.dp),
            colors = ghFieldColors(),
            modifier = Modifier.fillMaxWidth()
        )

        // ---------------------------------------------------------------- E. commit
        Column {
            GhButton(
                text = if (ui.busy == Busy.Uploading) (ui.progress?.phase ?: "Uploading") + "…" else "Commit Changes",
                onClick = {
                    val err = vm.validationError()
                    when {
                        err != null -> Graph.banner(err, Banner.Kind.ERROR)
                        ui.mode == CommitMode.REPLACE -> confirmReplace = true
                        else -> vm.startUpload()
                    }
                },
                icon = GhIcons.Upload,
                loading = ui.busy == Busy.Uploading,
                enabled = !working && ui.selection != null,
                modifier = Modifier.fillMaxWidth().height(52.dp)
            )
            val p = ui.progress
            if (working && p != null) {
                Spacer(Modifier.height(12.dp))
                if (p.total > 0) {
                    LinearProgressIndicator(
                        progress = { (p.done.toFloat() / p.total).coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
                        color = Gh.Green, trackColor = Gh.Elevated
                    )
                } else {
                    LinearProgressIndicator(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)), color = Gh.Green, trackColor = Gh.Elevated)
                }
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        if (p.total > 0) "${p.phase}: ${p.done} / ${p.total}" else p.phase,
                        color = Gh.TextSecondary, fontSize = 12.sp, modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = vm::cancelWork) { Text("Cancel", color = Gh.TextSecondary) }
                }
            }
        }

        // ---------------------------------------------------------------- Danger zone
        val dangerShape = RoundedCornerShape(12.dp)
        Column(
            Modifier.fillMaxWidth().clip(dangerShape).background(Gh.Red.copy(alpha = 0.06f))
                .border(1.dp, Gh.Red, dangerShape).padding(16.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                GhIcon(GhIcons.Trash, Gh.Red, 20.dp)
                Spacer(Modifier.width(8.dp))
                Text("Danger Zone", color = Gh.Red, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            }
            Spacer(Modifier.height(8.dp))
            Text(
                "Remove every tracked file in one commit. A single .gitkeep stays so the repository remains usable. The repository itself, its branches and settings are never touched.",
                color = Gh.TextSecondary, fontSize = 13.sp, lineHeight = 19.sp
            )
            Spacer(Modifier.height(12.dp))
            GhButton(
                "Delete All Files", onClick = { confirmDelete = true },
                icon = GhIcons.Trash, container = Gh.Red, pressedContainer = Color(0xFFDA3633),
                loading = ui.busy == Busy.Deleting, enabled = !working,
                modifier = Modifier.fillMaxWidth()
            )
        }

        ActivitySection()
        Spacer(Modifier.navigationBarsPadding().height(8.dp))
    }

    if (confirmReplace) {
        GhDialog(
            title = "Replace repository contents?",
            text = "Every file currently in ${repo.name} that isn't part of your selection will be removed in a single new commit. You can undo it from the commit history on GitHub, but this can't be undone from here.",
            confirmText = "Replace contents",
            destructive = true,
            onConfirm = { confirmReplace = false; vm.startUpload() },
            onDismiss = { confirmReplace = false }
        )
    }
    if (confirmDelete) {
        GhDialog(
            title = "Delete all files?",
            text = "This will remove all tracked repository files. The repository itself will remain.",
            confirmText = "Delete all files",
            destructive = true,
            onConfirm = { confirmDelete = false; vm.deleteAll() },
            onDismiss = { confirmDelete = false }
        )
    }
}

@Composable
private fun Stat(value: String, label: String, modifier: Modifier) {
    Column(modifier) {
        Text(value, color = Gh.Text, fontSize = 30.sp, fontWeight = FontWeight.Bold)
        Text(label, color = Gh.Muted, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.sp)
    }
}

// ------------------------------------------------------------------------------ activity log

@Composable
private fun ActivitySection() {
    val entries by Graph.log.entries.collectAsStateWithLifecycle()
    var open by remember { mutableStateOf(false) }
    val rot by animateFloatAsState(if (open) 180f else 0f, tween(220), label = "chev")
    val clipboard = LocalClipboardManager.current

    GhCard {
        Row(
            Modifier.fillMaxWidth().clickable { open = !open },
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Activity", color = Gh.Text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            Text("${entries.size}", color = Gh.Muted, fontSize = 13.sp)
            Spacer(Modifier.width(8.dp))
            GhIcon(GhIcons.ChevronDown, Gh.TextSecondary, 20.dp, Modifier.rotate(rot))
        }
        AnimatedVisibility(open, enter = expandVertically(tween(240)) + fadeIn(), exit = shrinkVertically(tween(240)) + fadeOut()) {
            Column {
                Spacer(Modifier.height(12.dp))
                if (entries.isEmpty()) {
                    StateMessage("No activity yet", "Operations will appear here as you work.", GhIcons.Branch)
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = { clipboard.setText(AnnotatedString(Graph.log.asText())) }) { Text("Copy log", color = Gh.Blue) }
                        TextButton(onClick = { Graph.log.clear() }) { Text("Clear", color = Gh.Blue) }
                    }
                    entries.take(100).forEach { ActivityRow(it) }
                }
            }
        }
    }
}

@Composable
private fun ActivityRow(e: ActivityEntry) {
    val tint = when (e.status) {
        Status.SUCCESS -> Gh.GreenHover
        Status.WARN -> Gh.Yellow
        Status.ERROR -> Gh.Red
        Status.INFO -> Gh.TextSecondary
    }
    val icon = when (e.status) {
        Status.SUCCESS -> GhIcons.Check
        Status.WARN -> GhIcons.Warning
        Status.ERROR -> GhIcons.Close
        Status.INFO -> GhIcons.Dash
    }
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.Top) {
        GhIcon(icon, tint, 16.dp, Modifier.padding(top = 2.dp))
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            Row {
                Text(e.event, color = Gh.Text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                Text(clockTime(e.time), color = Gh.Muted, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
            }
            Text(e.message, color = Gh.TextSecondary, fontSize = 12.sp, lineHeight = 16.sp)
        }
    }
}
