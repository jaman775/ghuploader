package com.gituploader.ui.components

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.gituploader.data.FeedItem
import com.gituploader.data.Load
import com.gituploader.ui.theme.GitColors
import com.gituploader.ui.theme.spacing

@Composable
fun StatusBadge(text: String) {
    val c = when (text.lowercase()) {
        "success", "open", "merged", "completed", "protected" -> GitColors.Success
        "failure", "closed", "cancelled", "timed_out", "failed" -> GitColors.Red
        "in_progress", "queued", "pending", "draft", "prerelease" -> GitColors.Yellow
        else -> GitColors.TextSecondary
    }
    Box(Modifier.border(1.dp, c.copy(alpha = .6f), RoundedCornerShape(50)).padding(horizontal = 8.dp, vertical = 2.dp)) {
        Text(text.replace('_', ' '), style = MaterialTheme.typography.labelSmall, color = c)
    }
}

@Composable
fun FeedCard(item: FeedItem, index: Int) {
    val uri = LocalUriHandler.current
    GitCard(Modifier.cardAppear(index), onClick = item.url?.takeIf { it.isNotBlank() }?.let { u -> { uri.openUri(u) } }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(item.title, style = MaterialTheme.typography.titleMedium, color = GitColors.TextPrimary,
                    maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (item.subtitle.isNotBlank()) {
                    Spacer(Modifier.height(spacing.xxs))
                    Text(item.subtitle, style = MaterialTheme.typography.bodySmall, color = GitColors.TextSecondary,
                        maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
            item.badge?.let { Spacer(Modifier.width(spacing.sm)); StatusBadge(it) }
        }
    }
}

@Composable
fun ErrorState(message: String, onRetry: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(spacing.xl), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(message, style = MaterialTheme.typography.bodyMedium, color = GitColors.Red)
        Spacer(Modifier.height(spacing.lg))
        GitButton("Try again", onRetry, style = GitButtonStyle.Secondary)
    }
}

@Composable
fun LoadList(load: Load<List<FeedItem>>, emptyTitle: String, emptyMessage: String, onRetry: () -> Unit) {
    val data = load.data
    when {
        data == null && load.error != null -> ErrorState(load.error, onRetry)
        data == null -> Column(Modifier.padding(spacing.lg), verticalArrangement = Arrangement.spacedBy(spacing.md)) {
            repeat(4) { RepoCardSkeleton() }
        }
        data.isEmpty() -> EmptyState(emptyTitle, emptyMessage)
        else -> LazyColumn(contentPadding = PaddingValues(spacing.lg), verticalArrangement = Arrangement.spacedBy(spacing.md)) {
            itemsIndexed(data) { i, item -> FeedCard(item, i) }
        }
    }
}
