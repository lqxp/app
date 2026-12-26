@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.getqxchat.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.getqxchat.ui.core.ChannelHealth
import com.getqxchat.ui.core.ChannelPost
import com.getqxchat.ui.i18n.LocalStrings
import com.getqxchat.ui.i18n.Strings
import com.getqxchat.ui.state.ChannelView
import com.getqxchat.ui.theme.QxIcons
import com.getqxchat.ui.theme.SpaceTokens

class ChannelActions(val readAgain: () -> Unit, val close: () -> Unit)

private const val DAY_MS = 86_400_000L

/** Read-only: every post shown is covered by a signed and witnessed head of the channel log. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChannelScreen(state: ChannelView, actions: ChannelActions, modifier: Modifier = Modifier) {
    val s = LocalStrings.current
    Scaffold(
        modifier = modifier.testTag(Tags.Channel),
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(state.name ?: s.chat.announcements, style = MaterialTheme.typography.titleLargeEmphasized, maxLines = 1)
                        Text(connectionText(s, state.connection), style = MaterialTheme.typography.labelMedium)
                    }
                },
                navigationIcon = { IconButton(onClick = actions.close) { Icon(QxIcons.Close, contentDescription = s.close) } },
            )
        },
        bottomBar = {
            Text(
                s.chat.channelReadOnly,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.fillMaxWidth().padding(SpaceTokens.Large),
            )
        },
    ) { padding ->
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = SpaceTokens.Large, end = SpaceTokens.Large,
                top = padding.calculateTopPadding(), bottom = padding.calculateBottomPadding(),
            ),
            verticalArrangement = Arrangement.spacedBy(SpaceTokens.Small),
        ) {
            item {
                Text(s.chat.channelNotice, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            when (state.health) {
                ChannelHealth.SplitView -> item {
                    SecurityBanner(
                        Severity.Alarm, QxIcons.Alarm, s.chat.channelSplitView, s.chat.readAgain, actions.readAgain,
                        Modifier.testTag(Tags.ChannelReadAgain), title = s.chat.alarmTitle,
                    )
                }
                ChannelHealth.Withheld -> item {
                    Text(s.chat.channelWithheld, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
                }
                ChannelHealth.Stale -> item {
                    Text(s.chat.channelStale, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
                }
                ChannelHealth.Ok -> Unit
            }
            if (state.posts.isEmpty()) item { Text(s.chat.noPosts, style = MaterialTheme.typography.bodyLarge) }
            items(state.posts, key = { it.index }) { Post(s, it) }
        }
    }
}

@Composable
private fun Post(s: Strings, post: ChannelPost) {
    val scheme = MaterialTheme.colorScheme
    Surface(shape = MaterialTheme.shapes.large, color = scheme.surfaceContainer, modifier = Modifier.fillMaxWidth().testTag(Tags.ChannelPost)) {
        Column(Modifier.padding(SpaceTokens.Medium), verticalArrangement = Arrangement.spacedBy(SpaceTokens.XSmall)) {
            // Noon UTC falls on the same calendar date in every time zone.
            val day = dateLabel(post.day * DAY_MS + DAY_MS / 2)
            Text("${post.author} · $day · ${s.chat.verifiedPost}", style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant)
            if (post.replyTo != null) Text(s.chat.inReply, style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
            val removed = post.removed
            if (removed != null) {
                Text(s.chat.removedBy(removed), style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
            } else {
                Text(post.text, style = MaterialTheme.typography.bodyLarge)
            }
        }
    }
}
