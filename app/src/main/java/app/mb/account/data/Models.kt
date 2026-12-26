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

data class Settings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val dynamicColor: Boolean = false,
    val searchEngine: SearchEngine = SearchEngine.GOOGLE,
    val homepage: String = DEFAULT_HOME,
    val javaScript: Boolean = true,
    val cookies: Boolean = true,
    val thirdPartyCookies: Boolean = false,
    val desktopDefault: Boolean = false,
    val forceDarkWeb: Boolean = true,
    /** Adblock with uBlock Origin filter lists, on by default. */
    val adBlock: Boolean = true,
    /** When true, links never auto-redirect out to other apps. */
    val disableAutoAppRedirect: Boolean = false,
    val textZoom: Int = 100,
    val appLock: Boolean = false,
    val secureScreen: Boolean = false,
    val clearCacheOnExit: Boolean = false,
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
