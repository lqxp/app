package com.getqxchat.ui.screens.saved

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.backhandler.BackHandler
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.getqxchat.ui.core.Contact
import com.getqxchat.ui.core.ContactId
import com.getqxchat.ui.core.Message
import com.getqxchat.ui.core.MessageId
import com.getqxchat.ui.i18n.LocalStrings
import com.getqxchat.ui.i18n.groupRest
import com.getqxchat.ui.i18n.verifying
import com.getqxchat.ui.screens.rowClick
import com.getqxchat.ui.screens.CubeLook
import com.getqxchat.ui.screens.CubeSpot
import com.getqxchat.ui.screens.Face
import com.getqxchat.ui.screens.Hollow
import com.getqxchat.ui.screens.PlaceTitle
import com.getqxchat.ui.screens.Round
import com.getqxchat.ui.screens.SearchField
import com.getqxchat.ui.screens.TitleIcon
import com.getqxchat.ui.screens.rowTime
import com.getqxchat.ui.screens.localDay
import com.getqxchat.ui.screens.familyType
import com.getqxchat.ui.screens.foldAccents
import com.getqxchat.ui.screens.heldByEdge
import com.getqxchat.ui.screens.placeholder
import com.getqxchat.ui.screens.runsIntoPage
import com.getqxchat.ui.theme.Picture
import com.getqxchat.ui.theme.QxIcons
import com.getqxchat.ui.theme.Sheet
import com.getqxchat.ui.theme.chatSheet
import com.getqxchat.ui.theme.isDark
import com.getqxchat.ui.theme.tabular
import com.getqxchat.ui.screens.search.Failed

object SavedTags {
    const val Sheet = "saved-sheet"
    const val Hit = "saved-hit"
    const val Empty = "saved-empty"
    const val Failed = "saved-failed"
    const val Back = "saved-back"
    const val Find = "saved-find"
    const val Field = "saved-field"
}

/** The chat a kept message is in, as the page draws it. */
class KeptChat(val contact: Contact?, val picture: Picture? = null, val sheet: Sheet? = null)

/**
 * The kept messages of every chat, the newest first as the core lists them, each on its chat's surface.
 * [entries] is null while they are read. On a phone each is held by the left edge; on a computer ([compact]
 * false) the page stands in the list's place and the [open] message runs into its chat.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun KeptPage(
    entries: List<Message>?, failed: Boolean, chatOf: (ContactId) -> KeptChat, whoOf: (Message) -> String, onOpen: (Message) -> Unit, onClose: () -> Unit,
    modifier: Modifier = Modifier, compact: Boolean = true, open: MessageId? = null, again: () -> Unit = {},
) {
    val s = LocalStrings.current
    val t = s.verifying
    var asked by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    val field = remember { FocusRequester() }
    LaunchedEffect(asked) { if (asked) runCatching { field.requestFocus() } }
    fun back() = if (asked) { asked = false; query = "" } else onClose()
    BackHandler { back() }
    val shown = remember(entries, query) {
        val q = foldAccents(query.trim()).lowercase()
        if (q.isEmpty()) entries.orEmpty()
        else entries.orEmpty().filter { m -> q in foldAccents(m.text.orEmpty()).lowercase() || q in foldAccents(m.chat?.let { chatOf(it).contact?.displayName }.orEmpty()).lowercase() }
    }
    BoxWithConstraints(modifier.fillMaxSize().testTag(SavedTags.Sheet)) {
        val widest = maxWidth * .86f
        Column(Modifier.fillMaxSize()) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 8.dp)) {
                TitleIcon(QxIcons.Back, s.actionBack, SavedTags.Back, ::back)
                PlaceTitle(t.kept, compact, start = 8.dp) { if (!entries.isNullOrEmpty() && !asked) TitleIcon(QxIcons.Search, t.searchKept, SavedTags.Find) { asked = true } }
            }
            if (asked) SearchField(query, { query = it }, t.searchKept, Modifier.focusRequester(field).testTag(SavedTags.Field))
            if (failed) Failed(s.saved.failed, Modifier.weight(1f).testTag(SavedTags.Failed), s.unreadable.retry, QxIcons.Sync, again)
            else LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(top = 12.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(if (compact) 14.dp else 8.dp)) {
                when {
                    entries == null -> item { CubeSpot(CubeLook.Loading, 72.dp, Modifier.padding(20.dp)) }
                    shown.isEmpty() -> item { Note(if (query.isBlank()) s.saved.empty else s.groupRest.noMatch, SavedTags.Empty) }
                }
                items(shown, key = { "${it.chat?.raw}:${it.id.raw}" }, contentType = { "kept" }) { m ->
                    KeptRow(m, m.chat?.let(chatOf) ?: KeptChat(null), whoOf(m), compact, m.id == open, Modifier.widthIn(max = widest)) { onOpen(m) }
                }
            }
        }
    }
}

@Composable
private fun Note(text: String, tag: String) =
    Text(text, Modifier.padding(20.dp).testTag(tag), style = familyType(18, 631, 1.35f), color = MaterialTheme.colorScheme.onSurface)

@Composable
private fun KeptRow(m: Message, chat: KeptChat, who: String, compact: Boolean, here: Boolean, width: Modifier, open: () -> Unit) {
    val s = LocalStrings.current
    val dark = MaterialTheme.isDark
    val where = chat.contact?.displayName ?: who
    val sheet = chat.sheet ?: remember(where, dark) { chatSheet(where, null, null, dark) }
    val group = chat.contact?.group != null
    val text = m.text ?: placeholder(s, m)
    val path = remember { Path() }
    val place = if (compact) width.heldByEdge(sheet.colour, Round, atEnd = false).clip(RoundedCornerShape(topEnd = Round, bottomEnd = Round))
    else Modifier.fillMaxWidth().then(
        if (here) Modifier.drawBehind {
            path.rewind()
            path.runsIntoPage(8.dp.toPx(), 0f, size.width, size.height, Round.toPx(), Hollow.toPx())
            drawPath(path, sheet.colour)
        } else Modifier,
    ).padding(start = 8.dp, end = if (here) 0.dp else 12.dp).clip(RoundedCornerShape(topStart = Round, bottomStart = Round, topEnd = if (here) 0.dp else Round, bottomEnd = if (here) 0.dp else Round)).background(sheet.colour)
    Column(
        place.rowClick(here, sheet.ink, s.saved.open(where), open).semantics(mergeDescendants = true) {}.testTag(SavedTags.Hit).heightIn(min = 72.dp)
            .padding(start = 16.dp, end = if (here) 28.dp else 18.dp, top = 11.dp, bottom = 12.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Face(where, chat.picture, 28.dp, group = group, ground = sheet.colour)
            Text(where, Modifier.weight(1f, fill = !compact), style = familyType(15, 700, 1.2f), color = sheet.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(rowTime(s, m.sentAtMs, localDay(kotlin.time.Clock.System.now().toEpochMilliseconds())), Modifier.padding(start = 8.dp), style = familyType(13, 550).tabular(), color = sheet.ink, maxLines = 1)
        }
        Text(if (group && who.isNotEmpty()) "$who\u00a0: $text".let { if (s === com.getqxchat.ui.i18n.French) it else it.replace("\u00a0:", ":") } else text, style = familyType(17, 550, 1.3f), color = sheet.ink, maxLines = 3, overflow = TextOverflow.Ellipsis)
    }
}
