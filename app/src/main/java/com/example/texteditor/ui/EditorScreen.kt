package com.example.texteditor.ui

import androidx.activity.compose.BackHandler
import com.example.texteditor.syntax.Language
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.material.icons.filled.Check
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.clickable
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.ViewColumn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.texteditor.R
import com.example.texteditor.data.AppSettings
import com.example.texteditor.data.DocState
import com.example.texteditor.data.ThemeMode
import com.example.texteditor.data.ViewMode
import com.example.texteditor.viewmodel.EditorViewModel
import com.example.texteditor.viewmodel.UiEvent
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@Composable
fun EditorApp(vm: EditorViewModel, onExit: () -> Unit) {
    var showSettings by rememberSaveable { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }

    // Picker file lewat Storage Access Framework
    val openLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.openFile(uri)
    }
    val saveLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        if (uri != null) vm.saveAs(uri) else vm.onSaveAsCancelled()
    }
    val pdfLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
        if (uri != null) vm.exportPdf(uri) else vm.onExportCancelled()
    }

    LaunchedEffect(Unit) {
        vm.events.collect { e ->
            when (e) {
                UiEvent.LaunchOpen -> openLauncher.launch(arrayOf("*/*"))
                is UiEvent.LaunchSaveAs -> saveLauncher.launch(e.suggestedName)
                is UiEvent.LaunchExportPdf -> pdfLauncher.launch(e.suggestedName)
                UiEvent.Exit -> onExit()
            }
        }
    }
    LaunchedEffect(Unit) {
        vm.messages.collect { m ->
            snackbar.currentSnackbarData?.dismiss()
            launch { snackbar.showSnackbar(m) }
        }
    }

    if (showSettings) {
        BackHandler { showSettings = false }
        SettingsScreen(vm = vm, onClose = { showSettings = false })
    } else {
        BackHandler(enabled = vm.find.visible || vm.anyDirty) { vm.onBack() }
        EditorScreen(vm = vm, snackbar = snackbar, onOpenSettings = { showSettings = true })
    }

    UnsavedDialog(vm)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EditorScreen(vm: EditorViewModel, snackbar: SnackbarHostState, onOpenSettings: () -> Unit) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    var menuOpen by remember { mutableStateOf(false) }
    val title = (if (vm.dirty) "● " else "") + docLabel(vm.active)

    Scaffold(
        modifier = Modifier.imePadding(),
        topBar = {
            TopAppBar(
                title = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                actions = {
                    // Pengalih tampilan Markdown: Edit / Preview / Split.
                    Row {
                        ModeButton(Icons.Default.Edit, R.string.view_edit, vm.viewMode == ViewMode.EDIT) {
                            vm.setViewMode(ViewMode.EDIT)
                        }
                        ModeButton(Icons.Default.Visibility, R.string.view_preview, vm.viewMode == ViewMode.PREVIEW) {
                            vm.setViewMode(ViewMode.PREVIEW)
                        }
                        ModeButton(Icons.Default.ViewColumn, R.string.view_split, vm.viewMode == ViewMode.SPLIT) {
                            vm.setViewMode(ViewMode.SPLIT)
                        }
                    }
                    IconButton(onClick = vm::undo, enabled = vm.canUndo) {
                        Icon(Icons.AutoMirrored.Filled.Undo, stringResource(R.string.undo))
                    }
                    IconButton(onClick = vm::redo, enabled = vm.canRedo) {
                        Icon(Icons.AutoMirrored.Filled.Redo, stringResource(R.string.redo))
                    }
                    IconButton(onClick = vm::openFind) {
                        Icon(Icons.Default.Search, stringResource(R.string.menu_find))
                    }
                    IconButton(onClick = { menuOpen = true }) {
                        Icon(Icons.Default.MoreVert, stringResource(R.string.more_options))
                    }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        MenuItem(R.string.menu_new) { menuOpen = false; vm.requestNew() }
                        MenuItem(R.string.menu_open) { menuOpen = false; vm.requestOpen() }
                        MenuItem(R.string.menu_save) { menuOpen = false; vm.save() }
                        MenuItem(R.string.menu_save_as) { menuOpen = false; vm.saveAs() }
                        MenuItem(R.string.menu_export_pdf) { menuOpen = false; vm.exportPdf() }
                        MenuItem(R.string.menu_find) { menuOpen = false; vm.openFind() }
                        MenuItem(R.string.menu_settings) { menuOpen = false; onOpenSettings() }
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = { StatusBar(vm) },
    ) { inner ->
        Column(Modifier.padding(inner).fillMaxSize()) {
            TabBar(vm)
            if (vm.find.visible) FindBar(vm)
            // key: setiap tab punya state scroll sendiri
            key(vm.activeId) {
                val doc = vm.active
                when (vm.viewMode) {
                    ViewMode.EDIT -> EditorPane(vm, settings, doc, Modifier.weight(1f))
                    ViewMode.PREVIEW -> MarkdownPreview(doc, vm.preview, settings, Modifier.weight(1f))
                    ViewMode.SPLIT -> BoxWithConstraints(Modifier.weight(1f)) {
                        // Layar sempit: tumpuk; layar lebar: berdampingan.
                        if (maxWidth < 600.dp) {
                            Column {
                                EditorPane(vm, settings, doc, Modifier.weight(1f))
                                MarkdownPreview(doc, vm.preview, settings, Modifier.weight(1f))
                            }
                        } else {
                            Row {
                                EditorPane(vm, settings, doc, Modifier.weight(1f))
                                VerticalDivider()
                                MarkdownPreview(doc, vm.preview, settings, Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MenuItem(label: Int, onClick: () -> Unit) {
    DropdownMenuItem(text = { Text(stringResource(label)) }, onClick = onClick)
}

/** Panel editor, dipakai baik di mode Edit maupun Split. */
@Composable
private fun EditorPane(
    vm: EditorViewModel,
    settings: AppSettings,
    doc: DocState,
    modifier: Modifier = Modifier,
) {
    CodeEditor(
        value = vm.text,
        onValueChange = vm::onTextChange,
        settings = settings,
        syntax = doc.highlight,
        matches = if (vm.find.visible) vm.find.matches else emptyList(),
        currentMatch = vm.find.current,
        scrollTick = vm.scrollTick,
        initialScroll = doc.scroll,
        onScrollChange = { doc.scroll = it },
        modifier = modifier,
    )
}

/** Tombol kecil pemilih mode tampilan di toolbar. */
@Composable
private fun ModeButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: Int,
    selected: Boolean,
    onClick: () -> Unit,
) {
    IconButton(onClick = onClick) {
        Icon(
            icon,
            contentDescription = stringResource(label),
            tint = if (selected) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun FindBar(vm: EditorViewModel) {
    val f = vm.find
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }

    Surface(tonalElevation = 2.dp) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = f.query,
                    onValueChange = vm::setQuery,
                    modifier = Modifier.weight(1f).focusRequester(focus),
                    singleLine = true,
                    placeholder = { Text(stringResource(R.string.find_hint)) },
                )
                IconButton(onClick = vm::findPrev) {
                    Icon(Icons.Default.KeyboardArrowUp, stringResource(R.string.prev_match))
                }
                IconButton(onClick = vm::findNext) {
                    Icon(Icons.Default.KeyboardArrowDown, stringResource(R.string.next_match))
                }
                IconButton(onClick = vm::closeFind) {
                    Icon(Icons.Default.Close, stringResource(R.string.close))
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = f.replacement,
                    onValueChange = vm::setReplacement,
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                    placeholder = { Text(stringResource(R.string.replace_hint)) },
                )
                TextButton(onClick = vm::replaceCurrent, enabled = f.matches.isNotEmpty()) {
                    Text(stringResource(R.string.replace))
                }
                TextButton(onClick = vm::replaceAll, enabled = f.matches.isNotEmpty()) {
                    Text(stringResource(R.string.replace_all))
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
            ) {
                FilterChip(
                    selected = f.caseSensitive,
                    onClick = vm::toggleCase,
                    label = { Text(stringResource(R.string.match_case)) },
                )
                FilterChip(
                    selected = f.wholeWord,
                    onClick = vm::toggleWholeWord,
                    label = { Text(stringResource(R.string.whole_word)) },
                )
                Spacer(Modifier.weight(1f))
                val info = when {
                    f.query.isEmpty() -> ""
                    f.matches.isEmpty() -> stringResource(R.string.no_results)
                    else -> stringResource(R.string.match_count, f.current + 1, f.matches.size)
                }
                Text(info, style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}

@Composable
private fun StatusBar(vm: EditorViewModel) {
    val value = vm.text
    val doc = vm.active
    val words = remember(value.text) { countWords(value.text) }
    val (line, col) = remember(value.text, value.selection.start) {
        val t = value.text
        val off = value.selection.start.coerceIn(0, t.length)
        var l = 1
        for (i in 0 until off) if (t[i] == '\n') l++
        l to (off - (t.lastIndexOf('\n', off - 1) + 1) + 1)
    }
    var langMenu by remember { mutableStateOf(false) }

    Surface(tonalElevation = 3.dp) {
        // Bisa digeser horizontal supaya tidak terpotong di layar sempit
        Row(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val style = MaterialTheme.typography.labelSmall
            Text(stringResource(R.string.status_line_col, line, col), style = style)
            Text(stringResource(R.string.status_words, words), style = style)
            Text(stringResource(R.string.status_chars, value.text.length), style = style)

            // Jenis file/bahasa; ketuk untuk mengganti manual
            Box {
                val langName = stringResource(doc.language.labelRes)
                val label = if (doc.highlightOff) stringResource(R.string.status_highlight_off, langName) else langName
                val desc = stringResource(R.string.status_language_desc, label)
                Text(
                    label,
                    style = style,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .clickable { langMenu = true }
                        .semantics { contentDescription = desc }
                        .padding(vertical = 8.dp, horizontal = 4.dp),
                )
                DropdownMenu(expanded = langMenu, onDismissRequest = { langMenu = false }) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.lang_auto)) },
                        leadingIcon = { if (!doc.languageManual) Icon(Icons.Default.Check, null) },
                        onClick = { langMenu = false; vm.setLanguage(null) },
                    )
                    Language.entries.forEach { lang ->
                        DropdownMenuItem(
                            text = { Text(stringResource(lang.labelRes)) },
                            leadingIcon = {
                                if (doc.languageManual && doc.language == lang) Icon(Icons.Default.Check, null)
                            },
                            onClick = { langMenu = false; vm.setLanguage(lang) },
                        )
                    }
                }
            }
            Text("UTF-8 · " + if (vm.crlf) "CRLF" else "LF", style = style)
        }
    }
}

private fun countWords(s: String): Int {
    var count = 0
    var inWord = false
    for (c in s) {
        if (c.isWhitespace()) inWord = false
        else if (!inWord) { inWord = true; count++ }
    }
    return count
}

@Composable
private fun UnsavedDialog(vm: EditorViewModel) {
    val doc = vm.pendingDoc ?: return
    AlertDialog(
        onDismissRequest = vm::dismissPending,
        title = { Text(stringResource(R.string.unsaved_title)) },
        text = { Text(stringResource(R.string.unsaved_message, docLabel(doc))) },
        confirmButton = {
            TextButton(onClick = { vm.confirmPending(save = true) }) { Text(stringResource(R.string.save)) }
        },
        dismissButton = {
            Row {
                TextButton(onClick = vm::dismissPending) { Text(stringResource(R.string.cancel)) }
                TextButton(onClick = { vm.confirmPending(save = false) }) { Text(stringResource(R.string.discard)) }
            }
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SettingsScreen(vm: EditorViewModel, onClose: () -> Unit) {
    val s by vm.settings.collectAsStateWithLifecycle()
    var fontSlider by remember(s.fontSize) { mutableFloatStateOf(s.fontSize.toFloat()) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.settings_title)) },
                navigationIcon = {
                    IconButton(onClick = onClose) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back))
                    }
                },
            )
        },
    ) { inner ->
        Column(
            Modifier.padding(inner).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(stringResource(R.string.settings_font_size, fontSlider.roundToInt()))
            Slider(
                value = fontSlider,
                onValueChange = { fontSlider = it },
                onValueChangeFinished = { vm.setFontSize(fontSlider.roundToInt()) },
                valueRange = 10f..28f,
                steps = 17,
            )

            Text(stringResource(R.string.settings_theme), style = MaterialTheme.typography.titleSmall)
            ThemeOption(R.string.theme_system, s.theme == ThemeMode.SYSTEM) { vm.setTheme(ThemeMode.SYSTEM) }
            ThemeOption(R.string.theme_light, s.theme == ThemeMode.LIGHT) { vm.setTheme(ThemeMode.LIGHT) }
            ThemeOption(R.string.theme_dark, s.theme == ThemeMode.DARK) { vm.setTheme(ThemeMode.DARK) }

            SwitchRow(R.string.settings_word_wrap, s.wordWrap, vm::setWordWrap)
            SwitchRow(R.string.settings_line_numbers, s.showLineNumbers, vm::setShowLineNumbers)

            Text(
                stringResource(R.string.about_version),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 16.dp),
            )
        }
    }
}

@Composable
private fun ThemeOption(label: Int, selected: Boolean, onSelect: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().selectable(selected = selected, onClick = onSelect, role = Role.RadioButton),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null)
        Text(stringResource(label), Modifier.padding(start = 12.dp, top = 8.dp, bottom = 8.dp))
    }
}

@Composable
private fun SwitchRow(label: Int, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(label), Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
