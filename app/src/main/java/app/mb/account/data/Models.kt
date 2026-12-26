package app.mb.account.data

import java.util.UUID

fun newId(): String = UUID.randomUUID().toString()

data class Account(
    val id: String = newId(),
    val name: String,
    val startUrl: String = DEFAULT_HOME,
    val colorIndex: Int = 0,
    val tag: String = "",
    val pinned: Boolean = false,
    /** Temporary account: site data is wiped when its browser closes. */
    val ephemeral: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val lastOpenedAt: Long = 0L,
    val lastUrl: String = "",
    val lastTitle: String = "",
) {
    /** WebView profile name. One profile per account = isolated session. */
    val profileName: String get() = "mb_$id"
}

data class TabItem(
    val id: String = newId(),
    val accountId: String,
    val url: String,
    val title: String = "",
    val createdAt: Long = System.currentTimeMillis(),
)

data class Bookmark(
    val id: String = newId(),
    val accountId: String,
    val url: String,
    val title: String,
    val createdAt: Long = System.currentTimeMillis(),
)

data class HistoryItem(
    val id: String = newId(),
    val accountId: String,
    val url: String,
    val title: String,
    val visitedAt: Long = System.currentTimeMillis(),
)

enum class ThemeMode { SYSTEM, LIGHT, DARK }
enum class SortMode { RECENT, NAME, CREATED }

enum class SearchEngine(val label: String, val queryUrl: String) {
    GOOGLE("Google", "https://www.google.com/search?q="),
    BING("Bing", "https://www.bing.com/search?q="),
    DUCKDUCKGO("DuckDuckGo", "https://duckduckgo.com/?q="),
    BRAVE("Brave", "https://search.brave.com/search?q="),
}

enum class UserAgentMode(val label: String, val userAgent: String?) {
    DEFAULT("Default", null),
    IPHONE(
        "iPhone (iOS 18)",
        "Mozilla/5.0 (iPhone; CPU iPhone OS 18_0 like Mac OS X) " +
            "AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.0 " +
            "Mobile/15E148 Safari/604.1",
    ),
    ANDROID(
        "Android",
        "Mozilla/5.0 (Linux; Android 15; Pixel 9) AppleWebKit/537.36 " +
            "(KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36",
    ),
    MOZILLA(
        "Mozilla Firefox",
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:133.0) " +
            "Gecko/20100101 Firefox/133.0",
    ),
    BRAVE(
        "Brave",
        "Mozilla/5.0 (Linux; Android 15; Pixel 9) AppleWebKit/537.36 " +
            "(KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36",
    ),
    MICROSOFT(
        "Microsoft Edge",
        "Mozilla/5.0 (Linux; Android 15; Pixel 9) AppleWebKit/537.36 " +
            "(KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36 " +
            "EdgA/131.0.0.0",
    ),
    CUSTOM("Custom", null),
}

/**
 * A user extension (userscript): custom JavaScript and/or CSS injected
 * into matching pages. WebView has no Chrome-extension support, so
 * MB Account runs extensions as userscripts instead.
 */
data class Extension(
    val id: String = java.util.UUID.randomUUID().toString(),
    val name: String = "",
    /** Host pattern: "*", "example.com", or "*.example.com". */
    val match: String = "*",
    val code: String = "",
    val css: String = "",
    val enabled: Boolean = true,
)

data class Settings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val dynamicColor: Boolean = false,
    val searchEngine: SearchEngine = SearchEngine.GOOGLE,
    val homepage: String = DEFAULT_HOME,
    val javaScript: Boolean = true,
    val cookies: Boolean = true,
    val thirdPartyCookies: Boolean = false,
    val desktopDefault: Boolean = false,
    val userAgentMode: UserAgentMode = UserAgentMode.DEFAULT,
    val customUserAgent: String = "",
    val forceDarkWeb: Boolean = false,
    /** Adblock with uBlock Origin filter lists, on by default. */
    val adBlock: Boolean = true,
    /** When true, links never auto-redirect out to other apps. */
    val disableAutoAppRedirect: Boolean = false,
    val textZoom: Int = 100,
    val appLock: Boolean = false,
    val secureScreen: Boolean = false,
    val clearCacheOnExit: Boolean = false,
    val autoUpdate: Boolean = true,
    val extensions: List<Extension> = emptyList(),
    val gridView: Boolean = false,
    val sortMode: SortMode = SortMode.RECENT,
)

data class AppState(
    val accounts: List<Account> = emptyList(),
    val tabs: List<TabItem> = emptyList(),
    val activeTabByAccount: Map<String, String> = emptyMap(),
    val bookmarks: List<Bookmark> = emptyList(),
    val history: List<HistoryItem> = emptyList(),
    val settings: Settings = Settings(),
    val loaded: Boolean = false,
)

const val DEFAULT_HOME = "https://www.google.com"
const val HISTORY_LIMIT_PER_ACCOUNT = 500

/** Run [block], ignoring failures. For best-effort platform calls. */
inline fun ignoreFailure(block: () -> Unit) {
    try {
        block()
    } catch (_: Throwable) {
        // Best effort only; the caller has a safe fallback state.
    }
}
