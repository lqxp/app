package com.getqxchat.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.backhandler.BackHandler
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.getqxchat.ui.core.Secret
import com.getqxchat.ui.i18n.LocalStrings
import com.getqxchat.ui.state.Phase
import com.getqxchat.ui.state.Problem
import com.getqxchat.ui.state.RecoveryStep
import com.getqxchat.ui.state.Work
import com.getqxchat.ui.theme.QxIcons
import com.getqxchat.ui.theme.WeightTokens
import kotlinx.coroutines.launch

class RecoveryActions(
    /** The words were written down: three of them are asked. */
    val written: () -> Unit,
    val back: () -> Unit,
    /** The receiver closes the answers. */
    val confirm: (List<Secret>) -> Unit,
    /** The file with the words was written to its end. */
    val saved: () -> Unit = {},
    /** Goes on after [saved]: nothing is asked, the file has the words. */
    val confirmSaved: () -> Unit = {},
)

private const val WORDS_FILE = "qxchat-24-words.txt"

/** One word a line, with its number. */
internal fun wordsFile(words: List<String>): ByteArray =
    words.withIndex().joinToString("\n", prefix = "QxChat\n\n", postfix = "\n") { (i, word) -> "${i + 1}. $word" }.encodeToByteArray()

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun RecoveryScreen(state: Phase.RecoverySetup, actions: RecoveryActions) = CubeHost {
    val busy = state.work != Work.Idle
    BackHandler(enabled = state.step == RecoveryStep.Confirm && !busy) { actions.back() }
    val working = lasting(busy)
    PilePages(if (working) null else state.step, { it?.ordinal ?: -1 }) { page ->
        when (page) {
            null -> Working(state.work)
            RecoveryStep.Write -> Words(state, actions, busy)
            RecoveryStep.Confirm -> TypeBack(state, actions, busy)
        }
    }
}

@Composable
private fun Words(state: Phase.RecoverySetup, actions: RecoveryActions, busy: Boolean) {
    val s = LocalStrings.current
    val a = s.arrival
    val saveFile = LocalPlatform.current.saveFile
    val scope = rememberCoroutineScope()
    var saving by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    val idle = !busy && !saving
    val save: () -> Unit = {
        scope.launch {
            saving = true
            failed = false
            val bytes = wordsFile(state.words.words())
            try {
                // Null: the user closed the picker. Only a file really written counts.
                when (saveFile?.invoke(WORDS_FILE, bytes)) {
                    true -> actions.saved()
                    false -> failed = true
                    null -> Unit
                }
            } finally {
                bytes.fill(0)
                saving = false
            }
        }
    }
    val note = Way(a.written, Tags.WordsNoted, enabled = idle, go = actions.written)
    val done = Way(a.downloaded, Tags.SaveWords, SheetTone.Olive, QxIcons.Check, enabled = idle, go = save).takeIf { state.saved && saveFile != null }
    // Where no file can be saved, writing them down is the only way on.
    val byHand = !state.saved && saveFile == null
    // The logo does not fly to this page: nothing passes over the words.
    CompositionLocalProvider(LocalUncrossed provides true) {
        PilePage(
            SheetTone.Gold, a.wordsTitle, if (failed) a.downloadFailed else state.problem?.let(s.problem), kind = PileKind.Plain,
            others = listOfNotNull(done, note.takeIf { !byHand }),
        ) {
            if (state.again) SheetNote(a.oldFile)
            WordGrid(state.words.words())
            Text(a.wordsBody, Modifier.padding(horizontal = LocalPile.current.side).padding(top = 14.dp), style = sheetStyle(LocalPile.current.note, WeightTokens.Emphasized))
            PageFoot(near = true) {
                when {
                    state.saved -> BigButton(a.next, actions.confirmSaved, Tags.Submit, enabled = idle)
                    byHand -> BigButton(a.written, actions.written, Tags.WordsNoted, enabled = idle)
                    else -> BigButton(a.download, save, Tags.SaveWords, enabled = idle)
                }
            }
        }
    }
}

@Composable
private fun TypeBack(state: Phase.RecoverySetup, actions: RecoveryActions, busy: Boolean) {
    val s = LocalStrings.current
    val answers = remember(state.confirm) { List(state.confirm.size) { TextFieldState() } }
    val ready = !busy && answers.all { it.text.isNotBlank() }
    val submit = { actions.confirm(answers.map { it.takeSecret(words = true) }) }
    // The answers are gone with the press: what was refused stays until something new is typed.
    val said = state.problem?.takeIf { answers.all { a -> a.text.isEmpty() } }?.let { if (it == Problem.WrongWords) s.arrival.wrongWord else s.problem(it) }
    PilePage(SheetTone.Slate, s.arrival.threeWords, said, actions.back, SheetTone.Gold, enabled = !busy, kind = PileKind.Short) {
        SheetFields {
            for (i in answers.indices) {
                BigField(
                    answers[i], s.wordNumber(state.confirm[i] + 1), "${Tags.ConfirmWord}-$i", enabled = !busy, keyboard = KeyboardType.Password,
                    last = i == answers.lastIndex, enter = { if (ready) submit() },
                )
            }
        }
        PageFoot { BigButton(s.arrival.next, submit, Tags.Submit, enabled = ready) }
    }
}

/**
 * The words in columns read from top to bottom: three of eight on a phone, four of six on a computer, fewer where words
 * would be cut. Every other row is darker, from edge to edge.
 */
@Composable
internal fun WordGrid(words: List<String>) = BoxWithConstraints(Modifier.fillMaxWidth()) {
    val wide = LocalPile.current.shares
    val sheet = currentSheet()
    val density = LocalDensity.current
    val text = density.fontScale
    // The narrowest cell the longest word of the list fits in, at text size 1.
    val narrowest = (if (wide) 140.dp else 100.dp) * text
    val side = if (wide) 44.dp else 0.dp
    val across = maxWidth - side * 2
    val columns = ((if (wide) 4 else 3) downTo 2).firstOrNull { across / it >= narrowest } ?: 1
    val rows = (words.size + columns - 1) / columns
    val size = if (wide) (maxWidth * 0.0375f - 3.5.dp).coerceIn(20.dp * text, 31.dp * text) else (across * 0.059f - 3.9.dp).coerceIn(15.dp * text, 19.dp * text)
    val word = sheetStyle(with(density) { size.toSp() }, line = 1.15f)
    val number = sheetStyle(with(density) { maxOf(12.dp, size * 0.65f).toSp() }, WeightTokens.Emphasized, line = 1.15f).copy(textAlign = TextAlign.End, fontFeatureSettings = "tnum")
    val stripe = mix(sheet.strong, 0.6f, sheet.ground)
    Row(
        Modifier.fillMaxWidth().drawBehind {
            val high = this.size.height / rows
            for (row in 0 until rows step 2) drawRect(stripe, Offset(0f, high * row), Size(this.size.width, high))
        }.padding(horizontal = side),
    ) {
        words.chunked(rows).forEachIndexed { col, chunk ->
            Column(Modifier.weight(1f).semantics { isTraversalGroup = true }) {
                chunk.forEachIndexed { row, one ->
                    val n = col * rows + row
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = if (wide) 59.dp else 50.dp).padding(start = if (wide) 0.dp else 9.dp)
                            .testTag("${Tags.RecoveryWord}-$n").clearAndSetSemantics { this.text = AnnotatedString("${n + 1}. $one") },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(size * 0.42f),
                    ) {
                        Text("${n + 1}", Modifier.widthIn(min = maxOf(12.dp, size * 0.65f) * 1.2f), color = sheet.quiet, style = number)
                        Text(one, color = sheet.ink, style = word, maxLines = 1, softWrap = false)
                    }
                }
            }
        }
    }
}
