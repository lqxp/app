@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.getqxchat.ui.screens

import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.getqxchat.ui.core.EmojiPrefs
import com.getqxchat.ui.i18n.LocalStrings
import com.getqxchat.ui.res.Res
import com.getqxchat.ui.theme.SpaceTokens
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** The Unicode groups, in the order of the data file. */
enum class EmojiCategory { Smileys, People, Animals, Food, Travel, Activities, Objects, Symbols, Flags }

/** The five Fitzpatrick modifiers U+1F3FB to U+1F3FF. */
val SkinTones = listOf("🏻", "🏼", "🏽", "🏾", "🏿")
private val ToneMark = Regex(SkinTones.joinToString("|"))
private const val Handshake = "🤝"

private fun codePoints(s: String): List<String> {
    val out = ArrayList<String>()
    var i = 0
    while (i < s.length) {
        val n = if (s[i].isHighSurrogate() && i + 1 < s.length) 2 else 1
        out.add(s.substring(i, i + n))
        i += n
    }
    return out
}

/**
 * Every fully-qualified RGI emoji (Unicode 18, the set the core accepts)
 * by group, and the CLDR names and keywords of one language plus English.
 * The files under `files/emoji` are the web client's `src/emoji/rgi.ts` and
 * `src/emoji/names/<lang>.json` (written by its `scripts/gen-emoji.ts`),
 * one entry per line; CLDR is under the Unicode License v3
 * (`files/emoji/LICENSE-unicode.txt`).
 */
class EmojiData(rgi: String, own: String, english: String, private val draws: (String) -> Boolean = ::canDraw) {
    /** Base emoji of each group (no skin tone); the toned forms come from [withTone]. */
    val groups: Map<EmojiCategory, List<String>>
    private val all: Set<String>
    private val names: Map<String, String>
    private val words: Map<String, List<String>>

    init {
        val lines = rgi.lineSequence().filter { it.isNotBlank() }.map { it.split('\t', limit = 2) }.toList()
        require(lines.size == EmojiCategory.entries.size) { "emoji groups" }
        val every = lines.map { it[1].split(' ') }
        all = every.flatten().toSet()
        // Nothing is offered that would show as an empty box.
        groups = EmojiCategory.entries.zip(every.map { g -> g.filter { !ToneMark.containsMatchIn(it) && draws(it) } }).toMap()
        fun table(text: String) = text.lineSequence().filter { it.isNotBlank() }.map { it.split('\t') }.associate { it[0] to it.drop(1) }
        val ownTable = table(own)
        val englishTable = table(english)
        names = ownTable.mapValues { it.value.firstOrNull().orEmpty() }
        words = ownTable.mapValues { (e, v) -> foldAccents((v + englishTable[e].orEmpty()).joinToString(" ")).split(' ', ':', ',', '.', '(', ')').filter { it.isNotEmpty() } }
    }

    val base: List<String> by lazy { groups.values.flatten() }

    fun isEmoji(text: String) = text in all

    /** The CLDR name in the loaded language, or the emoji itself. */
    fun name(emoji: String): String = names[emoji.replace(ToneMark, "")]?.takeIf { it.isNotEmpty() } ?: emoji

    /** Whether every word of [query] starts a word of the emoji's names or keywords ("_" is a space). */
    fun matches(emoji: String, query: String): Boolean {
        val wanted = foldAccents(query.replace('_', ' ')).split(' ').filter { it.isNotEmpty() }
        val own = words[emoji] ?: return false
        return wanted.isNotEmpty() && wanted.all { w -> own.any { it.startsWith(w) } }
    }

    fun search(query: String): List<String> = base.filter { it == query.trim() || matches(it, query) }

    /** [search], the emoji whose own name has the words first (":party" gives the party popper first). */
    fun suggest(query: String): List<String> {
        val wanted = foldAccents(query.replace('_', ' ')).split(' ').filter { it.isNotEmpty() }
        return search(query).sortedByDescending { e ->
            val own = foldAccents(names[e].orEmpty()).split(' ', ':', ',', '.', '(', ')')
            wanted.all { w -> own.any { it.startsWith(w) } }
        }
    }

    /**
     * [emoji] in skin tone [tone] when Unicode defines that sequence, else
     * unchanged. Every person in a sequence takes the same tone; the
     * handshake between two people keeps its default colour.
     */
    fun withTone(emoji: String, tone: String): String {
        if (tone.isEmpty()) return emoji
        val every = toned(emoji, tone, "")
        if (every in all) return every
        val people = toned(emoji, tone, Handshake)
        return if (people in all) people else emoji
    }

    private val toneBases: Set<String> by lazy {
        all.flatMap { e -> codePoints(e).zipWithNext().filter { (_, next) -> next in SkinTones }.map { it.first } }.toSet()
    }

    private fun toned(emoji: String, tone: String, skip: String): String {
        val out = StringBuilder()
        var afterBase = false
        for (c in codePoints(emoji)) {
            // The tone takes the place of the variation selector.
            if (afterBase && c == "️") continue
            afterBase = c in toneBases && c != skip
            out.append(c)
            if (afterBase) out.append(tone)
        }
        return out.toString()
    }

    companion object {
        private val lock = Mutex()
        @kotlin.concurrent.Volatile private var loaded = mapOf<String, EmojiData>()

        /** The data for [language] when it was read before: no frame without its emoji. */
        fun ready(language: String): EmojiData? = loaded[language]

        /** The data for [language] (en, fr, es, ru, pl; English otherwise), read once. */
        suspend fun load(language: String): EmojiData = lock.withLock {
            val lang = language.takeIf { it in listOf("en", "fr", "es", "ru", "pl") } ?: "en"
            loaded[lang] ?: run {
                suspend fun file(name: String) = Res.readBytes("files/emoji/$name").decodeToString()
                EmojiData(file("rgi.tsv"), file("names-$lang.tsv"), file("names-en.tsv")).also { loaded = loaded + (lang to it) }
            }
        }
    }
}

/**
 * The picker's recents and skin tone. The core keeps them in
 * its sealed state; this holds the copy the screens show. Without a scope
 * (previews, screen tests) they last as long as the holder.
 */
class EmojiPrefsStore(
    private val scope: CoroutineScope?,
    private val read: suspend () -> EmojiPrefs = { EmojiPrefs() },
    private val use: suspend (String) -> EmojiPrefs = { EmojiPrefs() },
    private val tone: suspend (Int) -> EmojiPrefs = { EmojiPrefs() },
) {
    private val state = mutableStateOf(EmojiPrefs())
    val prefs: State<EmojiPrefs> get() = state
    private var loaded = false

    fun load() {
        if (loaded) return
        loaded = true
        call { read() }
    }

    fun used(emoji: String) {
        state.value = state.value.copy(recent = (listOf(emoji) + state.value.recent.filter { it != emoji }).take(MAX_RECENT))
        call { use(emoji) }
    }

    fun setTone(t: Int) {
        state.value = state.value.copy(tone = t)
        call { tone(t) }
    }

    private fun call(block: suspend () -> EmojiPrefs) {
        val s = scope ?: return
        s.launch { runCatching { block() }.onSuccess { state.value = it } }
    }

    companion object {
        const val MAX_RECENT = 24
    }
}

/** Provided by the app with the core behind it; null in previews and screen tests. */
val LocalEmojiPrefs = staticCompositionLocalOf<EmojiPrefsStore?> { null }

/** The provided store, or one that lives as long as the screen (never one shared between screens). */
@Composable
internal fun emojiPrefsStore(): EmojiPrefsStore = LocalEmojiPrefs.current ?: remember { EmojiPrefsStore(null) }

/** The emoji data of the screen's language, null while it loads. */
@Composable
fun rememberEmojiData(): EmojiData? {
    val lang = LocalStrings.current.chat.emojiNames
    val data by produceState<EmojiData?>(EmojiData.ready(lang), lang) { value = withContext(Dispatchers.Default) { EmojiData.load(lang) } }
    return data
}

private val ShortcodeAtEnd = Regex("(?:^|\\s):([\\p{L}\\p{N}_+-]{2,32})$")

/** The `:shortcode` being typed at the end of [text] (two letters or more, at a word start), else null. */
fun shortcodeAt(text: String): String? = ShortcodeAtEnd.find(text)?.groupValues?.get(1)

/** Emoji matching the `:shortcode` at the end of [text], as chips; a tap puts the emoji in its place. */
@Composable
fun ShortcodeSuggestions(text: String, onText: (String) -> Unit) {
    val query = shortcodeAt(text) ?: return
    val data = rememberEmojiData() ?: return
    val store = emojiPrefsStore()
    val tone = SkinTones.getOrNull(store.prefs.value.tone - 1).orEmpty()
    val picks = data.suggest(query).take(8).map { data.withTone(it, tone) }
    if (picks.isEmpty()) return
    val label = LocalStrings.current.chat.emojiSuggestions
    FlowRow(Modifier.testTag(Tags.ShortcodeSuggestions).semantics { contentDescription = label }, horizontalArrangement = Arrangement.spacedBy(SpaceTokens.Small)) {
        for (e in picks) {
            AssistChip(
                onClick = { store.used(e); onText(text.dropLast(query.length + 1) + e) },
                label = { Text("$e ${data.name(e)}") },
                modifier = Modifier.testTag(Tags.ShortcodeOption),
            )
        }
    }
}
