package com.example.texteditor.find

/**
 * Pencarian dan penggantian murni Kotlin, tanpa bergantung pada Android atau ViewModel.
 * Dipisah supaya perilakunya bisa diuji langsung di JVM.
 */
object FindEngine {

    /** Supaya daftar hasil tidak membesar tanpa batas pada dokumen besar. */
    const val MAX_MATCHES = 10_000

    /** Query diperlakuan sebagai teks biasa, bukan pola regex. */
    fun regex(query: String, caseSensitive: Boolean, wholeWord: Boolean): Regex {
        var pattern = Regex.escape(query)
        if (wholeWord) pattern = "(?<!\\w)$pattern(?!\\w)"
        return Regex(pattern, if (caseSensitive) emptySet() else setOf(RegexOption.IGNORE_CASE))
    }

    fun findAll(
        text: String,
        query: String,
        caseSensitive: Boolean,
        wholeWord: Boolean,
    ): List<IntRange> {
        if (query.isEmpty()) return emptyList()
        val out = ArrayList<IntRange>()
        for (m in regex(query, caseSensitive, wholeWord).findAll(text)) {
            out.add(m.range)
            if (out.size >= MAX_MATCHES) break
        }
        return out
    }

    /**
     * Ganti semua kecocokan. Pengganti diperlakukan literal, jadi '$' tidak dibaca
     * sebagai referensi grup seperti pada Regex.replace biasa.
     */
    fun replaceAll(
        text: String,
        query: String,
        replacement: String,
        caseSensitive: Boolean,
        wholeWord: Boolean,
    ): Pair<String, Int> {
        if (query.isEmpty()) return text to 0
        var count = 0
        val result = regex(query, caseSensitive, wholeWord).replace(text) {
            count++
            replacement
        }
        return result to count
    }

    /** Ganti satu rentang hasil; dipakai tombol "Ganti". */
    fun replaceAt(text: String, range: IntRange, replacement: String): String? {
        if (range.first < 0 || range.last >= text.length) return null
        return text.replaceRange(range.first, range.last + 1, replacement)
    }
}
