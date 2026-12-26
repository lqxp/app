package com.getqxchat.ui.core

import com.getqxchat.ui.theme.Accent
import com.getqxchat.ui.theme.Contrast

/**
 * The theme file shared between devices, people and clients (web uses the
 * same keys). Version 1:
 *
 * ```
 * { "qxchatTheme": 1, "mode": "system|light|dark", "accent": "blue|graphite|emerald|rose|amber|wallpaper",
 *   "seed": "#rrggbb", "contrast": "system|standard|medium|high", "motion": "expressive|standard|reduced" (none: the system's),
 *   "textScale": 85..200, "shapeScale": 50..150, "density": "compact|normal|comfortable", "amoled": bool,
 *   "overrides": { "primary|secondary|tertiary|surface|onSurface|error": "#rrggbb" },
 *   "wallpaper": { "pattern": "none|dots|grid|waves", "dim": 0..80, "blur": 0..24 },
 *   "bubbles": { "layout": "bubbles|lines", "radius": 4..28, "own": "#rrggbb", "other": "#rrggbb" } }
 * ```
 *
 * Every key but `qxchatTheme` is optional. Unknown keys, wrong types, values
 * out of range, nesting deeper than these objects and files over
 * [MAX_BYTES] are refused as a whole: a theme is either read exactly or
 * not at all. A picture wallpaper never leaves the device; the file says
 * only `"pattern": "none"` for it.
 */
object ThemeJson {
    const val VERSION = 1
    const val MAX_BYTES = 4096

    class Invalid(message: String) : Exception(message)

    fun encode(a: Appearance): String {
        val out = StringBuilder("{\n")
        fun field(key: String, value: String, last: Boolean = false) {
            out.append("  \"").append(key).append("\": ").append(value).append(if (last) "\n" else ",\n")
        }
        field("qxchatTheme", VERSION.toString())
        field("mode", q(a.theme.name.lowercase()))
        field("accent", q(a.accent?.name?.lowercase() ?: "wallpaper"))
        a.seed?.let { field("seed", q(hex(it))) }
        field("contrast", q(a.contrast?.name?.lowercase() ?: "system"))
        a.motion?.let { field("motion", q(it.name.lowercase())) }
        field("textScale", a.textScale.toString())
        field("shapeScale", a.shapeScale.toString())
        field("density", q(a.density.name.lowercase()))
        field("amoled", a.amoled.toString())
        if (a.overrides.isNotEmpty()) {
            field("overrides", a.overrides.entries.joinToString(", ", "{ ", " }") { (role, c) -> "${q(roleKey(role))}: ${q(hex(c))}" })
        }
        val w = a.wallpaper
        field("wallpaper", "{ \"pattern\": ${q(w.pattern?.name?.lowercase() ?: "none")}, \"dim\": ${w.dim}, \"blur\": ${w.blur} }")
        val b = a.bubbles
        val colours = listOfNotNull(b.own?.let { "\"own\": ${q(hex(it))}" }, b.other?.let { "\"other\": ${q(hex(it))}" })
        field("bubbles", (listOf("\"layout\": ${q(b.layout.name.lowercase())}", "\"radius\": ${b.radius}") + colours).joinToString(", ", "{ ", " }"), last = true)
        return out.append("}\n").toString()
    }

    /** Reads a theme file; [keep] supplies what the file cannot carry (the picture wallpaper). */
    fun decode(text: String, keep: Appearance = Appearance()): Appearance {
        if (text.encodeToByteArray().size > MAX_BYTES) throw Invalid("larger than $MAX_BYTES bytes")
        val root = Parser(text).document()
        root.int("qxchatTheme", VERSION..VERSION) ?: throw Invalid("not a QxChat theme")
        root.only("qxchatTheme", "mode", "accent", "seed", "contrast", "motion", "textScale", "shapeScale", "density", "amoled", "overrides", "wallpaper", "bubbles")
        val d = Appearance()
        val overrides = root.obj("overrides")?.let { o ->
            o.fields.keys.associate { key ->
                val role = ColorRole.entries.firstOrNull { roleKey(it) == key } ?: throw Invalid("unknown colour role $key")
                role to (o.colour(key) ?: throw Invalid("$key needs a colour"))
            }
        } ?: emptyMap()
        val wallpaper = root.obj("wallpaper")?.let { w ->
            w.only("pattern", "dim", "blur")
            val pattern = when (val p = w.str("pattern")) {
                null, "none" -> null
                else -> enumOf(WallpaperPattern.entries, p, "pattern")
            }
            ChatWallpaper(
                pattern = pattern,
                image = pattern == null && keep.wallpaper.image,
                dim = w.int("dim", ChatWallpaper.Dims) ?: 0,
                blur = w.int("blur", ChatWallpaper.Blurs) ?: 0,
            )
        } ?: ChatWallpaper()
        val bubbles = root.obj("bubbles")?.let { b ->
            b.only("layout", "radius", "own", "other")
            BubbleStyle(
                layout = b.str("layout")?.let { enumOf(MessageLayout.entries, it, "layout") } ?: MessageLayout.Bubbles,
                radius = b.int("radius", BubbleStyle.Radii) ?: d.bubbles.radius,
                own = b.colour("own"),
                other = b.colour("other"),
            )
        } ?: BubbleStyle()
        return Appearance(
            theme = root.str("mode")?.let { enumOf(ThemeChoice.entries, it, "mode") } ?: d.theme,
            accent = when (val a = root.str("accent")) {
                null -> d.accent
                "wallpaper" -> null
                else -> enumOf(Accent.entries, a, "accent")
            },
            seed = root.colour("seed"),
            contrast = when (val c = root.str("contrast")) {
                null, "system" -> null
                else -> enumOf(Contrast.entries, c, "contrast")
            },
            motion = root.str("motion")?.let { enumOf(MotionLevel.entries, it, "motion") } ?: d.motion,
            textScale = root.int("textScale", 85..200)?.let { v -> Appearance.TextScales.minBy { kotlin.math.abs(it - v) } } ?: d.textScale,
            shapeScale = root.int("shapeScale", 50..150)?.let { v -> Appearance.ShapeScales.minBy { kotlin.math.abs(it - v) } } ?: d.shapeScale,
            density = root.str("density")?.let { enumOf(UiDensity.entries, it, "density") } ?: d.density,
            amoled = root.bool("amoled") ?: d.amoled,
            overrides = overrides,
            wallpaper = wallpaper,
            bubbles = bubbles,
        )
    }

    /** A chat's own look: only the parts it sets, so the rest follows the app theme. */
    fun encodeChat(t: ChatTheme): String {
        val parts = mutableListOf("\"qxchatTheme\": $VERSION")
        t.seed?.let { parts += "\"seed\": ${q(hex(it))}" }
        t.wallpaper?.let { w -> parts += "\"wallpaper\": { \"pattern\": ${q(w.pattern?.name?.lowercase() ?: "none")}, \"dim\": ${w.dim}, \"blur\": ${w.blur} }" }
        t.bubbles?.let { b ->
            val colours = listOfNotNull(b.own?.let { "\"own\": ${q(hex(it))}" }, b.other?.let { "\"other\": ${q(hex(it))}" })
            parts += "\"bubbles\": " + (listOf("\"layout\": ${q(b.layout.name.lowercase())}", "\"radius\": ${b.radius}") + colours).joinToString(", ", "{ ", " }")
        }
        return parts.joinToString(", ", "{ ", " }")
    }

    /** Reads what [encodeChat] wrote; [Invalid] for anything else. */
    fun decodeChat(text: String): ChatTheme {
        val a = decode(text)
        val keys = Parser(text).document().fields.keys
        return ChatTheme(
            seed = a.seed,
            wallpaper = a.wallpaper.takeIf { "wallpaper" in keys },
            bubbles = a.bubbles.takeIf { "bubbles" in keys },
        )
    }

    private fun roleKey(r: ColorRole) = r.name.replaceFirstChar { it.lowercase() }
    private fun q(s: String) = "\"$s\""
    fun hex(argb: Int) = "#" + (argb and 0xFFFFFF).toString(16).padStart(6, '0')

    /** "#rrggbb" to opaque ARGB, null when it is not one. */
    fun parseHex(text: String): Int? {
        val t = text.trim().removePrefix("#")
        if (t.length != 6 || t.any { it !in "0123456789abcdefABCDEF" }) return null
        return (0xFF000000.toInt()) or t.toInt(16)
    }

    private fun <E : Enum<E>> enumOf(entries: List<E>, value: String, key: String): E =
        entries.firstOrNull { it.name.lowercase() == value } ?: throw Invalid("$key: unknown value $value")

    private class Obj(val fields: Map<String, Any>) {
        fun only(vararg keys: String) {
            fields.keys.firstOrNull { it !in keys }?.let { throw Invalid("unknown key $it") }
        }
        fun str(k: String): String? = fields[k]?.let { it as? String ?: throw Invalid("$k must be text") }
        fun bool(k: String): Boolean? = fields[k]?.let { it as? Boolean ?: throw Invalid("$k must be true or false") }
        fun obj(k: String): Obj? = fields[k]?.let { it as? Obj ?: throw Invalid("$k must be an object") }
        fun int(k: String, range: IntRange): Int? = fields[k]?.let {
            val n = (it as? Long) ?: throw Invalid("$k must be a whole number")
            if (n !in range.first..range.last) throw Invalid("$k out of range")
            n.toInt()
        }
        fun colour(k: String): Int? = str(k)?.let { parseHex(it) ?: throw Invalid("$k must be #rrggbb") }
    }

    /** JSON objects of strings, whole numbers, booleans and objects; depth at most 2 below the root. */
    private class Parser(private val text: String) {
        private var i = 0

        fun document(): Obj {
            val o = obj(0)
            space()
            if (i != text.length) throw Invalid("text after the theme")
            return o
        }

        private fun space() {
            while (i < text.length && text[i] in " \t\r\n") i++
        }

        private fun expect(c: Char) {
            space()
            if (i >= text.length || text[i] != c) throw Invalid("expected '$c' at $i")
            i++
        }

        private fun obj(depth: Int): Obj {
            if (depth > 1) throw Invalid("nested too deep")
            expect('{')
            val fields = LinkedHashMap<String, Any>()
            space()
            if (i < text.length && text[i] == '}') { i++; return Obj(fields) }
            while (true) {
                space()
                val key = string()
                if (key in fields) throw Invalid("duplicate key $key")
                expect(':')
                fields[key] = value(depth)
                space()
                if (i < text.length && text[i] == ',') { i++; continue }
                expect('}')
                return Obj(fields)
            }
        }

        private fun value(depth: Int): Any {
            space()
            if (i >= text.length) throw Invalid("unexpected end")
            return when (val c = text[i]) {
                '{' -> obj(depth + 1)
                '"' -> string()
                't' -> word("true", true)
                'f' -> word("false", false)
                else -> if (c == '-' || c.isDigit()) number() else throw Invalid("unexpected '$c' at $i")
            }
        }

        private fun word(w: String, v: Boolean): Boolean {
            if (!text.startsWith(w, i)) throw Invalid("unexpected value at $i")
            i += w.length
            return v
        }

        private fun number(): Long {
            val start = i
            if (text[i] == '-') i++
            while (i < text.length && text[i].isDigit()) i++
            if (i - start > 6) throw Invalid("number too long")
            return text.substring(start, i).toLongOrNull() ?: throw Invalid("bad number at $start")
        }

        // Plain strings only: theme values never need escapes.
        private fun string(): String {
            expect('"')
            val start = i
            while (i < text.length && text[i] != '"') {
                if (text[i] == '\\' || text[i] < ' ') throw Invalid("escapes are not allowed")
                i++
            }
            if (i >= text.length || i - start > 64) throw Invalid("bad string at $start")
            return text.substring(start, i++)
        }
    }
}
