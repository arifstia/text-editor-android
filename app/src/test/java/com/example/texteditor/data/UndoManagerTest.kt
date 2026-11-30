package com.example.texteditor.data

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UndoManagerTest {

    private fun value(text: String, cursor: Int = text.length) =
        TextFieldValue(text, TextRange(cursor))

    @Test
    fun undoDanRedoMengembalikanTeksSertaSeleksi() {
        val manager = UndoManager()
        val before = value("abc", 3)
        val after = value("abcd", 4)
        manager.record(before, after, now = 1_000)

        assertTrue(manager.canUndo)
        assertFalse(manager.canRedo)

        val undone = manager.undo(after)!!
        assertEquals("abc", undone.text)
        assertEquals(3, undone.selection.start)
        assertTrue(manager.canRedo)

        val redone = manager.redo(undone)!!
        assertEquals("abcd", redone.text)
        assertEquals(4, redone.selection.start)
    }

    @Test
    fun ketikanBerurutanDigabungSatuLangkah() {
        val manager = UndoManager()
        val a = value("a")
        val b = value("ab")
        val c = value("abc")
        manager.record(a, b, now = 1_000)
        manager.record(b, c, now = 1_500)

        assertEquals("a", manager.undo(c)!!.text)
        assertFalse(manager.canUndo)
    }

    @Test
    fun jedaLebihDariSatuDetikMembuatLangkahBaru() {
        val manager = UndoManager()
        val a = value("a")
        val b = value("ab")
        val c = value("abc")
        manager.record(a, b, now = 1_000)
        manager.record(b, c, now = 2_500)

        assertEquals("ab", manager.undo(c)!!.text)
        assertEquals("a", manager.undo(value("ab"))!!.text)
    }

    @Test
    fun hapusMundurBerurutanDigabungSatuLangkah() {
        val manager = UndoManager()
        val a = value("abc")
        val b = value("ab", 2)
        val c = value("a", 1)
        manager.record(a, b, now = 1_000)
        manager.record(b, c, now = 1_100)

        val undone = manager.undo(c)!!
        assertEquals("abc", undone.text)
        assertFalse(manager.canUndo)
    }

    @Test
    fun suntinganBaruMenghapusRiwayatRedo() {
        val manager = UndoManager()
        manager.record(value("a"), value("ab"), now = 1_000)
        manager.undo(value("ab"))
        assertTrue(manager.canRedo)

        manager.record(value("a"), value("ax"), now = 5_000)
        assertFalse(manager.canRedo)
        assertNull(manager.redo(value("ax")))
    }

    @Test
    fun riwayatTidakMelebihiBatas() {
        val manager = UndoManager(limit = 2)
        manager.record(value(""), value("a"), now = 0)
        manager.record(value("a"), value("ab"), now = 2_000)
        manager.record(value("ab"), value("abc"), now = 4_000)

        assertEquals("ab", manager.undo(value("abc"))!!.text)
        assertEquals("a", manager.undo(value("ab"))!!.text)
        assertFalse(manager.canUndo)
    }

    @Test
    fun clearMengosongkanUndoDanRedo() {
        val manager = UndoManager()
        manager.record(value("a"), value("ab"), now = 1_000)
        manager.undo(value("ab"))
        manager.clear()

        assertFalse(manager.canUndo)
        assertFalse(manager.canRedo)
        assertNull(manager.undo(value("a")))
        assertNull(manager.redo(value("a")))
    }
}
