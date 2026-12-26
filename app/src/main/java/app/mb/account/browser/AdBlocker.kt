package app.mb.account.browser

import app.mb.account.data.ignoreFailure
import android.content.Context
import android.net.Uri
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Built-in adblock powered by the uBlock Origin filter lists.
 *
 * WebView has no extension support, so MB Account runs the same public
 * lists uBlock Origin ships (uAssets + EasyList + EasyPrivacy) through a
 * small native engine:
 *  - network rules (`||domain^`) block ad/tracker requests,
 *  - exception rules (`@@||domain^`) whitelist.
 * Cosmetic CSS rules are intentionally not injected: they can break
 * page layout in a WebView, network blocking does the real work.
 *
 * Lists are downloaded from the upstream repositories, cached on device,
 * and refreshed weekly (or manually from Settings), so blocking always
 * uses the latest uBlock Origin filters. A small built-in domain set
 * covers the first launch before the first download finishes.
 */
object AdBlocker {

    // Video/media CDNs: blocking these breaks playback (YouTube etc).
    private val PROTECTED_MEDIA_DOMAINS = setOf(
        "googlevideo.com", "ytimg.com", "ggpht.com",
        "googleusercontent.com", "youtube.com", "youtu.be",
        "akamaized.net", "cloudfront.net", "fbcdn.net",
        "cdninstagram.com", "twimg.com", "vimeocdn.com",
        "jwplayer.com", "brightcove.com",
    )

    private val AD_URL_MARKERS = listOf(
        "doubleclick.net", "googlesyndication.com", "googleadservices.com",
        "adsbygoogle", "/pagead/", "adservice.google", "/adserver/",
        "amazon-adsystem.com", "taboola.com", "outbrain.com",
        "criteo.com", "adnxs.com", "/adsense/", "moatads.com",
        "/ads/", "/ad/banner", "adsystem", "adnxs", "smartadserver",
    )

    private val LIST_URLS = listOf(
        "https://raw.githubusercontent.com/uBlockOrigin/uAssets/master/filters/filters.txt",
        "https://raw.githubusercontent.com/uBlockOrigin/uAssets/master/filters/privacy.txt",
        "https://raw.githubusercontent.com/uBlockOrigin/uAssets/master/filters/quick-fixes.txt",
        "https://easylist.to/easylist/easylist.txt",
        "https://easylist.to/easylist/easyprivacy.txt",
    )

    private const val CACHE_FILE = "adblock-filters.txt"
    private const val META_FILE = "adblock-meta.txt"
    private const val MAX_AGE_MS = 7L * 24 * 60 * 60 * 1000

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var blockedDomains: Set<String> = TrackerBlocker.domains

    @Volatile
    private var allowedDomains: Set<String> = emptySet()

    @Volatile
    var ruleCount: Int = 0
        private set

    @Volatile
    var updatedAt: Long = 0L
        private set

    @Volatile
    private var appContext: Context? = null

    /** Mirrors the user setting; service-worker filtering reads this. */
    @Volatile
    var enabled: Boolean = true

    fun init(context: Context) {
        appContext = context.applicationContext
        scope.launch {
            loadFromCache()
            val age = System.currentTimeMillis() - updatedAt
            if (updatedAt == 0L || age > MAX_AGE_MS) {
                refresh()
            }
        }
    }

    /** Force-download the latest uBlock Origin lists. Returns rule count. */
    suspend fun refreshNow(): Int = withContext(Dispatchers.IO) { refresh() }

    private fun refresh(): Int {
        val context = appContext ?: return ruleCount
        val downloaded = StringBuilder()
        var success = 0
        for (url in LIST_URLS) {
            ignoreFailure {
                val connection = URL(url).openConnection() as HttpURLConnection
                connection.connectTimeout = 15_000
                connection.readTimeout = 30_000
                connection.setRequestProperty("User-Agent", "MB-Account-Adblock")
                // Error pages are not filter lists; count them as failures
                // so a partial download never replaces a good cache.
                check(connection.responseCode in 200..299) {
                    "HTTP ${connection.responseCode} for $url"
                }
                connection.inputStream.bufferedReader().use { reader ->
                    downloaded.append(reader.readText()).append('\n')
                }
                success++
            }
        }
        // All-or-nothing: a partial download (e.g. easylist.to down while
        // GitHub raw works) must not overwrite the complete cached lists
        // nor refresh the meta timestamp, which would lock out the retry
        // for MAX_AGE_MS (7 days) with silently weakened blocking.
        if (success < LIST_URLS.size || downloaded.isEmpty()) return ruleCount
        val text = downloaded.toString()
        ignoreFailure {
            File(context.filesDir, CACHE_FILE).writeText(text)
            File(context.filesDir, META_FILE)
                .writeText(System.currentTimeMillis().toString())
        }
        parse(text)
        updatedAt = System.currentTimeMillis()
        return ruleCount
    }

    private fun loadFromCache() {
        val context = appContext ?: return
        ignoreFailure {
            val meta = File(context.filesDir, META_FILE)
            if (meta.exists()) {
                updatedAt = meta.readText().trim().toLongOrNull() ?: 0L
            }
            val cache = File(context.filesDir, CACHE_FILE)
            if (cache.exists() && cache.length() > 0) {
                parse(cache.readText())
            }
        }
    }

    private fun parse(text: String) {
        val blocked = HashSet<String>(TrackerBlocker.domains)
        val allowed = HashSet<String>()
        var rules = 0
        for (rawLine in text.lineSequence()) {
            val line = rawLine.trim()
            if (line.isEmpty() || line.startsWith("!") || line.startsWith("[")) continue
            rules++
            when {
                line.startsWith("@@||") -> extractDomain(line.substring(4))
                    ?.let { allowed.add(it) }

                line.startsWith("||") -> extractDomain(line.substring(2))
                    ?.let { blocked.add(it) }

            }
        }
        blockedDomains = blocked
        allowedDomains = allowed
        ruleCount = rules
    }

    /**
     * Only domain-wide rules become domain blocks: `||domain^`,
     * optionally `$third-party`. Path-specific or option-restricted
     * rules (e.g. `||googlevideo.com/videoplayback$...`) must NOT
     * block the whole domain — that breaks video playback and sites.
     */
    private fun extractDomain(rule: String): String? {
        val caret = rule.indexOf('^')
        val dollar = rule.indexOf('$')
        val domainEnd = when {
            caret >= 0 -> caret
            dollar >= 0 -> dollar
            else -> rule.length
        }
        val domain = rule.substring(0, domainEnd)
            .trim()
            .lowercase()
            .removePrefix("*.")
        // Anything between domain and options other than ^ means the
        // rule is path/port specific: skip it.
        val between = rule.substring(domainEnd)
        val options = when {
            between.isEmpty() -> ""
            between == "^" -> ""
            between.startsWith("^$") -> between.substring(2)
            between.startsWith("$") -> between.substring(1)
            else -> return null
        }
        if (options.isNotEmpty()) {
            val allowed = setOf("third-party", "3p")
            val parts = options.split(',').map { it.trim().lowercase() }
            if (!parts.all { it in allowed }) return null
        }
        if (domain.isEmpty() || domain.contains('*') || domain.contains(' ')) return null
        if (!domain.contains('.')) return null
        if (!domain.all { it.isLetterOrDigit() || it == '-' || it == '.' || it == '_' }) {
            return null
        }
        return domain
    }


    /**
     * True when [uri] is an ad/tracker request that should be blocked.
     * First-party assets (same site as [pageUrl]) are never blocked:
     * filter lists occasionally match a site's own CSS/JS/font hosts,
     * which breaks rendering instead of removing ads.
     */
    fun shouldBlock(uri: Uri, isMainFrame: Boolean, pageUrl: String? = null): Boolean {
        // Adblock must never crash the browser, whatever a site sends.
        return runCatching { shouldBlockInternal(uri, isMainFrame, pageUrl) }
            .getOrDefault(false)
    }

    private fun shouldBlockInternal(
        uri: Uri,
        isMainFrame: Boolean,
        pageUrl: String?,
    ): Boolean {
        if (isMainFrame) return false
        val host = uri.host?.lowercase() ?: return false
        // Ad markers in the URL itself (also catches ads proxied
        // through the site's own domain, e.g. web proxies).
        val urlText = uri.toString().lowercase()
        if (AD_URL_MARKERS.any { urlText.contains(it) }) return true
        val pageHost = pageUrl?.let { Uri.parse(it).host?.lowercase() }
        if (pageHost != null && registrableDomain(host) == registrableDomain(pageHost)) {
            return false
        }
        if (registrableDomain(host) in PROTECTED_MEDIA_DOMAINS) return false
        if (matchesAny(host, allowedDomains)) return false
        return matchesAny(host, blockedDomains)
    }

    private fun registrableDomain(host: String): String {
        val parts = host.split('.')
        if (parts.size <= 2) return host
        // Common two-level public suffixes (co.id, com.au, ...).
        val twoLevel = setOf("co", "com", "org", "net", "ac", "go", "or", "sch")
        return if (parts[parts.size - 2] in twoLevel && parts.last().length == 2) {
            parts.takeLast(3).joinToString(".")
        } else {
            parts.takeLast(2).joinToString(".")
        }
    }

    private fun matchesAny(host: String, domains: Set<String>): Boolean {
        var candidate = host
        while (true) {
            if (candidate in domains) return true
            val dot = candidate.indexOf('.')
            if (dot < 0) return false
            candidate = candidate.substring(dot + 1)
            if (!candidate.contains('.')) {
                return candidate in domains
            }
        }
    }

}

/**
 * Also filter requests made by service workers, not just pages.
 * Installed once; honours [AdBlocker.enabled] at request time.
 */
private var serviceWorkerFilterInstalled = false

/** Call after the first WebView exists; safe to call repeatedly. */
fun ensureServiceWorkerFilter() {
    if (serviceWorkerFilterInstalled) return
    serviceWorkerFilterInstalled = true
    installServiceWorkerFilter()
}

private fun installServiceWorkerFilter() {
    if (!androidx.webkit.WebViewFeature.isFeatureSupported(
            androidx.webkit.WebViewFeature.SERVICE_WORKER_BASIC_USAGE,
        )
    ) {
        return
    }
    app.mb.account.data.ignoreFailure {
        androidx.webkit.ServiceWorkerControllerCompat.getInstance()
            .setServiceWorkerClient(
                object : androidx.webkit.ServiceWorkerClientCompat() {
                    override fun shouldInterceptRequest(
                        request: android.webkit.WebResourceRequest,
                    ): android.webkit.WebResourceResponse? {
                        return runCatching {
                        if (AdBlocker.enabled &&
                            AdBlocker.shouldBlock(
                                request.url,
                                request.isForMainFrame,
                                request.requestHeaders?.get("Referer"),
                            )
                        ) {
                            return android.webkit.WebResourceResponse(
                                "text/plain",
                                "utf-8",
                                java.io.ByteArrayInputStream(ByteArray(0)),
                            )
                        }
                        null
                        }.getOrNull()
                    }
                },
            )
    }
}
