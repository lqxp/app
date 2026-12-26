package com.getqxchat.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.unit.sp
import com.getqxchat.ui.theme.mcu.contrastRatio
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.getqxchat.ui.core.CoreFailure
import com.getqxchat.ui.core.TorRelay
import com.getqxchat.ui.i18n.LocalStrings
import com.getqxchat.ui.i18n.TorStrings
import com.getqxchat.ui.res.Res
import com.getqxchat.ui.state.SettingsState
import com.getqxchat.ui.theme.CornerTokens
import com.getqxchat.ui.theme.SpaceTokens
import com.getqxchat.ui.theme.extraColors
import kotlin.math.PI
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlinx.coroutines.delay

/** What the Tor page reads from Arti; [CoreFailure.Unsupported] while Tor is off. */
class TorReader(
    val relays: suspend () -> List<TorRelay>,
    /** The message feed's circuit, entry first; null until it connects. */
    val circuit: suspend () -> List<TorRelay>?,
    /** How often the open page reads the circuit again; null reads it once (tests). */
    val refreshMs: Long? = 5_000,
)

/** The country name in the strings' language; the code itself when unknown. */
internal expect fun countryName(code: String, language: String): String

private fun TorStrings.speedOf(kbs: Int) = speed(kbs / 1000, kbs % 1000 / 100)

private fun TorStrings.country(code: String) = if (code.isEmpty()) unknownCountry else countryName(code, language)

enum class TorSheet { Relays }

/** The page, loading what Arti holds while Tor is on; the circuit is read again every few seconds. */
@Composable
internal fun TorSection(state: SettingsState, actions: SettingsActions) {
    val on = state.tree["NW02"] == 1
    val reader = actions.tor
    var relays by remember { mutableStateOf<List<TorRelay>?>(null) }
    var failed by remember { mutableStateOf(false) }
    var circuit by remember { mutableStateOf<List<TorRelay>?>(null) }
    LaunchedEffect(on, reader) {
        relays = null
        circuit = null
        failed = false
        if (!on || reader == null) return@LaunchedEffect
        try {
            relays = reader.relays()
        } catch (_: CoreFailure) {
            failed = true
        }
        do {
            circuit = try {
                reader.circuit()
            } catch (_: CoreFailure) {
                null
            }
            val every = reader.refreshMs ?: break
            delay(every)
        } while (true)
    }
    var sheet by rememberSaveable { mutableStateOf<TorSheet?>(null) }
    TorPage(
        on, relays, circuit, failed,
        setTor = { actions.change(state.copy(tree = state.tree + ("NW02" to if (it) 1 else 0))) },
        open = { sheet = it },
    )
    val shown = sheet ?: return
    QxSheet({ sheet = null }, Modifier.testTag(Tags.torSheet(shown))) {
        TorSheetContent(shown, relays.orEmpty())
    }
}

/** The page itself, stateless (tests and screenshots draw it). */
@Composable
fun TorPage(
    on: Boolean,
    relays: List<TorRelay>?,
    circuit: List<TorRelay>?,
    failed: Boolean,
    setTor: (Boolean) -> Unit,
    open: (TorSheet) -> Unit,
) {
    val s = LocalStrings.current
    val t = s.tor
    SegmentedGroup(Modifier.padding(top = SpaceTokens.Medium)) {
        row { shapes ->
            SwitchRow(
                shapes, s.tree.label("NW02"), on, setTor, modifier = Modifier.testTag(Tags.setting("NW02")),
                supporting = if (on) s.tree.hint("NW02") else s.ipNotice,
            )
        }
    }

    Label(t.circuit)
    val hops = circuit?.takeIf { on }
    WorldMapCard(hops)
    when {
        !on -> Note(t.offNote)
        hops == null -> Note(t.waiting)
        else -> SegmentedGroup(Modifier.padding(top = SpaceTokens.Small).testTag(Tags.TorCircuit)) {
            hops.forEachIndexed { i, r ->
                row { shapes ->
                    LinkRow(
                        shapes, "${hopName(t, i, hops.size)} · ${t.country(r.country)}",
                        supporting = listOf(r.nickname, t.speedOf(r.bandwidthKbs)).filter { it.isNotEmpty() }.joinToString(" · "),
                        lead = { HopDot(i, hops.size) },
                    )
                }
            }
        }
    }
    val ready = on && !relays.isNullOrEmpty()
    Label(t.relays)
    SegmentedGroup {
        row { shapes ->
            LinkRow(
                shapes, t.relayList,
                supporting = when {
                    !on -> null
                    failed -> t.relaysFailed
                    relays == null -> null
                    else -> t.relayCount(relays.size)
                },
                chevron = ready, modifier = Modifier.testTag(Tags.TorRelays),
                onClick = if (ready) ({ open(TorSheet.Relays) }) else null,
            )
        }
    }
}

private fun hopName(t: TorStrings, i: Int, n: Int) = when (i) {
    0 -> t.entry
    n - 1 -> t.exit
    else -> t.middle
}

@Composable
private fun hopColor(i: Int, n: Int): Color = when (i) {
    0 -> MaterialTheme.colorScheme.primary
    n - 1 -> MaterialTheme.colorScheme.tertiary
    else -> MaterialTheme.colorScheme.secondary
}

/** Map colours in one place so the test can check them: land quiet, hop fills tinted, links/markers solid. */
internal class MapPalette(outline: Color, val sea: Color, val hop: List<Color>, val ink: Color, val ring: Color) {
    // Land: the paler end of the outline colour that still keeps 3:1 over the sea, so a link can clear both.
    val land: Color = (0..20).map { lerp(sea, outline, it / 20f) }.firstOrNull { contrastRatio(it.toArgb(), sea.toArgb()) >= 3.1 } ?: outline
    fun tint(i: Int) = lerp(hop[i], sea, 0.5f)
    // A link must keep 3:1 against land and sea: shift its hop colour toward black or white, the smaller shift that passes.
    fun link(i: Int): Color {
        val ok = { c: Color -> listOf(land, sea).all { contrastRatio(c.toArgb(), it.toArgb()) >= 3.0 } }
        for (k in 0..20) for (end in listOf(Color.Black, Color.White)) lerp(hop[i], end, k / 20f).let { if (ok(it)) return it }
        return hop[i]
    }
}

@Composable
private fun mapPalette(n: Int): MapPalette {
    val s = MaterialTheme.colorScheme
    return MapPalette(s.outline, MaterialTheme.extraColors.cardIn, (0 until n).map { hopColor(it, n) }, s.onSurface, s.surface)
}

internal fun mapPalette(s: ColorScheme, sea: Color) = MapPalette(s.outline, sea, listOf(s.primary, s.secondary, s.tertiary), s.onSurface, s.surface)

private fun Color.onText(light: Color, dark: Color) = if (contrastRatio(toArgb(), light.toArgb()) >= contrastRatio(toArgb(), dark.toArgb())) light else dark

private fun DrawScope.hopMarker(p: Offset, color: Color, ring: Color, label: String, tm: TextMeasurer, ink: Color) {
    drawCircle(ring, 10.dp.toPx(), p)
    drawCircle(color, 8.dp.toPx(), p)
    val r = tm.measure(label, TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Bold, color = color.onText(ring, ink)))
    drawText(r, topLeft = p - Offset(r.size.width / 2f, r.size.height / 2f))
}

@Composable
private fun HopDot(i: Int, n: Int) {
    val c = hopColor(i, n)
    val ring = MaterialTheme.colorScheme.surface
    val ink = MaterialTheme.colorScheme.onSurface
    val tm = rememberTextMeasurer()
    Canvas(Modifier.size(20.dp)) { hopMarker(center, c, ring, "${i + 1}", tm, ink) }
}

/** The relay sheet, stateless (tests and screenshots draw it). */
@Composable
fun TorSheetContent(sheet: TorSheet, relays: List<TorRelay>) {
    val t = LocalStrings.current.tor
    Column(
        Modifier.padding(horizontal = SpaceTokens.XLarge).padding(bottom = SpaceTokens.XLarge),
        verticalArrangement = Arrangement.spacedBy(SpaceTokens.Small),
    ) {
        when (sheet) {
            TorSheet.Relays -> {
                Text(t.relayList, style = MaterialTheme.typography.titleLarge)
                var query by rememberSaveable { mutableStateOf("") }
                SearchField(query, { query = it }, t.searchRelays, Modifier.fillMaxWidth().testTag(Tags.TorRelaySearch))
                val shown = remember(relays, query, t) { relays.filter { it.matches(query, t) }.sortedByDescending { it.bandwidthKbs } }
                if (shown.isEmpty()) Note(t.noRelayFound)
                LazyColumn(Modifier.heightIn(max = 520.dp)) {
                    items(shown, key = { it.fingerprint }) { r -> RelayRow(r, t) }
                }
            }
        }
    }
}

private fun TorRelay.matches(query: String, t: TorStrings): Boolean {
    val q = query.trim()
    if (q.isEmpty()) return true
    return nickname.contains(q, ignoreCase = true) || fingerprint.contains(q, ignoreCase = true) ||
        country.equals(q, ignoreCase = true) || t.country(country).contains(q, ignoreCase = true)
}

@Composable
private fun RelayRow(r: TorRelay, t: TorStrings) {
    val flags = listOfNotNull(
        t.flagGuard.takeIf { r.guard }, t.flagExit.takeIf { r.exit && !r.badExit }, t.flagBadExit.takeIf { r.badExit },
        t.flagFast.takeIf { r.fast }, t.flagStable.takeIf { r.stable },
    )
    Column(Modifier.fillMaxWidth().padding(vertical = SpaceTokens.Small).testTag(Tags.torRelay(r.fingerprint))) {
        Text(r.nickname.ifEmpty { r.fingerprint.take(8) }, style = MaterialTheme.typography.bodyLarge)
        Text("${t.country(r.country)} · ${t.speedOf(r.bandwidthKbs)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (flags.isNotEmpty()) Text(flags.joinToString(" · "), style = MaterialTheme.typography.labelMedium)
        Text(r.fingerprint.chunked(4).joinToString(" "), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

// ---- The world map: bundled country outlines (tools/gen-world-map.py), drawn on the device. ----

/** One country of the bundled map: its outline rings (lon, lat pairs) and where its marker goes. */
class MapCountry(val code: String, val labelLon: Float, val labelLat: Float, val rings: List<FloatArray>)

/** Reads files/world.bin (format in tools/gen-world-map.py). */
fun parseWorldMap(bytes: ByteArray): List<MapCountry> {
    var at = 0
    fun u16(): Int = ((bytes[at].toInt() and 0xFF) shl 8 or (bytes[at + 1].toInt() and 0xFF)).also { at += 2 }
    fun i16(): Float = u16().toShort() / 50f
    require(bytes.size > 6 && bytes.decodeToString(0, 4) == "QXW1") { "not a world map" }
    at = 4
    return List(u16()) {
        val code = bytes.decodeToString(at, at + 2).also { at += 2 }
        val lon = i16()
        val lat = i16()
        val rings = List(u16()) { FloatArray(u16() * 2) { i16() } }
        MapCountry(code, lon, lat, rings)
    }
}

private var loadedWorldMap: List<MapCountry>? = null

/** The bundled map, read once per process. */
suspend fun worldMap(): List<MapCountry> = loadedWorldMap ?: parseWorldMap(Res.readBytes("files/world.bin")).also { loadedWorldMap = it }

// Equal Earth (Šavrič, Patterson, Jenny 2018): equal-area, pleasant shapes, simple formulas.
private const val A1 = 1.340264
private const val A2 = -0.081106
private const val A3 = 0.000893
private const val A4 = 0.003796
private val M = sqrt(3.0) / 2

internal fun equalEarth(lon: Float, lat: Float): Offset {
    val theta = asin(M * sin(lat * PI / 180))
    val t2 = theta * theta
    val t6 = t2 * t2 * t2
    val x = lon * PI / 180 * cos(theta) / (M * (A1 + 3 * A2 * t2 + t6 * (7 * A3 + 9 * A4 * t2)))
    val y = theta * (A1 + A2 * t2 + t6 * (A3 + A4 * t2))
    return Offset(x.toFloat(), -y.toFloat())
}

private const val TOP_LAT = 84f
private const val BOTTOM_LAT = -58f
private val X_MAX = equalEarth(180f, 0f).x
private val Y_TOP = equalEarth(0f, TOP_LAT).y
private val Y_BOTTOM = equalEarth(0f, BOTTOM_LAT).y

@Composable
private fun WorldMapCard(hops: List<TorRelay>?) {
    val t = LocalStrings.current.tor
    val map by produceState(loadedWorldMap) { value = worldMap() }
    val scheme = MaterialTheme.colorScheme
    // Land in the outline colour keeps the 3:1 of a graphic; borders in the card's colour.
    val pal = mapPalette(hops?.size?.coerceAtLeast(1) ?: 1)
    val border = MaterialTheme.extraColors.cardIn
    val land = pal.land
    val tm = rememberTextMeasurer()
    val description = if (hops != null && hops.size == 3) t.mapCircuit(t.country(hops[0].country), t.country(hops[1].country), t.country(hops[2].country)) else t.mapEmpty
    Surface(
        Modifier.fillMaxWidth().testTag(Tags.TorMap).semantics { contentDescription = description },
        shape = RoundedCornerShape(CornerTokens.ExtraLarge),
        color = MaterialTheme.extraColors.cardIn,
    ) {
        Box(Modifier.padding(SpaceTokens.Medium)) {
            val countries = map ?: return@Box
            Canvas(Modifier.fillMaxWidth().aspectRatio(2 * X_MAX / (Y_BOTTOM - Y_TOP)).clipToBounds()) {
                // Fit the view to the hops' bounding box (padded); the whole world when a hop is unknown.
                val byCode = countries.associateBy { it.code }
                val hopPts = hops.orEmpty().map { h -> byCode[h.country]?.let { equalEarth(it.labelLon, it.labelLat) } }
                val worldW = 2 * X_MAX
                val worldH = Y_BOTTOM - Y_TOP
                var vw = worldW
                var left = -X_MAX
                var top = Y_TOP
                if (hopPts.isNotEmpty() && hopPts.all { it != null }) {
                    val p = hopPts.filterNotNull()
                    val bw = p.maxOf { it.x } - p.minOf { it.x }
                    val bh = p.maxOf { it.y } - p.minOf { it.y }
                    // 1.6 pads the box; at least 8% of the world so one country is not blown up.
                    vw = maxOf(bw * 1.6f, bh * 1.6f * worldW / worldH, worldW * 0.08f).coerceAtMost(worldW)
                    val vh = vw * worldH / worldW
                    left = ((p.minOf { it.x } + p.maxOf { it.x }) / 2 - vw / 2).coerceIn(-X_MAX, X_MAX - vw)
                    top = ((p.minOf { it.y } + p.maxOf { it.y }) / 2 - vh / 2).coerceIn(Y_TOP, Y_BOTTOM - vh)
                }
                val scale = size.width / vw
                fun place(o: Offset) = Offset((o.x - left) * scale, (o.y - top) * scale)
                fun at(lon: Float, lat: Float) = place(equalEarth(lon, lat))
                val outline = Path().apply {
                    moveTo(at(-180f, TOP_LAT).x, at(-180f, TOP_LAT).y)
                    var lat = TOP_LAT
                    while (lat > BOTTOM_LAT) { lat -= 2f; at(-180f, lat).let { lineTo(it.x, it.y) } }
                    while (lat < TOP_LAT) { lat += 2f; at(180f, lat).let { lineTo(it.x, it.y) } }
                    close()
                }
                val hopCountries = hops.orEmpty().map { it.country }
                clipPath(outline) {
                    for (c in countries) {
                        val path = Path().apply {
                            fillType = PathFillType.EvenOdd
                            for (ring in c.rings) {
                                for (i in ring.indices step 2) {
                                    val p = at(ring[i], ring[i + 1].coerceIn(BOTTOM_LAT - 2, TOP_LAT + 2))
                                    if (i == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y)
                                }
                                close()
                            }
                        }
                        // The exit's colour wins when two hops share a country.
                        val hop = hopCountries.lastIndexOf(c.code)
                        drawPath(path, if (hop >= 0) pal.tint(hop) else land)
                        drawPath(path, border, style = Stroke(width = 0.6f))
                    }
                }
                val gap = 22.dp.toPx()
                val points = hopCountries.map { cc -> byCode[cc]?.let { at(it.labelLon, it.labelLat) } }.toMutableList()
                // Markers must not overlap when countries are tiny or adjacent: push later ones away.
                for (i in points.indices) {
                    var p = points[i] ?: continue
                    for (j in 0 until i) {
                        val q = points[j] ?: continue
                        val d = p - q
                        if (d.getDistance() < gap) p = q + (if (d.getDistance() < 1f) Offset(gap, 0f) else d / d.getDistance() * gap)
                    }
                    points[i] = p
                }
                val halo = Stroke(width = 7.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                val line = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                for (i in 0 until points.size - 1) {
                    val a = points[i] ?: continue
                    val b = points[i + 1] ?: continue
                    val side = if (i % 2 == 0) -1f else 1f
                    val dir = b - a
                    val len = dir.getDistance().coerceAtLeast(1f)
                    val n = Offset(-dir.y, dir.x) / len
                    val c = (a + b) / 2f + n * (side * len * 0.25f)
                    val mid = a * 0.25f + c * 0.5f + b * 0.25f
                    val u = dir / len
                    val w = Offset(-u.y, u.x)
                    val h = 7.dp.toPx()
                    val arrow = Path().apply { moveTo((mid + u * h).x, (mid + u * h).y); lineTo((mid - u * h + w * h).x, (mid - u * h + w * h).y); lineTo((mid - u * h - w * h).x, (mid - u * h - w * h).y); close() }
                    val curve = Path().apply { moveTo(a.x, a.y); quadraticTo(c.x, c.y, b.x, b.y) }
                    val col = pal.link(i + 1)
                    drawPath(curve, pal.ring, style = halo)
                    drawPath(arrow, pal.ring, style = halo)
                    drawPath(curve, col, style = line)
                    drawPath(arrow, col)
                }
                points.forEachIndexed { i, p ->
                    if (p != null) hopMarker(p, pal.hop[i], pal.ring, "${i + 1}", tm, pal.ink)
                }
            }
        }
    }
}
