package app.mb.account.data

import java.net.IDN
import java.net.URLEncoder

/**
 * Omnibox resolution, Chrome/Brave style:
 * a typed host, IP, localhost or full URL opens directly,
 * everything else becomes a search query.
 */
object UrlResolver {

    private val schemeRegex = Regex("^[a-zA-Z][a-zA-Z0-9+.-]*://.*", RegexOption.DOT_MATCHES_ALL)
    private val hostLike = Regex(
        """^(\[[0-9a-fA-F:]+]|localhost|(\d{1,3}\.){3}\d{1,3}|[^\s./?#@:]+(\.[^\s./?#@:]+)+)(:\d{1,5})?([/?#].*)?$""",
    )
    private val knownTlds = setOf(
        "com", "net", "org", "id", "co", "io", "dev", "app", "me", "info", "biz",
        "xyz", "site", "online", "store", "tech", "ai", "gg", "tv", "cc", "us",
        "uk", "de", "jp", "cn", "in", "au", "br", "ru", "fr", "it", "es", "nl",
        "se", "no", "fi", "dk", "pl", "kr", "tw", "hk", "sg", "my", "th", "vn",
        "ph", "edu", "gov", "mil", "int", "pro", "name", "mobi", "asia", "club",
        "top", "vip", "fun", "life", "world", "today", "news", "blog", "shop",
        "cloud", "digital", "network", "systems", "solutions", "company", "group",
    )

    /** True when [input] should be opened as an address, not searched. */
    fun isUrl(input: String): Boolean {
        val text = input.trim()
        if (text.isEmpty()) return false
        if (schemeRegex.matches(text)) return true
        if (text.startsWith("about:") || text.startsWith("data:") || text.startsWith("blob:")) return true
        if (text.any { it.isWhitespace() }) return false
        if (!hostLike.matches(text)) return false
        val host = text.substringBefore('/').substringBefore('?').substringBefore('#')
            .substringBefore(':').trim('[', ']')
        if (host == "localhost") return true
        if (host.matches(Regex("""(\d{1,3}\.){3}\d{1,3}"""))) {
            return host.split('.').all { (it.toIntOrNull() ?: 999) in 0..255 }
        }
        if (host.contains(':')) return true // IPv6 literal
        val tld = host.substringAfterLast('.').lowercase()
        // Unknown single-label endings are treated as searches ("halo.dunia" is
        // still a host in a browser, but two-label text with a real TLD is the
        // common case; deeper hosts always count as addresses).
        return host.count { it == '.' } >= 2 || tld in knownTlds || tld.length == 2
    }

    /** Resolve omnibox [input] to a loadable URL. */
    fun resolve(input: String, engine: SearchEngine = SearchEngine.GOOGLE): String {
        val text = input.trim()
        if (text.isEmpty()) return DEFAULT_HOME
        if (schemeRegex.matches(text) || text.startsWith("about:") ||
            text.startsWith("data:") || text.startsWith("blob:")
        ) {
            return text
        }
        if (isUrl(text)) {
            val hostPart = text.substringBefore('/').substringBefore('?').substringBefore('#')
            val rest = text.removePrefix(hostPart)
            val asciiHost = runCatching {
                val bare = hostPart.substringBefore(':')
                val port = hostPart.removePrefix(bare)
                IDN.toASCII(bare) + port
            }.getOrDefault(hostPart)
            val local = asciiHost.startsWith("localhost") ||
                asciiHost.matches(Regex("""(\d{1,3}\.){3}\d{1,3}(:\d+)?"""))
            return (if (local) "http://" else "https://") + asciiHost + rest
        }
        return engine.queryUrl + URLEncoder.encode(text, "UTF-8")
    }

    /** Short host label for lists and the omnibox, e.g. `google.com`. */
    fun displayHost(url: String): String {
        val host = url.substringAfter("://", url)
            .substringBefore('/').substringBefore('?').substringBefore('#')
            .substringAfter('@')
        return host.removePrefix("www.").ifBlank { url }
    }

    /** Normalize a user-entered start/home URL; falls back to Google. */
    fun normalizeHome(input: String): String {
        val text = input.trim()
        if (text.isEmpty()) return DEFAULT_HOME
        return if (isUrl(text) || schemeRegex.matches(text)) resolve(text) else DEFAULT_HOME
    }
}
