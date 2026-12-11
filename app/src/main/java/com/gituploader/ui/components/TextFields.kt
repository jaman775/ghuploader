package com.gituploader.ui.components

import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.VisualTransformation
import com.gituploader.ui.theme.GitColors

@Composable
fun GitTextField(value: String, onValueChange: (String) -> Unit, label: String, modifier: Modifier = Modifier,
                 error: String? = null, singleLine: Boolean = true,
                 visualTransformation: VisualTransformation = VisualTransformation.None) {
    OutlinedTextField(
        value, onValueChange, modifier, label = { Text(label) }, singleLine = singleLine,
        isError = error != null, visualTransformation = visualTransformation, supportingText = error?.let { { Text(it) } },
        shape = MaterialTheme.shapes.small,
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = GitColors.Background, unfocusedContainerColor = GitColors.Background,
            focusedBorderColor = GitColors.Blue, unfocusedBorderColor = GitColors.Border,
            errorBorderColor = GitColors.Red, cursorColor = GitColors.Blue,
            focusedTextColor = GitColors.TextPrimary, unfocusedTextColor = GitColors.TextPrimary,
            focusedLabelColor = GitColors.Blue, unfocusedLabelColor = GitColors.TextSecondary,
            errorSupportingTextColor = GitColors.Red,
        ),
    )
}
