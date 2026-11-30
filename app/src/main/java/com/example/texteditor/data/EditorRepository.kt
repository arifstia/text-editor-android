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
import org.json.JSONArray
import org.json.JSONObject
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
        val arr = JSONArray()
        for (t in tabs) {
            arr.put(
                JSONObject()
                    .put("id", t.id)
                    .put("untitledNo", t.untitledNo)
                    .put("uri", t.uri ?: JSONObject.NULL)
                    .put("name", t.name ?: JSONObject.NULL)
                    .put("dirty", t.dirty)
                    .put("crlf", t.crlf)
                    .put("selStart", t.selStart)
                    .put("selEnd", t.selEnd)
                    .put("scroll", t.scroll)
                    .put("lang", t.language)
                    .put("langManual", t.langManual)
                    .put("view", t.viewMode)
                    .put("previewScroll", t.previewScroll)
            )
        }
        val json = JSONObject().put("active", activeId).put("tabs", arr).toString()
        store.edit { it[Keys.SESSION] = json }
    }

    suspend fun loadSession(): Session? {
        val raw = store.data.first()[Keys.SESSION] ?: return null
        return withContext(Dispatchers.IO) {
            try {
                val root = JSONObject(raw)
                val arr = root.getJSONArray("tabs")
                val tabs = ArrayList<DraftTab>()
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val id = o.getString("id")
                    val file = File(dir, "draft_$id.txt")
                    if (!file.exists()) continue
                    tabs.add(
                        DraftTab(
                            id = id,
                            untitledNo = o.optInt("untitledNo", 1),
                            text = file.readText(),
                            uri = if (o.isNull("uri")) null else o.getString("uri"),
                            name = if (o.isNull("name")) null else o.getString("name"),
                            dirty = o.optBoolean("dirty"),
                            crlf = o.optBoolean("crlf"),
                            selStart = o.optInt("selStart"),
                            selEnd = o.optInt("selEnd"),
                            scroll = o.optInt("scroll"),
                            language = o.optString("lang", "plain"),
                            langManual = o.optBoolean("langManual"),
                            viewMode = o.optString("view", "edit"),
                            previewScroll = o.optInt("previewScroll"),
                        )
                    )
                }
                Session(tabs, root.optString("active").ifEmpty { null })
            } catch (_: Exception) {
                null
            }
        }
    }
}
