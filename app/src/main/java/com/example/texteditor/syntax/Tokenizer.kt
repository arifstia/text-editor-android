package com.example.texteditor.syntax

import androidx.compose.ui.graphics.Color
import java.util.regex.Pattern

enum class TokenType {
    KEYWORD, STRING, COMMENT, NUMBER, TYPE, FUNCTION, ANNOTATION, PROPERTY,
    TAG, ATTRIBUTE, HEADING, EMPHASIS, LINK, QUOTE, LIST
}

data class Span(val start: Int, val end: Int, val type: TokenType)

/** Hasil highlight untuk teks sepanjang [sourceLength] karakter. */
class Highlight(val sourceLength: Int, val spans: List<Span>)

/**
 * Tokenizer ringan berbasis regex. Semua aturan digabung jadi satu pola alternatif;
 * aturan yang lebih dulu menang pada posisi yang sama (komentar/string didahulukan).
 */
private class Grammar(rules: List<Pair<TokenType, String>>, flags: Int = 0) {
    private val types = rules.map { it.first }
    private val pattern: Pattern =
        Pattern.compile(rules.joinToString("|") { "(${it.second})" }, flags)

    fun tokenize(text: CharSequence, offset: Int = 0, out: MutableList<Span> = ArrayList()): MutableList<Span> {
        val m = pattern.matcher(text)
        while (m.find()) {
            if (m.end() == m.start()) continue
            for (i in types.indices) {
                if (m.start(i + 1) >= 0) {
                    out.add(Span(m.start() + offset, m.end() + offset, types[i]))
                    break
                }
            }
        }
        return out
    }
}

object Tokenizer {

    // ---- Potongan pola umum (tanpa grup penangkap; string memakai bentuk "unrolled" agar tidak stack overflow) ----
    private const val TQ = "\"\"\""
    private const val BS = "\\\\"

    private fun quoted(q: String, multiline: Boolean = false): String {
        val nl = if (multiline) "" else "\\n"
        return "$q[^$q$BS$nl]*(?:$BS[\\s\\S][^$q$BS$nl]*)*$q?"
    }

    private val DQ = quoted("\"")
    private val SQ = quoted("'")
    private val BT = quoted("`", multiline = true)
    private const val LINE_C = "//[^\\n]*"
    private const val BLOCK_C = "/\\*[\\s\\S]*?(?:\\*/|\\z)"
    private const val NUM =
        "\\b0[xX][0-9a-fA-F_]+[uUlL]*\\b|\\b0[bB][01_]+\\b|\\b\\d[\\d_]*(?:\\.\\d+)?(?:[eE][+-]?\\d+)?[fFlLuU]*\\b"
    private const val TYPE_NAME = "\\b[A-Z]\\w*\\b"
    private const val CALL = "\\b[a-zA-Z_]\\w*(?=\\s*\\()"

    private fun kw(words: String) = "\\b(?:" + words.trim().split(Regex("\\s+")).joinToString("|") + ")\\b"

    private val KOTLIN_KW = kw(
        """as break class continue do else false for fun if in interface is null object package return super this
        throw true try typealias typeof val var when while by catch constructor finally get import init set where
        abstract annotation companion const crossinline data enum external final infix inline inner internal
        lateinit noinline open operator out override private protected public reified sealed suspend tailrec vararg"""
    )
    private val JAVA_KW = kw(
        """abstract assert boolean break byte case catch char class const continue default do double else enum extends
        final finally float for goto if implements import instanceof int interface long native new package private
        protected public return short static strictfp super switch synchronized this throw throws transient try void
        volatile while var record true false null"""
    )
    private val JS_KW = kw(
        """async await break case catch class const continue debugger default delete do else export extends false
        finally for function if import in instanceof let new null of return static super switch this throw true try
        typeof undefined var void while with yield"""
    )
    private val PY_KW = kw(
        """and as assert async await break class continue def del elif else except False finally for from global if
        import in is lambda None nonlocal not or pass raise return True try while with yield match case"""
    )

    private val grammars: Map<Language, Grammar> by lazy {
        mapOf(
            Language.KOTLIN to Grammar(
                listOf(
                    TokenType.COMMENT to "$LINE_C|$BLOCK_C",
                    TokenType.STRING to "$TQ[\\s\\S]*?(?:$TQ|\\z)|$DQ|$SQ",
                    TokenType.ANNOTATION to "@[A-Za-z_]\\w*",
                    TokenType.NUMBER to NUM,
                    TokenType.KEYWORD to KOTLIN_KW,
                    TokenType.TYPE to TYPE_NAME,
                    TokenType.FUNCTION to CALL,
                )
            ),
            Language.JAVA to Grammar(
                listOf(
                    TokenType.COMMENT to "$LINE_C|$BLOCK_C",
                    TokenType.STRING to "$TQ[\\s\\S]*?(?:$TQ|\\z)|$DQ|$SQ",
                    TokenType.ANNOTATION to "@[A-Za-z_]\\w*",
                    TokenType.NUMBER to NUM,
                    TokenType.KEYWORD to JAVA_KW,
                    TokenType.TYPE to TYPE_NAME,
                    TokenType.FUNCTION to CALL,
                )
            ),
            Language.JAVASCRIPT to Grammar(
                listOf(
                    TokenType.COMMENT to "$LINE_C|$BLOCK_C",
                    TokenType.STRING to "$DQ|$SQ|$BT",
                    TokenType.NUMBER to NUM,
                    TokenType.KEYWORD to JS_KW,
                    TokenType.TYPE to TYPE_NAME,
                    TokenType.FUNCTION to CALL,
                )
            ),
            Language.PYTHON to Grammar(
                listOf(
                    TokenType.COMMENT to "#[^\\n]*",
                    TokenType.STRING to "[rRbBfF]?(?:$TQ[\\s\\S]*?(?:$TQ|\\z)|'''[\\s\\S]*?(?:'''|\\z)|$DQ|$SQ)",
                    TokenType.ANNOTATION to "@[A-Za-z_][\\w.]*",
                    TokenType.NUMBER to NUM,
                    TokenType.KEYWORD to PY_KW,
                    TokenType.TYPE to TYPE_NAME,
                    TokenType.FUNCTION to CALL,
                )
            ),
            Language.JSON to Grammar(
                listOf(
                    TokenType.PROPERTY to "$DQ(?=\\s*:)",
                    TokenType.STRING to DQ,
                    TokenType.NUMBER to "-?\\b\\d+(?:\\.\\d+)?(?:[eE][+-]?\\d+)?\\b",
                    TokenType.KEYWORD to "\\b(?:true|false|null)\\b",
                )
            ),
            Language.CSS to Grammar(
                listOf(
                    TokenType.COMMENT to BLOCK_C,
                    TokenType.STRING to "$DQ|$SQ",
                    TokenType.ANNOTATION to "@[\\w-]+",
                    TokenType.PROPERTY to "(?<=[{;]\\s{0,60})[\\w-]+(?=\\s*:)",
                    TokenType.NUMBER to "#[0-9a-fA-F]{3,8}(?![\\w-])|(?<![\\w-])-?\\d*\\.?\\d+(?:[a-z%]+)?",
                    TokenType.KEYWORD to "!important",
                    TokenType.TYPE to "[.#][A-Za-z_-][\\w-]*",
                )
            ),
            Language.MARKDOWN to Grammar(
                listOf(
                    TokenType.STRING to "^```[\\s\\S]*?(?:\\n```[^\\n]*|\\z)",
                    TokenType.HEADING to "^#{1,6}[ \\t].*",
                    TokenType.QUOTE to "^>.*",
                    TokenType.LIST to "^[ \\t]*(?:[-*+]|\\d+[.)])(?=[ \\t])",
                    TokenType.STRING to "`[^`\\n]+`",
                    TokenType.EMPHASIS to "\\*\\*[^*\\n]+\\*\\*|__[^_\\n]+__|(?<![*\\w])\\*[^*\\s][^*\\n]*\\*(?!\\*)",
                    TokenType.LINK to "!?\\[[^\\]\\n]*\\]\\([^)\\n]*\\)",
                ),
                Pattern.MULTILINE
            ),
        )
    }

    // XML/HTML: string hanya diwarnai di dalam tag agar apostrof di teks biasa tidak merusak warna
    private val xmlOuter: Pattern = Pattern.compile(
        "(<!--[\\s\\S]*?(?:-->|\\z))" +
            "|(</?[A-Za-z!?][^<>\"']*(?:(?:\"[^\"]*\"|'[^']*')[^<>\"']*)*>?)" +
            "|(&#?\\w+;)"
    )
    private val xmlInner = Grammar(
        listOf(
            TokenType.TAG to "^</?[!?\\w:.-]+",
            TokenType.ATTRIBUTE to "[\\w:.-]+(?=\\s*=)",
            TokenType.STRING to "\"[^\"]*\"|'[^']*'",
            TokenType.TAG to "/?>",
        )
    )

    private fun tokenizeXml(text: String): List<Span> {
        val out = ArrayList<Span>()
        val m = xmlOuter.matcher(text)
        while (m.find()) {
            when {
                m.start(1) >= 0 -> out.add(Span(m.start(), m.end(), TokenType.COMMENT))
                m.start(2) >= 0 -> xmlInner.tokenize(text.subSequence(m.start(), m.end()), m.start(), out)
                m.start(3) >= 0 -> out.add(Span(m.start(), m.end(), TokenType.NUMBER))
            }
        }
        return out
    }

    /** Hitung semua token. Dijalankan di background thread. */
    fun tokenize(lang: Language, text: String): List<Span> = try {
        when (lang) {
            Language.PLAIN -> emptyList()
            Language.XML -> tokenizeXml(text)
            else -> grammars[lang]?.tokenize(text) ?: emptyList()
        }
    } catch (_: StackOverflowError) {
        emptyList() // pola regex terlalu dalam untuk input ini: lewati highlight
    }

    /**
     * Geser span lama agar tetap kira-kira cocok dengan teks yang baru diketik,
     * selama hasil highlight baru masih dihitung (debounce). Memakai posisi kursor sebagai titik edit.
     */
    fun adjust(spans: List<Span>, oldLen: Int, newLen: Int, cursor: Int): List<Span> {
        val delta = newLen - oldLen
        if (delta == 0) return spans
        val c = cursor.coerceIn(0, newLen)
        val out = ArrayList<Span>(spans.size)
        if (delta > 0) {
            val editStart = (c - delta).coerceAtLeast(0)
            for (s in spans) {
                val ns = if (s.start >= editStart) s.start + delta else s.start
                val ne = if (s.end > editStart) s.end + delta else s.end
                if (ns < ne && ne <= newLen) out.add(Span(ns, ne, s.type))
            }
        } else {
            val removedEnd = c - delta
            for (s in spans) {
                val ns = when {
                    s.start >= removedEnd -> s.start + delta
                    s.start > c -> c
                    else -> s.start
                }
                val ne = when {
                    s.end >= removedEnd -> s.end + delta
                    s.end > c -> c
                    else -> s.end
                }
                if (ns < ne && ne <= newLen) out.add(Span(ns, ne, s.type))
            }
        }
        return out
    }
}

/** Warna token untuk tema terang dan gelap. */
object HighlightTheme {
    fun color(type: TokenType, dark: Boolean): Color = if (dark) when (type) {
        TokenType.KEYWORD, TokenType.HEADING -> Color(0xFFC792EA)
        TokenType.STRING -> Color(0xFFC3E88D)
        TokenType.COMMENT, TokenType.QUOTE -> Color(0xFF8B97A3)
        TokenType.NUMBER, TokenType.LIST -> Color(0xFFF78C6C)
        TokenType.TYPE, TokenType.ATTRIBUTE, TokenType.EMPHASIS -> Color(0xFFFFCB6B)
        TokenType.FUNCTION -> Color(0xFF82AAFF)
        TokenType.ANNOTATION, TokenType.LINK -> Color(0xFF7FDBCA)
        TokenType.PROPERTY -> Color(0xFF89DDFF)
        TokenType.TAG -> Color(0xFFF07178)
    } else when (type) {
        TokenType.KEYWORD, TokenType.HEADING -> Color(0xFF8250DF)
        TokenType.STRING -> Color(0xFF1A7F37)
        TokenType.COMMENT, TokenType.QUOTE -> Color(0xFF6E7781)
        TokenType.NUMBER, TokenType.LIST -> Color(0xFFB35900)
        TokenType.TYPE, TokenType.ATTRIBUTE, TokenType.EMPHASIS -> Color(0xFF953800)
        TokenType.FUNCTION -> Color(0xFF0550AE)
        TokenType.ANNOTATION, TokenType.LINK -> Color(0xFF0A7B83)
        TokenType.PROPERTY -> Color(0xFF0969DA)
        TokenType.TAG -> Color(0xFF116329)
    }
}
