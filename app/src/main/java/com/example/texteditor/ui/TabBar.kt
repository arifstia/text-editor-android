package com.example.texteditor.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.texteditor.R
import com.example.texteditor.data.DocState
import com.example.texteditor.viewmodel.EditorViewModel

/** Nama tampilan tab: nama file, atau "Tanpa judul N" untuk dokumen baru. */
@Composable
fun docLabel(doc: DocState): String =
    doc.fileName ?: stringResource(R.string.untitled_n, doc.untitledNo)

/** Tab bar horizontal. Ketuk untuk pindah, tekan lama untuk menu Tutup/Tutup Lainnya/Tutup Semua. */
@Composable
fun TabBar(vm: EditorViewModel, modifier: Modifier = Modifier) {
    val listState = rememberLazyListState()
    val activeIndex = vm.tabs.indexOfFirst { it.id == vm.activeId }

    // Pastikan tab aktif selalu terlihat
    LaunchedEffect(vm.activeId, vm.tabs.size) {
        if (activeIndex >= 0) listState.animateScrollToItem(activeIndex)
    }

    Surface(modifier = modifier.fillMaxWidth(), tonalElevation = 1.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            LazyRow(
                state = listState,
                modifier = Modifier.weight(1f),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                itemsIndexed(vm.tabs, key = { _, d -> d.id }) { _, doc ->
                    TabItem(vm, doc, selected = doc.id == vm.activeId)
                }
            }
            IconButton(onClick = vm::requestNew) {
                Icon(Icons.Default.Add, stringResource(R.string.tab_new))
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TabItem(vm: EditorViewModel, doc: DocState, selected: Boolean) {
    var menuOpen by remember { mutableStateOf(false) }
    val label = docLabel(doc)
    val unsaved = stringResource(R.string.tab_unsaved)
    val colors = MaterialTheme.colorScheme

    Box {
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = if (selected) colors.secondaryContainer else colors.surfaceVariant.copy(alpha = 0.5f),
            contentColor = if (selected) colors.onSecondaryContainer else colors.onSurfaceVariant,
            modifier = Modifier
                .semantics { contentDescription = if (doc.dirty) "$label, $unsaved" else label }
                .combinedClickable(
                    onClick = { vm.setActive(doc.id) },
                    onLongClick = { menuOpen = true },
                ),
        ) {
            Row(
                Modifier.padding(start = 10.dp, end = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // Titik penanda perubahan belum disimpan
                if (doc.dirty) {
                    Text("● ", style = MaterialTheme.typography.labelLarge, color = colors.primary)
                }
                Text(
                    label,
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(max = 140.dp),
                )
                IconButton(onClick = { vm.requestClose(doc.id) }, modifier = Modifier.size(32.dp)) {
                    Icon(
                        Icons.Default.Close,
                        contentDescription = stringResource(R.string.tab_close_desc, label),
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.tab_close)) },
                onClick = { menuOpen = false; vm.requestClose(doc.id) },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.tab_close_others)) },
                enabled = vm.tabs.size > 1,
                onClick = { menuOpen = false; vm.requestCloseOthers(doc.id) },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.tab_close_all)) },
                onClick = { menuOpen = false; vm.requestCloseAll() },
            )
        }
    }
}
