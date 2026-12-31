package com.phoneagent.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.CheckBoxOutlineBlank
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

sealed class MarkdownBlock {
    data class Paragraph(val text: String) : MarkdownBlock()
    data class Heading(val level: Int, val text: String) : MarkdownBlock()
    data class BulletItem(val text: String) : MarkdownBlock()
    data class ChecklistItem(val lineIndex: Int, val isChecked: Boolean, val text: String) : MarkdownBlock()
    data class CodeBlock(val language: String, val code: String) : MarkdownBlock()
    data class Table(val headers: List<String>, val rows: List<List<String>>) : MarkdownBlock()
}

/**
 * Zero-dependency Markdown parser & Jetpack Compose renderer for chat replies (v4.3 -> v5.4).
 * Supports fenced code blocks (with 1-tap Copy), GitHub-style scrollable tables, headings,
 * bullet lists, clickable [links](https://...) & raw URLs, **bold**, *italic*, and `inline code`.
 */
object MarkdownParser {

    private val tableDividerCellRegex = Regex("""^:?-{3,}:?$""")

    private fun splitTableCells(line: String): List<String> {
        val trimmed = line.trim().removePrefix("|").removeSuffix("|")
        return trimmed.split("|").map { it.trim() }
    }

    private fun isTableRow(line: String): Boolean {
        val t = line.trim()
        if (!t.contains('|')) return false
        val cells = splitTableCells(t)
        return cells.size >= 2 && cells.any { it.isNotEmpty() }
    }

    private fun isTableSeparator(line: String): Boolean {
        val t = line.trim()
        if (!t.contains('|')) return false
        val cells = splitTableCells(t)
        return cells.size >= 2 && cells.all { tableDividerCellRegex.matches(it) }
    }

    fun parseBlocks(raw: String): List<MarkdownBlock> {
        if (raw.isBlank()) return emptyList()
        val blocks = mutableListOf<MarkdownBlock>()
        val lines = raw.replace("\r\n", "\n").split("\n")
        val paragraphBuf = StringBuilder()
        var inCode = false
        var codeLang = ""
        val codeBuf = StringBuilder()

        fun flushParagraph() {
            val text = paragraphBuf.toString().trim()
            if (text.isNotEmpty()) {
                blocks.add(MarkdownBlock.Paragraph(text))
            }
            paragraphBuf.clear()
        }

        var i = 0
        while (i < lines.size) {
            val line = lines[i]
            val trimmed = line.trimStart()
            if (trimmed.startsWith("```")) {
                if (!inCode) {
                    flushParagraph()
                    inCode = true
                    codeLang = trimmed.removePrefix("```").trim()
                    codeBuf.clear()
                } else {
                    blocks.add(MarkdownBlock.CodeBlock(codeLang, codeBuf.toString().trimEnd()))
                    inCode = false
                    codeLang = ""
                    codeBuf.clear()
                }
                i++
                continue
            }

            if (inCode) {
                if (codeBuf.isNotEmpty()) codeBuf.append('\n')
                codeBuf.append(line)
                i++
                continue
            }

            // Detect Markdown table (header row + separator row + optional data rows)
            if (i + 1 < lines.size && isTableRow(line) && isTableSeparator(lines[i + 1])) {
                flushParagraph()
                val headers = splitTableCells(line)
                val colCount = headers.size
                val rows = mutableListOf<List<String>>()
                i += 2
                while (i < lines.size && isTableRow(lines[i]) && !isTableSeparator(lines[i])) {
                    val cells = splitTableCells(lines[i])
                    val normalized = List(colCount) { idx -> cells.getOrElse(idx) { "" } }
                    rows.add(normalized)
                    i++
                }
                blocks.add(MarkdownBlock.Table(headers = headers, rows = rows))
                continue
            }

            val checklistMatch = Regex("""^(?:[-*•]|\d+\.)\s*\[([ xX])]\s+(.+)$""").matchEntire(trimmed)
            when {
                trimmed.isEmpty() -> flushParagraph()
                trimmed.startsWith("### ") -> {
                    flushParagraph()
                    blocks.add(MarkdownBlock.Heading(3, trimmed.removePrefix("### ").trim()))
                }
                trimmed.startsWith("## ") -> {
                    flushParagraph()
                    blocks.add(MarkdownBlock.Heading(2, trimmed.removePrefix("## ").trim()))
                }
                trimmed.startsWith("# ") -> {
                    flushParagraph()
                    blocks.add(MarkdownBlock.Heading(1, trimmed.removePrefix("# ").trim()))
                }
                checklistMatch != null -> {
                    flushParagraph()
                    val isChecked = checklistMatch.groupValues[1].equals("x", ignoreCase = true)
                    val itemText = checklistMatch.groupValues[2].trim()
                    blocks.add(MarkdownBlock.ChecklistItem(lineIndex = i, isChecked = isChecked, text = itemText))
                }
                trimmed.startsWith("- ") || trimmed.startsWith("* ") -> {
                    flushParagraph()
                    blocks.add(MarkdownBlock.BulletItem(trimmed.drop(2).trim()))
                }
                else -> {
                    if (paragraphBuf.isNotEmpty()) paragraphBuf.append('\n')
                    paragraphBuf.append(line)
                }
            }
            i++
        }

        if (inCode && codeBuf.isNotEmpty()) {
            blocks.add(MarkdownBlock.CodeBlock(codeLang, codeBuf.toString().trimEnd()))
        }
        flushParagraph()
        return blocks
    }

    private val inlineRegex = Regex(
        """(\[([^\]]+)]\((https?://[^)\s]+)\))|(\*\*(.+?)\*\*)|(`([^`]+?)`)|(https?://[^\s<>()]+)|(\*([^*]+?)\*)"""
    )

    fun parseInline(
        text: String,
        codeBg: Color,
        linkColor: Color = Color(0xFF2563EB)
    ): AnnotatedString {
        val linkStyle = TextLinkStyles(
            style = SpanStyle(
                color = linkColor,
                textDecoration = TextDecoration.Underline,
                fontWeight = FontWeight.Medium
            )
        )
        return buildAnnotatedString {
            var lastIndex = 0
            for (match in inlineRegex.findAll(text)) {
                if (match.range.first > lastIndex) {
                    append(text.substring(lastIndex, match.range.first))
                }
                val mdLinkLabel = match.groups[2]?.value
                val mdLinkUrl = match.groups[3]?.value
                val boldContent = match.groups[5]?.value
                val codeContent = match.groups[7]?.value
                val rawUrl = match.groups[8]?.value
                val italicContent = match.groups[10]?.value

                when {
                    mdLinkLabel != null && mdLinkUrl != null -> {
                        withLink(LinkAnnotation.Url(url = mdLinkUrl, styles = linkStyle)) {
                            append(mdLinkLabel)
                        }
                    }
                    boldContent != null -> {
                        withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                            append(boldContent)
                        }
                    }
                    codeContent != null -> {
                        withStyle(
                            SpanStyle(
                                fontFamily = FontFamily.Monospace,
                                background = codeBg
                            )
                        ) {
                            append(" $codeContent ")
                        }
                    }
                    rawUrl != null -> {
                        val cleanUrl = rawUrl.trimEnd('.', ',', ';', '!', '?')
                        val trailing = rawUrl.removePrefix(cleanUrl)
                        withLink(LinkAnnotation.Url(url = cleanUrl, styles = linkStyle)) {
                            append(cleanUrl)
                        }
                        if (trailing.isNotEmpty()) append(trailing)
                    }
                    italicContent != null -> {
                        withStyle(SpanStyle(fontStyle = FontStyle.Italic)) {
                            append(italicContent)
                        }
                    }
                }
                lastIndex = match.range.last + 1
            }
            if (lastIndex < text.length) {
                append(text.substring(lastIndex))
            }
        }
    }

    /**
     * Converts a parsed Markdown table into RFC 4180 CSV text for 1-tap copy/paste into Sheets/Excel (v5.9).
     */
    fun tableToCsv(table: MarkdownBlock.Table): String {
        fun escapeCsvCell(raw: String): String {
            val clean = raw.trim()
            return if (clean.contains(',') || clean.contains('"') || clean.contains('\n') || clean.contains('\r')) {
                "\"${clean.replace("\"", "\"\"")}\""
            } else {
                clean
            }
        }
        return buildString {
            append(table.headers.joinToString(",") { escapeCsvCell(it) })
            for (row in table.rows) {
                append('\n')
                append(row.joinToString(",") { escapeCsvCell(it) })
            }
        }
    }
}

private fun androidx.compose.ui.text.TextStyle.scaledBy(factor: Float): androidx.compose.ui.text.TextStyle {
    if (factor == 1.0f) return this
    return copy(
        fontSize = if (fontSize.isSp) fontSize * factor else fontSize,
        lineHeight = if (lineHeight.isSp) lineHeight * factor else lineHeight
    )
}

@Composable
internal fun MarkdownChatText(
    text: String,
    textColor: Color,
    modifier: Modifier = Modifier,
    fontScale: Float = 1.0f,
    onToggleChecklistLine: ((Int) -> Unit)? = null
) {
    val context = LocalContext.current
    val blocks = remember(text) { MarkdownParser.parseBlocks(text) }
    val inlineCodeBg = textColor.copy(alpha = 0.12f)
    val linkColor = MaterialTheme.colorScheme.primary
    val bodyStyle = MaterialTheme.typography.bodyMedium.scaledBy(fontScale)

    if (blocks.isEmpty()) {
        Text(text = text, color = textColor, style = bodyStyle, modifier = modifier)
        return
    }

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        blocks.forEach { block ->
            when (block) {
                is MarkdownBlock.Heading -> {
                    val style = when (block.level) {
                        1 -> MaterialTheme.typography.titleMedium
                        2 -> MaterialTheme.typography.titleSmall
                        else -> MaterialTheme.typography.labelLarge
                    }.scaledBy(fontScale)
                    Text(
                        text = MarkdownParser.parseInline(block.text, inlineCodeBg, linkColor),
                        color = textColor,
                        style = style,
                        fontWeight = FontWeight.Bold
                    )
                }

                is MarkdownBlock.BulletItem -> {
                    Row(verticalAlignment = Alignment.Top) {
                        Text(
                            text = "• ",
                            color = textColor,
                            style = bodyStyle,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = MarkdownParser.parseInline(block.text, inlineCodeBg, linkColor),
                            color = textColor,
                            style = bodyStyle
                        )
                    }
                }

                is MarkdownBlock.ChecklistItem -> {
                    val rowMod = if (onToggleChecklistLine != null) {
                        Modifier
                            .fillMaxWidth()
                            .clickable { onToggleChecklistLine(block.lineIndex) }
                            .padding(vertical = 2.dp)
                            .testTag("md_checklist_${block.lineIndex}")
                    } else {
                        Modifier
                            .fillMaxWidth()
                            .padding(vertical = 2.dp)
                            .testTag("md_checklist_${block.lineIndex}")
                    }
                    Row(
                        modifier = rowMod,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (block.isChecked) Icons.Default.CheckBox else Icons.Default.CheckBoxOutlineBlank,
                            contentDescription = if (block.isChecked) "Checked" else "Unchecked",
                            tint = if (block.isChecked) MaterialTheme.colorScheme.primary else textColor.copy(alpha = 0.78f),
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = MarkdownParser.parseInline(block.text, inlineCodeBg, linkColor),
                            color = if (block.isChecked) textColor.copy(alpha = 0.55f) else textColor,
                            style = if (block.isChecked) bodyStyle.copy(textDecoration = TextDecoration.LineThrough) else bodyStyle,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                is MarkdownBlock.Paragraph -> {
                    Text(
                        text = MarkdownParser.parseInline(block.text, inlineCodeBg, linkColor),
                        color = textColor,
                        style = bodyStyle
                    )
                }

                is MarkdownBlock.Table -> {
                    val tableTextStyle = MaterialTheme.typography.bodySmall.scaledBy(fontScale)
                    var copiedCsv by remember(block) { mutableStateOf(false) }
                    LaunchedEffect(copiedCsv) {
                        if (copiedCsv) {
                            delay(1500)
                            copiedCsv = false
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.82f),
                        border = BorderStroke(1.dp, textColor.copy(alpha = 0.16f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
                                    .padding(horizontal = 10.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "📊 ${block.rows.size}×${block.headers.size}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = textColor.copy(alpha = 0.72f),
                                    modifier = Modifier.weight(1f)
                                )
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.8f),
                                    modifier = Modifier
                                        .clickable {
                                            copyToDeviceClipboard(context, MarkdownParser.tableToCsv(block))
                                            copiedCsv = true
                                        }
                                        .testTag("copy_table_csv_button")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = if (copiedCsv) Icons.Default.Check else Icons.Default.ContentCopy,
                                            contentDescription = "Copy CSV",
                                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                            modifier = Modifier.size(12.dp)
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        Text(
                                            text = if (copiedCsv) "CSV ✓" else "CSV",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer
                                        )
                                    }
                                }
                            }
                            HorizontalDivider(color = textColor.copy(alpha = 0.12f))
                            Column(
                                modifier = Modifier.horizontalScroll(rememberScrollState())
                            ) {
                                Row(
                                    modifier = Modifier
                                        .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f))
                                        .padding(vertical = 6.dp)
                                ) {
                                    block.headers.forEach { header ->
                                        Text(
                                            text = MarkdownParser.parseInline(header, inlineCodeBg, linkColor),
                                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                                            style = tableTextStyle,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier
                                                .widthIn(min = 84.dp, max = 180.dp)
                                                .padding(horizontal = 10.dp)
                                        )
                                    }
                                }
                                HorizontalDivider(color = textColor.copy(alpha = 0.14f))
                                block.rows.forEachIndexed { rowIdx, row ->
                                    val rowBg = if (rowIdx % 2 == 1) textColor.copy(alpha = 0.04f) else Color.Transparent
                                    Row(
                                        modifier = Modifier
                                            .background(rowBg)
                                            .padding(vertical = 6.dp)
                                    ) {
                                        row.forEach { cell ->
                                            Text(
                                                text = MarkdownParser.parseInline(cell, inlineCodeBg, linkColor),
                                                color = textColor,
                                                style = tableTextStyle,
                                                modifier = Modifier
                                                    .widthIn(min = 84.dp, max = 180.dp)
                                                    .padding(horizontal = 10.dp)
                                            )
                                        }
                                    }
                                    if (rowIdx < block.rows.lastIndex) {
                                        HorizontalDivider(color = textColor.copy(alpha = 0.08f))
                                    }
                                }
                            }
                        }
                    }
                }

                is MarkdownBlock.CodeBlock -> {
                    var copied by remember(block.code) { mutableStateOf(false) }
                    LaunchedEffect(copied) {
                        if (copied) {
                            delay(1500)
                            copied = false
                        }
                    }
                    Surface(
                        color = Color(0xFF0F172A),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(Modifier.padding(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    color = Color(0xFF1E293B),
                                    shape = RoundedCornerShape(6.dp)
                                ) {
                                    Text(
                                        text = block.language.ifBlank { "code" }.uppercase(),
                                        color = Color(0xFF94A3B8),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                    )
                                }
                                Spacer(Modifier.weight(1f))
                                Surface(
                                    color = if (copied) Color(0xFF065F46) else Color(0xFF1E293B),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier
                                        .clickable {
                                            copyToDeviceClipboard(context, block.code)
                                            copied = true
                                        }
                                        .testTag("copy_code_button")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = if (copied) Icons.Default.Check else Icons.Default.ContentCopy,
                                            contentDescription = "Copy code",
                                            tint = Color(0xFFE2E8F0),
                                            modifier = Modifier.size(12.dp)
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        Text(
                                            text = if (copied) "✓" else "Copy",
                                            color = Color(0xFFE2E8F0),
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = block.code,
                                color = Color(0xFFE2E8F0),
                                fontFamily = FontFamily.Monospace,
                                fontSize = (12f * fontScale).sp,
                                lineHeight = (16f * fontScale).sp,
                                modifier = Modifier.horizontalScroll(rememberScrollState())
                            )
                        }
                    }
                }
            }
        }
    }
}
