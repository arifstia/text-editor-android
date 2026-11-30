package com.example.texteditor.export

import android.content.Context
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.FileNotFoundException

/**
 * Ekspor teks/Markdown ke PDF memakai PdfDocument (API bawaan Android, sejak API 19).
 * Tidak ada pustaka pihak ketiga: tata letak halaman dan pembungkusan baris
 * dilakukan manual supaya ketergantungan tetap kecil.
 */
class PdfExporter(private val context: Context) {

    companion object {
        private const val PAGE_W = 595   // A4 dalam point (72 dpi)
        private const val PAGE_H = 842
        private const val MARGIN = 48f
        private const val LINE_H = 16f
        private const val MAX_PAGES = 500
    }

    private data class DrawLine(val text: String, val paint: Paint, val code: Boolean)

    /** Mengembalikan true jika dokumen terlalu panjang sehingga dipotong. */
    suspend fun write(uri: Uri, text: String): Boolean = withContext(Dispatchers.IO) {
        val paints = Paints()
        val lines = buildLines(text, paints)
        val doc = PdfDocument()
        var pageNo = 1
        var page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, pageNo).create())
        var canvas = page.canvas
        var y = MARGIN
        var index = 0
        var pageOpen = true
        val bottom = PAGE_H - MARGIN

        try {
            while (index < lines.size) {
                if (y + LINE_H > bottom && index < lines.size) {
                    doc.finishPage(page)
                    pageOpen = false
                    if (pageNo >= MAX_PAGES) break
                    pageNo++
                    page = doc.startPage(
                        PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, pageNo).create()
                    )
                    canvas = page.canvas
                    y = MARGIN
                    pageOpen = true
                }
                val line = lines[index++]
                if (line.code && line.text.isNotBlank()) {
                    canvas.drawRect(
                        MARGIN - 4f, y - 12f, PAGE_W - MARGIN + 4f, y + 3f, paints.band
                    )
                }
                canvas.drawText(line.text, MARGIN, y, line.paint)
                y += LINE_H
            }
            if (pageOpen) doc.finishPage(page)

            val out = context.contentResolver.openOutputStream(uri, "wt")
                ?: throw FileNotFoundException(uri.toString())
            out.use { stream ->
                doc.writeTo(stream)
                stream.flush()
            }
            index < lines.size
        } finally {
            doc.close()
        }
    }

    private class Paints {
        val normal = make(11f)
        val bold = make(11f, bold = true)
        val code = make(10f, mono = true)
        val quote = make(11f, italic = true)
        val h1 = make(18f, bold = true)
        val h2 = make(15f, bold = true)
        val h3 = make(13f, bold = true)
        val band = Paint().apply { color = Color.rgb(235, 235, 235); style = Paint.Style.FILL }

        private fun make(size: Float, bold: Boolean = false, italic: Boolean = false, mono: Boolean = false) =
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.BLACK
                textSize = size
                typeface = when {
                    mono -> Typeface.MONOSPACE
                    bold -> Typeface.DEFAULT_BOLD
                    italic -> Typeface.create(Typeface.DEFAULT, Typeface.ITALIC)
                    else -> Typeface.DEFAULT
                }
            }
    }

    /** Ubah baris teks menjadi baris siap gambar, termasuk pembungkusan dan gaya Markdown. */
    private fun buildLines(text: String, p: Paints): List<DrawLine> {
        val out = ArrayList<DrawLine>()
        val width = PAGE_W - 2 * MARGIN
        var inCode = false
        val source = text.replace("\r\n", "\n").replace('\r', '\n')

        for (raw in source.split('\n')) {
            val line = raw.trimEnd()
            val fence = line.trimStart().startsWith("```") || line.trimStart().startsWith("~~~")
            if (fence) {
                inCode = !inCode
                continue
            }
            val heading = Regex("^ {0,3}(#{1,3})[ \\t]+(.*)$").matchEntire(line)
            val paint = when {
                inCode -> p.code
                heading != null -> when (heading.groupValues[1].length) {
                    1 -> p.h1
                    2 -> p.h2
                    else -> p.h3
                }
                line.trimStart().startsWith(">") -> p.quote
                else -> p.normal
            }
            val body = when {
                heading != null -> heading.groupValues[2]
                inCode -> line
                else -> line
            }
            for (piece in wrap(body, paint, width)) {
                out.add(DrawLine(piece, paint, inCode))
            }
        }
        return out
    }

    /** Potong baris panjang pada spasi terakhir yang masih muat. */
    private fun wrap(text: String, paint: Paint, width: Float): List<String> {
        if (text.isEmpty()) return listOf("")
        val result = ArrayList<String>()
        var rest = text
        while (rest.isNotEmpty()) {
            val fit = paint.breakText(rest, true, width, null)
            if (fit <= 0) {
                result.add(rest.take(1))
                rest = rest.drop(1)
                continue
            }
            val chunk = rest.take(fit)
            val space = chunk.lastIndexOf(' ')
            val cut = if (space > 0 && rest.length > fit) space else fit
            result.add(rest.substring(0, cut).trimEnd())
            rest = rest.substring(cut).dropWhile { it == ' ' }
        }
        return result.ifEmpty { listOf("") }
    }
}
