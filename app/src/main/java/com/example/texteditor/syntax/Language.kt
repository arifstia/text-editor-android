package com.example.texteditor.syntax

import androidx.annotation.StringRes
import com.example.texteditor.R

/** Bahasa yang didukung syntax highlighting. */
enum class Language(val id: String, @StringRes val labelRes: Int, val extensions: Set<String>) {
    PLAIN("plain", R.string.lang_plain, setOf("txt", "text", "log")),
    KOTLIN("kotlin", R.string.lang_kotlin, setOf("kt", "kts")),
    JAVA("java", R.string.lang_java, setOf("java")),
    JSON("json", R.string.lang_json, setOf("json", "jsonc", "geojson")),
    XML("xml", R.string.lang_xml, setOf("xml", "html", "htm", "xhtml", "svg", "xsd", "plist")),
    CSS("css", R.string.lang_css, setOf("css")),
    JAVASCRIPT("javascript", R.string.lang_javascript, setOf("js", "mjs", "cjs", "jsx")),
    PYTHON("python", R.string.lang_python, setOf("py", "pyw")),
    MARKDOWN("markdown", R.string.lang_markdown, setOf("md", "markdown", "mdown"));

    companion object {
        /** Deteksi bahasa dari ekstensi nama file. */
        fun fromFileName(name: String?): Language {
            val ext = name?.substringAfterLast('.', "")?.lowercase().orEmpty()
            return entries.firstOrNull { ext in it.extensions } ?: PLAIN
        }

        fun fromId(id: String?): Language = entries.firstOrNull { it.id == id } ?: PLAIN
    }
}
