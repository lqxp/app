@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.getqxchat.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.getqxchat.ui.core.QrMatrix
import com.getqxchat.ui.i18n.LocalStrings
import com.getqxchat.ui.state.InviteSheet
import com.getqxchat.ui.state.Work
import com.getqxchat.ui.theme.Contrast
import com.getqxchat.ui.theme.LocalContrast
import com.getqxchat.ui.theme.QxIcons
import com.getqxchat.ui.theme.SpaceTokens
import com.getqxchat.ui.theme.qrColours
import com.getqxchat.ui.theme.tabular
import kotlin.math.hypot
import kotlin.time.Clock
import kotlinx.coroutines.delay

/**
 * Safety-number layout: twelve groups of five digits, three per line, the
 * same as the web client (and Signal), so two people comparing a phone
 * with a browser read the same lines.
 */
private const val DIGITS_PER_GROUP = 5
private const val GROUPS_PER_LINE = 3
private const val TICK_MS = 1_000L

class InviteActions(
    val create: () -> Unit,
    val join: (String) -> Unit,
    val close: () -> Unit,
    val newGroup: (() -> Unit)? = null,
    val joinGroup: (() -> Unit)? = null,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InviteBottomSheet(state: InviteSheet, actions: InviteActions, now: () -> Long = { Clock.System.now().toEpochMilliseconds() }) {
    val s = LocalStrings.current
    val busy = state.work != Work.Idle
    var code by rememberSaveable { mutableStateOf("") }
    QxSheet(actions.close) {
        Column(
            Modifier.fillMaxWidth().imePadding().navigationBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = SpaceTokens.XLarge, vertical = SpaceTokens.Small),
            verticalArrangement = Arrangement.spacedBy(SpaceTokens.Large),
        ) {
            val c = sheetHere()
            Text(s.inviteTitle, Modifier.semantics { heading() }, color = c.ink, style = familyType(24, 700, 1.2f))
            Text(s.shareTitle, Modifier.semantics { heading() }, color = c.ink, style = familyType(18, 700, 1.25f))
            Text(s.shareBody, color = c.ink, style = familyType(16, 550, 1.4f))
            val issued = state.code
            if (issued == null) {
                SheetButton(s.getCode, c, full = false, enabled = !busy, onClick = actions.create)
            } else {
                var clock by remember { mutableLongStateOf(now()) }
                LaunchedEffect(issued) {
                    while (clock < issued.expiresAtMs) {
                        delay(TICK_MS)
                        clock = now()
                    }
                }
                val left = ((issued.expiresAtMs - clock).coerceAtLeast(0) / 1000).toInt()
                Text(issued.code, Modifier.testTag(Tags.InviteCode), color = c.ink, style = familyType(36, 700, 1.2f).tabular())
                Text(if (left > 0) s.codeExpires(left / 60, left % 60) else s.codeExpired, color = c.quiet, style = familyType(15, 631, 1.3f))
            }
            Text(s.joinTitle, Modifier.padding(top = SpaceTokens.Small).semantics { heading() }, color = c.ink, style = familyType(18, 700, 1.25f))
            SheetField(code, { if (!busy) code = it.uppercase() }, s.fieldCode, Tags.CodeField, c, keyboard = KeyboardType.Ascii, size = 20) { if (!busy) actions.join(code) }
            state.problem?.let { ProblemText(s.problem(it)) }
            if (busy) LoadingIndicator()
            SheetButton(s.join, c, enabled = !busy, modifier = Modifier.testTag(Tags.Submit)) { actions.join(code) }
            actions.newGroup?.let { SheetButton(s.groups.newGroup, c, full = false, modifier = Modifier.testTag(Tags.NewGroup), onClick = it) }
            actions.joinGroup?.let { SheetButton(s.groups.joinGroup, c, full = false, onClick = it) }
        }
    }
}

/**
 * Every code the app shows: near black on a light tint of [colour] in both themes, since many
 * scanners do not read an inverted code; black on white at high contrast. Joined round modules, our
 * bubbles in the middle where level M repairs what they hide, four modules of quiet ground.
 */
@Composable
internal fun QrCode(qr: QrMatrix, colour: Color, modifier: Modifier = Modifier) {
    val (ground, ink) = if (LocalContrast.current == Contrast.High) Color.White to Color.Black
    else qrColours(colour.toArgb()).let { Color(it.first) to Color(it.second) }
    val modules = remember(qr) { qrModules(qr) }
    val bubbles = remember { PathParser().parsePathString(BUBBLE_PATH).toPath() }
    Canvas(modifier.size(QrSize).clip(RoundedCornerShape(Round)).background(ground)) {
        val n = qr.size
        if (n == 0) return@Canvas
        val m = size.width / (n + 2 * QR_QUIET_MODULES)
        withTransform({
            scale(m, m, Offset.Zero)
            translate(QR_QUIET_MODULES.toFloat(), QR_QUIET_MODULES.toFloat())
        }) {
            drawPath(modules, ink)
            fun square(x: Int, y: Int, side: Int, r: Float, c: Color) =
                drawRoundRect(c, Offset(x.toFloat(), y.toFloat()), Size(side.toFloat(), side.toFloat()), CornerRadius(r))
            for ((x, y) in listOf(0 to 0, n - 7 to 0, 0 to n - 7)) {
                square(x, y, 7, 2.3f, ink)
                square(x + 1, y + 1, 5, 1.35f, ground)
                square(x + 2, y + 2, 3, 1.05f, ink)
            }
            // The logo's drawing: a disc of radius 11.68 around 8, 8, the bubbles mirrored in it.
            val r = QR_DISC * n
            withTransform({
                translate(n / 2f - r, n / 2f - r)
                scale(r / 11.68f, r / 11.68f, Offset.Zero)
                translate(3.68f, 3.68f)
            }) {
                drawCircle(ink, 11.68f, Offset(8f, 8f))
                withTransform({
                    translate(16f, 1f)
                    scale(-1f, 1f, Offset.Zero)
                }) { drawPath(bubbles, ground) }
            }
        }
    }
}

/** The data modules as one path in module units, without the finders and what the disc covers. */
private fun qrModules(qr: QrMatrix): Path {
    val n = qr.size
    val hole = QR_DISC * n + 0.75f
    fun free(x: Int, y: Int) = x in 0 until n && y in 0 until n &&
        !((x < 7 && (y < 7 || y >= n - 7)) || (x >= n - 7 && y < 7)) &&
        hypot(x + 0.5f - n / 2f, y + 0.5f - n / 2f) >= hole
    fun on(x: Int, y: Int) = free(x, y) && qr.dark[y * n + x]
    val path = Path()
    val round = CornerRadius(0.5f)
    for (y in 0 until n) for (x in 0 until n) {
        val up = on(x, y - 1)
        val down = on(x, y + 1)
        val left = on(x - 1, y)
        val right = on(x + 1, y)
        if (on(x, y)) {
            fun corner(alone: Boolean) = if (alone) round else CornerRadius.Zero
            path.addRoundRect(
                RoundRect(
                    Rect(x.toFloat(), y.toFloat(), x + 1f, y + 1f),
                    corner(!up && !left), corner(!up && !right), corner(!down && !right), corner(!down && !left),
                ),
            )
        } else if (free(x, y)) {
            // An inner corner of three dark modules is filled round.
            fun fill(cx: Float, cy: Float, sx: Int, sy: Int) {
                val start = if (sx > 0) 180f else 0f
                val end = if (sy > 0) 270f else 90f
                path.moveTo(cx, cy)
                path.arcTo(Rect(Offset(cx + sx * 0.5f, cy + sy * 0.5f), 0.5f), start, (end - start + 540f) % 360f - 180f, false)
                path.close()
            }
            if (up && left && on(x - 1, y - 1)) fill(x.toFloat(), y.toFloat(), 1, 1)
            if (up && right && on(x + 1, y - 1)) fill(x + 1f, y.toFloat(), -1, 1)
            if (down && left && on(x - 1, y + 1)) fill(x.toFloat(), y + 1f, 1, -1)
            if (down && right && on(x + 1, y + 1)) fill(x + 1f, y + 1f, -1, -1)
        }
    }
    return path
}

private const val QR_QUIET_MODULES = 4

/** The middle disc's radius, in code widths. */
private const val QR_DISC = 0.119f
private val QrSize = 224.dp

/** Sheet properties that keep its window out of screenshots where the platform can. */
@OptIn(ExperimentalMaterial3Api::class)
internal expect fun secretSheetProperties(): ModalBottomSheetProperties

/** 60 digits as four lines of three groups of five. */
fun safetyLines(digits: String): String =
    digits.chunked(DIGITS_PER_GROUP).chunked(GROUPS_PER_LINE).joinToString("\n") { it.joinToString(" ") }
