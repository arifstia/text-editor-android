package com.example.texteditor.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File

private val Context.dataStore by preferencesDataStore(name = "editor_prefs")

/** Menyimpan pengaturan (DataStore) dan sesi tab: metadata JSON + satu file draf per tab. */
class EditorRepository(private val context: Context) {

    private object Keys {
        val FONT = intPreferencesKey("font_size")
        val THEME = stringPreferencesKey("theme")
        val WRAP = booleanPreferencesKey("word_wrap")
        val LINES = booleanPreferencesKey("line_numbers")
        val SESSION = stringPreferencesKey("session_v2")
    }

    private val store = context.dataStore
    private val dir get() = context.filesDir

    val settings: Flow<AppSettings> = store.data.map { p ->
        AppSettings(
            fontSize = p[Keys.FONT] ?: 14,
            theme = runCatching { ThemeMode.valueOf(p[Keys.THEME] ?: "SYSTEM") }.getOrDefault(ThemeMode.SYSTEM),
            wordWrap = p[Keys.WRAP] ?: false,
            showLineNumbers = p[Keys.LINES] ?: true,
        )
    }

    suspend fun setFontSize(v: Int) { store.edit { it[Keys.FONT] = v } }
    suspend fun setTheme(v: ThemeMode) { store.edit { it[Keys.THEME] = v.name } }
    suspend fun setWordWrap(v: Boolean) { store.edit { it[Keys.WRAP] = v } }
    suspend fun setShowLineNumbers(v: Boolean) { store.edit { it[Keys.LINES] = v } }

    suspend fun saveSession(tabs: List<TabSnapshot>, activeId: String) {
        withContext(Dispatchers.IO) {
            // Tulis hanya isi tab yang berubah (atomik via file sementara)
            for (t in tabs) {
                val text = t.text ?: continue
                val tmp = File(dir, "draft_${t.id}.tmp")
                tmp.writeText(text)
                tmp.renameTo(File(dir, "draft_${t.id}.txt"))
            }
            // Hapus draf milik tab yang sudah ditutup (termasuk draf format lama)
            val keep = tabs.map { "draft_${it.id}.txt" }.toSet()
            dir.listFiles()?.forEach { f ->
                val n = f.name
                val isDraft = n == "draft.txt" || (n.startsWith("draft_") && (n.endsWith(".txt") || n.endsWith(".tmp")))
                if (isDraft && n !in keep) f.delete()
            }
        }
        store.edit { it[Keys.SESSION] = SessionCodec.encode(tabs, activeId) }
    }

    suspend fun loadSession(): Session? {
        val raw = store.data.first()[Keys.SESSION] ?: return null
        return withContext(Dispatchers.IO) {
            SessionCodec.parse(raw) { id ->
                val file = File(dir, "draft_$id.txt")
                if (file.exists()) file.readText() else null
            }
        }
    }
}
