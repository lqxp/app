package com.getqxchat.desktop

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Immutable
data class SampleMessage(val id: Int, val sender: String, val outgoing: Boolean, val text: String, val time: String)

private val words = (
    "the key update arrived after the checkpoint so the client waited for the next epoch before " +
        "showing it and the safety number still matched on both devices tomorrow we test the group call"
    ).split(' ')

/** Deterministic messages of varied length, so rows wrap to one to six lines. */
fun sampleConversation(count: Int): List<SampleMessage> = List(count) { i ->
    val n = 3 + (i * 7919 % 61)
    val text = buildString {
        for (w in 0 until n) {
            if (w > 0) append(' ')
            append(words[(i * 31 + w * 17) % words.size])
        }
    }
    val outgoing = i % 3 == 0
    SampleMessage(i, if (outgoing) "You" else "Alice", outgoing, text, "${(i / 60 % 24).toString().padStart(2, '0')}:${(i % 60).toString().padStart(2, '0')}")
}

@Composable
fun ConversationScreen(messages: List<SampleMessage>, listState: LazyListState, modifier: Modifier = Modifier) {
    LazyColumn(
        modifier.fillMaxSize(),
        state = listState,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        items(messages, key = { it.id }) { MessageRow(it) }
    }
}

@Composable
private fun MessageRow(m: SampleMessage) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp),
        horizontalArrangement = if (m.outgoing) Arrangement.End else Arrangement.Start,
        verticalAlignment = Alignment.Bottom,
    ) {
        if (!m.outgoing) {
            Surface(Modifier.size(32.dp), shape = CircleShape, color = MaterialTheme.colorScheme.tertiaryContainer) {
                Box(contentAlignment = Alignment.Center) { Text(m.sender.take(1), style = MaterialTheme.typography.labelLarge) }
            }
        }
        Surface(
            Modifier.padding(start = 8.dp).widthIn(max = 420.dp),
            shape = RoundedCornerShape(18.dp),
            color = if (m.outgoing) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
        ) {
            Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                Text(m.text, style = MaterialTheme.typography.bodyLarge)
                Text(m.time, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
