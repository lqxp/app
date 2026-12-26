package com.getqxchat.ui.screens

import kotlin.math.roundToInt
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.focusable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.getqxchat.ui.i18n.LocalStrings
import com.getqxchat.ui.i18n.photo
import com.getqxchat.ui.theme.QxIcons
import com.getqxchat.ui.theme.Sheet
import com.getqxchat.ui.theme.tabular
import kotlinx.coroutines.launch

object PhotoTags {
    const val Close = "photo-close"
    const val Less = "photo-less"
    const val More = "photo-more"
    const val Value = "photo-value"
    const val Save = "photo-save"
}

/** Per cent; the steps of the two buttons. */
private const val ZOOM_LEAST = 50
private const val ZOOM_MOST = 300
private const val ZOOM_STEP = 25

/**
 * A photo in the chat's place: the head, the panel and the foot stay where they were, the photo fills the
 * panel, the field's place is the zoom. [image] is null while it is decoded; [save] where the platform can.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun PhotoPage(image: ImageBitmap?, name: String, bytes: Long, sheet: Sheet, save: (suspend () -> Boolean?)?, close: () -> Unit, modifier: Modifier = Modifier) {
    val s = LocalStrings.current
    val t = s.photo
    val scope = rememberCoroutineScope()
    val still = reducedMotion()
    var zoom by remember { mutableStateOf(100) }
    // Two fingers: between the steps, within the same bounds. Read before the scroll, which would take the gesture on a large photo.
    var fingers by remember { mutableFloatStateOf(1f) }
    val pinch = Modifier.pointerInput(Unit) {
        awaitEachGesture {
            do {
                val e = awaitPointerEvent(PointerEventPass.Initial)
                if (e.changes.count { it.pressed } > 1) {
                    fingers = (fingers * e.calculateZoom()).coerceIn(ZOOM_LEAST / 100f, ZOOM_MOST / 100f)
                    zoom = (fingers * 100).roundToInt()
                    e.changes.forEach { it.consume() }
                }
            } while (e.changes.any { it.pressed })
        }
    }
    LaunchedEffect(zoom) { if ((fingers * 100).roundToInt() != zoom) fingers = zoom / 100f }
    var failed by remember { mutableStateOf(false) }
    val shown by animateFloatAsState(zoom / 100f, if (still) snap() else spring(.85f, 400f))
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { first.requestFocus() } }
    BackHandler { close() }
    val keep: () -> Unit = { if (save != null) scope.launch { failed = save() == false } }
    // Nothing under the page is touched through it; the keyboard starts from it.
    BoxWithConstraints(modifier.focusRequester(first).focusable().fillMaxSize().pointerInput(Unit) {}.background(sheet.colour).testTag(Tags.PhotoSheet)) {
        val beside = maxWidth >= 840.dp && maxHeight >= 560.dp
        val cross: @Composable () -> Unit = { BarIcon(QxIcons.Close, t.close, PhotoTags.Close, sheet, onClick = close) }
        val words: @Composable (Modifier) -> Unit = { m ->
            Column(m, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(name, Modifier.semantics { heading() }, style = familyType(if (beside) 24 else if (name.length > 24) 16 else 18, 700, 1.25f), color = sheet.ink)
                Text(t.size(bytes), style = familyType(13, 467), color = sheet.ink)
                if (failed) Text(t.notSaved, Modifier.semantics { liveRegion = LiveRegionMode.Assertive }, style = familyType(15, 700, 1.3f), color = sheet.ink)
            }
        }
        val picture: @Composable (Modifier) -> Unit = { m ->
            BoxWithConstraints(m.clip(RoundedCornerShape(Round)).background(MaterialTheme.colorScheme.surface), contentAlignment = Alignment.Center) {
                val w = maxWidth
                val h = maxHeight
                if (image != null) {
                    val fit = minOf(w.value / image.width, h.value / image.height)
                    // Larger than the panel it scrolls both ways, by finger, wheel or pad.
                    Box(Modifier.fillMaxSize().then(pinch).horizontalScroll(centredScroll()).verticalScroll(centredScroll())) {
                        Box(Modifier.size(maxOf(w, (image.width * fit * shown).dp), maxOf(h, (image.height * fit * shown).dp)), contentAlignment = Alignment.Center) {
                            Image(image, s.ui.photoOrVideo, Modifier.size((image.width * fit * shown).dp, (image.height * fit * shown).dp), contentScale = ContentScale.Fit)
                        }
                    }
                }
            }
        }
        val scale: @Composable (Modifier) -> Unit = { m ->
            Row(m.clip(CircleShape).background(sheet.hollow).heightIn(min = if (beside) 56.dp else 52.dp), verticalAlignment = Alignment.CenterVertically) {
                Step(false, t.further, PhotoTags.Less, zoom > ZOOM_LEAST, sheet) { zoom = maxOf(ZOOM_LEAST, zoom - ZOOM_STEP) }
                Text(
                    "$zoom\u00a0%", Modifier.weight(1f).clip(CircleShape).clickable(role = Role.Button, onClickLabel = t.whole) { zoom = 100 }.testTag(PhotoTags.Value).semantics { liveRegion = LiveRegionMode.Polite }.heightIn(min = 48.dp).padding(vertical = 13.dp),
                    style = familyType(17, 631).tabular(), color = sheet.ink, textAlign = TextAlign.Center, maxLines = 1,
                )
                Step(true, t.closer, PhotoTags.More, zoom < ZOOM_MOST, sheet) { zoom = minOf(ZOOM_MOST, zoom + ZOOM_STEP) }
            }
        }
        if (beside) Row(Modifier.fillMaxSize()) {
            picture(Modifier.weight(1f).fillMaxHeight())
            Column(Modifier.width(320.dp).fillMaxHeight().padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.align(Alignment.End)) { cross() }
                words(Modifier.weight(1f).verticalScroll(rememberScrollState()))
                scale(Modifier.fillMaxWidth())
                if (save != null) SheetButton(t.save, sheet, QxIcons.Download, modifier = Modifier.testTag(PhotoTags.Save), onClick = keep)
            }
        } else Column(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth().heightIn(min = 72.dp).padding(start = 4.dp, end = 16.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                cross()
                // A long name in large letters leaves the photo its half.
                words(Modifier.weight(1f).heightIn(max = this@BoxWithConstraints.maxHeight * .35f).verticalScroll(rememberScrollState()))
            }
            picture(Modifier.weight(1f).fillMaxWidth())
            Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                scale(Modifier.weight(1f))
                if (save != null) Box(
                    Modifier.size(52.dp).clip(CircleShape).background(sheet.ink).clickable(role = Role.Button, onClick = keep).testTag(PhotoTags.Save), contentAlignment = Alignment.Center,
                ) { Icon(QxIcons.Download, t.save, Modifier.size(24.dp), tint = sheet.colour) }
            }
        }
    }
}

/** A scroll that keeps what is in the middle there while the content grows or shrinks; at first its centre. */
@Composable
private fun centredScroll(): ScrollState {
    val s = rememberScrollState()
    LaunchedEffect(s) {
        var middle = .5f
        var most = -1
        snapshotFlow { s.maxValue to s.value }.collect { (max, at) ->
            val half = s.viewportSize / 2f
            when {
                max == Int.MAX_VALUE || half == 0f -> Unit
                max != most -> { most = max; s.scrollTo((middle * (max + 2 * half) - half).roundToInt()) }
                max > 0 -> middle = (at + half) / (max + 2 * half)
            }
        }
    }
    return s
}

/** Less or more: two strokes drawn alike. */
@Composable
private fun Step(more: Boolean, label: String, tag: String, on: Boolean, sheet: Sheet, run: () -> Unit) = Box(
    Modifier.size(52.dp).clip(CircleShape).clickable(enabled = on, role = Role.Button, onClick = run).testTag(tag).semantics { contentDescription = label; if (!on) disabled() }
        .drawBehind {
            val r = 9.dp.toPx()
            val ink = if (on) sheet.ink else sheet.quiet
            drawLine(ink, center - Offset(r, 0f), center + Offset(r, 0f), 2.dp.toPx(), StrokeCap.Round)
            if (more) drawLine(ink, center - Offset(0f, r), center + Offset(0f, r), 2.dp.toPx(), StrokeCap.Round)
        },
)
