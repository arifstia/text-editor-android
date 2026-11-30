package com.example.texteditor.data

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue

/**
 * Riwayat undo/redo berbasis selisih (diff), bukan salinan seluruh teks,
 * sehingga hemat memori untuk file besar. Ketikan berurutan digabung jadi satu langkah.
 */
class UndoManager(private val limit: Int = 100) {

    private class Edit(
        var start: Int,
        var removed: String,
        var inserted: String,
        val selBefore: TextRange,
        var selAfter: TextRange,
        var time: Long,
    )

    private val undoStack = ArrayDeque<Edit>()
    private val redoStack = ArrayDeque<Edit>()

    val canUndo: Boolean get() = undoStack.isNotEmpty()
    val canRedo: Boolean get() = redoStack.isNotEmpty()

    fun clear() {
        undoStack.clear()
        redoStack.clear()
    }

    /** Catat perubahan dari [old] ke [new]. */
    fun record(old: TextFieldValue, new: TextFieldValue, now: Long = System.currentTimeMillis()) {
        val a = old.text
        val b = new.text
        val max = minOf(a.length, b.length)
        var p = 0
        while (p < max && a[p] == b[p]) p++
        var s = 0
        while (s < max - p && a[a.length - 1 - s] == b[b.length - 1 - s]) s++
        val removed = a.substring(p, a.length - s)
        val inserted = b.substring(p, b.length - s)

        redoStack.clear()

        val last = undoStack.lastOrNull()
        if (last != null && now - last.time < 1000) {
            // Gabungkan ketikan berurutan
            if (last.removed.isEmpty() && removed.isEmpty() &&
                p == last.start + last.inserted.length && inserted.none { it == '\n' }
            ) {
                last.inserted += inserted
                last.selAfter = new.selection
                last.time = now
                return
            }
            // Gabungkan hapus mundur (backspace) berurutan
            if (last.inserted.isEmpty() && inserted.isEmpty() && p + removed.length == last.start) {
                last.start = p
                last.removed = removed + last.removed
                last.selAfter = new.selection
                last.time = now
                return
            }
        }
        undoStack.addLast(Edit(p, removed, inserted, old.selection, new.selection, now))
        while (undoStack.size > limit) undoStack.removeFirst()
    }

    fun undo(current: TextFieldValue): TextFieldValue? {
        val e = undoStack.removeLastOrNull() ?: return null
        if (e.start + e.inserted.length > current.text.length) {
            clear(); return null
        }
        redoStack.addLast(e)
        val t = current.text.replaceRange(e.start, e.start + e.inserted.length, e.removed)
        return TextFieldValue(t, e.selBefore.clampTo(t.length))
    }

    fun redo(current: TextFieldValue): TextFieldValue? {
        val e = redoStack.removeLastOrNull() ?: return null
        if (e.start + e.removed.length > current.text.length) {
            clear(); return null
        }
        undoStack.addLast(e)
        val t = current.text.replaceRange(e.start, e.start + e.removed.length, e.inserted)
        return TextFieldValue(t, e.selAfter.clampTo(t.length))
    }

    private fun TextRange.clampTo(len: Int) = TextRange(start.coerceIn(0, len), end.coerceIn(0, len))
}
