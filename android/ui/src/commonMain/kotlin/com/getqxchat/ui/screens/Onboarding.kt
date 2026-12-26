package com.getqxchat.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.backhandler.BackHandler
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.center
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.getqxchat.ui.core.Secret
import com.getqxchat.ui.core.invitationIn
import com.getqxchat.ui.i18n.LocalStrings
import com.getqxchat.ui.state.OnboardingMode
import com.getqxchat.ui.state.Phase
import com.getqxchat.ui.state.Problem
import com.getqxchat.ui.state.Work
import com.getqxchat.ui.theme.QxIcons
import com.getqxchat.ui.theme.SpaceTokens
import com.getqxchat.ui.theme.decodeWallpaper
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch

/** The secrets passed belong to the receiver, which closes them. */
class OnboardingActions(
    val selectMode: (OnboardingMode) -> Unit,
    val register: (login: String, password: Secret, displayName: String) -> Unit,
    val signIn: (login: String, password: Secret) -> Unit,
    val recover: (login: String, words: Secret, newPassword: Secret) -> Unit,
    /** This device's Tor switch, shown on first run with what the server sees while it is off. */
    val useTor: Boolean = true,
    val setTor: (Boolean) -> Unit = {},
    /** The older accounts set aside; null where none is offered. */
    val aside: AsideActions? = null,
    /** Keeps the picked picture for the account being made and returns it as it will be sent, null when it cannot be; null: no photo page. */
    val choosePhoto: (suspend (ByteArray) -> ByteArray?)? = null,
    /** An invitation is in place for the account to be made. */
    val invited: Boolean = false,
    /** Takes the invitation out of a pasted link; false when there is no whole one in it. */
    val invite: (CharSequence) -> Boolean = { false },
)

/**
 * Takes the secret out of a text field: copied character by character,
 * then the field is cleared. Secret fields use a plain `remember`, never
 * `rememberSaveable`, which would write them into the saved instance
 * state.
 */
internal fun TextFieldState.takeSecret(words: Boolean = false): Secret {
    val secret = if (words) Secret.words(text) else Secret.of(text)
    clearText()
    return secret
}

/** In their order: the sheet of a later one rises over an earlier one. */
private enum class ArrivalStep { Welcome, Invitation, Who, Password, Photo, SignIn, Recover, NewPassword, Unfinished }

/** The fewest characters of a new password, as on the web. */
internal const val MIN_PASSWORD = 10
private val LoginLength = 2..64
private const val RECOVERY_WORDS = 24

/** Work shorter than this shows no cube. */
internal const val CUBE_AFTER_MS = 300L

/** What the login may be, as the core checks it; whether it is taken is known only once the account is made. */
internal fun loginFits(login: CharSequence): Boolean =
    login.trim().let { t -> t.length in LoginLength && t.none { it.isWhitespace() || it.isISOControl() } }

internal fun countWords(text: CharSequence): Int {
    var words = 0
    var inside = false
    for (c in text) {
        if (!c.isWhitespace() && !inside) words++
        inside = !c.isWhitespace()
    }
    return words
}

/** True once [busy] has lasted long enough to be worth showing. */
@Composable
internal fun lasting(busy: Boolean): Boolean {
    var late by remember { mutableStateOf(busy) }
    LaunchedEffect(busy) {
        if (busy) delay(CUBE_AFTER_MS)
        late = busy
    }
    return busy && late
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun OnboardingScreen(state: Phase.Onboarding, actions: OnboardingActions) = CubeHost {
    val s = LocalStrings.current.arrival
    val busy = state.work != Work.Idle
    val pick = LocalPlatform.current.pickImage
    val withPhoto = actions.choosePhoto != null && pick != null
    var step by rememberSaveable {
        mutableStateOf(
            when {
                state.unfinished != null -> ArrivalStep.Unfinished
                state.mode == OnboardingMode.Create -> if (actions.invited) ArrivalStep.Who else ArrivalStep.Invitation
                state.mode == OnboardingMode.Recover -> ArrivalStep.Recover
                else -> if (state.chosen) ArrivalStep.SignIn else ArrivalStep.Welcome
            },
        )
    }
    val login = rememberTextFieldState()
    val name = rememberTextFieldState()
    val password = remember { TextFieldState() }
    val again = remember { TextFieldState() }
    val words = remember { TextFieldState() }
    val link = remember { TextFieldState() }
    DisposableEffect(Unit) {
        onDispose { listOf(password, again, words, link).forEach { it.clearText() } }
    }
    // What was refused is said until something else is typed.
    var edited by remember { mutableStateOf(false) }
    LaunchedEffect(state.problem) {
        edited = false
        when (state.problem) {
            Problem.LoginTaken -> step = ArrivalStep.Who
            Problem.WrongWords -> step = ArrivalStep.Recover
            Problem.InvitationNeeded, Problem.InvitationRefused -> step = ArrivalStep.Invitation
            else -> Unit
        }
    }
    LaunchedEffect(Unit) {
        // A field emptied by its own button says nothing new.
        snapshotFlow { listOf(login.text, password.text, words.text, link.text) }.drop(1).collect { if (it.any(CharSequence::isNotEmpty)) edited = true }
    }
    val problem = state.problem.takeIf { !edited }

    fun go(to: ArrivalStep, mode: OnboardingMode? = null) {
        // Another way in starts over: no password waits on a page nobody sees.
        if (mode != null) {
            listOf(password, again, words).forEach { it.clearText() }
            actions.selectMode(mode)
        }
        step = to
    }
    // A link opened on one of the first pages leads to the sign-up; further on, what is being typed is left alone.
    LaunchedEffect(actions.invited) {
        if (actions.invited) when (step) {
            ArrivalStep.Welcome, ArrivalStep.SignIn -> go(ArrivalStep.Who, OnboardingMode.Create)
            ArrivalStep.Invitation -> go(ArrivalStep.Who)
            else -> Unit
        }
    }
    val back: (() -> Unit)? = when (step) {
        ArrivalStep.Welcome -> null
        // Also the way out for someone who lost that password: another account, or a new one.
        ArrivalStep.Unfinished, ArrivalStep.SignIn, ArrivalStep.Invitation, ArrivalStep.Who -> ({ go(ArrivalStep.Welcome, OnboardingMode.SignIn) })
        ArrivalStep.Password -> ({ go(ArrivalStep.Who) })
        ArrivalStep.Photo -> ({ go(ArrivalStep.Password) })
        ArrivalStep.Recover -> ({ go(ArrivalStep.SignIn, OnboardingMode.SignIn) })
        ArrivalStep.NewPassword -> ({ go(ArrivalStep.Recover) })
    }
    BackHandler(enabled = back != null && !busy) { back?.invoke() }

    // The fields are kept while the account is made: a login already taken is changed alone.
    fun register() = actions.register(login.text.toString(), Secret.of(password.text), name.text.toString())

    val working = lasting(busy)
    val who = Spine(name.text.trim().toString(), login.text.trim().toString())
    var network by remember { mutableStateOf(false) }
    // Tor may be what does not get through: the page that says so leads to its switch.
    val byTor = Way(s.network, Tags.NetworkRow, SheetTone.Olive, enabled = !busy) { network = true }.takeIf { problem == Problem.Network && actions.useTor }
    CompositionLocalProvider(LocalByTor provides byTor) { PilePages(if (working) null else step, { it?.ordinal ?: -1 }) { page ->
        when (page) {
            null -> Working(state.work)
            ArrivalStep.Welcome -> Welcome(actions, busy, { go(if (actions.invited) ArrivalStep.Who else ArrivalStep.Invitation, OnboardingMode.Create) }, { go(ArrivalStep.SignIn, OnboardingMode.SignIn) })
            ArrivalStep.SignIn -> SignIn(login, password, problem, busy, back, { actions.signIn(login.text.toString(), password.takeSecret()) }, { go(ArrivalStep.Recover, OnboardingMode.Recover) })
            ArrivalStep.Invitation -> Invitation(
                link, problem, busy, back,
                // Refused at the very end: all is typed already, so it is sent again.
                next = {
                    val typed = loginFits(login.text) && name.text.isNotBlank() && password.text.length >= MIN_PASSWORD && password.text.contentEquals(again.text)
                    if (actions.invite(link.text)) {
                        link.clearText()
                        if (typed) register() else go(ArrivalStep.Who)
                    }
                },
                none = { go(ArrivalStep.Who) }.takeIf { state.problem != Problem.InvitationNeeded && state.problem != Problem.InvitationRefused },
            )
            ArrivalStep.Who -> Who(login, name, problem, busy, back, actions.invited, { go(ArrivalStep.SignIn, OnboardingMode.SignIn) }) { go(ArrivalStep.Password) }
            ArrivalStep.Password -> NewPassword(
                s.passwordTitle, if (withPhoto) s.next else s.createAccount, password, again, problem, busy, back, listOf(who),
            ) { if (withPhoto) go(ArrivalStep.Photo) else register() }
            ArrivalStep.Photo -> Photo(name.text.toString(), listOf(who, Spine(dots = password.text.length)), actions.choosePhoto, pick, problem, busy, back, ::register)
            ArrivalStep.Recover -> Recover(login, words, problem, busy, back) { go(ArrivalStep.NewPassword) }
            ArrivalStep.NewPassword -> NewPassword(s.newPasswordTitle, s.recover, password, again, problem, busy, back) {
                actions.recover(login.text.toString(), Secret.words(words.text), Secret.of(password.text))
            }
            ArrivalStep.Unfinished -> Unfinished(password, problem, busy, back) { actions.signIn(state.unfinished.orEmpty(), password.takeSecret()) }
        }
    } }
    if (network) QxSheet({ network = false }) { NetworkChoice(actions) }
}

/** The way to the Tor switch, while the server does not answer through Tor. */
private val LocalByTor = compositionLocalOf<Way?> { null }

/** The cube alone while the account is made or opened; how far the proof of work is, is read out. */
@Composable
internal fun Working(work: Work) {
    val s = LocalStrings.current
    val proof = work as? Work.ProvingWork
    LoadingCube(
        Modifier.testTag(if (proof != null) Tags.PowProgress else Tags.Working).semantics {
            contentDescription = if (proof != null) s.provingWork((proof.fraction * 100).toInt()) else s.working
            progressBarRangeInfo = if (proof != null) ProgressBarRangeInfo(proof.fraction, 0f..1f) else ProgressBarRangeInfo.Indeterminate
        },
    )
}

/** What takes the place of the title. */
@Composable
private fun titleOf(problem: Problem?): String? = LocalStrings.current.run {
    when (problem) {
        null -> null
        Problem.WrongCredentials -> arrival.refused
        Problem.LoginTaken -> arrival.taken
        Problem.WrongWords -> arrival.wrongWord
        Problem.Network -> if (LocalByTor.current != null) arrival.networkByTor else problem(problem)
        else -> problem(problem)
    }
}

@Composable
internal fun Welcome(actions: OnboardingActions, busy: Boolean, create: () -> Unit, signIn: () -> Unit) {
    val s = LocalStrings.current
    var network by remember { mutableStateOf(false) }
    val aside = actions.aside?.takeIf { it.vaults.vaults.isNotEmpty() }
    val ways = listOf(
        Way(s.arrival.create, Tags.CreateAccount, SheetTone.Ink, enabled = !busy, go = create),
        Way(s.arrival.haveAccount, Tags.HaveAccount, enabled = !busy, go = signIn),
        Way(s.arrival.network, Tags.NetworkRow, SheetTone.Olive) { network = true },
    )
    PileFrame(PileKind.Plain) { room ->
        OnSheet(SheetTone.Blue) { sheet ->
            val mark = @Composable { modifier: Modifier, size: Dp, title: Dp, gap: Dp ->
                Column(modifier, Arrangement.Center, Alignment.CenterHorizontally) {
                    CubeSpot(CubeLook.Logo, size)
                    val text = with(LocalDensity.current) { title.toSp() }
                    Text(s.appName, Modifier.padding(top = gap).semantics { heading() }, color = sheet.ink, style = sheetStyle(text, line = 1.15f), maxLines = 1, softWrap = false)
                }
            }
            val old: (@Composable ColumnScope.() -> Unit)? = if (aside == null) null else ({ SetAsideCard(aside, enabled = !busy) })
            if (room.wide) {
                Row(Modifier.fillMaxWidth().background(sheet.ground).heightIn(min = room.high)) {
                    mark(Modifier.weight(580f).heightIn(min = room.high), if (old == null) 340.dp else 260.dp, 104.dp, 44.dp)
                    old?.let { WaitingSheet(Modifier.width(300.dp).height(room.high), true, room.foot, sheet.ground, it) }
                    WaySheets(ways, if (old == null) sheet.ground else SheetTone.Slate.run { if (darkTheme()) dark else light }) { way, below, last ->
                        val (share, size) = if (way.tone == SheetTone.Ink) 288f to 62.sp else if (last) 178f to 26.sp else 194f to 38.sp
                        WaySheet(way, below, true, Modifier.weight(share).heightIn(min = room.high), size, 50.dp)
                    }
                }
            } else {
                Shared(Modifier.fillMaxWidth().background(sheet.ground).heightIn(min = room.high)) {
                    val left = room.high - if (old == null) 288.dp else 438.dp
                    val title = minOf(with(LocalDensity.current) { 54.sp.toDp() }, 70.dp, room.across * 0.15f)
                    mark(Modifier.grow().fillMaxWidth().padding(top = maxOf(58.dp, room.safeTop), bottom = SpaceTokens.LargeIncreased), minOf(230.dp, room.across * 0.63f, left * 0.41f).coerceAtLeast(64.dp), title, 20.dp)
                    old?.let { WaitingSheet(Modifier.fillMaxWidth(), false, SpaceTokens.Large, sheet.ground, it) }
                    WaySheets(ways, if (old == null) sheet.ground else SheetTone.Slate.run { if (darkTheme()) dark else light }) { way, below, last ->
                        if (way.tone == SheetTone.Ink) WaySheet(way, below, false, Modifier.fillMaxWidth().heightIn(min = 108.dp), 30.sp, 36.dp)
                        else WaySheet(way, below, false, Modifier.fillMaxWidth().heightIn(min = if (last) 76.dp + room.foot else 80.dp), if (last) 17.sp else 21.sp, 21.dp)
                    }
                }
            }
        }
    }
    if (network) QxSheet({ network = false }) { NetworkChoice(actions) }
}

/** Tor on this device, and what the server sees without it. */
@Composable
internal fun NetworkChoice(actions: OnboardingActions) {
    val s = LocalStrings.current
    Column(
        // Large text or a low window: the switch stays in reach.
        Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(horizontal = SpaceTokens.XLarge).padding(bottom = SpaceTokens.XLarge),
        verticalArrangement = Arrangement.spacedBy(SpaceTokens.Large),
    ) {
        Text(s.arrival.network, style = MaterialTheme.typography.headlineSmallEmphasized)
        SegmentedGroup {
            row { shapes ->
                SwitchRow(
                    shapes, s.tree.label("NW02"), actions.useTor, actions.setTor,
                    modifier = Modifier.testTag(Tags.setting("NW02")),
                    supporting = if (actions.useTor) s.tree.hint("NW02") else s.ipNotice,
                    inPane = false,
                )
            }
        }
    }
}

@Composable
private fun SignIn(login: TextFieldState, password: TextFieldState, problem: Problem?, busy: Boolean, back: (() -> Unit)?, submit: () -> Unit, forgot: () -> Unit) {
    val s = LocalStrings.current.arrival
    val said = titleOf(problem)
    val refused = said.takeIf { problem == Problem.WrongCredentials }
    val ready = !busy && login.text.isNotBlank() && password.text.isNotEmpty()
    PilePage(
        SheetTone.Slate, s.signInTitle, said, back, enabled = !busy, kind = PileKind.Plain,
        others = listOfNotNull(Way(s.forgot, Tags.Forgot, SheetTone.Gold, QxIcons.Key, enabled = !busy, go = forgot), LocalByTor.current),
    ) {
        SheetFields {
            BigField(login, s.loginField, Tags.Login, enabled = !busy, keyboard = KeyboardType.Ascii, last = false, problem = refused)
            BigField(password, s.passwordField, Tags.Password, secret = true, enabled = !busy, enter = { if (ready) submit() }, problem = refused)
        }
        PageFoot { BigButton(s.signIn, submit, Tags.Submit, enabled = ready) }
    }
}

@Composable
private fun Who(
    login: TextFieldState, name: TextFieldState, problem: Problem?, busy: Boolean, back: (() -> Unit)?,
    invited: Boolean, mine: () -> Unit, next: () -> Unit,
) {
    val s = LocalStrings.current.arrival
    val taken = problem == Problem.LoginTaken
    // Said while typing only once it can no longer become right.
    val bad = login.text.trim().let { t -> t.isNotEmpty() && !loginFits(t) && !(t.length < 2 && loginFits("$t$t")) }
    val ready = !busy && !taken && loginFits(login.text) && name.text.isNotBlank()
    PilePage(
        SheetTone.Green, s.whoTitle, titleOf(problem), back, enabled = !busy, kind = PileKind.Plain,
        // Taken may mean made just now, with the answer lost on the way: its owner signs in.
        others = listOfNotNull(Way(s.mine, Tags.Mine, enabled = !busy, go = mine).takeIf { taken }, LocalByTor.current),
    ) {
        SheetFields {
            BigField(
                login, s.loginField, Tags.Login, help = s.loginHelp, enabled = !busy, keyboard = KeyboardType.Ascii, last = false,
                problem = if (taken) s.taken else if (bad) s.loginRule else null, share = 1.2f,
            )
            BigField(name, s.nameField, Tags.DisplayName, enabled = !busy, enter = { if (ready) next() })
        }
        if (bad) SheetRule(s.loginRule) else if (invited) SheetRule(s.invitationReady, kept = true)
        PageFoot(near = bad || invited) { BigButton(s.next, next, Tags.Submit, enabled = ready) }
    }
}

/** The link a friend sent, pasted. [none] goes on without one, for a server open to all; null once the server asked for one. */
@Composable
private fun Invitation(link: TextFieldState, problem: Problem?, busy: Boolean, back: (() -> Unit)?, next: () -> Unit, none: (() -> Unit)?) {
    val s = LocalStrings.current.arrival
    val whole = remember(link.text) { invitationIn(link.text)?.also { it.close() } != null }
    val said = if (link.text.isNotBlank() && !whole) s.invitationCut else titleOf(problem)
    PilePage(
        SheetTone.Olive, s.invitationTitle, said, back, enabled = !busy, kind = PileKind.Plain,
        others = listOfNotNull(none?.let { Way(s.noInvitation, Tags.NoInvitation, enabled = !busy, go = it) }, LocalByTor.current),
    ) {
        SheetFields { BigField(link, s.invitationField, Tags.Invitation, enabled = !busy, keyboard = KeyboardType.Password, area = true, problem = said) }
        PageFoot { BigButton(s.next, next, Tags.Submit, enabled = !busy && whole) }
    }
}

/** A new password, typed twice: for a new account or after a recovery. */
@Composable
private fun NewPassword(
    title: String, action: String, password: TextFieldState, again: TextFieldState, problem: Problem?, busy: Boolean, back: (() -> Unit)?,
    spines: List<Spine> = emptyList(), done: () -> Unit,
) {
    val s = LocalStrings.current.arrival
    val long = password.text.length >= MIN_PASSWORD
    val same = password.text.contentEquals(again.text)
    // The second one is judged once it is as long as the first, or wrong already.
    val differs = again.text.isNotEmpty() && !password.text.startsWith(again.text)
    val ready = !busy && long && same
    PilePage(SheetTone.Slate, title, if (differs) s.passwordsDiffer else titleOf(problem), back, enabled = !busy, kind = PileKind.Plain, spines = spines, others = listOfNotNull(LocalByTor.current)) {
        SheetFields {
            BigField(password, s.passwordField, Tags.Password, secret = true, enabled = !busy, last = false)
            BigField(again, s.again, Tags.PasswordAgain, secret = true, enabled = !busy, enter = { if (ready) done() }, problem = s.passwordsDiffer.takeIf { differs })
        }
        SheetRule(s.passwordRule, kept = long)
        PageFoot(near = true) { BigButton(action, done, Tags.Submit, enabled = ready) }
    }
}

/** The app was left before the words were confirmed: the password alone, then new words. */
@Composable
private fun Unfinished(password: TextFieldState, problem: Problem?, busy: Boolean, back: (() -> Unit)?, submit: () -> Unit) {
    val s = LocalStrings.current.arrival
    val said = titleOf(problem)
    val ready = !busy && password.text.isNotEmpty()
    PilePage(SheetTone.Slate, s.passwordTitle, said, back, enabled = !busy, kind = PileKind.Plain, others = listOfNotNull(LocalByTor.current)) {
        SheetNote(s.oldFile)
        SheetFields { BigField(password, s.passwordField, Tags.Password, secret = true, enabled = !busy, enter = { if (ready) submit() }, problem = said.takeIf { problem == Problem.WrongCredentials }) }
        PageFoot { BigButton(s.next, submit, Tags.Submit, enabled = ready) }
    }
}

@Composable
private fun Recover(login: TextFieldState, words: TextFieldState, problem: Problem?, busy: Boolean, back: (() -> Unit)?, next: () -> Unit) {
    val s = LocalStrings.current.arrival
    val wrong = problem == Problem.WrongWords
    val said = titleOf(problem)
    val count = countWords(words.text)
    val ready = !busy && !wrong && login.text.isNotBlank() && count == RECOVERY_WORDS
    PilePage(SheetTone.Gold, s.recoverTitle, said, back, enabled = !busy, kind = PileKind.Short, others = listOfNotNull(LocalByTor.current)) {
        SheetFields {
            BigField(login, s.loginField, Tags.Login, enabled = !busy, keyboard = KeyboardType.Ascii, last = false, problem = said.takeIf { wrong }, share = 0f)
            BigField(
                words, s.wordsField, Tags.Words, enabled = !busy, keyboard = KeyboardType.Password, area = true, count = s.wordCount(count), problem = said.takeIf { wrong },
                // Smaller for the last lines, so that all 24 are seen at once.
                typed = LocalPile.current.area * if (count > 20) 0.85f else 1f,
            )
        }
        PageFoot { BigButton(s.next, next, Tags.Submit, enabled = ready) }
    }
}

@Composable
private fun Photo(
    name: String, spines: List<Spine>, keep: (suspend (ByteArray) -> ByteArray?)?, pick: (suspend () -> ByteArray?)?, problem: Problem?, busy: Boolean, back: (() -> Unit)?, create: () -> Unit,
) {
    val s = LocalStrings.current.arrival
    val scope = rememberCoroutineScope()
    var picture by remember { mutableStateOf<ImageBitmap?>(null) }
    var refused by remember { mutableStateOf(false) }
    val choose: () -> Unit = {
        scope.launch {
            val bytes = pick?.invoke() ?: return@launch
            val ready = keep?.invoke(bytes)?.let(::decodeWallpaper)
            refused = ready == null
            if (ready != null) picture = ready
        }
    }
    PicturePage(s.photoTitle, if (refused) s.photoRefused else titleOf(problem), back, !busy, spines, picture = { room -> PhotoPane(name, picture, room) }) {
        if (picture == null) {
            BigButton(s.choosePhoto, choose, Tags.ChoosePhoto, enabled = !busy)
            SheetLink(s.withoutPhoto, create, Tags.Submit, enabled = !busy)
        } else {
            BigButton(s.createAccount, create, Tags.Submit, enabled = !busy)
            SheetLink(s.changePhoto, choose, Tags.ChoosePhoto, enabled = !busy)
        }
        LocalByTor.current?.let { SheetLink(it.text, it.go, it.tag, it.enabled) }
    }
}

/** The photo as wide as its sheet, or the first letter of the name while there is none; a new photo opens from the middle. */
@Composable
private fun BoxScope.PhotoPane(name: String, picture: ImageBitmap?, room: PileRoom) {
    val corner = LocalPile.current.corner
    val letter = with(LocalDensity.current) { (if (room.wide) 460.dp else minOf(260.dp, room.high * 0.4f)).toSp() }
    Text(
        initials(name).take(1), Modifier.align(Alignment.Center).padding(bottom = if (room.wide) 0.dp else corner, end = if (room.wide) corner else 0.dp).clearAndSetSemantics {},
        style = sheetStyle(letter, line = 1f), maxLines = 1, softWrap = false,
    )
    if (picture == null) return
    val open = remember(picture) { Animatable(0f) }
    val still = reducedMotion()
    LaunchedEffect(picture) { if (still) open.snapTo(1f) else open.animateTo(1f, spring(0.86f, 230f)) }
    Image(
        picture, contentDescription = null, contentScale = ContentScale.Crop,
        modifier = Modifier.matchParentSize().drawWithContent {
            val circle = Path().apply { addOval(Rect(size.center, size.maxDimension * 0.75f * open.value)) }
            clipPath(circle) { this@drawWithContent.drawContent() }
        },
    )
}
