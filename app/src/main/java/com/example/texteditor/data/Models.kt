package com.example.texteditor.data

import java.io.IOException

enum class ThemeMode { SYSTEM, LIGHT, DARK }

/** Cara tampil dokumen: teks saja, pratinjau saja, atau keduanya berdampingan. */
enum class ViewMode(val id: String) {
    EDIT("edit"),
    PREVIEW("preview"),
    SPLIT("split"),
    ;

    companion object {
        fun fromId(id: String?): ViewMode = entries.firstOrNull { it.id == id } ?: EDIT
    }
}

/** Pengaturan aplikasi yang disimpan di DataStore. */
data class AppSettings(
    val fontSize: Int = 14,
    val theme: ThemeMode = ThemeMode.SYSTEM,
    val wordWrap: Boolean = false,
    val showLineNumbers: Boolean = true,
)

/** Satu tab yang dipulihkan dari sesi sebelumnya. Teks memakai line ending LF. */
data class DraftTab(
    val id: String,
    val untitledNo: Int = 1,
    val text: String,
    val uri: String?,
    val name: String?,
    val dirty: Boolean,
    val crlf: Boolean,
    val selStart: Int,
    val selEnd: Int,
    val scroll: Int,
    val language: String = "plain",
    val langManual: Boolean = false,
    val viewMode: String = "edit",
    val previewScroll: Int = 0,
)

/** Ringkasan satu tab untuk disimpan. [text] null berarti isi draf belum berubah. */
data class TabSnapshot(
    val id: String,
    val untitledNo: Int = 1,
    val text: String?,
    val uri: String?,
    val name: String?,
    val dirty: Boolean,
    val crlf: Boolean,
    val selStart: Int,
    val selEnd: Int,
    val scroll: Int,
    val language: String = "plain",
    val langManual: Boolean = false,
    val viewMode: String = "edit",
    val previewScroll: Int = 0,
)

data class Session(val tabs: List<DraftTab>, val activeId: String?)

class FileTooLargeException : IOException("File terlalu besar")
class InvalidEncodingException : IOException("Encoding tidak didukung")
