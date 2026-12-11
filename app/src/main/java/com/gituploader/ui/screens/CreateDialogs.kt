package com.gituploader.ui.screens

import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.gituploader.data.Repo
import com.gituploader.ui.AppViewModel
import com.gituploader.ui.components.*
import com.gituploader.ui.theme.GitColors
import com.gituploader.ui.theme.spacing

@Composable
private fun FormDialog(
    title: String, confirmText: String, successText: String, vm: AppViewModel, enabled: Boolean,
    onConfirm: () -> Unit, onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit,
) {
    val ctx = LocalContext.current
    val state = vm.create
    LaunchedEffect(Unit) { vm.resetCreate() }
    LaunchedEffect(state.doneUrl) {
        if (state.doneUrl != null) {
            Toast.makeText(ctx, successText, Toast.LENGTH_SHORT).show()
            vm.resetCreate(); onDismiss()
        }
    }
    AlertDialog(
        onDismissRequest = { if (!state.running) onDismiss() },
        containerColor = GitColors.Elevated,
        title = { Text(title, color = GitColors.TextPrimary) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(spacing.md)) {
                content()
                state.error?.let { Text(it, color = GitColors.Red, style = MaterialTheme.typography.bodySmall) }
            }
        },
        confirmButton = { GitButton(confirmText, onConfirm, enabled = enabled, loading = state.running) },
        dismissButton = { TextButton(onDismiss, enabled = !state.running) { Text("Cancel", color = GitColors.Blue) } },
    )
}

@Composable
private fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = spacing.minTouchTarget), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), color = GitColors.TextPrimary, style = MaterialTheme.typography.bodyMedium)
        Switch(checked, onChange, colors = SwitchDefaults.colors(
            checkedTrackColor = GitColors.Green, checkedThumbColor = GitColors.TextPrimary,
            uncheckedTrackColor = GitColors.Surface, uncheckedThumbColor = GitColors.TextSecondary,
            uncheckedBorderColor = GitColors.Border,
        ))
    }
}

@Composable
private fun BranchPicker(label: String, value: String, options: List<String>, onPick: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Column {
        Text(label, style = MaterialTheme.typography.labelMedium, color = GitColors.TextSecondary)
        Spacer(Modifier.height(spacing.xs))
        Box {
            GitButton(value.ifBlank { "Choose branch" }, { open = true }, Modifier.fillMaxWidth(), style = GitButtonStyle.Secondary)
            DropdownMenu(open, { open = false }) {
                options.forEach { b -> DropdownMenuItem(text = { Text(b) }, onClick = { onPick(b); open = false }) }
            }
        }
    }
}

@Composable
fun NewIssueDialog(vm: AppViewModel, repo: Repo, onDismiss: () -> Unit) {
    var title by remember { mutableStateOf("") }
    var body by remember { mutableStateOf("") }
    FormDialog("New issue", "Create issue", "Issue created", vm, title.isNotBlank(),
        { vm.createIssue(repo, title, body) }, onDismiss) {
        GitTextField(title, { title = it }, "Title", Modifier.fillMaxWidth())
        GitTextField(body, { body = it }, "Description (optional)", Modifier.fillMaxWidth().heightIn(min = 120.dp), singleLine = false)
    }
}

@Composable
fun NewPullRequestDialog(vm: AppViewModel, repo: Repo, onDismiss: () -> Unit) {
    LaunchedEffect(Unit) { vm.loadTab(repo, "Branches") }
    val branches = vm.rows["${repo.fullName}/Branches"]?.data?.map { it.title }.orEmpty()
    var head by remember { mutableStateOf("") }
    var base by remember { mutableStateOf(repo.defaultBranch) }
    var title by remember { mutableStateOf("") }
    var body by remember { mutableStateOf("") }
    var draft by remember { mutableStateOf(false) }
    FormDialog("New pull request", "Create pull request", "Pull request created", vm,
        title.isNotBlank() && head.isNotBlank() && head != base,
        { vm.createPullRequest(repo, title, body, head, base, draft) }, onDismiss) {
        BranchPicker("Compare (source branch)", head, branches) { head = it; if (title.isBlank()) title = it }
        BranchPicker("Base (target branch)", base, branches) { base = it }
        if (head.isNotBlank() && head == base)
            Text("Pick two different branches.", color = GitColors.Yellow, style = MaterialTheme.typography.bodySmall)
        GitTextField(title, { title = it }, "Title", Modifier.fillMaxWidth())
        GitTextField(body, { body = it }, "Description (optional)", Modifier.fillMaxWidth().heightIn(min = 100.dp), singleLine = false)
        SwitchRow("Create as draft", draft) { draft = it }
    }
}

@Composable
fun NewReleaseDialog(vm: AppViewModel, repo: Repo, onDismiss: () -> Unit) {
    var tag by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var body by remember { mutableStateOf("") }
    var target by remember { mutableStateOf(repo.defaultBranch) }
    var pre by remember { mutableStateOf(false) }
    var draft by remember { mutableStateOf(false) }
    var auto by remember { mutableStateOf(true) }
    FormDialog("New release", if (draft) "Save draft" else "Publish release", if (draft) "Draft saved" else "Release published",
        vm, tag.isNotBlank() && target.isNotBlank(),
        { vm.createRelease(repo, tag, name, body, target, pre, draft, auto && body.isBlank()) }, onDismiss) {
        GitTextField(tag, { tag = it }, "Tag (for example v1.0.0)", Modifier.fillMaxWidth())
        GitTextField(target, { target = it }, "Target branch or commit", Modifier.fillMaxWidth())
        GitTextField(name, { name = it }, "Release title (optional)", Modifier.fillMaxWidth())
        GitTextField(body, { body = it }, "Release notes (optional)", Modifier.fillMaxWidth().heightIn(min = 100.dp), singleLine = false)
        SwitchRow("Generate notes if left empty", auto) { auto = it }
        SwitchRow("Pre-release", pre) { pre = it }
        SwitchRow("Save as draft", draft) { draft = it }
    }
}
