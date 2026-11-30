package com.example.texteditor.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.texteditor.R
import com.example.texteditor.data.AppSettings
import com.example.texteditor.data.DocState
import com.example.texteditor.markdown.MdBlock
import com.example.texteditor.markdown.MdDocument

/** Pratinjau Markdown. Posisi scroll ikut tersimpan per tab, seperti di editor. */
@Composable
fun MarkdownPreview(
    doc: DocState,
    document: MdDocument?,
    settings: AppSettings,
    modifier: Modifier = Modifier,
) {
    val scroll = rememberScrollState(doc.previewScroll)
    LaunchedEffect(scroll) {
        snapshotFlow { scroll.value }.collect { doc.previewScroll = it }
    }

    val baseSize = settings.fontSize.sp
    val colors = MaterialTheme.colorScheme

    Column(
        modifier
            .fillMaxSize()
            .verticalScroll(scroll)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (document == null) {
            Text(
                stringResource(R.string.preview_loading),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
            )
            return@Column
        }
        if (document.truncated) {
            Text(
                stringResource(R.string.preview_truncated),
                style = MaterialTheme.typography.labelSmall,
                color = colors.error,
            )
        }
        if (document.blocks.isEmpty()) {
            Text(
                stringResource(R.string.preview_empty),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
            )
        }

        document.blocks.forEach { block ->
            when (block) {
                is MdBlock.Heading -> {
                    val size = when (block.level) {
                        1 -> baseSize * 1.75f
                        2 -> baseSize * 1.5f
                        3 -> baseSize * 1.25f
                        else -> baseSize * 1.1f
                    }
                    Text(
                        block.text,
                        style = MaterialTheme.typography.headlineSmall.copy(
                            fontSize = size,
                            fontWeight = FontWeight.Bold,
                        ),
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }

                is MdBlock.Paragraph -> Text(
                    block.text,
                    style = MaterialTheme.typography.bodyLarge.copy(fontSize = baseSize),
                )

                is MdBlock.Code -> Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = colors.surfaceVariant.copy(alpha = 0.55f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                ) {
                    Text(
                        block.code,
                        style = TextStyle(
                            fontFamily = FontFamily.Monospace,
                            fontSize = (settings.fontSize - 1).sp,
                            color = colors.onSurface,
                        ),
                        modifier = Modifier.padding(12.dp),
                    )
                }

                is MdBlock.Quote -> Row(
                    Modifier.fillMaxWidth().padding(start = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier
                            .width(3.dp)
                            .heightIn(min = 24.dp)
                            .background(colors.primary),
                    )
                    Text(
                        block.text,
                        style = MaterialTheme.typography.bodyLarge.copy(
                            fontSize = baseSize,
                            fontStyle = FontStyle.Italic,
                        ),
                        color = colors.onSurfaceVariant,
                        modifier = Modifier.padding(start = 12.dp),
                    )
                }

                is MdBlock.ListItem -> Row(
                    Modifier.fillMaxWidth().padding(start = (block.indent * 16).dp),
                ) {
                    Text(
                        if (block.ordered) "${block.marker} " else "• ",
                        style = MaterialTheme.typography.bodyLarge.copy(fontSize = baseSize),
                        color = colors.primary,
                        modifier = Modifier.widthIn(min = 26.dp),
                    )
                    Text(
                        block.text,
                        style = MaterialTheme.typography.bodyLarge.copy(fontSize = baseSize),
                        modifier = Modifier.weight(1f),
                    )
                }

                MdBlock.Rule -> HorizontalDivider(Modifier.padding(vertical = 4.dp))

                is MdBlock.Table -> TableBlock(block, baseSize)
            }
        }
    }
}

@Composable
private fun TableBlock(block: MdBlock.Table, baseSize: androidx.compose.ui.unit.TextUnit) {
    val colors = MaterialTheme.colorScheme

    Column(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
        Row(Modifier.fillMaxWidth().background(colors.surfaceVariant.copy(alpha = 0.5f))) {
            block.header.forEachIndexed { index, cell ->
                Text(
                    cell,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontSize = baseSize * 0.95f,
                        fontWeight = FontWeight.Bold,
                    ),
                    textAlign = alignOf(block.align.getOrElse(index) { 0 }),
                    modifier = Modifier.weight(1f).padding(6.dp),
                )
            }
        }
        HorizontalDivider()
        block.rows.forEach { row ->
            Row(Modifier.fillMaxWidth()) {
                row.forEachIndexed { index, cell ->
                    Text(
                        cell,
                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = baseSize * 0.95f),
                        textAlign = alignOf(block.align.getOrElse(index) { 0 }),
                        modifier = Modifier.weight(1f).padding(6.dp),
                    )
                }
            }
            HorizontalDivider(color = colors.outlineVariant.copy(alpha = 0.5f))
        }
    }
}

private fun alignOf(value: Int): TextAlign = when (value) {
    1 -> TextAlign.Center
    2 -> TextAlign.End
    else -> TextAlign.Start
}
