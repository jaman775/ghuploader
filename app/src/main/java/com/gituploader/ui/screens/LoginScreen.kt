package com.gituploader.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.gituploader.ui.AppViewModel
import com.gituploader.ui.components.*
import com.gituploader.ui.theme.GitColors
import com.gituploader.ui.theme.spacing

private const val TOKEN_URL =
    "https://github.com/settings/tokens/new?scopes=repo,workflow,notifications,read:org&description=Git%20Uploader"

@Composable
fun LoginScreen(vm: AppViewModel) {
    var token by remember { mutableStateOf("") }
    val uri = LocalUriHandler.current
    Column(
        Modifier.fillMaxSize().background0().verticalScroll(rememberScrollState()).padding(spacing.xl).statusBarsPadding(),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
    ) {
        GitUploaderLogo(96.dp)
        Spacer(Modifier.height(spacing.lg))
        Text("Sign in to Git Uploader", style = MaterialTheme.typography.headlineMedium, color = GitColors.TextPrimary, textAlign = TextAlign.Center)
        Spacer(Modifier.height(spacing.sm))
        Text("Use a GitHub personal access token with repo and workflow access. It is stored encrypted on this device.",
            style = MaterialTheme.typography.bodyMedium, color = GitColors.TextSecondary, textAlign = TextAlign.Center)
        Spacer(Modifier.height(spacing.xl))
        GitTextField(token, { token = it }, "Personal access token", Modifier.fillMaxWidth(),
            error = vm.loginError, visualTransformation = PasswordVisualTransformation())
        Spacer(Modifier.height(spacing.lg))
        GitButton("Sign in", { vm.signIn(token) }, Modifier.fillMaxWidth(), loading = vm.loginLoading, enabled = token.isNotBlank())
        Spacer(Modifier.height(spacing.sm))
        GitButton("Create a token on GitHub", { uri.openUri(TOKEN_URL) }, Modifier.fillMaxWidth(), style = GitButtonStyle.Link)
    }
}

private fun Modifier.background0(): Modifier = this.then(Modifier.background(GitColors.Background))
