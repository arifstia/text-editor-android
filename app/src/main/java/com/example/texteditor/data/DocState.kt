package com.example.texteditor.data

import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.input.TextFieldValue
import com.example.texteditor.markdown.MdDocument
import com.example.texteditor.syntax.Highlight
import com.example.texteditor.syntax.Language
import kotlinx.coroutines.Job
import java.util.UUID

/**
 * State satu tab: isi teks (termasuk kursor), file, status belum disimpan,
 * riwayat undo/redo sendiri, posisi scroll, dan mode tampilan Markdown.
 */
class DocState(
    var id: String = UUID.randomUUID().toString(),
    var untitledNo: Int,
) {
    var text by mutableStateOf(TextFieldValue(""))
    var fileUri by mutableStateOf<Uri?>(null)
    var fileName by mutableStateOf<String?>(null)
    var dirty by mutableStateOf(false)
    var crlf by mutableStateOf(false)
    var canUndo by mutableStateOf(false)
    var canRedo by mutableStateOf(false)

    val undo = UndoManager(limit = 100)

    // Syntax highlighting
    var language by mutableStateOf(Language.PLAIN)
    var languageManual: Boolean = false
    var highlight by mutableStateOf<Highlight?>(null)
    var highlightOff by mutableStateOf(false) // true jika dimatikan karena file terlalu besar
    var highlightJob: Job? = null

    // Pratinjau Markdown
    var viewMode by mutableStateOf(ViewMode.EDIT)
    var preview by mutableStateOf<MdDocument?>(null)
    var previewJob: Job? = null

    /** Posisi scroll editor dan pratinjau. Tidak memicu recompose setiap frame. */
    var scroll: Int = 0
    var previewScroll: Int = 0

    /** Naik setiap isi teks berubah; dipakai agar autosave hanya menulis tab yang berubah. */
    var version: Int = 0
    var draftVersion: Int = -1

    fun syncUndoFlags() {
        canUndo = undo.canUndo
        canRedo = undo.canRedo
    }
}
