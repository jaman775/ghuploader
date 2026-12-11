package com.gituploader.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.gituploader.ui.components.BannerHost
import com.gituploader.ui.components.animationsEnabled
import com.gituploader.ui.screens.DetailScreen
import com.gituploader.ui.screens.LoginScreen
import com.gituploader.ui.screens.RepoListScreen
import com.gituploader.ui.theme.Gh

@Composable
fun App() {
    val vm: AppViewModel = viewModel()
    val screen by vm.screen.collectAsStateWithLifecycle()
    val animate = animationsEnabled()

    Surface(Modifier.fillMaxSize(), color = Gh.Bg, contentColor = Gh.Text) {
        Box(Modifier.fillMaxSize()) {
            AnimatedContent(
                targetState = screen,
                modifier = Modifier.fillMaxSize(),
                label = "navigation",
                contentKey = { it::class },
                transitionSpec = {
                    val forward = targetState is AppViewModel.Screen.Detail ||
                        (targetState is AppViewModel.Screen.Repos && initialState is AppViewModel.Screen.Login)
                    when {
                        !animate -> EnterTransition.None togetherWith ExitTransition.None
                        forward -> (slideInHorizontally(tween(280)) { it / 5 } + fadeIn(tween(280))) togetherWith
                            (slideOutHorizontally(tween(280)) { -it / 5 } + fadeOut(tween(200)))
                        else -> (slideInHorizontally(tween(280)) { -it / 5 } + fadeIn(tween(280))) togetherWith
                            (slideOutHorizontally(tween(280)) { it / 5 } + fadeOut(tween(200)))
                    }
                }
            ) { s ->
                when (s) {
                    AppViewModel.Screen.Login -> LoginScreen(vm)
                    AppViewModel.Screen.Repos -> RepoListScreen(vm)
                    is AppViewModel.Screen.Detail -> DetailScreen(s.repo, onBack = vm::back)
                }
            }
            BannerHost(Modifier.align(Alignment.TopCenter))
        }
    }
}
