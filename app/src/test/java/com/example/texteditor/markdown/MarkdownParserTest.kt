package com.example.texteditor.markdown

import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MarkdownParserTest {

    @Test
    fun headingMembacaLevelDanMembuangPagarAkhir() {
        val doc = MarkdownParser.parse("# Judul\n\n## Bagian ##\n\n###### Kecil")
        val headings = doc.blocks.filterIsInstance<MdBlock.Heading>()

        assertEquals(listOf(1, 2, 6), headings.map { it.level })
        assertEquals("Judul", headings[0].text.text)
        assertEquals("Bagian", headings[1].text.text)
        assertEquals("Kecil", headings[2].text.text)
    }

    @Test
    fun barisBersambungJadiSatuParagraf() {
        val doc = MarkdownParser.parse("baris satu\nbaris dua\n\nbaris tiga")
        val paragraphs = doc.blocks.filterIsInstance<MdBlock.Paragraph>()

        assertEquals(2, paragraphs.size)
        assertEquals("baris satu baris dua", paragraphs[0].text.text)
        assertEquals("baris tiga", paragraphs[1].text.text)
    }

    @Test
    fun crlfDinormalisasiSebelumDiurai() {
        val doc = MarkdownParser.parse("# A\r\n\r\nB\r\nC")
        assertEquals(2, doc.blocks.size)
        assertEquals("B C", (doc.blocks[1] as MdBlock.Paragraph).text.text)
    }

    @Test
    fun keduaJenisFenceMenghasilkanBlokKode() {
        val doc = MarkdownParser.parse(
            "awal\n\n```kotlin\nfun a() {}\n```\n\n~~~\n~x~\n~~~\n\nakhir"
        )
        val codes = doc.blocks.filterIsInstance<MdBlock.Code>()

        assertEquals(2, codes.size)
        assertEquals("kotlin", codes[0].language)
        assertTrue(codes[0].code.contains("fun a() {}"))
        assertNull(codes[1].language)
        assertTrue(codes[1].code.contains("~x~"))
        assertEquals("akhir", (doc.blocks.last() as MdBlock.Paragraph).text.text)
    }

    @Test
    fun kutipanBeberapaBarisDigabung() {
        val doc = MarkdownParser.parse("> satu\n> dua\n\nteks")
        val quote = doc.blocks.filterIsInstance<MdBlock.Quote>().single()
        assertEquals("satu dua", quote.text.text)
    }

    @Test
    fun daftarBiasaDanBernomorDibedakan() {
        val doc = MarkdownParser.parse("- pertama\n- kedua\n\n1. satu\n2. dua")
        val items = doc.blocks.filterIsInstance<MdBlock.ListItem>()

        assertEquals(4, items.size)
        assertEquals(listOf(false, false, true, true), items.map { it.ordered })
        assertEquals(listOf("pertama", "kedua", "satu", "dua"), items.map { it.text.text })
    }

    @Test
    fun tabelMenyimpanPerataanDanPipeTereskap() {
        val doc = MarkdownParser.parse("| A | B |\n| :--- | ---: |\n| x \\| y | z |")
        val table = doc.blocks.filterIsInstance<MdBlock.Table>().single()

        assertEquals(listOf("A", "B"), table.header.map { it.text })
        assertEquals(listOf(0, 2), table.align)
        assertEquals(1, table.rows.size)
        assertEquals(listOf("x | y", "z"), table.rows[0].map { it.text })
    }

    @Test
    fun gayaInlineDanTautanTertanamDiAnnotatedString() {
        val text = (MarkdownParser.parse(
            "**tebal** _miring_ ~~core~~ `kode` [tautan](https://example.com) <https://x.org>"
        ).blocks.first() as MdBlock.Paragraph).text

        assertEquals("tebal miring core kode tautan https://x.org", text.text)
        // Parser menulis gaya per karakter, jadi kumpulkan potongan yang sama gayanya.
        fun styled(predicate: (androidx.compose.ui.text.SpanStyle) -> Boolean) =
            text.spanStyles.filter { predicate(it.item) }
                .joinToString("") { text.subSequence(it.start, it.end).text }

        assertEquals("tebal", styled { it.fontWeight == FontWeight.Bold })
        assertEquals("miring", styled { it.fontStyle == FontStyle.Italic })
        assertEquals("core", styled { it.textDecoration == TextDecoration.LineThrough })
        assertEquals("kode", styled { it.fontFamily == FontFamily.Monospace })

        val urls = text.getLinkAnnotations(0, text.length).map { (it.item as LinkAnnotation.Url).url }
        assertEquals(listOf("https://example.com", "https://x.org"), urls)
    }

    @Test
    fun backtickBerulangMembungkusKodeDenganBacktickTunggal() {
        val text = (MarkdownParser.parse("``a ` b``").blocks.first() as MdBlock.Paragraph).text
        assertEquals("a ` b", text.text)
        assertTrue(text.spanStyles.any { it.item.fontFamily == FontFamily.Monospace })
    }

    @Test
    fun garisHorizontalDikenal() {
        val doc = MarkdownParser.parse("---\n\n***\n\n___")
        assertEquals(3, doc.blocks.count { it == MdBlock.Rule })
    }

    @Test
    fun dokumenPanjangDipotongDanDitandai() {
        val doc = MarkdownParser.parse("a".repeat(MarkdownParser.MAX_CHARS + 50))
        assertTrue(doc.truncated)
        assertEquals(MarkdownParser.MAX_CHARS, (doc.blocks.single() as MdBlock.Paragraph).text.text.length)
    }

    @Test
    fun dokumenKosongTidakMenghasilkanBlok() {
        val doc = MarkdownParser.parse("")
        assertTrue(doc.blocks.isEmpty())
        assertFalse(doc.truncated)
    }
}
