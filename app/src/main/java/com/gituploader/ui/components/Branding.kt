package com.gituploader.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.gituploader.R

/** One logo composable for Splash, Login, Header and About screens. */
@Composable
fun GitUploaderLogo(size: Dp = 40.dp, modifier: Modifier = Modifier) {
    Image(
        painter = painterResource(R.drawable.ic_git_uploader_logo),
        contentDescription = "Git Uploader",
        modifier = modifier.size(size).clip(RoundedCornerShape(size * 0.22f)),
    )
}
