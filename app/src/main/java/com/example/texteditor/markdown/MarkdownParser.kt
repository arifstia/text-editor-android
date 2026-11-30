package com.example.texteditor.markdown

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration

/**
 * Pengurai Markdown ringan tanpa pustaka pihak ketiga.
 * Cakupannya: heading, paragraf, blok kode, kutipan, daftar, garis horizontal,
 * tabel sederhana, serta teks inline (tebal, miring, coret, kode, tautan).
 */
object MarkdownParser {

    /** Batasi dokumen besar supaya pratinjau tidak mengunci UI. */
    const val MAX_CHARS = 200_000

    private const val ALIGN_LEFT = 0
    private const val ALIGN_CENTER = 1
    private const val ALIGN_RIGHT = 2

    private val RE_HEADING = Regex("^ {0,3}(#{1,6})[ \\t]+(.*)$")
    private val RE_RULE = Regex("^ {0,3}([-*_])[ \\t]*(?:\\1[ \\t]*){2,}$")
    private val RE_LIST = Regex("^( *)([-+*]|\\d+[.)])[ \\t]+(.*)$")
    private val RE_FENCE = Regex("^ {0,3}(`{3,}|~{3,})(.*)$")
    private val RE_QUOTE = Regex("^ {0,3}> ?(.*)$")
    private val RE_TABLE_SEP =
        Regex("^\\s*\\|?\\s*:?-{3,}:?\\s*(\\|\\s*:?-{3,}:?\\s*)+\\|?\\s*$")
    private val RE_TRAILING_HASH = Regex("\\s+#+\\s*$")
    private val RE_CELL = Regex("(?<!\\\\)\\|")

    fun parse(input: String): MdDocument {
        val truncated = input.length > MAX_CHARS
        val source = if (truncated) input.substring(0, MAX_CHARS) else input
        val lines = source.replace("\r\n", "\n").replace('\r', '\n').split('\n')
        val blocks = ArrayList<MdBlock>()
        val para = StringBuilder()

        fun flushPara() {
            if (para.isNotBlank()) {
                blocks.add(MdBlock.Paragraph(inline(para.toString().trim())))
                para.setLength(0)
            }
        }

        var i = 0
        while (i < lines.size) {
            val line = lines[i]
            val fence = RE_FENCE.matchEntire(line)
            val heading = RE_HEADING.matchEntire(line)
            val quote = RE_QUOTE.matchEntire(line)

            when {
                line.isBlank() -> {
                    flushPara()
                    i++
                }

                fence != null -> {
                    flushPara()
                    val mark = fence.groupValues[1]
                    val info = fence.groupValues[2].trim().substringBefore(' ').ifEmpty { null }
                    val code = StringBuilder()
                    i++
                    while (i < lines.size && !lines[i].trimStart().startsWith(mark)) {
                        code.append(lines[i]).append('\n')
                        i++
                    }
                    if (i < lines.size) i++ // lewatkan garis penutup
                    blocks.add(MdBlock.Code(info, code.toString().trimEnd('\n')))
                }

                heading != null -> {
                    flushPara()
                    val level = heading.groupValues[1].length
                    val body = heading.groupValues[2].replace(RE_TRAILING_HASH, "").trim()
                    blocks.add(MdBlock.Heading(level, inline(body)))
                    i++
                }

                RE_RULE.matchEntire(line) != null -> {
                    flushPara()
                    blocks.add(MdBlock.Rule)
                    i++
                }

                quote != null -> {
                    flushPara()
                    val text = StringBuilder()
                    while (i < lines.size) {
                        val q = RE_QUOTE.matchEntire(lines[i]) ?: break
                        if (text.isNotEmpty()) text.append(' ')
                        text.append(q.groupValues[1])
                        i++
                    }
                    blocks.add(MdBlock.Quote(inline(text.toString())))
                }

                isTableStart(lines, i) -> {
                    flushPara()
                    val header = splitRow(lines[i])
                    val align = splitRow(lines[i + 1]).map(::alignOf)
                    val width = maxOf(header.size, align.size)
                    i += 2
                    val rows = ArrayList<List<AnnotatedString>>()
                    while (i < lines.size && lines[i].isNotBlank() && lines[i].contains('|')) {
                        val cells = splitRow(lines[i])
                        rows.add(List(width) { idx -> inline(cells.getOrElse(idx) { "" }) })
                        i++
                    }
                    blocks.add(
                        MdBlock.Table(
                            List(width) { idx -> inline(header.getOrElse(idx) { "" }) },
                            List(width) { idx -> align.getOrElse(idx) { ALIGN_LEFT } },
                            rows,
                        )
                    )
                }

                RE_LIST.matchEntire(line) != null -> {
                    flushPara()
                    // Kumpulkan baris daftar yang berurutan, termasuk baris lanjutannya.
                    while (i < lines.size) {
                        val m = RE_LIST.matchEntire(lines[i]) ?: break
                        val indent = m.groupValues[1].length / 2
                        val marker = m.groupValues[2]
                        val ordered = marker.length > 1
                        val body = StringBuilder(m.groupValues[3])
                        i++
                        while (i < lines.size && lines[i].isNotBlank() &&
                            lines[i].startsWith("  ") && RE_LIST.matchEntire(lines[i]) == null
                        ) {
                            body.append(' ').append(lines[i].trim())
                            i++
                        }
                        blocks.add(
                            MdBlock.ListItem(ordered, marker, indent, inline(body.toString()))
                        )
                    }
                }

                else -> {
                    if (para.isNotEmpty()) para.append(' ')
                    para.append(line.trim())
                    i++
                }
            }
        }
        flushPara()
        return MdDocument(blocks, truncated)
    }

    private fun isTableStart(lines: List<String>, index: Int): Boolean =
        index + 1 < lines.size &&
            lines[index].contains('|') &&
            RE_TABLE_SEP.matchEntire(lines[index + 1]) != null

    private fun splitRow(line: String): List<String> {
        var s = line.trim()
        if (s.startsWith("|")) s = s.substring(1)
        if (s.endsWith("|") && !s.endsWith("\\|")) s = s.dropLast(1)
        return s.split(RE_CELL).map { it.trim() }
    }

    private fun alignOf(cell: String): Int = when {
        cell.startsWith(":") && cell.endsWith(":") -> ALIGN_CENTER
        cell.endsWith(":") -> ALIGN_RIGHT
        else -> ALIGN_LEFT
    }

    // ---- Teks inline ----

    private fun inline(text: String): AnnotatedString = buildAnnotatedString {
        emit(this, text, 0, text.length, false, false, false, false)
    }

    private fun appendStyled(
        out: AnnotatedString.Builder,
        value: String,
        bold: Boolean,
        italic: Boolean,
        strike: Boolean,
        code: Boolean,
    ) {
        if (value.isEmpty()) return
        val style = SpanStyle(
            fontWeight = if (bold) FontWeight.Bold else null,
            fontStyle = if (italic) FontStyle.Italic else null,
            textDecoration = if (strike) TextDecoration.LineThrough else null,
            fontFamily = if (code) FontFamily.Monospace else null,
        )
        if (style != SpanStyle()) {
            out.pushStyle(style)
            out.append(value)
            out.pop()
        } else {
            out.append(value)
        }
    }

    /** Pindai rentang teks dan terapkan style inline secara bertingkat. */
    private fun emit(
        out: AnnotatedString.Builder,
        t: String,
        from: Int,
        to: Int,
        bold: Boolean,
        italic: Boolean,
        strike: Boolean,
        code: Boolean,
    ) {
        var i = from
        while (i < to) {
            when {
                // Backslash meng-escape tanda baca Markdown.
                t[i] == '\\' && i + 1 < to && !t[i + 1].isLetterOrDigit() -> {
                    appendStyled(out, t[i + 1].toString(), bold, italic, strike, code)
                    i += 2
                }

                // Kode inline: tanda backtick berpasangan dengan jumlah yang sama.
                t[i] == '`' -> {
                    var run = 0
                    while (i + run < to && t[i + run] == '`') run++
                    val mark = "`".repeat(run)
                    val close = t.indexOf(mark, i + run)
                    if (close in i + run until to) {
                        appendStyled(out, t.substring(i + run, close), bold, italic, strike, true)
                        i = close + run
                    } else {
                        appendStyled(out, mark, bold, italic, strike, code)
                        i += run
                    }
                }

                t.startsWith("**", i) || t.startsWith("__", i) -> {
                    val mark = t.substring(i, i + 2)
                    val close = t.indexOf(mark, i + 2)
                    if (close in i + 2 until to && close > i + 2) {
                        emit(out, t, i + 2, close, true, italic, strike, code)
                        i = close + 2
                    } else {
                        appendStyled(out, mark, bold, italic, strike, code)
                        i += 2
                    }
                }

                t[i] == '*' || (t[i] == '_' && (i == from || !t[i - 1].isLetterOrDigit())) -> {
                    val mark = t[i].toString()
                    val close = t.indexOf(mark, i + 1)
                    if (close in i + 1 until to && close > i + 1) {
                        emit(out, t, i + 1, close, bold, true, strike, code)
                        i = close + 1
                    } else {
                        appendStyled(out, mark, bold, italic, strike, code)
                        i++
                    }
                }

                t.startsWith("~~", i) -> {
                    val close = t.indexOf("~~", i + 2)
                    if (close in i + 2 until to && close > i + 2) {
                        emit(out, t, i + 2, close, bold, italic, true, code)
                        i = close + 2
                    } else {
                        appendStyled(out, "~~", bold, italic, strike, code)
                        i += 2
                    }
                }

                t[i] == '[' || (t[i] == '!' && i + 1 < to && t[i + 1] == '[') -> {
                    val labelStart = if (t[i] == '!') i + 2 else i + 1
                    val mid = t.indexOf("](", labelStart)
                    val end = if (mid in labelStart until to) t.indexOf(')', mid + 2) else -1
                    if (mid in labelStart until to && end in mid + 2 until to) {
                        val url = t.substring(mid + 2, end)
                        out.pushStyle(SpanStyle(textDecoration = TextDecoration.Underline))
                        out.pushLink(LinkAnnotation.Url(url))
                        emit(out, t, labelStart, mid, bold, italic, strike, code)
                        out.pop()
                        out.pop()
                        i = end + 1
                    } else {
                        appendStyled(out, t[i].toString(), bold, italic, strike, code)
                        i++
                    }
                }

                // Tautan otomatis: <https://...> atau <mailto:...>
                t[i] == '<' -> {
                    val close = t.indexOf('>', i + 1)
                    val value = if (close in i + 1 until to) t.substring(i + 1, close) else ""
                    if (value.startsWith("http://") || value.startsWith("https://") ||
                        value.startsWith("mailto:")
                    ) {
                        out.pushStyle(SpanStyle(textDecoration = TextDecoration.Underline))
                        out.pushLink(LinkAnnotation.Url(value))
                        appendStyled(out, value, bold, italic, strike, code)
                        out.pop()
                        out.pop()
                        i = close + 1
                    } else {
                        appendStyled(out, "<", bold, italic, strike, code)
                        i++
                    }
                }

                else -> {
                    appendStyled(out, t[i].toString(), bold, italic, strike, code)
                    i++
                }
            }
        }
    }
}
