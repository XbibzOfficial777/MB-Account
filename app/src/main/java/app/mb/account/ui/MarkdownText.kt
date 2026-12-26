package app.mb.account.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Small, dependency-free Markdown renderer for release changelogs:
 * headings, bold, italic, inline code, links, bullet/numbered lists,
 * blockquotes, and horizontal rules.
 */
@Composable
fun MarkdownText(markdown: String, modifier: Modifier = Modifier) {
    val primary = MaterialTheme.colorScheme.primary
    val codeBg = MaterialTheme.colorScheme.surfaceContainerHighest
    Column(modifier) {
        markdown.lines().forEach { rawLine ->
            val line = rawLine.trimEnd()
            when {
                line.isBlank() -> Text("", fontSize = 6.sp)
                line.startsWith("### ") -> Text(
                    inline(line.removePrefix("### "), primary, codeBg),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(top = 10.dp, bottom = 2.dp),
                )
                line.startsWith("## ") -> Text(
                    inline(line.removePrefix("## "), primary, codeBg),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(top = 12.dp, bottom = 2.dp),
                )
                line.startsWith("# ") -> Text(
                    inline(line.removePrefix("# "), primary, codeBg),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(top = 12.dp, bottom = 2.dp),
                )
                line.startsWith("---") || line.startsWith("***") -> Text(
                    "─".repeat(24),
                    color = MaterialTheme.colorScheme.outlineVariant,
                    modifier = Modifier.padding(vertical = 6.dp),
                )
                line.startsWith("> ") -> Text(
                    inline(line.removePrefix("> "), primary, codeBg),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 12.dp, top = 2.dp, bottom = 2.dp),
                )
                line.startsWith("- ") || line.startsWith("* ") -> Text(
                    buildAnnotatedString {
                        append("•  ")
                        append(inline(line.substring(2), primary, codeBg))
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(start = 8.dp, top = 2.dp, bottom = 2.dp),
                )
                NUMBERED.containsMatchIn(line) -> Text(
                    inline(line, primary, codeBg),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(start = 8.dp, top = 2.dp, bottom = 2.dp),
                )
                line.startsWith("|") -> Text(
                    line.trim('|').split('|').joinToString("  ·  ") { it.trim() },
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = FontFamily.Monospace,
                    modifier = Modifier.padding(vertical = 2.dp),
                )
                else -> Text(
                    inline(line, primary, codeBg),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(vertical = 2.dp),
                )
            }
        }
    }
}

private val NUMBERED = Regex("""^\d+[.)]\s""")
private val INLINE = Regex(
    """(\*\*[^*]+\*\*|__[^_]+__|\*[^*]+\*|_[^_]+_|`[^`]+`|\[[^\]]+\]\([^)]+\))""",
)

private fun inline(
    text: String,
    linkColor: androidx.compose.ui.graphics.Color,
    codeBg: androidx.compose.ui.graphics.Color,
): AnnotatedString = buildAnnotatedString {
    var last = 0
    for (match in INLINE.findAll(text)) {
        if (match.range.first > last) {
            append(text.substring(last, match.range.first))
        }
        val token = match.value
        when {
            token.startsWith("**") || token.startsWith("__") -> withStyle(
                SpanStyle(fontWeight = FontWeight.Bold),
            ) { append(token.substring(2, token.length - 2)) }

            token.startsWith("`") -> withStyle(
                SpanStyle(fontFamily = FontFamily.Monospace, background = codeBg),
            ) { append(token.substring(1, token.length - 1)) }

            token.startsWith("[") -> {
                val label = token.substring(1, token.indexOf(']'))
                withStyle(
                    SpanStyle(
                        color = linkColor,
                        textDecoration = TextDecoration.Underline,
                    ),
                ) { append(label) }
            }

            else -> withStyle(
                SpanStyle(fontStyle = androidx.compose.ui.text.font.FontStyle.Italic),
            ) { append(token.substring(1, token.length - 1)) }
        }
        last = match.range.last + 1
    }
    if (last < text.length) append(text.substring(last))
}
