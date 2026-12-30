@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
package com.querydoc.lecturerecorder.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.ClickableText
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

@Composable
fun ConspectMarkdown(
    markdown: String,
    onCitationClick: ((Int) -> Unit)? = null,
    collapsedSections: Set<String> = emptySet(),
    onToggleSection: ((String) -> Unit)? = null,
    sectionRequesters: Map<String, BringIntoViewRequester> = emptyMap(),
    sectionPositions: MutableMap<String, Int>? = null,
    bodyScale: Float = 1f,
) {
    val lines = markdown.lines()
    val bodyStyle = MaterialTheme.typography.bodyMedium.copy(
        fontSize = (14f * bodyScale).sp,
        lineHeight = (20f * bodyScale).sp,
    )
    var skippedSection: String? = null
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        var index = 0
        while (index < lines.size) {
            val line = lines[index].trimEnd()
            val trimmed = line.trim()
            if (trimmed.startsWith("## ")) {
                val sectionTitle = trimmed.removePrefix("## ").trim()
                val collapsed = sectionTitle in collapsedSections
                val requester = sectionRequesters[sectionTitle]
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(if (requester != null) Modifier.bringIntoViewRequester(requester) else Modifier)
                        .then(
                            if (sectionPositions != null) {
                                Modifier.onGloballyPositioned {
                                    sectionPositions[sectionTitle] = it.positionInRoot().y.roundToInt()
                                }
                            } else Modifier
                        )
                        .then(if (onToggleSection != null) Modifier.clickable { onToggleSection(sectionTitle) } else Modifier)
                        .padding(top = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = sectionTitle,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFF0F172A),
                        modifier = Modifier.weight(1f),
                    )
                    if (onToggleSection != null) {
                        Icon(
                            imageVector = if (collapsed) Icons.Filled.ChevronRight else Icons.Filled.ExpandMore,
                            contentDescription = if (collapsed) "Развернуть раздел" else "Свернуть раздел",
                            tint = Color(0xFF64748B),
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
                skippedSection = if (collapsed) sectionTitle else null
                index += 1
                continue
            }
            if (skippedSection != null) {
                index += 1
                continue
            }
            if (trimmed.startsWith("$$")) {
                val formula = StringBuilder()
                val first = trimmed.removePrefix("$$")
                if (first.endsWith("$$")) {
                    formula.append(first.removeSuffix("$$"))
                    index += 1
                } else {
                    formula.append(first)
                    index += 1
                    while (index < lines.size) {
                        val next = lines[index].trim()
                        if (next.contains("$$")) {
                            formula.append(' ').append(next.substringBefore("$$"))
                            index += 1
                            break
                        }
                        formula.append(' ').append(next)
                        index += 1
                    }
                }
                FormulaBlock(formula.toString(), bodyStyle)
                continue
            }
            when {
                line.startsWith("# ") -> Text(
                    text = line.removePrefix("# ").trim(),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                )
                line.startsWith("- ") || line.startsWith("* ") -> Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text("•", style = bodyStyle, color = Color(0xFF4338CA))
                    CitationText(
                        text = line.drop(2).trim(),
                        onCitationClick = onCitationClick,
                        style = bodyStyle,
                        modifier = Modifier.weight(1f),
                    )
                }
                line.isBlank() -> Spacer(Modifier.height(4.dp))
                else -> CitationText(
                    text = line,
                    onCitationClick = onCitationClick,
                    style = bodyStyle,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            index += 1
        }
    }
}

@Composable
private fun FormulaBlock(formula: String, bodyStyle: TextStyle) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xFFF1F5F9), RoundedCornerShape(8.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp),
    ) {
        Text(
            text = latexToReadable(formula),
            style = bodyStyle.copy(fontFamily = FontFamily.Monospace),
            color = Color(0xFF1E293B),
        )
    }
}

@Composable
private fun CitationText(
    text: String,
    onCitationClick: ((Int) -> Unit)?,
    style: TextStyle,
    modifier: Modifier = Modifier,
) {
    val annotated = inlineFormatted(text)
    if (onCitationClick == null || annotated.getStringAnnotations("citation", 0, annotated.length).isEmpty()) {
        Text(text = annotated, style = style, modifier = modifier)
        return
    }
    ClickableText(
        text = annotated,
        style = style,
        modifier = modifier,
        onClick = { offset ->
            annotated.getStringAnnotations("citation", offset, offset).firstOrNull()?.let { annotation ->
                annotation.item.toIntOrNull()?.let(onCitationClick)
            }
        },
    )
}

private fun inlineFormatted(text: String): AnnotatedString = buildAnnotatedString {
    val parts = text.split("**")
    parts.forEachIndexed { index, part ->
        if (index % 2 == 1) {
            withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { appendWithCitations(part) }
        } else {
            appendWithCitations(part)
        }
    }
}

private fun AnnotatedString.Builder.appendWithCitations(text: String) {
    val math = Regex("""\$([^$]+)\$""")
    var cursor = 0
    math.findAll(text).forEach { match ->
        if (match.range.first > cursor) appendWithPlainCitations(text.substring(cursor, match.range.first))
        withStyle(
            SpanStyle(
                fontFamily = FontFamily.Monospace,
                background = Color(0xFFF1F5F9),
                color = Color(0xFF1E293B),
            ),
        ) {
            append(latexToReadable(match.groupValues[1]))
        }
        cursor = match.range.last + 1
    }
    if (cursor < text.length) appendWithPlainCitations(text.substring(cursor))
}

private fun AnnotatedString.Builder.appendWithPlainCitations(text: String) {
    val regex = Regex("""\[(\d+)]""")
    var cursor = 0
    regex.findAll(text).forEach { match ->
        if (match.range.first > cursor) append(text.substring(cursor, match.range.first))
        val start = length
        val label = match.value
        pushStyle(
            SpanStyle(
                color = Color(0xFF4338CA),
                textDecoration = TextDecoration.Underline,
                fontWeight = FontWeight.Medium,
            ),
        )
        append(label)
        pop()
        addStringAnnotation("citation", match.groupValues[1], start, length)
        cursor = match.range.last + 1
    }
    if (cursor < text.length) append(text.substring(cursor))
}

private val greekCommands = mapOf(
    "alpha" to "α", "beta" to "β", "gamma" to "γ", "delta" to "δ", "epsilon" to "ε",
    "theta" to "θ", "lambda" to "λ", "mu" to "μ", "pi" to "π", "rho" to "ρ",
    "sigma" to "σ", "tau" to "τ", "phi" to "φ", "omega" to "ω", "Delta" to "Δ",
    "Omega" to "Ω", "Sigma" to "Σ", "infty" to "∞", "sum" to "Σ", "int" to "∫",
    "cdot" to "·", "times" to "×", "le" to "≤", "ge" to "≥", "neq" to "≠",
    "pm" to "±", "approx" to "≈", "to" to "→", "rightarrow" to "→",
)

private val superscripts = mapOf(
    '0' to '⁰', '1' to '¹', '2' to '²', '3' to '³', '4' to '⁴',
    '5' to '⁵', '6' to '⁶', '7' to '⁷', '8' to '⁸', '9' to '⁹',
    '+' to '⁺', '-' to '⁻', 'n' to 'ⁿ', 'i' to 'ⁱ', 'x' to 'ˣ',
)

private val subscripts = mapOf(
    '0' to '₀', '1' to '₁', '2' to '₂', '3' to '₃', '4' to '₄',
    '5' to '₅', '6' to '₆', '7' to '₇', '8' to '₈', '9' to '₉',
    '+' to '₊', '-' to '₋', 'i' to 'ᵢ', 'j' to 'ⱼ', 'n' to 'ₙ', 'k' to 'ₖ',
)

private fun latexToReadable(raw: String): String {
    var value = raw.trim()
    value = value.replace(Regex("""\\text\{([^{}]*)\}"""), "$1")
    value = value.replace(Regex("""\\frac\{([^{}]*)\}\{([^{}]*)\}"""), "($1)/($2)")
    value = value.replace(Regex("""\\sqrt\{([^{}]*)\}"""), "√($1)")
    value = value.replace(Regex("""\\(left|right|,|;|!|quad|qquad)"""), "")
    greekCommands.forEach { (command, symbol) -> value = value.replace("\\" + command, symbol) }
    value = renderScripts(value, '^', superscripts)
    value = renderScripts(value, '_', subscripts)
    value = value.replace("{", "").replace("}", "")
    value = value.replace("\\", "")
    return value.replace(Regex("""\s+"""), " ").trim()
}

private fun renderScripts(value: String, marker: Char, map: Map<Char, Char>): String {
    val result = StringBuilder()
    var index = 0
    while (index < value.length) {
        val ch = value[index]
        if (ch != marker || index + 1 >= value.length) {
            result.append(ch)
            index += 1
            continue
        }

        var nextIndex = index + 1
        var token: String? = null
        if (value[nextIndex] == '{') {
            var depth = 0
            var end = nextIndex
            while (end < value.length) {
                when (value[end]) {
                    '{' -> depth += 1
                    '}' -> {
                        depth -= 1
                        if (depth == 0) break
                    }
                }
                end += 1
            }
            if (depth == 0 && end < value.length) {
                token = value.substring(nextIndex + 1, end)
                nextIndex = end + 1
            }
        } else {
            // Models often write 10^30 instead of 10^{30}; treat a run of
            // digits (with sign) as the exponent/subscript.
            var end = nextIndex
            if (value[end] == '-' || value[end] == '+') end += 1
            if (end < value.length && value[end].isDigit()) {
                while (end < value.length && value[end].isDigit()) end += 1
                token = value.substring(nextIndex, end)
                nextIndex = end
            } else {
                token = value[nextIndex].toString()
                nextIndex += 1
            }
        }

        if (token == null) {
            result.append(ch)
            index += 1
            continue
        }
        if (token.isNotEmpty() && token.all { map.containsKey(it) }) {
            token.forEach { result.append(map.getValue(it)) }
        } else {
            result.append(ch).append(token)
        }
        index = nextIndex
    }
    return result.toString()
}
