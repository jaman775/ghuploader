package com.gituploader.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.gituploader.data.Repo
import com.gituploader.ui.AppViewModel
import com.gituploader.ui.components.*
import com.gituploader.ui.theme.GitColors
import com.gituploader.ui.theme.spacing

@Composable
fun RepoCard(repo: Repo, index: Int, onClick: () -> Unit) {
    GitCard(Modifier.cardAppear(index), onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(repo.name, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, color = GitColors.Blue)
            if (repo.isPrivate) StatusBadge("private")
        }
        repo.description?.takeIf { it.isNotBlank() }?.let {
            Spacer(Modifier.height(spacing.xs))
            Text(it, style = MaterialTheme.typography.bodyMedium, color = GitColors.TextSecondary, maxLines = 2)
        }
        Spacer(Modifier.height(spacing.sm))
        Text(listOfNotNull(repo.language, "★ ${repo.stars}", "Updated ${repo.updated}").joinToString("  ·  "),
            style = MaterialTheme.typography.bodySmall, color = GitColors.TextSecondary)
    }
}

@Composable
fun HomeScreen(vm: AppViewModel, onOpenRepo: (Repo) -> Unit) {
    val load = vm.repos
    val data = load.data
    LazyColumn(contentPadding = PaddingValues(spacing.lg), verticalArrangement = Arrangement.spacedBy(spacing.md)) {
        item {
            Text("Hi, ${vm.user?.name?.takeIf { it.isNotBlank() } ?: vm.user?.login ?: ""}",
                style = MaterialTheme.typography.headlineMedium, color = GitColors.TextPrimary)
            Text("${data?.size ?: 0} repositories · ${vm.user?.followers ?: 0} followers",
                style = MaterialTheme.typography.bodyMedium, color = GitColors.TextSecondary)
        }
        item { Text("Recently updated", style = MaterialTheme.typography.titleMedium, color = GitColors.TextPrimary) }
        when {
            data == null && load.error != null -> item { ErrorState(load.error, vm::refresh) }
            data == null -> items(3) { RepoCardSkeleton() }
            data.isEmpty() -> item { EmptyState("No repositories", "Create a repository on GitHub to start uploading.") }
            else -> itemsIndexed(data.take(5)) { i, r -> RepoCard(r, i) { onOpenRepo(r) } }
        }
    }
}

@Composable
fun RepositoriesScreen(vm: AppViewModel, onOpenRepo: (Repo) -> Unit) {
    var query by remember { mutableStateOf("") }
    val load = vm.repos
    val data = load.data
    Column {
        GitTextField(query, { query = it }, "Search repositories", Modifier.fillMaxWidth().padding(spacing.lg))
        when {
            data == null && load.error != null -> ErrorState(load.error, vm::refresh)
            data == null -> Column(Modifier.padding(horizontal = spacing.lg), verticalArrangement = Arrangement.spacedBy(spacing.md)) {
                repeat(4) { RepoCardSkeleton() }
            }
            else -> {
                val filtered = data.filter { it.fullName.contains(query, ignoreCase = true) }
                if (filtered.isEmpty()) EmptyState("No matches", "Try a different name.")
                else LazyColumn(contentPadding = PaddingValues(horizontal = spacing.lg, vertical = spacing.xs),
                    verticalArrangement = Arrangement.spacedBy(spacing.md)) {
                    itemsIndexed(filtered) { i, r -> RepoCard(r, i) { onOpenRepo(r) } }
                }
            }
        }
    }
}

@Composable
fun RepoDetailScreen(vm: AppViewModel, owner: String, name: String) {
    val repo = vm.repos.data?.firstOrNull { it.owner == owner && it.name == name }
    if (repo == null) { EmptyState("Repository not found", "Go back and pick a repository."); return }
    val tabs = listOf("Branches", "Commits", "Issues", "Pull requests", "Actions", "Releases")
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var dialog by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(tab, vm.refreshTick) { vm.loadTab(repo, tabs[tab]) }
    Column {
        Column(Modifier.padding(horizontal = spacing.lg, vertical = spacing.md)) {
            Text(repo.fullName, style = MaterialTheme.typography.titleLarge, color = GitColors.TextPrimary)
            Text("Default branch: ${repo.defaultBranch}", style = MaterialTheme.typography.bodySmall, color = GitColors.TextSecondary)
        }
        RepoDetailTabs(tabs, tab) { tab = it }
        val createLabel = mapOf("Issues" to "New issue", "Pull requests" to "New pull request", "Releases" to "New release")[tabs[tab]]
        if (createLabel != null) {
            GitButton(createLabel, { dialog = tabs[tab] },
                Modifier.fillMaxWidth().padding(horizontal = spacing.lg, vertical = spacing.md))
        }
        LoadList(
            vm.rows["${repo.fullName}/${tabs[tab]}"] ?: com.gituploader.data.Load<List<com.gituploader.data.FeedItem>>(loading = true),
            "Nothing here yet", "No ${tabs[tab].lowercase()} in this repository.",
        ) { vm.loadTab(repo, tabs[tab], force = true) }
    }
    when (dialog) {
        "Issues" -> NewIssueDialog(vm, repo) { dialog = null }
        "Pull requests" -> NewPullRequestDialog(vm, repo) { dialog = null }
        "Releases" -> NewReleaseDialog(vm, repo) { dialog = null }
    }
}

@Composable
fun ActivityScreen(vm: AppViewModel) {
    LaunchedEffect(vm.user, vm.refreshTick) { vm.loadEvents() }
    LoadList(vm.rows["events"] ?: com.gituploader.data.Load<List<com.gituploader.data.FeedItem>>(loading = true),
        "No activity yet", "Your recent GitHub activity will show up here.") { vm.loadEvents(force = true) }
}
