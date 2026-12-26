package com.getqxchat.ui.screens

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.getqxchat.ui.core.UnlockMethod
import com.getqxchat.ui.i18n.LocalStrings
import com.getqxchat.ui.state.Phase
import com.getqxchat.ui.state.Problem
import com.getqxchat.ui.state.Work
import com.getqxchat.ui.theme.MotionTokens
import com.getqxchat.ui.theme.QxIcons
import com.getqxchat.ui.theme.SpaceTokens
import com.getqxchat.ui.theme.WeightTokens
import kotlinx.coroutines.flow.drop

// The lock: the app's blue, the same for everybody, and the way in on a panel held by the foot.

/** The change of screen the lock takes part in: its panel goes down into the foot when QxChat opens. */
internal val LocalLockScope = compositionLocalOf<AnimatedVisibilityScope?> { null }

private val PhoneLock = PileSizes(8.dp, 28.sp, 0.737f, 0.dp, 28.dp, 60.dp, 15.sp, 20.sp, 20.sp, 60.dp, 17.sp, 640.dp, 0.dp, 20.dp, 56.dp, 16.sp, 18.sp, 15.5.sp)
private val WideLock = PileSizes(12.dp, 34.sp, 0.737f, 0.dp, 34.dp, 68.dp, 15.sp, 22.sp, 22.sp, 68.dp, 19.sp, 640.dp, 0.dp, 20.dp, 60.dp, 17.sp, 18.sp, 15.5.sp)

/** The picture side of the lock is never all covered. */
private val LeastWall = 72.dp

/** What the method on screen needs, what went wrong, and the other ways to unlock. Nothing here says whose QxChat it is. */
@Composable
fun LockedScreen(state: Phase.Locked, actions: VaultActions) = CubeHost {
    val s = LocalStrings.current
    val u = s.unlock
    val passphrase = remember { TextFieldState() }
    val busy = state.work != Work.Idle
    val byPin = state.method == UnlockMethod.Pin
    val finger = LocalPlatform.current.onlyFingerprint
    val wait = if (byPin) pinWait(state.pinOpensAtMs, actions.pinWaitMs) else 0
    // Red until something is typed; what is still true stays under the title.
    var typed by remember { mutableStateOf(false) }
    LaunchedEffect(state.problem, state.work) { typed = false }
    LaunchedEffect(Unit) { snapshotFlow { passphrase.text.length }.drop(1).collect { if (it > 0) typed = true } }
    val problem = state.problem.takeIf { wait <= 0 || it != Problem.WrongPin }
    val cancelled = problem == Problem.UnlockCancelled
    val said = problem?.let {
        val words = s.said(it)
        when {
            finger && cancelled && state.method == UnlockMethod.Biometric -> words.copy(title = u.biometricCancelled)
            // The method that is gone from the list is the one that was lost.
            finger && it == Problem.MethodLost && UnlockMethod.Pin in state.methods -> words.copy(title = u.biometricLost)
            else -> words
        }
    }
    val red = wait > 0 || problem != null && !cancelled && !typed
    val title = when {
        wait > 0 -> u.pinWaits
        said != null && (cancelled || !typed) -> said.title
        byPin -> u.enterPin
        else -> s.lockedTitle
    }
    val refusal = rememberRefusal(!busy, red)
    // The finger is asked for at once; dismissed, it waits for the button.
    LaunchedEffect(state.method) { if (state.method == UnlockMethod.Biometric && state.problem == null && !busy) actions.unlock(null) }

    BoxWithConstraints(Modifier.fillMaxSize().background(if (darkTheme()) SheetTone.Wall.dark else SheetTone.Wall.light)) {
        val wide = maxWidth >= 640.dp
        val keyboard = WindowInsets.ime.asPaddingValues().calculateBottomPadding()
        val foot = if (keyboard > 0.dp) SpaceTokens.Medium else maxOf(if (wide) 16.dp else 28.dp, WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + SpaceTokens.Small)
        val head = if (wide) 24.dp else 20.dp
        val sight = remember { Sight() }
        val scroll = rememberScrollState()
        sight.wrong = red
        KeepInSight(sight, scroll)
        // The keyboard takes from the wall first.
        val most = maxHeight - keyboard - (LeastWall - keyboard).coerceAtLeast(0.dp) - WindowInsets.systemBars.asPaddingValues().calculateTopPadding()
        CompositionLocalProvider(LocalPile provides if (wide) WideLock else PhoneLock, LocalSight provides sight) {
            OnSheet(if (red) SheetTone.Red else SheetTone.Lock) { sheet ->
                val shape = RoundedCornerShape(topStart = 20.dp, topEnd = if (wide) 0.dp else 20.dp)
                Column(
                    Modifier.align(if (wide) Alignment.BottomEnd else Alignment.BottomCenter).then(if (wide) Modifier.width(500.dp) else Modifier.fillMaxWidth())
                        .leaving().shaken(refusal).then(if (wide) Modifier.joints(sheet.ground) else Modifier)
                        .clip(shape).background(sheet.ground).padding(bottom = keyboard).heightIn(max = most).verticalScroll(scroll).seenBy(sight.sheet)
                        .then(if (reducedMotion()) Modifier else Modifier.animateContentSize(MaterialTheme.motionScheme.fastEffectsSpec()))
                        .padding(horizontal = if (wide) 16.dp else SpaceTokens.Medium).padding(top = head, bottom = foot),
                ) {
                    AroundKeys(most - head - foot) {
                        LockTitle(title, red, sheet, Modifier.padding(bottom = 16.dp))
                        // The last try says by itself what one more mistake does.
                        for (line in listOfNotNull(said?.sentence ?: said?.title.takeIf { wait > 0 }, state.triesLeft?.takeIf { problem != Problem.LastTry }?.let(u.triesLeft))) {
                            Text(line, Modifier.padding(horizontal = LocalPile.current.side).padding(bottom = 18.dp), color = sheet.ink, style = sheetStyle(18.sp, WeightTokens.Emphasized))
                        }
                        when {
                            wait > 0 -> NextTryPanel(wait, sheet)
                            byPin -> PinKeys(
                                s.actionUnlock, !busy, refusal, onType = { typed = true }, mark = { CubeSpot(CubeLook.Loading, 44.dp, Modifier.testTag(Tags.Working)) },
                                modifier = Modifier.layoutId(Keys).padding(bottom = 10.dp),
                            ) { actions.unlock(it) }
                            state.method == UnlockMethod.Biometric -> Fingerprint(if (cancelled) u.retryBiometric else if (finger) u.openFingerprint else u.openBiometric, !busy, sheet) {
                                refusal.sent = true
                                actions.unlock(null)
                            }
                            else -> {
                                val asked = state.method == UnlockMethod.Passphrase
                                val ready = !busy && (!asked || passphrase.text.isNotEmpty())
                                val send = {
                                    refusal.sent = true
                                    actions.unlock(if (asked) passphrase.takeSecret() else null)
                                }
                                Column(Modifier.padding(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(SpaceTokens.Small)) {
                                    if (asked) BigField(
                                        passphrase, s.fieldPassphrase, Tags.Passphrase, labelled = false, secret = true, enabled = !busy,
                                        problem = said?.title.takeIf { red }, enter = { if (ready) send() }, hint = u.yourPassphrase,
                                    )
                                    BigButton(if (busy) u.oneMoment else s.actionUnlock, send, Tags.Submit, enabled = ready, busy = busy)
                                }
                            }
                        }
                        OtherWays(state.methods - state.method, s.methodName, !busy, sheet, actions.useMethod)
                    }
                }
            }
        }
    }
}

/** QxChat opens: the panel goes back into the foot. */
@Composable
private fun Modifier.leaving(): Modifier {
    val scope = LocalLockScope.current ?: return this
    if (reducedMotion()) return this
    return with(scope) { this@leaving.animateEnterExit(EnterTransition.None, slideOutVertically(MotionTokens.StandardFastSpatial.spec()) { it }) }
}

/** On a computer the panel takes the corner of the window: the wall rounds where they meet. */
private fun Modifier.joints(ground: Color) = drawBehind {
    val r = 12.dp.toPx()
    fun corner(x: Float, y: Float) = drawPath(
        Path().apply {
            moveTo(x, y)
            lineTo(x - r, y)
            arcTo(Rect(x - 2 * r, y - 2 * r, x, y), 90f, -90f, false)
            close()
        },
        ground,
    )
    corner(0f, size.height)
    corner(size.width, 0f)
}

private const val Keys = "keys"

/** One under the other; the keypad takes what the others leave of [high], within its own bounds. */
@Composable
private fun AroundKeys(high: Dp, content: @Composable () -> Unit) {
    val least = leastPinPad() + 10.dp
    Layout(content, Modifier.fillMaxWidth()) { parts, room ->
        val line = Constraints(minWidth = room.maxWidth, maxWidth = room.maxWidth)
        val rest = parts.map { if (it.layoutId == Keys) null else it.measure(line) }
        val left = high.roundToPx() - rest.sumOf { it?.height ?: 0 }
        val all = parts.mapIndexed { i, part -> rest[i] ?: part.measure(line.copy(maxHeight = left.coerceAtLeast(least.roundToPx()))) }
        layout(room.maxWidth, all.sumOf { it.height }) {
            var y = 0
            for (part in all) {
                part.place(0, y)
                y += part.height
            }
        }
    }
}

@Composable
private fun LockTitle(title: String, red: Boolean, sheet: ToneSheet, modifier: Modifier) {
    val pile = LocalPile.current
    val mark = with(LocalDensity.current) { pile.title.toDp() }
    Row(modifier.seenBy(LocalSight.current?.title).padding(horizontal = pile.side), Arrangement.spacedBy(mark * 0.33f)) {
        if (red) Box(Modifier.padding(top = mark * 0.09f)) { AlarmMark(sheet.alarm, sheet.ground, mark) }
        FitTitle(
            title, sheetStyle(pile.title, line = 1.18f), Modifier.weight(1f),
            Modifier.semantics {
                heading()
                liveRegion = if (red) LiveRegionMode.Assertive else LiveRegionMode.Polite
            },
            color = if (red) sheet.alarm else sheet.ink,
        )
    }
}

@Composable
private fun NextTryPanel(wait: Long, sheet: ToneSheet) = Column(Modifier.padding(bottom = 16.dp)) {
    // Said once by a screen reader, not at every second.
    Text(
        LocalStrings.current.unlock.pinNextTry, Modifier.padding(horizontal = LocalPile.current.side).testTag(Tags.PinWait).semantics { liveRegion = LiveRegionMode.Polite },
        color = sheet.ink, style = sheetStyle(18.sp, WeightTokens.Emphasized),
    )
    // As large as the panel, whatever the text size: it has only that to say.
    val size = with(LocalDensity.current) { 124.dp.toSp() }
    FitTitle(clockText(wait), sheetStyle(size, line = 1.25f).copy(textAlign = TextAlign.Center, fontFeatureSettings = "tnum"), Modifier.fillMaxWidth(), Modifier.fillMaxWidth(), least = 0.2f, color = sheet.ink)
}

@Composable
private fun Fingerprint(text: String, enabled: Boolean, sheet: ToneSheet, open: () -> Unit) = Column(
    Modifier.padding(bottom = 20.dp).clip(RoundedCornerShape(20.dp)).clickable(enabled = enabled, role = Role.Button, onClick = open).testTag(Tags.Submit).padding(horizontal = SpaceTokens.Medium),
    Arrangement.spacedBy(10.dp), Alignment.CenterHorizontally,
) {
    val ink = if (enabled) sheet.ink else sheet.quiet
    Icon(QxIcons.Fingerprint, contentDescription = null, tint = ink, modifier = Modifier.size(140.dp))
    Text(text, color = ink, textAlign = TextAlign.Center, style = sheetStyle(18.sp, line = 1.25f))
}

/** The other ways, joined: side by side when every name fits, else one under the other. */
@Composable
private fun OtherWays(methods: List<UnlockMethod>, name: (UnlockMethod) -> String, enabled: Boolean, sheet: ToneSheet, use: (UnlockMethod) -> Unit) {
    if (methods.isEmpty()) return
    val measurer = rememberTextMeasurer()
    val style = sheetStyle(16.sp, WeightTokens.Emphasized)
    val gap = 2.dp
    BoxWithConstraints {
        // The icon, its space, and the two ends.
        val needs = with(LocalDensity.current) { methods.map { measurer.measure(name(it), style, softWrap = false).size.width.toDp() + 34.dp + 20.dp } }
        val room = maxWidth - gap * (methods.size - 1)
        val row = needs.fold(0.dp) { a, b -> a + b } <= room
        val even = needs.all { it <= room / methods.size }
        val part = @Composable { i: Int, modifier: Modifier ->
            val first = i == 0
            val last = i == methods.lastIndex
            fun corner(outer: Boolean) = if (outer) 20.dp else SpaceTokens.Medium
            Row(
                modifier.heightIn(min = LocalPile.current.row)
                    .clip(RoundedCornerShape(corner(first), corner(if (row) last else first), corner(last), corner(if (row) first else last)))
                    .background(sheet.strong).clickable(enabled = enabled, role = Role.Button) { use(methods[i]) }.testTag(Tags.useMethod(methods[i])).padding(horizontal = SpaceTokens.Small, vertical = 11.dp),
                Arrangement.spacedBy(SpaceTokens.Medium, Alignment.CenterHorizontally), Alignment.CenterVertically,
            ) {
                Icon(methods[i].icon(), contentDescription = null, tint = sheet.ink, modifier = Modifier.size(22.dp))
                Text(name(methods[i]), color = sheet.ink, style = style)
            }
        }
        if (row) {
            // Even halves; a long name takes its share where even ones would cut it.
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(gap)) { for (i in methods.indices) part(i, Modifier.weight(if (even) 1f else needs[i].value)) }
        } else {
            Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(gap)) { for (i in methods.indices) part(i, Modifier.fillMaxWidth()) }
        }
    }
}
