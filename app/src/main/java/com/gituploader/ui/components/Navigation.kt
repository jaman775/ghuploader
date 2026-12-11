package com.gituploader.ui.components

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import com.gituploader.ui.theme.GitColors
import com.gituploader.ui.theme.spacing

enum class MainTab(val route: String, val label: String, val icon: ImageVector) {
    Home("home", "Home", Icons.Filled.Home),
    Repositories("repos", "Repositories", Icons.Filled.Folder),
    Upload("upload", "Upload", Icons.Filled.CloudUpload),
    Activity("activity", "Activity", Icons.Filled.History),
    Profile("profile", "Profile", Icons.Filled.Person),
}

@Composable
fun GitBottomBar(selected: MainTab, onSelect: (MainTab) -> Unit) {
    Column {
        HorizontalDivider(color = GitColors.Border)
        NavigationBar(containerColor = GitColors.Surface, tonalElevation = 0.dp) {
            MainTab.entries.forEach { tab ->
                NavigationBarItem(
                    selected = tab == selected,
                    onClick = { onSelect(tab) },
                    icon = { Icon(tab.icon, null) },
                    label = { Text(tab.label, maxLines = 1, style = MaterialTheme.typography.labelSmall) },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = GitColors.Blue, selectedTextColor = GitColors.TextPrimary,
                        indicatorColor = GitColors.Elevated,
                        unselectedIconColor = GitColors.TextSecondary, unselectedTextColor = GitColors.TextSecondary,
                    ),
                )
            }
        }
    }
}

/** Secondary navigation for repository detail screens. */
@Composable
fun RepoDetailTabs(tabs: List<String>, selectedIndex: Int, onSelect: (Int) -> Unit) {
    // e.g. listOf("Code","Branches","Commits","Issues","Pull requests","Actions","Releases")
    ScrollableTabRow(
        selectedTabIndex = selectedIndex, containerColor = GitColors.Background, edgePadding = spacing.lg,
        divider = { HorizontalDivider(color = GitColors.Border) },
        indicator = { pos -> TabRowDefaults.SecondaryIndicator(Modifier.tabIndicatorOffset(pos[selectedIndex]), color = GitColors.Green) },
    ) {
        tabs.forEachIndexed { i, t ->
            Tab(i == selectedIndex, { onSelect(i) },
                text = { Text(t, style = MaterialTheme.typography.labelLarge) },
                selectedContentColor = GitColors.TextPrimary, unselectedContentColor = GitColors.TextSecondary)
        }
    }
}

/** Animated segmented selector for commit mode. */
enum class CommitMode(val label: String) { Direct("Commit directly"), NewBranch("New branch"), PullRequest("Pull request") }

@Composable
fun CommitModeSelector(selected: CommitMode, onSelect: (CommitMode) -> Unit, modifier: Modifier = Modifier) {
    val modes = CommitMode.entries
    BoxWithConstraints(modifier.fillMaxWidth().height(44.dp)
        .background(GitColors.Surface, MaterialTheme.shapes.small)
        .border(BorderStroke(1.dp, GitColors.Border), MaterialTheme.shapes.small)) {
        val segment = maxWidth / modes.size
        val offset by animateDpAsState(segment * selected.ordinal, spring(dampingRatio = .8f, stiffness = 500f), label = "seg")
        Box(Modifier.offset(x = offset).width(segment).fillMaxHeight().padding(3.dp)
            .background(GitColors.Elevated, MaterialTheme.shapes.extraSmall))
        Row(Modifier.fillMaxSize()) {
            modes.forEach { m ->
                Box(Modifier.weight(1f).fillMaxHeight().selectable(m == selected, onClick = { onSelect(m) }, role = Role.RadioButton),
                    contentAlignment = Alignment.Center) {
                    Text(m.label, style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center,
                        color = if (m == selected) GitColors.TextPrimary else GitColors.TextSecondary)
                }
            }
        }
    }
}

/** Shared screen transitions for NavHost: fade + slide. */
object GitTransitions {
    val enter: AnimatedContentTransitionScope<*>.() -> EnterTransition =
        { fadeIn(tween(220)) + slideInHorizontally(tween(260)) { it / 12 } }
    val exit: AnimatedContentTransitionScope<*>.() -> ExitTransition =
        { fadeOut(tween(160)) + slideOutHorizontally(tween(260)) { -it / 12 } }
    val popEnter: AnimatedContentTransitionScope<*>.() -> EnterTransition =
        { fadeIn(tween(220)) + slideInHorizontally(tween(260)) { -it / 12 } }
    val popExit: AnimatedContentTransitionScope<*>.() -> ExitTransition =
        { fadeOut(tween(160)) + slideOutHorizontally(tween(260)) { it / 12 } }
}
