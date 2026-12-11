package com.gituploader.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gituploader.ui.AppViewModel
import com.gituploader.ui.components.GhButton
import com.gituploader.ui.components.GhIcon
import com.gituploader.ui.components.GhIcons
import com.gituploader.ui.components.GitLogo
import com.gituploader.ui.components.ghFieldColors
import com.gituploader.ui.theme.Gh

private const val TOKEN_URL =
    "https://github.com/settings/tokens/new?scopes=repo,workflow&description=Git%20Uploader"

@Composable
fun LoginScreen(vm: AppViewModel) {
    val auth by vm.auth.collectAsStateWithLifecycle()
    // Deliberately not rememberSaveable: the token must never be written to saved instance state.
    var token by remember { mutableStateOf("") }
    var visible by remember { mutableStateOf(false) }
    val uriHandler = LocalUriHandler.current

    Box(
        Modifier.fillMaxSize().background(Gh.Bg).systemBarsPadding().imePadding(),
        contentAlignment = Alignment.Center
    ) {
        Column(
            Modifier.widthIn(max = 420.dp).verticalScroll(rememberScrollState()).padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            GitLogo(88.dp)
            Spacer(Modifier.height(20.dp))
            Text("Git Uploader", color = Gh.Text, fontSize = 28.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(4.dp))
            Text("Upload projects directly to GitHub.", color = Gh.TextSecondary, fontSize = 15.sp, textAlign = TextAlign.Center)
            Spacer(Modifier.height(32.dp))

            OutlinedTextField(
                value = token,
                onValueChange = { token = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Personal Access Token") },
                singleLine = true,
                isError = auth.error != null,
                shape = RoundedCornerShape(8.dp),
                colors = ghFieldColors(),
                visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done, autoCorrectEnabled = false),
                keyboardActions = KeyboardActions(onDone = { if (token.isNotBlank()) vm.signIn(token) }),
                trailingIcon = {
                    IconButton(onClick = { visible = !visible }) {
                        GhIcon(if (visible) GhIcons.EyeOff else GhIcons.Eye)
                    }
                }
            )
            if (auth.error != null) {
                Spacer(Modifier.height(8.dp))
                Text(auth.error!!, color = Gh.Red, fontSize = 13.sp, modifier = Modifier.fillMaxWidth())
            }
            Spacer(Modifier.height(16.dp))
            GhButton(
                "Sign In",
                onClick = { vm.signIn(token) },
                modifier = Modifier.fillMaxWidth(),
                enabled = token.isNotBlank(),
                loading = auth.loading
            )
            Spacer(Modifier.height(20.dp))
            Text(
                "Generate GitHub Token",
                color = Gh.Blue,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.clickable { uriHandler.openUri(TOKEN_URL) }.padding(8.dp)
            )
            Spacer(Modifier.height(4.dp))
            Text(
                "Needs the repo and workflow scopes. Your token is stored encrypted on this device and only ever sent to GitHub.",
                color = Gh.Muted, fontSize = 12.sp, textAlign = TextAlign.Center
            )
        }
    }
}
