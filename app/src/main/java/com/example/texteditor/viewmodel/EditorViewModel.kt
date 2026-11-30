package com.example.texteditor.viewmodel

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.annotation.StringRes
import androidx.core.content.IntentCompat
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.texteditor.R
import com.example.texteditor.data.AppSettings
import com.example.texteditor.data.DocState
import com.example.texteditor.data.EditorRepository
import com.example.texteditor.data.FileHandler
import com.example.texteditor.data.FileTooLargeException
import com.example.texteditor.data.InvalidEncodingException
import com.example.texteditor.data.DraftTab
import com.example.texteditor.data.TabSnapshot
import com.example.texteditor.syntax.Highlight
import com.example.texteditor.syntax.Language
import com.example.texteditor.syntax.Tokenizer
import com.example.texteditor.data.ThemeMode
import com.example.texteditor.data.ViewMode
import com.example.texteditor.export.PdfExporter
import com.example.texteditor.markdown.MarkdownParser
import com.example.texteditor.markdown.MdDocument
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.FileNotFoundException
import java.io.IOException

/** Event satu kali yang ditangani UI (membuka picker, keluar). */
sealed interface UiEvent {
    data object LaunchOpen : UiEvent
    data class LaunchSaveAs(val suggestedName: String) : UiEvent
    data class LaunchExportPdf(val suggestedName: String) : UiEvent
    data object Exit : UiEvent
}

data class FindState(
    val visible: Boolean = false,
    val query: String = "",
    val replacement: String = "",
    val caseSensitive: Boolean = false,
    val wholeWord: Boolean = false,
    val matches: List<IntRange> = emptyList(),
    val current: Int = -1,
)

class EditorViewModel(app: Application) : AndroidViewModel(app) {

    companion object {
        const val MAX_TABS = 20
        const val HIGHLIGHT_LIMIT = 200_000 // karakter; di atas ini highlight dimatikan
    }

    private val repo = EditorRepository(app)
    private val files = FileHandler(app)
    private val pdf = PdfExporter(app)

    val settings: StateFlow<AppSettings> =
        repo.settings.stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())

    // ---- Tab ----
    val tabs = mutableStateListOf<DocState>()
    var activeId by mutableStateOf("")
        private set
    private var untitledCounter = 0

    val active: DocState get() = tabs.firstOrNull { it.id == activeId } ?: tabs.first()

    // Pintasan ke state tab aktif agar UI tetap sederhana
    val text: TextFieldValue get() = active.text
    val fileName: String? get() = active.fileName
    val dirty: Boolean get() = active.dirty
    val crlf: Boolean get() = active.crlf
    val canUndo: Boolean get() = active.canUndo
    val canRedo: Boolean get() = active.canRedo
    val anyDirty: Boolean get() = tabs.any { it.dirty }
    val viewMode: ViewMode get() = active.viewMode
    val preview: MdDocument? get() = active.preview

    /** Tab yang sedang menunggu keputusan pengguna (dialog simpan/buang). */
    var pendingDoc by mutableStateOf<DocState?>(null)
        private set

    var find by mutableStateOf(FindState())
        private set

    /** Bertambah setiap kali editor perlu menggulir ke posisi seleksi (hasil pencarian). */
    var scrollTick by mutableIntStateOf(0)
        private set

    private val _events = MutableSharedFlow<UiEvent>(extraBufferCapacity = 8)
    val events: SharedFlow<UiEvent> = _events.asSharedFlow()
    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    private var afterSave: (() -> Unit)? = null
    private var saveAsTargetId: String? = null
    private var pdfTargetId: String? = null
    private var pendingIntent: Intent? = null
    private var autosaveJob: Job? = null
    private var findJob: Job? = null
    private var ready = false // mencegah menimpa sesi sebelum pemulihan selesai

    // Antrean penutupan tab (untuk "Tutup", "Tutup Lainnya", "Tutup Semua", dan keluar)
    private val closeQueue = ArrayDeque<String>()
    private var exitAfterClose = false
    private var activateAfterClose: String? = null

    init {
        val first = newDoc()
        tabs.add(first)
        activeId = first.id

        viewModelScope.launch {
            val session = runCatching { repo.loadSession() }.getOrNull()
            if (session != null && session.tabs.isNotEmpty()) {
                tabs.clear()
                for (d in session.tabs) {
                    val doc = newDoc().restoreFrom(d)
                    tabs.add(doc)
                    scheduleHighlight(doc, immediate = true)
                    schedulePreview(doc, immediate = true)
                }
                activeId = tabs.firstOrNull { it.id == session.activeId }?.id ?: tabs.first().id
                if (tabs.any { it.dirty }) msg(R.string.msg_draft_restored)
            }
            ready = true
            // Intent yang datang lebih awal diproses setelah sesi selesai dipulihkan.
            pendingIntent?.let { dispatchIntent(it) }
            pendingIntent = null
        }
    }

    private fun newDoc(): DocState = DocState(untitledNo = ++untitledCounter)

    private fun DocState.restoreFrom(d: DraftTab): DocState {
        // Pertahankan id lama agar file draf tetap cocok.
        id = d.id
        untitledNo = d.untitledNo
        untitledCounter = maxOf(untitledCounter, d.untitledNo)
        val len = d.text.length
        text = TextFieldValue(d.text, TextRange(d.selStart.coerceIn(0, len), d.selEnd.coerceIn(0, len)))
        fileUri = d.uri?.let { Uri.parse(it) }
        fileName = d.name
        dirty = d.dirty
        crlf = d.crlf
        scroll = d.scroll
        languageManual = d.langManual
        language = if (d.langManual) Language.fromId(d.language) else Language.fromFileName(d.name)
        viewMode = ViewMode.fromId(d.viewMode)
        previewScroll = d.previewScroll
        version = 0
        draftVersion = 0 // isi draf sudah sesuai dengan keadaan ini
        syncUndoFlags()
        return this
    }

    // ---- Penyuntingan (selalu pada tab aktif) ----
    fun onTextChange(new: TextFieldValue) {
        val d = active
        val old = d.text
        if (new.text == old.text) {
            d.text = new // hanya kursor/seleksi yang berubah
            return
        }
        d.undo.record(old, new)
        d.text = new
        d.dirty = true
        d.version++
        d.syncUndoFlags()
        scheduleAutosave()
        scheduleHighlight(d)
        schedulePreview(d)
        if (find.visible && find.query.isNotEmpty()) refreshMatches(select = false)
    }

    fun undo() {
        val d = active
        d.undo.undo(d.text)?.let { applyHistory(d, it) }
    }

    fun redo() {
        val d = active
        d.undo.redo(d.text)?.let { applyHistory(d, it) }
    }

    private fun applyHistory(d: DocState, v: TextFieldValue) {
        d.text = v
        d.dirty = true
        d.version++
        d.syncUndoFlags()
        scheduleAutosave()
        scheduleHighlight(d)
        schedulePreview(d)
        if (find.visible && find.query.isNotEmpty()) refreshMatches(select = false)
    }

    // ---- Manajemen tab ----
    fun setActive(id: String) {
        if (id == activeId || tabs.none { it.id == id }) return
        activeId = id
        onActiveChanged()
    }

    private fun onActiveChanged() {
        if (find.visible && find.query.isNotEmpty()) refreshMatches(select = false)
        else if (find.matches.isNotEmpty()) find = find.copy(matches = emptyList(), current = -1)
        val d = active
        if (d.highlight == null && !d.highlightOff && d.language != Language.PLAIN) scheduleHighlight(d, immediate = true)
        if (d.viewMode != ViewMode.EDIT && d.preview == null) schedulePreview(d, immediate = true)
        scheduleAutosave()
    }

    private fun limitReached(): Boolean {
        if (tabs.size >= MAX_TABS) {
            msg(R.string.err_max_tabs, MAX_TABS)
            return true
        }
        return false
    }

    fun requestNew() {
        if (limitReached()) return
        val d = newDoc()
        tabs.add(d)
        activeId = d.id
        onActiveChanged()
    }

    fun requestOpen() { _events.tryEmit(UiEvent.LaunchOpen) }

    fun requestClose(id: String) = startClose(listOf(id))

    fun requestCloseOthers(id: String) {
        activateAfterClose = id
        setActive(id)
        startClose(tabs.map { it.id }.filter { it != id })
    }

    fun requestCloseAll() = startClose(tabs.map { it.id })

    fun onBack() {
        when {
            find.visible -> closeFind()
            anyDirty -> startClose(tabs.filter { it.dirty }.map { it.id }, exit = true)
            else -> viewModelScope.launch {
                persistSession()
                _events.tryEmit(UiEvent.Exit)
            }
        }
    }

    private fun startClose(ids: List<String>, exit: Boolean = false) {
        closeQueue.clear()
        closeQueue.addAll(ids)
        exitAfterClose = exit
        processCloseQueue()
    }

    /** Tutup tab satu per satu; berhenti di tab yang belum disimpan untuk meminta konfirmasi. */
    private fun processCloseQueue() {
        while (true) {
            val id = closeQueue.removeFirstOrNull() ?: break
            val doc = tabs.firstOrNull { it.id == id } ?: continue
            if (!doc.dirty) {
                closeTabNow(id)
                continue
            }
            setActive(id) // tampilkan tab yang akan dikonfirmasi
            pendingDoc = doc
            return
        }
        activateAfterClose?.let { id -> if (tabs.any { it.id == id }) setActive(id) }
        activateAfterClose = null
        if (exitAfterClose) {
            exitAfterClose = false
            viewModelScope.launch {
                persistSession()
                _events.tryEmit(UiEvent.Exit)
            }
        }
    }

    fun confirmPending(save: Boolean) {
        val doc = pendingDoc ?: return
        pendingDoc = null
        if (save) {
            afterSave = {
                closeTabNow(doc.id)
                processCloseQueue()
            }
            saveDoc(doc)
        } else {
            closeTabNow(doc.id)
            processCloseQueue()
        }
    }

    fun dismissPending() {
        pendingDoc = null
        abortQueue()
    }

    private fun abortQueue() {
        closeQueue.clear()
        exitAfterClose = false
        activateAfterClose = null
        afterSave = null
        saveAsTargetId = null
        pdfTargetId = null
    }

    private fun closeTabNow(id: String) {
        val idx = tabs.indexOfFirst { it.id == id }
        if (idx < 0) return
        val wasActive = id == activeId
        tabs.removeAt(idx)
        if (tabs.isEmpty()) {
            val d = newDoc()
            tabs.add(d)
            activeId = d.id
        } else if (wasActive) {
            activeId = tabs[minOf(idx, tabs.size - 1)].id
        }
        if (wasActive) onActiveChanged() else scheduleAutosave()
    }

    private fun resetDocument(d: DocState, t: String, uri: Uri?, name: String?, crlf: Boolean) {
        d.text = TextFieldValue(t)
        d.fileUri = uri
        d.fileName = name
        d.crlf = crlf
        d.dirty = false
        d.scroll = 0
        d.version++
        d.undo.clear()
        d.syncUndoFlags()
    }

    // ---- Aksi file ----
    fun openFile(uri: Uri) {
        // File yang sama sudah terbuka: pindah ke tabnya
        val existing = tabs.firstOrNull { it.fileUri?.toString() == uri.toString() }
        if (existing != null) {
            setActive(existing.id)
            return
        }
        viewModelScope.launch {
            try {
                val c = files.read(uri)
                files.takePermission(uri)
                val a = active
                val reuse = a.fileUri == null && !a.dirty && a.text.text.isEmpty()
                val target = if (reuse) a else {
                    if (limitReached()) return@launch
                    newDoc().also { tabs.add(it) }
                }
                resetDocument(target, c.text, uri, c.name, c.crlf)
                target.languageManual = false
                target.language = Language.fromFileName(c.name)
                target.highlightOff = false
                target.highlight = null
                scheduleHighlight(target, immediate = true)
                schedulePreview(target, immediate = true)
                activeId = target.id
                onActiveChanged()
                persistSession()
                if (c.sizeBytes > FileHandler.WARN_SIZE) {
                    msg(R.string.warn_large_file, c.sizeBytes / 1_000_000f)
                }
            } catch (e: Exception) {
                _messages.tryEmit(errorMessage(e))
            }
        }
    }

    fun save() = saveDoc(active)

    private fun saveDoc(doc: DocState) {
        val uri = doc.fileUri
        if (uri == null) requestSaveAs(doc) else writeTo(doc, uri, null)
    }

    fun saveAs() = requestSaveAs(active)

    private fun requestSaveAs(doc: DocState) {
        saveAsTargetId = doc.id
        _events.tryEmit(UiEvent.LaunchSaveAs(doc.fileName ?: str(R.string.default_file_name)))
    }

    /** Dipanggil UI setelah pengguna memilih lokasi simpan. */
    fun saveAs(uri: Uri) {
        val doc = tabs.firstOrNull { it.id == saveAsTargetId }
        saveAsTargetId = null
        if (doc == null) {
            abortQueue(); afterSave = null; return
        }
        files.takePermission(uri)
        viewModelScope.launch {
            val name = files.displayName(uri)
            writeTo(doc, uri, name)
        }
    }

    fun onSaveAsCancelled() {
        saveAsTargetId = null
        afterSave = null
        abortQueue()
    }

    private fun writeTo(doc: DocState, uri: Uri, newName: String?) {
        val snapshot = doc.text.text
        val wasCrlf = doc.crlf
        viewModelScope.launch {
            try {
                files.write(uri, snapshot, wasCrlf)
                doc.fileUri = uri
                if (newName != null) {
                    doc.fileName = newName
                    if (!doc.languageManual) {
                        val l = Language.fromFileName(newName)
                        if (l != doc.language) {
                            doc.language = l
                            scheduleHighlight(doc, immediate = true)
                        }
                    }
                }
                if (doc.text.text == snapshot) doc.dirty = false
                persistSession()
                msg(R.string.msg_saved)
                val callback = afterSave
                afterSave = null
                callback?.invoke()
            } catch (e: Exception) {
                afterSave = null
                abortQueue()
                _messages.tryEmit(errorMessage(e))
            }
        }
    }

    // ---- Syntax highlighting ----
    /** Ganti bahasa tab aktif. null = kembali ke deteksi otomatis dari ekstensi. */
    fun setLanguage(lang: Language?) {
        val d = active
        if (lang == null) {
            d.languageManual = false
            d.language = Language.fromFileName(d.fileName)
        } else {
            d.languageManual = true
            d.language = lang
        }
        d.highlightOff = false
        d.highlight = null
        scheduleHighlight(d, immediate = true)
        scheduleAutosave()
    }

    /** Hitung ulang highlight di background dengan debounce 150 ms. */
    private fun scheduleHighlight(doc: DocState, immediate: Boolean = false) {
        doc.highlightJob?.cancel()
        val lang = doc.language
        if (lang == Language.PLAIN) {
            doc.highlight = null
            doc.highlightOff = false
            return
        }
        val text = doc.text.text
        if (text.length > HIGHLIGHT_LIMIT) {
            if (!doc.highlightOff) {
                doc.highlightOff = true
                doc.highlight = null
                msg(R.string.warn_highlight_off)
            }
            return
        }
        doc.highlightOff = false
        val version = doc.version
        doc.highlightJob = viewModelScope.launch {
            if (!immediate) delay(150)
            val spans = withContext(Dispatchers.Default) { Tokenizer.tokenize(lang, text) }
            // Abaikan hasil usang: teks atau bahasa berubah selama penghitungan
            if (doc.version == version && doc.language == lang) {
                doc.highlight = Highlight(text.length, spans)
            }
        }
    }

    // ---- Pratinjau Markdown ----
    /** Ganti cara tampil tab aktif: Edit, Preview, atau Split. */
    fun setViewMode(mode: ViewMode) {
        val d = active
        if (d.viewMode == mode) return
        d.viewMode = mode
        if (mode != ViewMode.EDIT && d.preview == null) schedulePreview(d, immediate = true)
        scheduleAutosave()
    }

    /** Urai Markdown di background dengan debounce 120 ms supaya ketikan tetap lancar. */
    private fun schedulePreview(doc: DocState, immediate: Boolean = false) {
        doc.previewJob?.cancel()
        val version = doc.version
        val source = doc.text.text
        doc.previewJob = viewModelScope.launch {
            if (!immediate) delay(120)
            val result = withContext(Dispatchers.Default) { MarkdownParser.parse(source) }
            // Abaikan hasil usang bila teks sudah berubah saat penguraian selesai.
            if (doc.version == version) doc.preview = result
        }
    }

    // ---- Ekspor PDF ----
    fun exportPdf() {
        val d = active
        pdfTargetId = d.id
        val base = d.fileName?.substringBeforeLast('.')?.ifEmpty { null }
            ?: str(R.string.default_file_name).substringBeforeLast('.')
        _events.tryEmit(UiEvent.LaunchExportPdf("$base.pdf"))
    }

    /** Dipanggil UI setelah pengguna memilih lokasi berkas PDF. */
    fun exportPdf(uri: Uri) {
        val doc = tabs.firstOrNull { it.id == pdfTargetId } ?: active
        pdfTargetId = null
        viewModelScope.launch {
            try {
                val truncated = pdf.write(uri, doc.text.text)
                msg(if (truncated) R.string.warn_pdf_truncated else R.string.msg_pdf_exported)
            } catch (e: Exception) {
                _messages.tryEmit(str(R.string.err_pdf_failed, e.localizedMessage ?: "I/O"))
            }
        }
    }

    fun onExportCancelled() {
        pdfTargetId = null
    }

    // ---- Intent dari aplikasi lain ----
    /** Terima ACTION_VIEW (URI berkas) atau ACTION_SEND (teks/URI dari share sheet). */
    fun handleIncomingIntent(intent: Intent) {
        if (!ready) {
            pendingIntent = intent
            return
        }
        dispatchIntent(intent)
    }

    private fun dispatchIntent(intent: Intent) {
        when (intent.action) {
            Intent.ACTION_VIEW -> intent.data?.let { openFile(it) }
            Intent.ACTION_SEND -> {
                val stream = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
                if (stream != null) {
                    openFile(stream)
                } else {
                    val shared = intent.getStringExtra(Intent.EXTRA_TEXT)
                    if (!shared.isNullOrEmpty()) adoptSharedText(shared)
                }
            }
        }
    }

    /** Tempatkan teks hasil Bagikan ke tab kosong, atau ke tab aktif bila masih kosong. */
    private fun adoptSharedText(shared: String) {
        if (limitReached()) return
        val current = active
        val target = if (current.fileUri == null && !current.dirty && current.text.text.isEmpty()) {
            current
        } else {
            newDoc().also { tabs.add(it) }
        }
        target.text = TextFieldValue(shared)
        target.fileUri = null
        target.fileName = null
        target.crlf = shared.contains("\r\n")
        target.dirty = true
        target.version++
        target.undo.clear()
        target.syncUndoFlags()
        target.language = Language.PLAIN
        target.languageManual = false
        target.highlight = null
        activeId = target.id
        schedulePreview(target, immediate = true)
        onActiveChanged()
        viewModelScope.launch { persistSession() }
        msg(R.string.msg_shared_text)
    }

    // ---- Autosave sesi (semua tab) ----
    private fun scheduleAutosave() {
        autosaveJob?.cancel()
        autosaveJob = viewModelScope.launch {
            delay(1500)
            persistSession()
        }
    }

    private suspend fun persistSession() {
        if (!ready) return
        val snaps = tabs.map { d ->
            TabSnapshot(
                id = d.id,
                untitledNo = d.untitledNo,
                text = if (d.version != d.draftVersion) d.text.text else null,
                uri = d.fileUri?.toString(),
                name = d.fileName,
                dirty = d.dirty,
                crlf = d.crlf,
                selStart = d.text.selection.start,
                selEnd = d.text.selection.end,
                scroll = d.scroll,
                language = d.language.id,
                langManual = d.languageManual,
                viewMode = d.viewMode.id,
                previewScroll = d.previewScroll,
            )
        }
        val versions = tabs.associate { it.id to it.version }
        val ok = runCatching { repo.saveSession(snaps, activeId) }.isSuccess
        if (ok) tabs.forEach { d -> versions[d.id]?.let { d.draftVersion = it } }
    }

    /** Dipanggil dari Activity.onStop agar perubahan terakhir tidak hilang. */
    fun flushDraft() {
        autosaveJob?.cancel()
        viewModelScope.launch { persistSession() }
    }

    // ---- Cari & Ganti (pada tab aktif) ----
    fun openFind() {
        val sel = text.selection
        val selected = if (!sel.collapsed) text.text.substring(sel.min, sel.max) else ""
        val prefill = selected.takeIf { it.isNotEmpty() && it.length <= 100 && '\n' !in it }
        find = find.copy(visible = true, query = prefill ?: find.query)
        if (find.query.isNotEmpty()) refreshMatches(select = false)
    }

    fun closeFind() {
        findJob?.cancel()
        find = find.copy(visible = false, matches = emptyList(), current = -1)
    }

    fun setQuery(q: String) {
        find = find.copy(query = q)
        refreshMatches(select = true)
    }

    fun setReplacement(r: String) { find = find.copy(replacement = r) }

    fun toggleCase() {
        find = find.copy(caseSensitive = !find.caseSensitive)
        refreshMatches(select = true)
    }

    fun toggleWholeWord() {
        find = find.copy(wholeWord = !find.wholeWord)
        refreshMatches(select = true)
    }

    fun findNext() = moveMatch(+1)
    fun findPrev() = moveMatch(-1)

    private fun moveMatch(step: Int) {
        val n = find.matches.size
        if (n == 0) return
        find = find.copy(current = Math.floorMod(find.current + step, n))
        selectCurrent()
    }

    private fun selectCurrent() {
        val m = find.matches.getOrNull(find.current) ?: return
        val d = active
        val len = d.text.text.length
        val end = (m.last + 1).coerceAtMost(len)
        val start = m.first.coerceAtMost(end)
        d.text = d.text.copy(selection = TextRange(start, end))
        scrollTick++
    }

    private fun refreshMatches(select: Boolean) {
        findJob?.cancel()
        val f = find
        if (f.query.isEmpty()) {
            find = f.copy(matches = emptyList(), current = -1)
            return
        }
        val d = active
        val snapshot = d.text.text
        val cursor = d.text.selection.min
        findJob = viewModelScope.launch {
            delay(120) // debounce
            val result = withContext(Dispatchers.Default) { findAll(snapshot, f) }
            if (active.id != d.id) return@launch // tab berpindah saat menghitung
            val idx = if (result.isEmpty()) -1
            else result.indexOfFirst { it.first >= cursor }.let { if (it < 0) 0 else it }
            find = find.copy(matches = result, current = idx)
            if (select && idx >= 0) selectCurrent()
        }
    }

    fun replaceCurrent() {
        val m = find.matches.getOrNull(find.current) ?: return
        val t = text.text
        if (m.last + 1 > t.length) return
        val repl = find.replacement
        val newText = t.replaceRange(m.first, m.last + 1, repl)
        onTextChange(TextFieldValue(newText, TextRange(m.first + repl.length)))
        refreshMatches(select = true)
    }

    fun replaceAll() {
        val f = find
        if (f.query.isEmpty()) return
        val d = active
        val t = d.text.text
        viewModelScope.launch {
            val (newText, count) = withContext(Dispatchers.Default) {
                var c = 0
                val r = buildRegex(f).replace(t) { c++; f.replacement }
                r to c
            }
            if (active.id != d.id) return@launch
            if (count > 0) {
                onTextChange(TextFieldValue(newText, TextRange(minOf(d.text.selection.min, newText.length))))
                refreshMatches(select = false)
                msg(R.string.msg_replaced_all, count)
            } else {
                msg(R.string.no_results)
            }
        }
    }

    private fun buildRegex(f: FindState): Regex {
        var p = Regex.escape(f.query)
        if (f.wholeWord) p = "(?<!\\w)$p(?!\\w)"
        return Regex(p, if (f.caseSensitive) emptySet() else setOf(RegexOption.IGNORE_CASE))
    }

    private fun findAll(t: String, f: FindState): List<IntRange> {
        val out = ArrayList<IntRange>()
        for (m in buildRegex(f).findAll(t)) {
            out.add(m.range)
            if (out.size >= 10_000) break
        }
        return out
    }

    // ---- Pengaturan ----
    fun setFontSize(v: Int) { viewModelScope.launch { repo.setFontSize(v) } }
    fun setTheme(v: ThemeMode) { viewModelScope.launch { repo.setTheme(v) } }
    fun setWordWrap(v: Boolean) { viewModelScope.launch { repo.setWordWrap(v) } }
    fun setShowLineNumbers(v: Boolean) { viewModelScope.launch { repo.setShowLineNumbers(v) } }

    // ---- Pesan & error ----
    private fun str(@StringRes id: Int, vararg args: Any): String =
        getApplication<Application>().getString(id, *args)

    private fun msg(@StringRes id: Int, vararg args: Any) {
        _messages.tryEmit(str(id, *args))
    }

    private fun errorMessage(e: Throwable): String = when (e) {
        is FileTooLargeException -> str(R.string.err_too_large)
        is InvalidEncodingException -> str(R.string.err_encoding)
        is FileNotFoundException -> str(R.string.err_not_found)
        is SecurityException -> str(R.string.err_access_denied)
        is IOException ->
            if (e.message?.contains("ENOSPC") == true || e.message?.contains("No space", true) == true)
                str(R.string.err_storage_full)
            else str(R.string.err_generic, e.localizedMessage ?: "I/O")
        else -> str(R.string.err_generic, e.localizedMessage ?: e.javaClass.simpleName)
    }
}
