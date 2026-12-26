package com.getqxchat.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.backhandler.BackHandler
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.getqxchat.ui.i18n.LocalStrings
import com.getqxchat.ui.state.Problem
import com.getqxchat.ui.theme.QxIcons
import com.getqxchat.ui.theme.SpaceTokens
import com.getqxchat.ui.theme.WeightTokens
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * The public names, once the server has them.
 * Not in the arrival yet: `App` shows [AtNameScreen] when a core offers this.
 */
interface AtNames {
    /** True when nobody has [name]; null when it could not be asked. */
    suspend fun check(name: String): Boolean?
    /** True once [name] is ours; false when somebody took it first; null when it could not be asked. */
    suspend fun claim(name: String): Boolean?
}

/** At least two letters, digits, `_` or `.`; a sign only between two letters or digits. */
internal val AtNameRule = Regex("[A-Za-z0-9]+(?:[_.][A-Za-z0-9]+)*")

internal fun atNameFits(name: String): Boolean = name.length >= 2 && AtNameRule.matches(name)

/** Asked this long after the last letter. */
private const val AT_CHECK_MS = 300L

/** The public @name, asked after the words; it can wait. */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun AtNameScreen(names: AtNames, done: (String?) -> Unit) = CubeHost {
    val a = LocalStrings.current.arrival
    val scope = rememberCoroutineScope()
    val field = rememberTextFieldState()
    val name = field.text.toString()
    // What the server said, of the name it said it about.
    var answer by remember { mutableStateOf<Pair<String, Boolean>?>(null) }
    var busy by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    val fits = atNameFits(name)
    LaunchedEffect(name) {
        failed = false
        if (!fits || answer?.first == name) return@LaunchedEffect
        delay(AT_CHECK_MS)
        val free = names.check(name)
        if (free == null) failed = true else answer = name to free
    }
    val free = answer?.takeIf { it.first == name }?.second
    val claim: () -> Unit = {
        scope.launch {
            busy = true
            val ours = names.claim(name)
            busy = false
            when (ours) {
                true -> done(name)
                false -> answer = name to false
                null -> failed = true
            }
        }
    }
    val ready = fits && free == true && !busy
    BackHandler(enabled = !busy) { done(null) }
    val taken = fits && free == false
    val broken = LocalStrings.current.problem(Problem.Network).takeIf { failed }
    PilePage(
        SheetTone.Green, a.atTitle, kind = PileKind.Plain, red = taken || failed, others = listOf(Way(a.later, Tags.Later, enabled = !busy) { done(null) }),
    ) {
        SheetFields {
            // As large as the page allows: the name is all there is to say.
            val pile = LocalPile.current
            BigField(
                field, a.atTitle, Tags.AtName, labelled = false, prefix = "@", enabled = !busy, keyboard = KeyboardType.Ascii,
                typed = if (pile.shares) 159.sp else 82.sp / LocalDensity.current.fontScale * minOf(LocalDensity.current.fontScale, 1.25f), high = 190.dp,
                problem = broken ?: a.taken.takeIf { taken }, enter = { if (ready) claim() },
                verdict = { Verdict(broken ?: if (taken) a.taken else if (fits && free == true) a.atFree else a.atRule, taken || failed, said = failed || fits && free != null) },
            )
        }
        PageFoot { BigButton(a.next, claim, Tags.Submit, enabled = ready) }
    }
}

/** The rule of the name, or what the server said of it, read out when it changes. */
@Composable
private fun Verdict(text: String, wrong: Boolean, said: Boolean) {
    val sheet = currentSheet()
    val size = LocalPile.current.help * if (said) 1.36f else 1f
    Row(
        Modifier.fillMaxWidth().heightIn(min = 44.dp).padding(bottom = 10.dp).testTag(Tags.PageStatus).semantics { liveRegion = if (wrong) LiveRegionMode.Assertive else LiveRegionMode.Polite },
        Arrangement.spacedBy(SpaceTokens.Small), Alignment.CenterVertically,
    ) {
        val ink = if (wrong) sheet.alarm else if (said) sheet.ink else sheet.quiet
        if (said) Icon(if (wrong) QxIcons.Error else QxIcons.Check, contentDescription = null, tint = ink, modifier = Modifier.size(with(LocalDensity.current) { (size * 1.3f).toDp() }))
        Text(text, color = ink, style = sheetStyle(size, if (said) WeightTokens.Bold else WeightTokens.Emphasized))
    }
}
