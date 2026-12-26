package com.getqxchat.ui.screens

import com.getqxchat.ui.i18n.TreeStrings
import com.getqxchat.ui.state.SettingDef
import com.getqxchat.ui.state.SettingsCatalog
import com.getqxchat.ui.state.V1Scope

// commonMain has no java.text.Normalizer: Latin letters with diacritics
// (incl. Breton, Polish, Spanish, French) fold through this table.
private val Folds: Map<Char, String> = buildMap {
    fun fold(from: String, to: String) = from.forEach { this[it] = to }
    fold("àáâãäåāăą", "a")
    fold("çćčĉ", "c")
    fold("ďđ", "d")
    fold("èéêëēėęěẽ", "e")
    fold("ìíîïīįĩı", "i")
    fold("ł", "l")
    fold("ñńňņ", "n")
    fold("òóôõöøōő", "o")
    fold("ŕř", "r")
    fold("śšşș", "s")
    fold("ťţț", "t")
    fold("ùúûüūůűũ", "u")
    fold("ýÿŷ", "y")
    fold("źżž", "z")
    fold("ß", "ss")
    fold("æ", "ae")
    fold("œ", "oe")
    fold("ё", "е")
}

internal fun foldAccents(s: String): String = buildString {
    for (c in s.lowercase()) append(Folds[c] ?: c)
}

/**
 * The catalogue rows matching [query] in any of [strings]: label, hint,
 * options, keywords, section or group name. Rows whose label starts with
 * the query come first, then rows whose label contains it; at most 50.
 */
fun searchSettings(query: String, strings: List<TreeStrings>, scope: V1Scope = V1Scope()): List<SettingDef> {
    val q = foldAccents(query.trim())
    if (q.isEmpty()) return emptyList()
    fun rank(def: SettingDef): Int? {
        var best: Int? = null
        for (t in strings) {
            val label = foldAccents(t.label(def.id))
            if (label.startsWith(q)) return 0
            if (q in label) best = 1
            else if (best == null) {
                val rest = buildList {
                    t.hint(def.id)?.let(::add)
                    addAll(t.options(def.id))
                    addAll(t.keywords(def.id))
                    add(t.section(def.section))
                    t.groups(def.section).getOrNull(def.group)?.let(::add)
                }
                if (rest.any { q in foldAccents(it) }) best = 2
            }
        }
        return best
    }
    return SettingsCatalog
        .filter(scope::shows)
        .mapNotNull { def -> rank(def)?.let { def to it } }
        .sortedBy { it.second }
        .take(50)
        .map { it.first }
}
