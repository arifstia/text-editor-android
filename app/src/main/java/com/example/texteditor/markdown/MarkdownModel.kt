package com.example.texteditor.markdown

import androidx.compose.ui.text.AnnotatedString

/** Hasil uraian satu dokumen Markdown. Tiap blok sudah siap dirender. */
data class MdDocument(
    val blocks: List<MdBlock>,
    val truncated: Boolean = false,
)

/** Blok-blok yang dikenal pratinjau. Teks inline sudah memuat style dan tautan. */
sealed interface MdBlock {
    data class Heading(val level: Int, val text: AnnotatedString) : MdBlock
    data class Paragraph(val text: AnnotatedString) : MdBlock
    data class Code(val language: String?, val code: String) : MdBlock
    data class Quote(val text: AnnotatedString) : MdBlock
    data class ListItem(
        val ordered: Boolean,
        val marker: String,
        val indent: Int,
        val text: AnnotatedString,
    ) : MdBlock

    data object Rule : MdBlock

    data class Table(
        val header: List<AnnotatedString>,
        val align: List<Int>,
        val rows: List<List<AnnotatedString>>,
    ) : MdBlock
}
