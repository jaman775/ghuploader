package com.gituploader.ui.screens

import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gituploader.model.Repo
import com.gituploader.ui.AppViewModel
import com.gituploader.ui.components.*
import com.gituploader.ui.theme.Gh
import com.gituploader.utils.timeAgo
import com.gituploader.utils.validateRepoName

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RepoListScreen(vm: AppViewModel) {
    val state by vm.repos.collectAsStateWithLifecycle()
    val user by vm.user.collectAsStateWithLifecycle()
    val avatar by vm.avatar.collectAsStateWithLifecycle()
    var query by remember { mutableStateOf("") }
    var showNew by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }

    val q = query.trim()
    val filtered = remember(state.items, q) {
        if (q.isEmpty()) state.items else state.items.filter { it.name.contains(q, ignoreCase = true) }
    }
    val listState = rememberLazyListState()
    val seen = remember { HashSet<Long>() }

    // Infinite scroll: ask for the next page when the last few rows come into view.
    val nearEnd by remember {
        derivedStateOf {
            val info = listState.layoutInfo
            val last = info.visibleItemsInfo.lastOrNull()?.index ?: 0
            info.totalItemsCount > 0 && last >= info.totalItemsCount - 5
        }
    }
    LaunchedEffect(nearEnd, state.items.size) { if (nearEnd) vm.loadMore() }
    // While searching, keep fetching pages until something matches or there are no more.
    LaunchedEffect(q, filtered.size, state.hasMore, state.loadingMore) {
        if (q.isNotEmpty() && filtered.isEmpty() && state.hasMore && !state.loadingMore) vm.loadMore()
    }

    Column(Modifier.fillMaxSize().background(Gh.Bg).statusBarsPadding()) {
        // ---- top bar
        Row(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            GitLogo(30.dp)
            Spacer(Modifier.width(12.dp))
            Text("Repositories", color = Gh.Text, fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            IconButton(onClick = { vm.refresh() }) { RefreshIcon(state.refreshing || state.loading) }
            Box {
                Box(
                    Modifier
                        .padding(horizontal = 4.dp)
                        .size(34.dp)
                        .clip(CircleShape)
                        .border(1.dp, Gh.Border, CircleShape)
                        .background(Gh.Elevated)
                        .clickable { menu = true },
                    contentAlignment = Alignment.Center
                ) {
                    val bmp = avatar
                    if (bmp != null) {
                        Image(bmp, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    } else {
                        Text(user?.login?.take(1)?.uppercase() ?: "?", color = Gh.Text, fontWeight = FontWeight.Bold)
                    }
                }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }, modifier = Modifier.background(Gh.Surface)) {
                    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                        Text("Signed in as", color = Gh.Muted, fontSize = 12.sp)
                        Text(user?.login ?: "", color = Gh.Text, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        user?.name?.let { Text(it, color = Gh.TextSecondary, fontSize = 13.sp) }
                        user?.let {
                            Spacer(Modifier.height(6.dp))
                            Text("${it.publicRepos} public · ${it.privateRepos} private", color = Gh.TextSecondary, fontSize = 12.sp)
                            it.scopes?.let { s -> Text("Scopes: ${s.ifBlank { "none" }}", color = Gh.Muted, fontSize = 11.sp) }
                        }
                    }
                    HorizontalDivider(color = Gh.Border)
                    DropdownMenuItem(
                        text = { Text("Sign Out", color = Gh.Text) },
                        onClick = {
                            menu = false
                            vm.signOut()
                        }
                    )
                }
            }
        }

        // ---- toolbar
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SearchField(query, { query = it }, Modifier.weight(1f))
            Spacer(Modifier.width(12.dp))
            GhButton("New", onClick = { showNew = true }, icon = GhIcons.Plus, modifier = Modifier.height(40.dp))
        }
        HorizontalDivider(color = Gh.Border)

        // ---- content
        PullToRefreshBox(
            isRefreshing = state.refreshing,
            onRefresh = { vm.refresh() },
            modifier = Modifier.weight(1f).fillMaxWidth()
        ) {
            when {
                state.loading && state.items.isEmpty() -> SpinnerCentered()
                state.error != null && state.items.isEmpty() -> Box(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                    StateMessage(
                        "Couldn't load repositories", state.error!!, GhIcons.Warning, Gh.Red,
                        actionText = "Retry", onAction = { vm.refresh() }
                    )
                }
                state.items.isEmpty() -> Box(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                    StateMessage(
                        "No repositories yet", "Create your first repository to start uploading.", GhIcons.Folder,
                        actionText = "New repository", onAction = { showNew = true }
                    )
                }
                filtered.isEmpty() -> if (state.hasMore) SpinnerCentered() else Box(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                    StateMessage("No matching repositories", "Nothing matches \"$q\". Try another name.", GhIcons.Search)
                }
                else -> LazyColumn(Modifier.fillMaxSize(), state = listState) {
                    itemsIndexed(filtered, key = { _, r -> r.id }) { index, repo ->
                        val animate = remember { seen.add(repo.id) }
                        Stagger(index, animate) { RepoRow(repo) { vm.openRepo(repo) } }
                    }
                    if (state.loadingMore) {
                        item {
                            Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator(Modifier.size(24.dp), color = Gh.Green, strokeWidth = 2.dp)
                            }
                        }
                    }
                    item { Spacer(Modifier.navigationBarsPadding().height(8.dp)) }
                }
            }
        }
    }

    if (showNew) {
        NewRepoSheet(vm, onDismiss = { showNew = false; vm.resetCreate() })
    }
}

@Composable
private fun SearchField(value: String, onChange: (String) -> Unit, modifier: Modifier) {
    val shape = RoundedCornerShape(8.dp)
    Row(
        modifier.height(40.dp).clip(shape).background(Gh.Bg).border(1.dp, Gh.Border, shape).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        GhIcon(GhIcons.Search, Gh.Muted, 18.dp)
        Spacer(Modifier.width(8.dp))
        Box(Modifier.weight(1f)) {
            if (value.isEmpty()) Text("Find a repository…", color = Gh.Muted, fontSize = 14.sp)
            BasicTextField(
                value = value,
                onValueChange = onChange,
                singleLine = true,
                textStyle = TextStyle(color = Gh.Text, fontSize = 14.sp),
                cursorBrush = SolidColor(Gh.Blue),
                modifier = Modifier.fillMaxWidth()
            )
        }
        if (value.isNotEmpty()) {
            Box(Modifier.clickable { onChange("") }.padding(4.dp)) { GhIcon(GhIcons.Close, Gh.Muted, 16.dp) }
        }
    }
}

@Composable
private fun RepoRow(repo: Repo, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().pressClickable(onClick = onClick)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        repo.name, color = Gh.Blue, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                        maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false)
                    )
                    Spacer(Modifier.width(8.dp))
                    if (repo.isPrivate) GhBadge("Private", GhIcons.Lock) else GhBadge("Public", GhIcons.Globe, Gh.Blue)
                }
                repo.description?.let {
                    Spacer(Modifier.height(4.dp))
                    Text(it, color = Gh.TextSecondary, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    GhIcon(GhIcons.Branch, Gh.Muted, 14.dp)
                    Spacer(Modifier.width(4.dp))
                    Text(repo.defaultBranch, color = Gh.Muted, fontSize = 12.sp)
                    val ago = timeAgo(repo.updatedAt)
                    if (ago.isNotEmpty()) Text("  ·  Updated $ago", color = Gh.Muted, fontSize = 12.sp)
                }
            }
            GhIcon(GhIcons.Chevron, Gh.Muted, 20.dp)
        }
        HorizontalDivider(color = Gh.Border)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NewRepoSheet(vm: AppViewModel, onDismiss: () -> Unit) {
    val create by vm.create.collectAsStateWithLifecycle()
    var name by remember { mutableStateOf("") }
    var desc by remember { mutableStateOf("") }
    var isPrivate by remember { mutableStateOf(true) }
    var nameError by remember { mutableStateOf<String?>(null) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Gh.Surface
    ) {
        Column(Modifier.fillMaxWidth().imePadding().navigationBarsPadding().padding(horizontal = 20.dp).padding(bottom = 20.dp)) {
            Text("New repository", color = Gh.Text, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(16.dp))
            OutlinedTextField(
                value = name,
                onValueChange = { name = it; nameError = null },
                label = { Text("Repository name") },
                singleLine = true,
                isError = nameError != null,
                supportingText = nameError?.let { { Text(it, color = Gh.Red) } },
                shape = RoundedCornerShape(8.dp),
                colors = ghFieldColors(),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = desc,
                onValueChange = { desc = it },
                label = { Text("Description (optional)") },
                maxLines = 3,
                shape = RoundedCornerShape(8.dp),
                colors = ghFieldColors(),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(16.dp))
            Text("Visibility", color = Gh.TextSecondary, fontSize = 13.sp)
            Spacer(Modifier.height(8.dp))
            SlidingSegmented(listOf("Private", "Public"), if (isPrivate) 0 else 1, { isPrivate = it == 0 })
            if (create.error != null) {
                Spacer(Modifier.height(12.dp))
                Text(create.error!!, color = Gh.Red, fontSize = 13.sp)
            }
            Spacer(Modifier.height(20.dp))
            GhButton(
                "Create Repository",
                onClick = {
                    val err = validateRepoName(name.trim())
                    if (err != null) nameError = err
                    else vm.createRepo(name, desc, isPrivate, onSuccess = onDismiss)
                },
                loading = create.loading,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}
