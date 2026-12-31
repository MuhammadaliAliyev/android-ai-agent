package com.phoneagent.app.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentCopy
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
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

sealed class MarkdownBlock {
    data class Paragraph(val text: String) : MarkdownBlock()
    data class Heading(val level: Int, val text: String) : MarkdownBlock()
    data class BulletItem(val text: String) : MarkdownBlock()
    data class CodeBlock(val language: String, val code: String) : MarkdownBlock()
}

/**
 * Zero-dependency Markdown parser & Jetpack Compose renderer for chat replies (v4.3).
 * Supports fenced code blocks (with 1-tap Copy), headings, bullet lists, **bold**, *italic*, and `inline code`.
 */
object MarkdownParser {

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

        for (line in lines) {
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
                continue
            }

            if (inCode) {
                if (codeBuf.isNotEmpty()) codeBuf.append('\n')
                codeBuf.append(line)
                continue
            }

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
                trimmed.startsWith("- ") || trimmed.startsWith("* ") -> {
                    flushParagraph()
                    blocks.add(MarkdownBlock.BulletItem(trimmed.drop(2).trim()))
                }
                else -> {
                    if (paragraphBuf.isNotEmpty()) paragraphBuf.append('\n')
                    paragraphBuf.append(line)
                }
            }
        }

        if (inCode && codeBuf.isNotEmpty()) {
            blocks.add(MarkdownBlock.CodeBlock(codeLang, codeBuf.toString().trimEnd()))
        }
        flushParagraph()
        return blocks
    }

    private val inlineRegex = Regex("(\\*\\*(.+?)\\*\\*)|(`([^`]+?)`)|(\\*([^*]+?)\\*)")

    fun parseInline(text: String, codeBg: Color): AnnotatedString {
        return buildAnnotatedString {
            var lastIndex = 0
            for (match in inlineRegex.findAll(text)) {
                if (match.range.first > lastIndex) {
                    append(text.substring(lastIndex, match.range.first))
                }
                val boldContent = match.groups[2]?.value
                val codeContent = match.groups[4]?.value
                val italicContent = match.groups[6]?.value

                when {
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
    fontScale: Float = 1.0f
) {
    val context = LocalContext.current
    val blocks = remember(text) { MarkdownParser.parseBlocks(text) }
    val inlineCodeBg = textColor.copy(alpha = 0.12f)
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
                        text = MarkdownParser.parseInline(block.text, inlineCodeBg),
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
                            text = MarkdownParser.parseInline(block.text, inlineCodeBg),
                            color = textColor,
                            style = bodyStyle
                        )
                    }
                }

                is MarkdownBlock.Paragraph -> {
                    Text(
                        text = MarkdownParser.parseInline(block.text, inlineCodeBg),
                        color = textColor,
                        style = bodyStyle
                    )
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
                                Text(
                                    text = block.language.ifBlank { "code" },
                                    color = Color(0xFF94A3B8),
                                    style = MaterialTheme.typography.labelSmall,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(
                                    onClick = {
                                        copyToDeviceClipboard(context, block.code)
                                        copied = true
                                    },
                                    modifier = Modifier.size(22.dp)
                                ) {
                                    Icon(
                                        imageVector = if (copied) Icons.Default.Check else Icons.Default.ContentCopy,
                                        contentDescription = "Copy code",
                                        tint = Color(0xFFCBD5E1),
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                            Spacer(Modifier.height(4.dp))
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
