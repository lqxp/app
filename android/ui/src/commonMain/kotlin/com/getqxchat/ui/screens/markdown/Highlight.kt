package com.getqxchat.ui.screens.markdown

/**
 * Syntax colouring of code blocks: colours only, the font stays SN Pro.
 * A port of the web tokenizer (`client/src/features/markdown/highlight.ts`): the same
 * families and token kinds. Unknown languages stay uncoloured.
 */
enum class TokenKind { Plain, Keyword, String, Comment, Number, Literal, Type }

data class Token(val kind: TokenKind, val text: String)

private class Lang(
    val words: Set<String>,
    val literals: Set<String>,
    val line: List<String>,
    val block: Pair<String, String>? = null,
    val quotes: String,
    /** Capitalised names are types. */
    val types: Boolean = false,
)

private fun set(s: String): Set<String> = if (s.isEmpty()) emptySet() else s.split(" ").toSet()

private const val CLIKE = "if else for while do switch case break continue return fn func function def class struct enum interface trait impl type typealias let var val const static final public private protected internal override abstract import export from package use mod pub new this self super async await try catch finally throw throws in is as match where when object companion data sealed open lateinit suspend yield extends implements namespace using void int long short byte char float double bool boolean string unsigned signed mut ref dyn crate extern unsafe"
private const val C_LITERALS = "true false null nil undefined None NaN Infinity"

private val CLIKE_LANG = Lang(set(CLIKE), set(C_LITERALS), listOf("//"), "/*" to "*/", "\"'`", types = true)
private val PYTHON = Lang(
    set("and as assert async await break class continue def del elif else except finally for from global if import in is lambda nonlocal not or pass raise return try while with yield match case"),
    set("True False None"), listOf("#"), null, "\"'", types = true,
)
private val SHELL = Lang(
    set("if then else elif fi for while until do done case esac in function select time export local readonly return exit cd echo set unset source alias sudo"),
    set("true false"), listOf("#"), null, "\"'`",
)
private val SQL = Lang(
    set("select from where and or not insert into values update set delete create table alter drop index join left right inner outer full on group by order having limit offset as distinct union all primary key foreign references default unique check in is like between exists case when then else end begin commit rollback with"),
    set("true false null"), listOf("--"), "/*" to "*/", "\"'",
)
private val JSON_LANG = Lang(set(""), set("true false null"), emptyList(), null, "\"")
private val MARKUP = Lang(set(""), set(""), emptyList(), "<!--" to "-->", "\"'")
private val CSS = Lang(set("important media import font-face keyframes supports layer"), set("none auto inherit initial unset"), emptyList(), "/*" to "*/", "\"'")

private val LANGS: Map<String, Lang> = buildMap {
    for (k in "js jsx ts tsx javascript typescript rust rs kotlin kt java c cpp c++ h cs csharp go swift php dart scala".split(" ")) put(k, CLIKE_LANG)
    for (k in "py python".split(" ")) put(k, PYTHON)
    for (k in "sh bash shell zsh toml yaml yml ruby rb".split(" ")) put(k, SHELL)
    put("sql", SQL); put("json", JSON_LANG)
    for (k in "html xml svg".split(" ")) put(k, MARKUP)
    put("css", CSS)
}

/** Longer code is shown uncoloured. */
const val MAX_HIGHLIGHT = 8000

fun canHighlight(lang: String): Boolean = lang in LANGS

private val NUMBER_RE = Regex("^(?:0[xX][0-9a-fA-F_]+|\\d[\\d_]*(?:\\.\\d+)?(?:[eE][+-]?\\d+)?)[A-Za-z]{0,3}")

private fun isWordStart(c: Char) = c in 'A'..'Z' || c in 'a'..'z' || c == '_' || c == '$'
private fun isWord(c: Char) = c in 'A'..'Z' || c in 'a'..'z' || c in '0'..'9' || c == '_' || c == '$'

/** The tokens of [code] (their texts joined give [code] back); one plain token when there is no colouring. */
fun highlight(lang: String, code: String): List<Token> {
    val spec = LANGS[lang]
    if (spec == null || code.length > MAX_HIGHLIGHT) return listOf(Token(TokenKind.Plain, code))
    val out = ArrayList<Token>()
    fun push(kind: TokenKind, text: String) {
        val last = out.lastOrNull()
        if (last != null && last.kind == kind) out[out.lastIndex] = Token(kind, last.text + text) else out.add(Token(kind, text))
    }
    var i = 0
    while (i < code.length) {
        val c = code[i]
        val line = spec.line.firstOrNull { code.startsWith(it, i) }
        if (line != null) {
            val end = code.indexOf('\n', i)
            val stop = if (end < 0) code.length else end
            push(TokenKind.Comment, code.substring(i, stop))
            i = stop
        } else if (spec.block != null && code.startsWith(spec.block.first, i)) {
            val end = code.indexOf(spec.block.second, i + spec.block.first.length)
            val stop = if (end < 0) code.length else end + spec.block.second.length
            push(TokenKind.Comment, code.substring(i, stop))
            i = stop
        } else if (c in spec.quotes) {
            var j = i + 1
            while (j < code.length && code[j] != c && (c == '`' || code[j] != '\n')) j += if (code[j] == '\\') 2 else 1
            val stop = minOf(code.length, j + 1)
            push(TokenKind.String, code.substring(i, stop))
            i = stop
        } else if (c in '0'..'9') {
            val text = NUMBER_RE.find(code.substring(i, minOf(code.length, i + 40)))?.value ?: c.toString()
            push(TokenKind.Number, text)
            i += text.length
        } else if (isWordStart(c)) {
            var j = i + 1
            while (j < code.length && isWord(code[j])) j++
            val word = code.substring(i, j)
            push(
                when {
                    word in spec.words -> TokenKind.Keyword
                    word in spec.literals -> TokenKind.Literal
                    spec.types && word[0] in 'A'..'Z' -> TokenKind.Type
                    else -> TokenKind.Plain
                },
                word,
            )
            i = j
        } else {
            push(TokenKind.Plain, c.toString())
            i++
        }
    }
    return out
}
