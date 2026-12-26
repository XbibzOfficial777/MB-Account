package app.mb.account.data

import java.net.URLDecoder
import java.nio.charset.StandardCharsets

data class ParsedCookie(
    val name: String,
    val value: String,
    /** Raw value exactly as sent, before any decoding. */
    val rawValue: String = value,
)

/**
 * Proper cookie-header parsing for the DevTools cookie viewer.
 *
 * Handles the messy real-world cases: values containing `=`, quoted
 * values, empty values, stray spaces/semicolons, duplicate names
 * (last one wins, like browsers), and percent-encoded values.
 */
object CookieParser {

    fun parse(header: String?): List<ParsedCookie> {
        if (header.isNullOrBlank()) return emptyList()
        val byName = LinkedHashMap<String, ParsedCookie>()
        for (part in splitOutsideQuotes(header)) {
            val trimmed = part.trim()
            if (trimmed.isEmpty()) continue
            val eq = trimmed.indexOf('=')
            if (eq <= 0) continue
            val name = trimmed.substring(0, eq).trim()
            if (name.isEmpty() || name.any { it.isWhitespace() }) continue
            var raw = trimmed.substring(eq + 1).trim()
            if (raw.length >= 2 && raw.first() == '"' && raw.last() == '"') {
                raw = raw.substring(1, raw.length - 1)
            }
            byName[name] = ParsedCookie(
                name = name,
                value = decode(raw),
                rawValue = raw,
            )
        }
        return byName.values.toList()
    }

    /** Serialize back to a `Cookie:` header value. */
    fun toHeader(cookies: List<ParsedCookie>): String =
        cookies.joinToString("; ") { "${it.name}=${it.rawValue}" }

    /** JSON export with proper string escaping. */
    fun toJson(cookies: List<ParsedCookie>, domain: String): String {
        fun esc(value: String): String = buildString {
            for (ch in value) {
                when (ch) {
                    '\\' -> append("\\\\")
                    '"' -> append("\\\"")
                    '\n' -> append("\\n")
                    '\r' -> append("\\r")
                    '\t' -> append("\\t")
                    else -> append(ch)
                }
            }
        }
        return cookies.joinToString(
            separator = ",\n",
            prefix = "[\n",
            postfix = "\n]",
        ) { cookie ->
            "  {\"name\": \"${esc(cookie.name)}\", " +
                "\"value\": \"${esc(cookie.value)}\", " +
                "\"domain\": \"${esc(domain)}\", \"path\": \"/\"}"
        }
    }

    private fun splitOutsideQuotes(header: String): List<String> {
        val parts = mutableListOf<String>()
        val current = StringBuilder()
        var inQuotes = false
        for (ch in header) {
            when {
                ch == '"' -> {
                    inQuotes = !inQuotes
                    current.append(ch)
                }
                ch == ';' && !inQuotes -> {
                    parts.add(current.toString())
                    current.clear()
                }
                else -> current.append(ch)
            }
        }
        if (current.isNotEmpty()) parts.add(current.toString())
        return parts
    }

    private fun decode(raw: String): String {
        if (!raw.contains('%')) return raw
        return runCatching {
            URLDecoder.decode(raw, StandardCharsets.UTF_8.name())
        }.getOrDefault(raw)
    }
}
