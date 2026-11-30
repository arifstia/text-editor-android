package com.example.texteditor.ui

import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.texteditor.data.AppSettings
import com.example.texteditor.syntax.Highlight
import com.example.texteditor.syntax.HighlightTheme
import com.example.texteditor.syntax.Tokenizer

/**
 * Editor teks dengan nomor baris. Nomor baris mengikuti baris logis:
 * baris hasil word-wrap tidak diberi nomor baru.
 */
@Composable
fun CodeEditor(
    value: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
    settings: AppSettings,
    syntax: Highlight?,
    matches: List<IntRange>,
    currentMatch: Int,
    scrollTick: Int,
    initialScroll: Int,
    onScrollChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val vScroll = rememberScrollState(initialScroll)
    val hScroll = rememberScrollState()
    val focusRequester = remember { FocusRequester() }
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    val colors = MaterialTheme.colorScheme

    val textStyle = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontSize = settings.fontSize.sp,
        lineHeight = (settings.fontSize * 1.5f).sp,
        color = colors.onSurface,
    )

    // Susun teks nomor baris dari hasil layout
    val numbers = remember(layout) {
        val lr = layout
        if (lr == null) "1" else {
            val t = lr.layoutInput.text.text
            val sb = StringBuilder()
            var n = 0
            for (i in 0 until lr.lineCount) {
                val s = lr.getLineStart(i)
                if (s == 0 || t[s - 1] == '\n') {
                    n++
                    sb.append(n)
                }
                if (i < lr.lineCount - 1) sb.append('\n')
            }
            sb.toString()
        }
    }

    // Gabungan warna syntax dan sorotan hasil pencarian.
    // Saat hasil highlight baru belum selesai dihitung, span lama digeser mengikuti ketikan.
    val dark = colors.background.luminance() < 0.5f
    val matchColor = colors.tertiaryContainer
    val currentColor = colors.primary.copy(alpha = 0.45f)
    val cursor by rememberUpdatedState(value.selection.start)
    val transformation = remember(syntax, matches, currentMatch, dark, matchColor, currentColor) {
        if (syntax == null && matches.isEmpty()) VisualTransformation.None
        else VisualTransformation { text ->
            val styled = buildAnnotatedString {
                append(text)
                if (syntax != null) {
                    val spans = if (syntax.sourceLength == text.length) syntax.spans
                    else Tokenizer.adjust(syntax.spans, syntax.sourceLength, text.length, cursor)
                    for (sp in spans) {
                        if (sp.start < sp.end && sp.end <= text.length) {
                            addStyle(SpanStyle(color = HighlightTheme.color(sp.type, dark)), sp.start, sp.end)
                        }
                    }
                }
                matches.forEachIndexed { i, r ->
                    if (r.last < text.length) {
                        addStyle(
                            SpanStyle(background = if (i == currentMatch) currentColor else matchColor),
                            r.first, r.last + 1
                        )
                    }
                }
            }
            TransformedText(styled, OffsetMapping.Identity)
        }
    }

    val density = LocalDensity.current

    // Laporkan posisi scroll agar bisa dipulihkan saat kembali ke tab ini
    LaunchedEffect(vScroll) {
        snapshotFlow { vScroll.value }.collect { onScrollChange(it) }
    }

    BoxWithConstraints(modifier.fillMaxSize()) {
        val viewportPx = with(density) { maxHeight.toPx() }
        // Simpan ukuran ke variabel lokal supaya bisa dipakai di dalam modifier.
        val maxHeightDp = maxHeight
        val maxWidthDp = maxWidth
        var handledTick by remember { mutableIntStateOf(scrollTick) }

        // Gulir ke hasil pencarian saat pengguna berpindah hasil
        LaunchedEffect(scrollTick, layout) {
            val lr = layout
            if (scrollTick != handledTick && lr != null) {
                handledTick = scrollTick
                val off = value.selection.start.coerceIn(0, lr.layoutInput.text.length)
                val top = lr.getLineTop(lr.getLineForOffset(off))
                vScroll.animateScrollTo(
                    (top - viewportPx / 3f).toInt().coerceAtLeast(0),
                    animationSpec = tween(250)
                )
            }
        }

        Row(
            Modifier
                .fillMaxWidth()
                .verticalScroll(vScroll)
                .heightIn(min = maxHeightDp)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) { focusRequester.requestFocus() }
        ) {
            if (settings.showLineNumbers) {
                Text(
                    text = numbers,
                    style = textStyle.copy(
                        color = colors.onSurfaceVariant.copy(alpha = 0.7f),
                        textAlign = TextAlign.End,
                    ),
                    modifier = Modifier
                        .heightIn(min = maxHeightDp)
                        .background(colors.surfaceVariant.copy(alpha = 0.35f))
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                )
            }
            Box(
                Modifier
                    .weight(1f)
                    .then(if (!settings.wordWrap) Modifier.horizontalScroll(hScroll) else Modifier)
            ) {
                BasicTextField(
                    value = value,
                    onValueChange = onValueChange,
                    textStyle = textStyle,
                    cursorBrush = SolidColor(colors.primary),
                    visualTransformation = transformation,
                    onTextLayout = { layout = it },
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.None,
                        autoCorrectEnabled = false,
                    ),
                    modifier = Modifier
                        .then(
                            if (settings.wordWrap) Modifier.fillMaxWidth()
                            // Tanpa word wrap, beri ruang lebih lebar supaya baris panjang tidak terpotong.
                            else Modifier.widthIn(min = maxWidthDp * 4f)
                        )
                        .padding(8.dp)
                        .focusRequester(focusRequester),
                )
            }
        }
    }
}
