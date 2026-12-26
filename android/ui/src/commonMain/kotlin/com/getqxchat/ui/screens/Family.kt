package com.getqxchat.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.VectorPainter
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.getqxchat.ui.core.StatusKind
import com.getqxchat.ui.theme.Picture
import com.getqxchat.ui.theme.QxIcons
import com.getqxchat.ui.theme.isDark
import com.getqxchat.ui.theme.nameColour

// What every page of the family is made of: surfaces that join (round 20 where free, hollow 12 where
// they meet), faces, the status mark, and its text sizes.

/** The free corner of a joined surface. */
internal val Round = 20.dp

/** The corner cut into the ground where two surfaces join. */
internal val Hollow = 12.dp

/** SN Pro at [size] and [weight] (one of the bundled weights), set tight as the family is. */
@Composable
internal fun familyType(size: Int, weight: Int, line: Float = 1.25f): TextStyle {
    val base = MaterialTheme.typography.bodyLarge
    return remember(base, size, weight, line) { base.copy(fontSize = size.sp, lineHeight = (size * line).sp, fontWeight = FontWeight(weight), letterSpacing = 0.sp) }
}

/**
 * The tab of a bar: open above onto its page from [a] to [b], round below at [end], hollow where it
 * leaves the bar's upper edge (y 0). One quadratic curve a corner. Not closed, so it can be a line too.
 */
internal fun Path.tab(a: Float, b: Float, end: Float, round: Float, hollow: Float) {
    lineTo(a - hollow, 0f)
    quadraticTo(a, 0f, a, hollow)
    lineTo(a, end - round)
    quadraticTo(a, end, a + round, end)
    lineTo(b - round, end)
    quadraticTo(b, end, b, end - round)
    lineTo(b, hollow)
    quadraticTo(b, 0f, b + hollow, 0f)
}

/** A row that runs into the page at its right ([right]): round on the left, hollow above and below where it meets the page. */
internal fun Path.runsIntoPage(left: Float, top: Float, right: Float, bottom: Float, round: Float, hollow: Float) {
    moveTo(right, top - hollow)
    quadraticTo(right, top, right - hollow, top)
    lineTo(left + round, top)
    quadraticTo(left, top, left, top + round)
    lineTo(left, bottom - round)
    quadraticTo(left, bottom, left + round, bottom)
    lineTo(right - hollow, bottom)
    quadraticTo(right, bottom, right, bottom + hollow)
    close()
}

/** A person's or a group's picture; without one, the initials on the colour of the name. A group is a rounded square. */
@Composable
internal fun Face(name: String, picture: Picture?, size: Dp, modifier: Modifier = Modifier, group: Boolean = false, ground: Color = Color.Unspecified) {
    val shape = if (group) RoundedCornerShape(size * 0.28f) else CircleShape
    if (picture != null) {
        Image(picture.image, null, modifier.size(size).clip(shape), contentScale = ContentScale.Crop)
        return
    }
    // On the group's own colour, a lighter tone of it.
    val own = Color(0xff000000.toInt() or nameColour(name))
    // On a page of this very colour the disc would not be seen.
    val lost = LocalSheet.current?.colour?.let { kotlin.math.abs(it.red - own.red) + kotlin.math.abs(it.green - own.green) + kotlin.math.abs(it.blue - own.blue) < 0.08f } == true
    val colour = if (ground == Color.Unspecified) (if (lost) lerp(own, Color.White, 0.18f) else own) else if (MaterialTheme.isDark) lerp(ground, Color.White, 0.12f) else lerp(ground, Color.Black, 0.1f)
    val ink = if (ground == Color.Unspecified || MaterialTheme.isDark) Color.White else Color.Black
    Box(modifier.size(size).clip(shape).background(colour), contentAlignment = Alignment.Center) {
        // The letters belong to the picture: they do not grow with the text.
        val letters = with(LocalDensity.current) { (size * 0.36f).toSp() }
        Text(initials(name), color = ink, style = familyType(14, 631).copy(fontSize = letters, lineHeight = letters), textAlign = TextAlign.Center, maxLines = 1)
    }
}

/** Our own picture with our status in a bite of the [ground], at 45 degrees; no status, no mark. */
@Composable
internal fun MyFace(name: String, picture: Picture?, status: StatusKind?, size: Dp, mark: Dp, ground: Color, modifier: Modifier = Modifier) {
    val dark = MaterialTheme.isDark
    val eye = rememberVectorPainter(QxIcons.VisibilityOff)
    val ink = MaterialTheme.colorScheme.onSurface
    Face(
        name, picture, size,
        modifier.drawWithContent {
            drawContent()
            if (status == null) return@drawWithContent
            val d = mark.toPx()
            val centre = center + Offset(this.size.width / 2 * 0.74f, this.size.width / 2 * 0.74f)
            drawCircle(ground, d / 2 + 3.5.dp.toPx(), centre)
            translate(centre.x - d / 2, centre.y - d / 2) { statusMark(status, d, dark, ink, eye) }
        }
    )
}

/** The mark of [status] in a square of [side]: each has its own shape, so colour is never alone. */
internal fun DrawScope.statusMark(status: StatusKind, side: Float, dark: Boolean, ink: Color, eye: VectorPainter) {
    val u = side / 12
    when (status) {
        StatusKind.Online -> drawCircle(if (dark) Color(0xff6ddba7) else Color(0xff006c49), 5.4f * u, Offset(6 * u, 6 * u))
        StatusKind.DoNotDisturb -> {
            val c = if (dark) Color(0xffff8f86) else Color(0xffb3261e)
            drawLine(c, Offset(2.4f * u, 2.4f * u), Offset(9.6f * u, 9.6f * u), 3.2f * u, StrokeCap.Round)
            drawLine(c, Offset(9.6f * u, 2.4f * u), Offset(2.4f * u, 9.6f * u), 3.2f * u, StrokeCap.Round)
        }
        StatusKind.Idle -> {
            val c = if (dark) Color(0xff8ec7ff) else Color(0xff0562a4)
            drawArc(c, 90f, 180f, true, Offset(0.8f * u, 0.8f * u), Size(10.4f * u, 10.4f * u))
            drawCircle(c, 4.4f * u, Offset(6 * u, 6 * u), style = Stroke(1.7f * u))
        }
        StatusKind.Invisible -> with(eye) { draw(Size(side, side), colorFilter = ColorFilter.tint(ink)) }
        // Not offered nor drawn yet.
        StatusKind.Busy, StatusKind.Away -> {}
    }
}

/** The line the keyboard's focus draws round a joined part. */
internal fun DrawScope.focusRing(ink: Color, corner: Dp = 18.dp) {
    val w = 3.dp.toPx()
    drawRoundRect(ink, Offset(w / 2, w / 2), Size(size.width - w, size.height - w), CornerRadius(corner.toPx()), style = Stroke(w))
}

/** The mouse's second button, as a long press does on a phone. */
internal fun Modifier.onRightClick(run: () -> Unit): Modifier = pointerInput(run) {
    awaitPointerEventScope {
        while (true) {
            val e = awaitPointerEvent()
            if (e.type == PointerEventType.Press && e.buttons.isSecondaryPressed) {
                e.changes.forEach { it.consume() }
                run()
            }
        }
    }
}
