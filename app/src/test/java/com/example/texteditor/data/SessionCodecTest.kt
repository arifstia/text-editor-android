package com.example.texteditor.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionCodecTest {

    private val drafts = mapOf(
        "lama" to "isi lama",
        "baru" to "isi baru",
        "ada" to "isi ada",
    )

    private fun readDraft(id: String) = drafts[id]

    @Test
    fun sesiLamaTanpaKunciBaruDibacaDenganNilaiBawaan() {
        val raw = """
            {"active":"baru","tabs":[
              {"id":"lama","uri":null,"name":null,"dirty":true,"crlf":false,
               "selStart":1,"selEnd":2,"scroll":3},
              {"id":"baru","uri":"content://dokumen/1","name":"catatan.md","dirty":false,
               "crlf":true,"selStart":0,"selEnd":0,"scroll":5,
               "lang":"markdown","langManual":true,"view":"split","previewScroll":44}
            ]}
        """.trimIndent()

        val session = SessionCodec.parse(raw, ::readDraft)!!
        assertEquals("baru", session.activeId)
        assertEquals(2, session.tabs.size)

        val old = session.tabs[0]
        assertEquals("lama", old.id)
        assertEquals(1, old.untitledNo)
        assertEquals("isi lama", old.text)
        assertNull(old.uri)
        assertNull(old.name)
        assertEquals("edit", old.viewMode)
        assertEquals(0, old.previewScroll)
        assertEquals("plain", old.language)
        assertFalse(old.langManual)

        val new = session.tabs[1]
        assertEquals("isi baru", new.text)
        assertEquals("content://dokumen/1", new.uri)
        assertEquals("catatan.md", new.name)
        assertEquals("split", new.viewMode)
        assertEquals(44, new.previewScroll)
        assertEquals("markdown", new.language)
        assertTrue(new.langManual)
        assertTrue(new.crlf)
    }

    @Test
    fun putaranEncodeParseMempertahankanSemuaField() {
        val snapshot = TabSnapshot(
            id = "t1",
            untitledNo = 7,
            text = null, // isi tidak ikut di JSON; dibaca dari berkas draf
            uri = null,
            name = null,
            dirty = true,
            crlf = true,
            selStart = 4,
            selEnd = 9,
            scroll = 120,
            language = "json",
            langManual = true,
            viewMode = "preview",
            previewScroll = 33,
        )

        val encoded = SessionCodec.encode(listOf(snapshot), "t1")
        val restored = SessionCodec.parse(encoded) { "dari draf" }!!.tabs.single()

        assertEquals("t1", restored.id)
        assertEquals(7, restored.untitledNo)
        assertEquals("dari draf", restored.text)
        assertEquals(true, restored.dirty)
        assertEquals(true, restored.crlf)
        assertEquals(4, restored.selStart)
        assertEquals(9, restored.selEnd)
        assertEquals(120, restored.scroll)
        assertEquals("json", restored.language)
        assertTrue(restored.langManual)
        assertEquals("preview", restored.viewMode)
        assertEquals(33, restored.previewScroll)
        assertNull(restored.uri)
        assertNull(restored.name)
    }

    @Test
    fun tabTanpaBerkasDrafDilewati() {
        val raw = """{"active":"ada","tabs":[{"id":"ada"},{"id":"hilang"}]}"""
        val session = SessionCodec.parse(raw, ::readDraft)!!
        assertEquals(1, session.tabs.size)
        assertEquals("ada", session.tabs.single().id)
        assertEquals("ada", session.activeId)
    }

    @Test
    fun jsonRusakMengembalikanNull() {
        assertNull(SessionCodec.parse("{", ::readDraft))
        assertNull(SessionCodec.parse("""{"tabs":"bukan array"}""", ::readDraft))
    }
}
