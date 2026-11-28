package com.frankzhu.hearthhybrid.ui.components

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import com.frankzhu.hearthhybrid.ui.theme.HearthTheme

private val HEADING_LINE_REGEX = Regex("^[ \\t]*(#+)[ \\t]+(.+?)\\s*$")
private val BULLET_LINE_REGEX = Regex("^([ \\t]*)[*-][ \\t]+(.+)$")
private val NUMBERED_LINE_REGEX = Regex("^([ \\t]*)(\\d+\\.\\s+)(.+)$")

@Composable
fun MarkdownText(
    text: String,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier,
) {
    val codeBackground = HearthTheme.colors.codeBg
    val annotated = remember(text, style.fontSize, codeBackground) {
        buildMarkdownAnnotatedString(
            text = text,
            baseFontSize = style.fontSize,
            codeBackground = codeBackground,
        )
    }
    Text(
        text = annotated,
        style = style,
        color = color,
        modifier = modifier,
    )
}

internal fun buildMarkdownAnnotatedString(
    text: String,
    baseFontSize: TextUnit,
    codeBackground: Color,
): AnnotatedString {
    if (text.isEmpty()) return AnnotatedString("")

    val baseSp = if (baseFontSize != TextUnit.Unspecified && baseFontSize.isSp) {
        baseFontSize.value
    } else {
        15f
    }
    val codeStyle = SpanStyle(
        fontFamily = FontFamily.Monospace,
        fontSize = (baseSp * 0.9f).sp,
        background = codeBackground,
    )

    val normalized = text.replace("\r\n", "\n").replace('\r', '\n')
    val lines = normalized.split('\n')

    return buildAnnotatedString {
        for (index in lines.indices) {
            if (index > 0) {
                append('\n')
            }
            val line = lines[index]
            if (line.isBlank()) {
                continue
            }

            val headingMatch = HEADING_LINE_REGEX.matchEntire(line)
            if (headingMatch != null && headingMatch.groupValues[1].length <= 6) {
                val level = headingMatch.groupValues[1].length
                val scale = when (level) {
                    1 -> 1.22f
                    2 -> 1.14f
                    else -> 1.08f
                }
                val headingStyle = SpanStyle(
                    fontWeight = FontWeight.Bold,
                    fontSize = (baseSp * scale).sp,
                )
                withStyle(headingStyle) {
                    appendInlineMarkdown(headingMatch.groupValues[2], codeStyle)
                }
                continue
            }

            val bulletMatch = BULLET_LINE_REGEX.matchEntire(line)
            if (bulletMatch != null) {
                val leadingWhitespace = bulletMatch.groupValues[1]
                var indentSpaces = 0
                for (ch in leadingWhitespace) {
                    indentSpaces += if (ch == '\t') 2 else 1
                }
                val indentLevel = (indentSpaces / 2).coerceAtMost(4)
                append("  ".repeat(indentLevel + 1))
                append("•  ")
                appendInlineMarkdown(bulletMatch.groupValues[2], codeStyle)
                continue
            }

            val numberedMatch = NUMBERED_LINE_REGEX.matchEntire(line)
            if (numberedMatch != null) {
                append(numberedMatch.groupValues[1])
                append(numberedMatch.groupValues[2])
                appendInlineMarkdown(numberedMatch.groupValues[3], codeStyle)
                continue
            }

            appendInlineMarkdown(line, codeStyle)
        }
    }
}

private fun AnnotatedString.Builder.appendInlineMarkdown(
    source: String,
    codeStyle: SpanStyle,
) {
    var i = 0
    val len = source.length
    while (i < len) {
        val ch = source[i]

        if (ch == '`') {
            val closeIdx = source.indexOf('`', i + 1)
            if (closeIdx > i + 1) {
                withStyle(codeStyle) {
                    append(source.substring(i + 1, closeIdx))
                }
                i = closeIdx + 1
                continue
            }
            append('`')
            i += 1
            continue
        }

        if (source.startsWith("***", i)) {
            val closeIdx = findClosingTripleStar(source, i + 3)
            if (closeIdx > i + 3 &&
                !source[i + 3].isWhitespace() &&
                !source[closeIdx - 1].isWhitespace()
            ) {
                withStyle(SpanStyle(fontWeight = FontWeight.Bold, fontStyle = FontStyle.Italic)) {
                    appendInlineMarkdown(source.substring(i + 3, closeIdx), codeStyle)
                }
                i = closeIdx + 3
                continue
            }
        }

        if (source.startsWith("**", i)) {
            val closeIdx = findClosingDoubleStar(source, i + 2)
            if (closeIdx > i + 2 &&
                !source[i + 2].isWhitespace() &&
                !source[closeIdx - 1].isWhitespace()
            ) {
                withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                    appendInlineMarkdown(source.substring(i + 2, closeIdx), codeStyle)
                }
                i = closeIdx + 2
                continue
            }
            append("**")
            i += 2
            continue
        }

        if (ch == '*') {
            val closeIdx = findClosingSingleStar(source, i + 1)
            if (closeIdx > i + 1 &&
                !source[i + 1].isWhitespace() &&
                !source[closeIdx - 1].isWhitespace()
            ) {
                withStyle(SpanStyle(fontStyle = FontStyle.Italic)) {
                    appendInlineMarkdown(source.substring(i + 1, closeIdx), codeStyle)
                }
                i = closeIdx + 1
                continue
            }
            append('*')
            i += 1
            continue
        }

        append(ch)
        i += 1
    }
}

private fun findClosingTripleStar(source: String, start: Int): Int {
    var k = start
    while (k <= source.length - 3) {
        if (source[k] == '`') {
            val endTick = source.indexOf('`', k + 1)
            if (endTick != -1) {
                k = endTick + 1
                continue
            }
        }
        if (source.startsWith("***", k)) {
            return k
        }
        k += 1
    }
    return -1
}

private fun findClosingDoubleStar(source: String, start: Int): Int {
    var k = start
    var singleStarsSeen = 0
    while (k <= source.length - 2) {
        if (source[k] == '`') {
            val endTick = source.indexOf('`', k + 1)
            if (endTick != -1) {
                k = endTick + 1
                continue
            }
        }
        if (source.startsWith("***", k)) {
            return if (singleStarsSeen % 2 == 1) k + 1 else k
        }
        if (source.startsWith("**", k)) {
            return k
        }
        if (source[k] == '*') {
            singleStarsSeen += 1
        }
        k += 1
    }
    return -1
}

private fun findClosingSingleStar(source: String, start: Int): Int {
    var k = start
    while (k < source.length) {
        if (source[k] == '`') {
            val endTick = source.indexOf('`', k + 1)
            if (endTick != -1) {
                k = endTick + 1
                continue
            }
        }
        if (source.startsWith("**", k)) {
            k += 2
            continue
        }
        if (source[k] == '*') {
            return k
        }
        k += 1
    }
    return -1
}
