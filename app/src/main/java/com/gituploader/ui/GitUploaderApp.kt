package com.gituploader.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.*
import androidx.navigation.navArgument
import com.gituploader.ui.components.*
import com.gituploader.ui.screens.*
import com.gituploader.ui.theme.GitColors
import com.gituploader.ui.theme.spacing

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GitUploaderApp(vm: AppViewModel = viewModel()) {
    if (!vm.signedIn) { LoginScreen(vm); return }

    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route
    val current = MainTab.entries.firstOrNull { it.route == route }
        ?: if (route?.startsWith("repo/") == true) MainTab.Repositories else MainTab.Home
    val openRepo: (com.gituploader.data.Repo) -> Unit = { nav.navigate("repo/${it.owner}/${it.name}") }

    Scaffold(
        containerColor = GitColors.Background,
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        GitUploaderLogo(32.dp)
                        Spacer(Modifier.width(spacing.md))
                        Text("Git Uploader", style = MaterialTheme.typography.titleMedium)
                    }
                },
                actions = { RefreshIndicator(vm.refreshing) { vm.refresh() } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = GitColors.Surface, titleContentColor = GitColors.TextPrimary),
            )
        },
        bottomBar = {
            GitBottomBar(current) { tab ->
                nav.navigate(tab.route) {
                    popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                    launchSingleTop = true
                    restoreState = true
                }
            }
        },
    ) { pad ->
        NavHost(
            nav, MainTab.Home.route, Modifier.padding(pad),
            enterTransition = GitTransitions.enter, exitTransition = GitTransitions.exit,
            popEnterTransition = GitTransitions.popEnter, popExitTransition = GitTransitions.popExit,
        ) {
            composable(MainTab.Home.route) { HomeScreen(vm, openRepo) }
            composable(MainTab.Repositories.route) { RepositoriesScreen(vm, openRepo) }
            composable(MainTab.Upload.route) { UploadScreen(vm) }
            composable(MainTab.Activity.route) { ActivityScreen(vm) }
            composable(MainTab.Profile.route) { ProfileScreen(vm) }
            composable("repo/{owner}/{name}",
                arguments = listOf(navArgument("owner") { type = NavType.StringType }, navArgument("name") { type = NavType.StringType }),
            ) { e ->
                RepoDetailScreen(vm, e.arguments?.getString("owner").orEmpty(), e.arguments?.getString("name").orEmpty())
            }
        }
    }
}
