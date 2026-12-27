@file:OptIn(ExperimentalComposeUiApi::class)

package com.getqxchat.ui.screens

import kotlin.io.encoding.ExperimentalEncodingApi
import kotlin.io.encoding.Base64
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.backhandler.BackHandler
import com.getqxchat.ui.theme.surfaceSheet
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.getqxchat.ui.i18n.LocalStrings
import com.getqxchat.ui.i18n.verifying
import com.getqxchat.ui.state.SafetySheet
import com.getqxchat.ui.theme.Picture
import com.getqxchat.ui.theme.QxIcons
import com.getqxchat.ui.theme.Sheet
import com.getqxchat.ui.theme.chatSheet
import com.getqxchat.ui.theme.isDark
import com.getqxchat.ui.theme.sheetOf
import com.getqxchat.ui.theme.tabular

object VerifyTags {
    const val OnThePhone = "verify-phone"
    const val Together = "verify-together"
    const val Different = "verify-different"
    const val Matched = "verify-matched"
    const val Close = "verify-close"
    const val Block = "verify-block"
    const val Mine = "verify-words-mine"
    const val Theirs = "verify-words-theirs"
}

/**
 * Whether this device reads words 1 to 4 aloud: of the two keys in the code of the comparison (the core's hashes of
 * the keys the words are of, ours first), ours is the smaller, byte by byte. Both devices find it without a message.
 * Null for a code that is not one: nothing is split then. The web client has the same rule and test values.
 */
@OptIn(ExperimentalEncodingApi::class)
internal fun readsFirstHalf(code: String?): Boolean? {
    if (code == null || !code.startsWith("QXSN:")) return null
    val b = runCatching { Base64.UrlSafe.withPadding(Base64.PaddingOption.ABSENT_OPTIONAL).decode(code.substring(5)) }.getOrNull() ?: return null
    if (b.size != 65 || b[0] != 1.toByte()) return null
    for (i in 1..32) {
        val d = (b[i].toInt() and 255) - (b[i + 32].toInt() and 255)
        if (d != 0) return d < 0
    }
    return null
}

/** The eight words in two halves: the one this device reads on [strong], the friend's below on the quiet block. */
@Composable
private fun HalfWords(words: List<String>, first: Boolean, name: String, strong: Sheet, quiet: Sheet) = Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
    val t = LocalStrings.current.verifying
    val (head, tail) = words.take(4) to words.drop(4)
    @Composable
    fun half(title: String, four: List<String>, colour: androidx.compose.ui.graphics.Color, ink: androidx.compose.ui.graphics.Color, shape: RoundedCornerShape, tag: String) =
        Column(Modifier.fillMaxWidth().clip(shape).background(colour).testTag(tag).semantics(mergeDescendants = true) {}.padding(horizontal = 22.dp, vertical = 14.dp)) {
            Text(title, Modifier.padding(bottom = 4.dp), style = familyType(13, 631), color = ink)
            for (word in four) Text(word, style = familyType(24, 700, 1.35f), color = ink)
        }
    half(t.youRead, if (first) head else tail, strong.colour, strong.ink, RoundedCornerShape(topStart = Round, topEnd = Round, bottomStart = Hollow, bottomEnd = Hollow), VerifyTags.Mine)
    half(t.reads(name), if (first) tail else head, quiet.hollow, quiet.ink, RoundedCornerShape(topStart = Hollow, topEnd = Hollow, bottomStart = Round, bottomEnd = Round), VerifyTags.Theirs)
}

internal const val VERIFIED_GREEN = 0x0f5a40
private const val BLUE = 0x0b497c

/** The core held something back: the key of the contact [name] changed since it was verified. */
@Composable
fun KeyQuestionSheet(name: String, answer: (Boolean) -> Unit, checkFailed: Boolean = false, verify: () -> Unit) {
    val s = LocalStrings.current.ui
    val t = LocalStrings.current.verifying
    val red = alarmSheet(MaterialTheme.isDark)
    QxSheet({ answer(false) }, colour = red.colour) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Said(if (checkFailed) s.checkFailedTitle(name) else s.keyQuestionTitle(name), if (checkFailed) t.differBody else t.mayBeNew(name), red)
            SheetButton(s.keyVerifyAgain, red, modifier = Modifier.testTag(Tags.KeyVerify), onClick = verify)
            SheetButton(t.sendAnyway, red, full = false, modifier = Modifier.testTag(Tags.KeyContinue)) { answer(true) }
        }
    }
}

/**
 * [scan] opens the platform's code scanner, which hands what it read to
 * `AppModel.verifyScanned`; the button is left out without a scanner.
 */
class SafetyActions(val match: () -> Unit, val close: () -> Unit, val scan: (() -> Unit)? = null, val compareAgain: () -> Unit = {}, val noMatch: () -> Unit = {}, val block: (() -> Unit)? = null)

/** Who is verified and who verifies, for the pictures of the page. */
class VerifyFaces(val sheet: Sheet? = null, val picture: Picture? = null, val me: String = "", val mine: Picture? = null)

/** The ground of the whole page: red once something is wrong. */
@Composable
internal fun verifySheet(state: SafetySheet, own: Sheet?): Sheet {
    val dark = MaterialTheme.isDark
    if (state.mismatch || state.changedAgain) return alarmSheet(dark)
    return own ?: remember(state.name, dark) { chatSheet(state.name, null, null, dark) }
}

@Composable
internal fun matchedSheet(): Sheet = MaterialTheme.isDark.let { dark -> remember(dark) { sheetOf(VERIFIED_GREEN, dark) } }

/** An answer that fills the page: the faces, what it means and what can be done, at its foot. */
@Composable
private fun Answer(title: String, body: String, sheet: Sheet, tag: String, modifier: Modifier, faces: @Composable (wide: Boolean) -> Unit, actions: @Composable ColumnScope.() -> Unit) =
    BoxWithConstraints(modifier.fillMaxSize().wholePage(sheet.colour).testTag(tag)) {
        val wide = maxWidth >= 600.dp
        val least = maxHeight
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).heightIn(min = least).padding(horizontal = if (wide) 28.dp else 12.dp, vertical = if (wide) 28.dp else 20.dp),
            verticalArrangement = Arrangement.Bottom,
        ) {
            Box(Modifier.padding(start = 8.dp, bottom = 28.dp).clearAndSetSemantics {}) { faces(wide) }
            Column(Modifier.padding(horizontal = 8.dp).semantics { liveRegion = LiveRegionMode.Assertive }, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(title, Modifier.semantics { heading() }, style = familyType(if (wide) 38 else 34, 700, 1.22f), color = sheet.ink)
                Text(body, style = familyType(16, 467, 1.4f), color = sheet.ink)
            }
            Column(Modifier.padding(top = 18.dp).widthIn(max = 500.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { actions() }
        }
    }

/** What was compared matched: said once, in green. */
@Composable
fun MatchedPage(name: String, faces: VerifyFaces, close: () -> Unit, modifier: Modifier = Modifier) {
    val s = LocalStrings.current
    val green = matchedSheet()
    BackHandler { close() }
    Answer(s.verifying.matchTitle, s.verifying.matchBody, green, VerifyTags.Matched, modifier, { wide ->
        val mine = if (wide) 240.dp else 172.dp
        Box(Modifier.size(mine * 1.7f, mine * 1.12f)) {
            Face(faces.me, faces.mine, mine, ground = green.colour)
            Face(name, faces.picture, mine * .76f, Modifier.offset(mine * .9f, mine * .06f).border(4.dp, green.colour, CircleShape).padding(4.dp), ground = green.colour)
            Box(Modifier.offset(mine * .72f, mine * .72f).size(mine * .4f).background(green.colour, CircleShape).padding(5.dp).background(green.ink, CircleShape), contentAlignment = Alignment.Center) {
                Icon(QxIcons.Check, null, Modifier.size(mine * .2f), tint = green.colour)
            }
        }
    }) { SheetButton(s.ui.backToChat, green, onClick = close) }
}

/**
 * Verification, in the chat's place: together, the QR code (the machine compares); on the phone, 8 words read
 * aloud on both sides, digits on request. Never "pick the matching one": the user confirms or denies. The two
 * ways stand beside each other, or on a phone as two sheets, one of them open.
 */
@Composable
fun SafetyContent(state: SafetySheet, actions: SafetyActions, faces: VerifyFaces = VerifyFaces(), modifier: Modifier = Modifier) {
    val s = LocalStrings.current
    val t = s.verifying
    val dark = MaterialTheme.isDark
    val sheet = verifySheet(state, faces.sheet)
    var numbers by rememberSaveable { mutableStateOf(false) }
    // After words that differ: said first, compared again on request.
    var again by rememberSaveable { mutableStateOf(false) }
    // The way read aloud comes first where this device cannot scan.
    var phone by rememberSaveable { mutableStateOf(actions.scan == null || state.qr == null) }
    BackHandler { actions.close() }
    if (state.changedAgain) {
        // The number compared is void. The new one waits for a press of its own: a second tap on "They match" must not land on it.
        Answer(s.ui.keyChangedAgainTitle, s.ui.keyChangedAgainBody(state.name), sheet, Tags.KeyChangedAgain, modifier, { Face(state.name, faces.picture, 128.dp, ground = sheet.colour) }) {
            SheetButton(s.ui.showNewNumber, sheet, modifier = Modifier.testTag(Tags.ShowNewNumber), onClick = actions.compareAgain)
            SheetButton(s.close, sheet, full = false, onClick = actions.close)
        }
        return
    }
    if (state.mismatch && !again) {
        Answer(t.differTitle, t.differBody, sheet, Tags.SafetyMismatch, modifier, { wide ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(if (wide) 24.dp else 22.dp)) {
                Face(faces.me, faces.mine, if (wide) 190.dp else 128.dp, ground = sheet.colour)
                Icon(QxIcons.Close, null, Modifier.size(if (wide) 72.dp else 48.dp), tint = sheet.ink)
                Face(state.name, faces.picture, if (wide) 146.dp else 98.dp, ground = sheet.colour)
            }
        }) {
            SheetButton(t.compareInPerson, sheet) { again = true }
            Joined(sheet, listOfNotNull(actions.block?.let { Half(s.groups.block, VerifyTags.Block, it) }, Half(s.close, VerifyTags.Close, actions.close)), Modifier.fillMaxWidth())
        }
        return
    }
    val words = state.words.takeIf { !numbers }
    // Who reads which half; words that are not eight, or no key to tell by, stay in one list.
    val first = remember(state.code) { readsFirstHalf(state.code) }.takeIf { state.words?.size == 8 }
    val blue = remember(dark) { sheetOf(BLUE, dark) }
    val scan = actions.scan
    val together: @Composable (Sheet, Modifier) -> Unit = { on, code ->
        Text(if (scan != null) t.togetherBoth(state.name) else t.togetherHow(state.name), Modifier.padding(horizontal = 8.dp), style = familyType(16, 467, 1.4f), color = on.ink)
        state.qr?.let { QrCode(it, on.colour, code.testTag(Tags.SafetyQr)) }
    }
    val scanIt: @Composable (Sheet, Boolean) -> Unit = { on, main -> if (scan != null) SheetButton(s.chat.scanTheirCode, on, QxIcons.QrScanner, full = main, modifier = Modifier.testTag(Tags.ScanCode), onClick = scan) }
    val aloud: @Composable (Sheet) -> Unit = { on ->
        Text(if (words == null) s.ui.compareNumbers else if (first != null) t.readHalves else t.readAloud, Modifier.padding(horizontal = 8.dp), style = familyType(16, 467, 1.4f), color = on.ink)
        if (words != null) Column(Modifier.testTag(Tags.SafetyWords)) { if (first != null) HalfWords(words, first, state.name, blue, on) else SafeWords(words, on) }
        else Text(safetyLines(state.digits), Modifier.fillMaxWidth().clip(RoundedCornerShape(Round)).background(on.hollow).padding(16.dp).testTag(Tags.SafetyDigits), style = familyType(20, 631, 1.5f).tabular(), color = on.ink, textAlign = TextAlign.Center)
    }
    val answers: @Composable (Sheet) -> Unit = { on ->
        SheetButton(if (words != null) t.same else s.theyMatch, on, modifier = Modifier.testTag(Tags.SafetyMatch), onClick = actions.match)
        SheetButton(if (words != null) t.different else s.ui.theyDontMatch, on, full = false, modifier = Modifier.testTag(VerifyTags.Different)) { again = false; actions.noMatch() }
        if (state.words != null) Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).clickable(role = Role.Button) { numbers = !numbers }.testTag(Tags.ShowNumbers).heightIn(min = 48.dp).padding(horizontal = 20.dp), contentAlignment = Alignment.Center) {
            Text(if (numbers) s.ui.showAsWords else s.ui.showAsNumbers, style = familyType(15, 550), color = on.ink, textAlign = TextAlign.Center)
        }
    }
    val signed: @Composable (Sheet) -> Unit = { on -> Text(s.chat.signedNote, Modifier.padding(8.dp), style = familyType(14, 467, 1.4f), color = on.ink) }
    BoxWithConstraints(modifier.fillMaxSize()) {
        val least = maxHeight
        if (maxWidth >= 600.dp) Column(Modifier.fillMaxSize().wholePage(sheet.colour).verticalScroll(rememberScrollState()).heightIn(min = least).padding(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(Modifier.padding(start = 16.dp, top = 8.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(s.ui.verifyName(state.name), Modifier.weight(1f).semantics { heading() }, style = familyType(29, 700, 1.2f), color = sheet.ink)
                BarIcon(QxIcons.Close, s.close, VerifyTags.Close, sheet, onClick = actions.close)
            }
            // What lies in a hollow is lighter than it, so that it still shows.
            val on = remember(sheet) { sheet.copy(hollow = lerp(sheet.hollow, sheet.colour, 0.8f)) }
            Row(Modifier.heightIn(min = maxOf(0.dp, least - 110.dp)).height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (state.qr != null) Way(t.together, sheet, Modifier.weight(1f), { together(on, Modifier.fillMaxWidth().aspectRatio(1f)) }) { scanIt(on, false) }
                Way(t.onThePhone, sheet, Modifier.weight(1f), { aloud(on); signed(on) }) { answers(on) }
            }
        } else Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).heightIn(min = least).height(IntrinsicSize.Max)) {
            Row(Modifier.padding(start = 8.dp, end = 16.dp, top = 8.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                TitleIcon(QxIcons.Back, s.actionBack, VerifyTags.Close, actions.close)
                Text(s.ui.verifyName(state.name), Modifier.weight(1f).padding(start = 8.dp).semantics { heading() }, style = familyType(24, 700, 1.2f), color = MaterialTheme.colorScheme.onSurface)
            }
            val shut = surfaceSheet(MaterialTheme.colorScheme.surfaceContainer, MaterialTheme.colorScheme.onSurface, dark)
            if (phone && state.qr != null) Shut(QxIcons.QrCode, t.together, t.aCode, shut, sheet, VerifyTags.Together) { phone = false }
            val open = Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(topStart = Round, topEnd = Round))
            Column(
                // What stands under it goes on around its corners.
                Modifier.fillMaxWidth().weight(1f).background(if (phone && state.qr != null) shut.colour else MaterialTheme.colorScheme.surface),
            ) {
                Column(open.background(sheet.colour).padding(horizontal = 12.dp, vertical = 18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(if (phone) t.onThePhone else t.together, Modifier.padding(horizontal = 8.dp).semantics { heading() }, style = familyType(24, 700, 1.2f), color = sheet.ink)
                    if (phone) { aloud(sheet); answers(sheet); signed(sheet) } else { together(sheet, Modifier.fillMaxWidth().aspectRatio(1f)); scanIt(sheet, true) }
                }
            }
            if (!phone) Shut(QxIcons.Call, t.onThePhone, if (state.words != null) t.eightWords else s.ui.compareNumbers, blue, sheet, VerifyTags.OnThePhone, top = true) { phone = true }
        }
    }
}

/** One of the two ways on a wide page: what is compared above, the answers at its foot. */
@Composable
private fun Way(title: String, sheet: Sheet, modifier: Modifier, content: @Composable ColumnScope.() -> Unit, foot: @Composable ColumnScope.() -> Unit) = Column(
    modifier.fillMaxHeight().clip(RoundedCornerShape(Hollow)).background(sheet.hollow).padding(start = 12.dp, end = 12.dp, top = 24.dp, bottom = 20.dp), verticalArrangement = Arrangement.SpaceBetween,
) {
    Column(Modifier.padding(horizontal = 8.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(title, Modifier.padding(horizontal = 8.dp).semantics { heading() }, style = familyType(20, 700, 1.2f), color = sheet.ink)
        content()
    }
    Column(Modifier.padding(top = 16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) { foot() }
}

/** The way that is not open: one sheet, one line; [beside] is the open one, seen around its corners. */
@Composable
private fun Shut(icon: ImageVector, title: String, note: String, sheet: Sheet, beside: Sheet, tag: String, top: Boolean = false, open: () -> Unit) = Box(Modifier.fillMaxWidth().background(if (top) beside.colour else MaterialTheme.colorScheme.surface)) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(topStart = Round, topEnd = Round)).background(sheet.colour).clickable(role = Role.Button, onClick = open).testTag(tag)
            .heightIn(min = 96.dp).padding(horizontal = 28.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(24.dp),
    ) {
        Icon(icon, null, Modifier.size(24.dp), tint = sheet.ink)
        Column(Modifier.weight(1f)) {
            Text(title, style = familyType(17, 700, 1.2f), color = sheet.ink)
            Text(note, style = familyType(14, 467, 1.3f), color = sheet.ink)
        }
        Icon(QxIcons.ExpandMore, null, Modifier.size(24.dp), tint = sheet.ink)
    }
}

/** A title and its text, at the head of a sheet. */
@Composable
private fun Said(title: String, body: String, sheet: Sheet) = Column(Modifier.padding(horizontal = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Text(title, Modifier.semantics { heading() }, style = familyType(26, 700, 1.2f), color = sheet.ink)
    Text(body, style = familyType(16, 467, 1.4f), color = sheet.ink)
}
