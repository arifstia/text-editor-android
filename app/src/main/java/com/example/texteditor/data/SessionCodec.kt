package com.example.texteditor.data

import org.json.JSONArray
import org.json.JSONObject

/**
 * Ubah sesi tab ke dan dari JSON. Sengaja dipisah dari DataStore dan File supaya
 * kompatibilitas format lama bisa diuji tanpa perangkat.
 */
object SessionCodec {

    fun encode(tabs: List<TabSnapshot>, activeId: String): String {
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
        return JSONObject().put("active", activeId).put("tabs", arr).toString()
    }

    /**
     * [readDraft] mengembalikan isi draf untuk id tab, atau null bila berkasnya tidak ada.
     * Kunci yang belum ada di sesi lama dibaca dengan nilai bawaan.
     */
    fun parse(raw: String, readDraft: (String) -> String?): Session? = try {
        val root = JSONObject(raw)
        val arr = root.getJSONArray("tabs")
        val tabs = ArrayList<DraftTab>()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val id = o.getString("id")
            val text = readDraft(id) ?: continue
            tabs.add(
                DraftTab(
                    id = id,
                    untitledNo = o.optInt("untitledNo", 1),
                    text = text,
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
