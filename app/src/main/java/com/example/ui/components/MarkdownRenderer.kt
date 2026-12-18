package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.BrandBlue
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalMidoPalette
import kotlinx.coroutines.delay

private sealed class MdBlock {
    data class Heading(val level: Int, val text: String) : MdBlock()
    data class Paragraph(val text: String) : MdBlock()
    data class BulletItem(val text: String) : MdBlock()
    data class NumberedItem(val index: String, val text: String) : MdBlock()
    data class CodeBlock(val language: String, val code: String) : MdBlock()
}

@Composable
fun MarkdownMessageText(
    markdown: String,
    textColor: Color,
    modifier: Modifier = Modifier
) {
    val blocks = remember(markdown) { parseMarkdownBlocks(markdown) }

    SelectionContainer(modifier = modifier) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            blocks.forEach { block ->
                when (block) {
                    is MdBlock.Heading -> {
                        val size = when (block.level) {
                            1 -> 20.sp
                            2 -> 18.sp
                            else -> 16.sp
                        }
                        Text(
                            text = buildInlineStyledText(block.text, textColor),
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontSize = size,
                                fontWeight = FontWeight.Bold,
                                color = textColor,
                                textDirection = TextDirection.ContentOrRtl
                            )
                        )
                    }

                    is MdBlock.Paragraph -> {
                        Text(
                            text = buildInlineStyledText(block.text, textColor),
                            style = MaterialTheme.typography.bodyLarge.copy(
                                color = textColor,
                                textDirection = TextDirection.ContentOrRtl
                            )
                        )
                    }

                    is MdBlock.BulletItem -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.Top
                        ) {
                            Text(
                                text = "•",
                                style = MaterialTheme.typography.bodyLarge.copy(
                                    color = BrandBlue,
                                    fontWeight = FontWeight.Bold
                                ),
                                modifier = Modifier.padding(start = 4.dp, end = 8.dp)
                            )
                            Text(
                                text = buildInlineStyledText(block.text, textColor),
                                style = MaterialTheme.typography.bodyLarge.copy(
                                    color = textColor,
                                    textDirection = TextDirection.ContentOrRtl
                                ),
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    is MdBlock.NumberedItem -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.Top
                        ) {
                            Text(
                                text = "\u2066${block.index}.\u2069",
                                style = MaterialTheme.typography.bodyLarge.copy(
                                    color = BrandBlue,
                                    fontWeight = FontWeight.Bold
                                ),
                                modifier = Modifier.padding(start = 2.dp, end = 8.dp)
                            )
                            Text(
                                text = buildInlineStyledText(block.text, textColor),
                                style = MaterialTheme.typography.bodyLarge.copy(
                                    color = textColor,
                                    textDirection = TextDirection.ContentOrRtl
                                ),
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    is MdBlock.CodeBlock -> {
                        LtrCodeBlockCard(
                            language = block.language,
                            code = block.code
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LtrCodeBlockCard(
    language: String,
    code: String
) {
    val palette = LocalMidoPalette.current
    val clipboard = LocalClipboardManager.current
    var copied by remember { mutableStateOf(false) }

    LaunchedEffect(copied) {
        if (copied) {
            delay(1600L)
            copied = false
        }
    }

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(palette.codeBackground)
                .border(1.dp, palette.outlineSecondary, RoundedCornerShape(14.dp))
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color.White.copy(alpha = 0.05f))
                    .padding(start = 12.dp, end = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = language.ifBlank { "code" },
                    style = TextStyle(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 12.sp,
                        color = palette.codeText.copy(alpha = 0.72f)
                    )
                )

                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (copied) {
                        Text(
                            text = "تم النسخ",
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = BrandBlue
                            ),
                            modifier = Modifier.padding(end = 4.dp)
                        )
                    }
                    IconButton(
                        onClick = {
                            clipboard.setText(AnnotatedString(code))
                            copied = true
                        }
                    ) {
                        Icon(
                            imageVector = if (copied) Icons.Outlined.Check else Icons.Outlined.ContentCopy,
                            contentDescription = stringResource(R.string.cd_copy_code),
                            tint = if (copied) BrandBlue else palette.codeText.copy(alpha = 0.85f),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(12.dp)
            ) {
                Text(
                    text = code,
                    style = TextStyle(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 13.sp,
                        lineHeight = 20.sp,
                        color = palette.codeText,
                        textDirection = TextDirection.Ltr
                    )
                )
            }
        }
    }
}

@Composable
private fun buildInlineStyledText(
    raw: String,
    baseColor: Color
): AnnotatedString {
    val inlineCodeBg = Color.White.copy(alpha = 0.10f)

    return buildAnnotatedString {
        var i = 0
        while (i < raw.length) {
            when {
                raw[i] == '`' -> {
                    val end = raw.indexOf('`', i + 1)
                    if (end != -1) {
                        val codeToken = raw.substring(i + 1, end)
                        append("\u2066")
                        withStyle(
                            SpanStyle(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 14.sp,
                                background = inlineCodeBg,
                                color = baseColor
                            )
                        ) {
                            append(" $codeToken ")
                        }
                        append("\u2069")
                        i = end + 1
                    } else {
                        append(raw[i])
                        i++
                    }
                }

                raw.startsWith("**", i) -> {
                    val end = raw.indexOf("**", i + 2)
                    if (end != -1) {
                        val inner = raw.substring(i + 2, end)
                        withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                            appendWithLatinIsolation(inner)
                        }
                        i = end + 2
                    } else {
                        append("**")
                        i += 2
                    }
                }

                raw[i] == '*' -> {
                    val end = raw.indexOf('*', i + 1)
                    if (end != -1 && end > i + 1) {
                        val inner = raw.substring(i + 1, end)
                        withStyle(SpanStyle(fontStyle = FontStyle.Italic)) {
                            appendWithLatinIsolation(inner)
                        }
                        i = end + 1
                    } else {
                        append(raw[i])
                        i++
                    }
                }

                else -> {
                    val nextMarker = findNextMarkerIndex(raw, i)
                    val segment = raw.substring(i, nextMarker)
                    appendWithLatinIsolation(segment)
                    i = nextMarker
                }
            }
        }
    }
}

private fun AnnotatedString.Builder.appendWithLatinIsolation(text: String) {
    val latinRegex = Regex("[A-Za-z0-9_./:+@#\\-]+(?:\\s+[A-Za-z0-9_./:+@#\\-]+)*")
    var lastEnd = 0
    for (match in latinRegex.findAll(text)) {
        if (match.range.first > lastEnd) {
            append(text.substring(lastEnd, match.range.first))
        }
        val token = match.value
        val hasLetters = token.any { it in 'A'..'Z' || it in 'a'..'z' }
        if (hasLetters) {
            append("\u2066")
            append(token)
            append("\u2069")
        } else {
            append(token)
        }
        lastEnd = match.range.last + 1
    }
    if (lastEnd < text.length) {
        append(text.substring(lastEnd))
    }
}

private fun findNextMarkerIndex(raw: String, start: Int): Int {
    var idx = start + 1
    while (idx < raw.length) {
        val c = raw[idx]
        if (c == '`' || c == '*') return idx
        idx++
    }
    return raw.length
}

private fun parseMarkdownBlocks(input: String): List<MdBlock> {
    val lines = input.replace("\r\n", "\n").split("\n")
    val blocks = mutableListOf<MdBlock>()
    val paragraphBuffer = mutableListOf<String>()
    var inCode = false
    var codeLang = ""
    val codeBuffer = mutableListOf<String>()

    fun flushParagraph() {
        if (paragraphBuffer.isNotEmpty()) {
            blocks.add(MdBlock.Paragraph(paragraphBuffer.joinToString("\n")))
            paragraphBuffer.clear()
        }
    }

    for (line in lines) {
        val trimmed = line.trimStart()
        if (trimmed.startsWith("```")) {
            if (!inCode) {
                flushParagraph()
                inCode = true
                codeLang = trimmed.removePrefix("```").trim()
                codeBuffer.clear()
            } else {
                inCode = false
                blocks.add(MdBlock.CodeBlock(codeLang, codeBuffer.joinToString("\n")))
                codeLang = ""
                codeBuffer.clear()
            }
            continue
        }

        if (inCode) {
            codeBuffer.add(line)
            continue
        }

        if (trimmed.isEmpty()) {
            flushParagraph()
            continue
        }

        when {
            trimmed.startsWith("### ") -> {
                flushParagraph()
                blocks.add(MdBlock.Heading(3, trimmed.removePrefix("### ").trim()))
            }
            trimmed.startsWith("## ") -> {
                flushParagraph()
                blocks.add(MdBlock.Heading(2, trimmed.removePrefix("## ").trim()))
            }
            trimmed.startsWith("# ") -> {
                flushParagraph()
                blocks.add(MdBlock.Heading(1, trimmed.removePrefix("# ").trim()))
            }
            trimmed.startsWith("- ") || trimmed.startsWith("* ") -> {
                flushParagraph()
                blocks.add(MdBlock.BulletItem(trimmed.drop(2).trim()))
            }
            else -> {
                val numbered = Regex("^(\\d+)[.)]\\s+(.*)$").find(trimmed)
                if (numbered != null) {
                    flushParagraph()
                    blocks.add(
                        MdBlock.NumberedItem(
                            index = numbered.groupValues[1],
                            text = numbered.groupValues[2].trim()
                        )
                    )
                } else {
                    paragraphBuffer.add(line)
                }
            }
        }
    }

    if (inCode && codeBuffer.isNotEmpty()) {
        blocks.add(MdBlock.CodeBlock(codeLang, codeBuffer.joinToString("\n")))
    } else {
        flushParagraph()
    }

    return blocks
}
