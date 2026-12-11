package com.gituploader.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import com.gituploader.data.Repo
import com.gituploader.ui.AppViewModel
import com.gituploader.ui.components.*
import com.gituploader.ui.theme.GitColors
import com.gituploader.ui.theme.spacing

@Composable
fun UploadScreen(vm: AppViewModel) {
    val repos = vm.repos.data.orEmpty()
    var repo by remember { mutableStateOf<Repo?>(null) }
    var menu by remember { mutableStateOf(false) }
    var mode by remember { mutableStateOf(CommitMode.Direct) }
    var branch by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("Add files via Git Uploader") }
    var dest by remember { mutableStateOf("") }
    val up = vm.upload
    val uri = LocalUriHandler.current

    val files = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { if (it.isNotEmpty()) vm.pickFiles(it) }
    val folder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { it?.let(vm::pickFolder) }
    val zip = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { it?.let(vm::pickZip) }

    Column(Modifier.verticalScroll(rememberScrollState()).padding(spacing.lg), verticalArrangement = Arrangement.spacedBy(spacing.lg)) {
        Text("Upload to GitHub", style = MaterialTheme.typography.titleLarge, color = GitColors.TextPrimary)

        Box {
            GitButton(repo?.fullName ?: "Choose repository", { menu = true }, Modifier.fillMaxWidth(), style = GitButtonStyle.Secondary)
            DropdownMenu(menu, { menu = false }) {
                repos.forEach { r -> DropdownMenuItem(text = { Text(r.fullName) }, onClick = { repo = r; menu = false }) }
            }
        }

        Text("What to upload", style = MaterialTheme.typography.titleMedium, color = GitColors.TextPrimary)
        Row(horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
            GitButton("Files", { files.launch(arrayOf("*/*")) }, Modifier.weight(1f), style = GitButtonStyle.Secondary, enabled = !up.running)
            GitButton("Folder", { folder.launch(null) }, Modifier.weight(1f), style = GitButtonStyle.Secondary, enabled = !up.running)
            GitButton("ZIP", { zip.launch(arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream")) },
                Modifier.weight(1f), style = GitButtonStyle.Secondary, enabled = !up.running)
        }
        if (vm.items.isNotEmpty())
            Text("${vm.sourceLabel}: ${vm.items.size} file(s) ready", style = MaterialTheme.typography.bodyMedium, color = GitColors.Success)

        Text("Commit", style = MaterialTheme.typography.titleMedium, color = GitColors.TextPrimary)
        CommitModeSelector(mode, { mode = it })
        if (mode != CommitMode.Direct)
            GitTextField(branch, { branch = it }, "New branch name (optional)", Modifier.fillMaxWidth())
        GitTextField(message, { message = it }, "Commit message", Modifier.fillMaxWidth())
        GitTextField(dest, { dest = it }, "Destination folder in repo (optional)", Modifier.fillMaxWidth())

        if (up.running || up.done) UploadProgressBar(up.progress, if (up.running) up.current else "Finished")
        if (up.done) {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { SuccessCheck() }
            Text("${up.uploaded} file(s) uploaded.", style = MaterialTheme.typography.bodyMedium, color = GitColors.Success)
            up.resultUrl?.let { GitButton("Open pull request", { uri.openUri(it) }, style = GitButtonStyle.Link) }
        }
        up.error?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = GitColors.Red) }
        if (up.failed.isNotEmpty()) {
            Text("${up.failed.size} file(s) failed:", style = MaterialTheme.typography.bodyMedium, color = GitColors.Yellow)
            up.failed.take(5).forEach { Text(it, style = MaterialTheme.typography.bodySmall, color = GitColors.TextSecondary) }
        }

        GitButton(
            "Upload", { repo?.let { vm.startUpload(it, mode, branch, message.ifBlank { "Add files via Git Uploader" }, dest) } },
            Modifier.fillMaxWidth(), loading = up.running, enabled = repo != null && vm.items.isNotEmpty(),
        )
        if (up.done || up.error != null) GitButton("Start over", vm::resetUpload, Modifier.fillMaxWidth(), style = GitButtonStyle.Secondary)
    }
}
