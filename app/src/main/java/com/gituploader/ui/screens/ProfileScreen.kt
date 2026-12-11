package com.gituploader.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.gituploader.data.Load
import com.gituploader.ui.AppViewModel
import com.gituploader.ui.components.*
import com.gituploader.ui.theme.GitColors
import com.gituploader.ui.theme.spacing

@Composable
private fun InlineRows(vm: AppViewModel, key: String, load: () -> Unit, empty: String) {
    LaunchedEffect(Unit) { load() }
    val state = vm.rows[key] ?: Load<List<com.gituploader.data.FeedItem>>(loading = true)
    val data = state.data
    when {
        data == null && state.error != null -> Text(state.error, color = GitColors.Red, style = MaterialTheme.typography.bodyMedium)
        data == null -> SkeletonBlock(Modifier.fillMaxWidth().height(16.dp))
        data.isEmpty() -> Text(empty, color = GitColors.TextSecondary, style = MaterialTheme.typography.bodyMedium)
        else -> Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
            data.forEach {
                Column {
                    Text(it.title, color = GitColors.TextPrimary, style = MaterialTheme.typography.bodyMedium)
                    if (it.subtitle.isNotBlank()) Text(it.subtitle, color = GitColors.TextSecondary, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

@Composable
fun ProfileScreen(vm: AppViewModel) {
    var confirm by remember { mutableStateOf(false) }
    val u = vm.user
    LazyColumn(contentPadding = PaddingValues(spacing.lg), verticalArrangement = Arrangement.spacedBy(spacing.md)) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                GitUploaderLogo(64.dp)
                Spacer(Modifier.width(spacing.lg))
                Column {
                    Text(u?.name?.takeIf { it.isNotBlank() } ?: u?.login ?: "", style = MaterialTheme.typography.titleLarge, color = GitColors.TextPrimary)
                    Text("@${u?.login ?: ""}", style = MaterialTheme.typography.bodyMedium, color = GitColors.TextSecondary)
                }
            }
        }
        item { u?.bio?.takeIf { it.isNotBlank() }?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = GitColors.TextSecondary) } }
        item { ExpandableSection("Organizations") { InlineRows(vm, "orgs", vm::loadOrgs, "You are not in any organization.") } }
        item { ExpandableSection("Notifications") { InlineRows(vm, "notifications", vm::loadNotifications, "You're all caught up.") } }
        item {
            ExpandableSection("About Git Uploader") {
                Text("Version 1.0.0. Upload files, folders and ZIP archives to GitHub from your phone.",
                    style = MaterialTheme.typography.bodyMedium, color = GitColors.TextSecondary)
            }
        }
        item { GitButton("Sign out", { confirm = true }, Modifier.fillMaxWidth(), style = GitButtonStyle.Danger) }
    }
    if (confirm) AlertDialog(
        onDismissRequest = { confirm = false },
        containerColor = GitColors.Elevated,
        title = { Text("Sign out?", color = GitColors.TextPrimary) },
        text = { Text("Your token will be removed from this device.", color = GitColors.TextSecondary) },
        confirmButton = { TextButton({ confirm = false; vm.signOut() }) { Text("Sign out", color = GitColors.Red) } },
        dismissButton = { TextButton({ confirm = false }) { Text("Cancel", color = GitColors.Blue) } },
    )
}
