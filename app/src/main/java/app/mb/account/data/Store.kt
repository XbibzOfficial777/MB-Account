package app.mb.account.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "mb_account")
private val STATE_KEY = stringPreferencesKey("state_json_v1")

/**
 * Single source of truth. State lives in memory as a [StateFlow] and is
 * persisted as one JSON document in DataStore — no database, no codegen,
 * fast enough for thousands of accounts.
 */
class Store(context: Context) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _state = MutableStateFlow(AppState())
    val state: StateFlow<AppState> = _state.asStateFlow()

    init {
        scope.launch {
            val raw = runCatching {
                appContext.dataStore.data.first()[STATE_KEY]
            }.getOrNull()
            _state.value = decode(raw).copy(loaded = true)
        }
    }

    /** Apply a mutation and persist it. */
    fun update(transform: (AppState) -> AppState) {
        val next = transform(_state.value)
        _state.value = next
        scope.launch {
            ignoreFailure {
                appContext.dataStore.edit { it[STATE_KEY] = encode(next) }
            }
        }
    }

    // -- Accounts ------------------------------------------------------------

    fun addAccount(account: Account) = update { it.copy(accounts = it.accounts + account) }

    fun addAccounts(accounts: List<Account>) =
        update { it.copy(accounts = it.accounts + accounts) }

    fun editAccount(account: Account) = update { state ->
        state.copy(accounts = state.accounts.map { if (it.id == account.id) account else it })
    }

    fun removeAccounts(ids: Set<String>) = update { state ->
        state.copy(
            accounts = state.accounts.filterNot { it.id in ids },
            tabs = state.tabs.filterNot { it.accountId in ids },
            bookmarks = state.bookmarks.filterNot { it.accountId in ids },
            history = state.history.filterNot { it.accountId in ids },
            activeTabByAccount = state.activeTabByAccount - ids,
        )
    }

    fun touchAccount(accountId: String, url: String, title: String) = update { state ->
        state.copy(
            accounts = state.accounts.map {
                if (it.id == accountId) {
                    it.copy(
                        lastOpenedAt = System.currentTimeMillis(),
                        lastUrl = url.ifBlank { it.lastUrl },
                        lastTitle = title.ifBlank { it.lastTitle },
                    )
                } else {
                    it
                }
            },
        )
    }

    // -- Tabs ----------------------------------------------------------------

    fun setTabs(accountId: String, tabs: List<TabItem>, activeTabId: String?) = update { state ->
        state.copy(
            tabs = state.tabs.filterNot { it.accountId == accountId } + tabs,
            activeTabByAccount = if (activeTabId == null) {
                state.activeTabByAccount - accountId
            } else {
                state.activeTabByAccount + (accountId to activeTabId)
            },
        )
    }

    fun updateTab(tab: TabItem) = update { state ->
        state.copy(tabs = state.tabs.map { if (it.id == tab.id) tab else it })
    }

    // -- Bookmarks & history -------------------------------------------------

    fun toggleBookmark(accountId: String, url: String, title: String): Boolean {
        val exists = _state.value.bookmarks.any { it.accountId == accountId && it.url == url }
        update { state ->
            state.copy(
                bookmarks = if (exists) {
                    state.bookmarks.filterNot { it.accountId == accountId && it.url == url }
                } else {
                    state.bookmarks + Bookmark(
                        accountId = accountId,
                        url = url,
                        title = title.ifBlank { UrlResolver.displayHost(url) },
                    )
                },
            )
        }
        return !exists
    }

    fun removeBookmark(id: String) = update { state ->
        state.copy(bookmarks = state.bookmarks.filterNot { it.id == id })
    }

    fun recordHistory(accountId: String, url: String, title: String) {
        if (url.isBlank() || url.startsWith("about:") || url.startsWith("data:")) return
        val current = _state.value.history
        val last = current.lastOrNull { it.accountId == accountId }
        if (last?.url == url) return
        update { state ->
            val mine = state.history.filter { it.accountId == accountId } +
                HistoryItem(accountId = accountId, url = url, title = title)
            val trimmed = mine.takeLast(HISTORY_LIMIT_PER_ACCOUNT)
            state.copy(
                history = state.history.filterNot { it.accountId == accountId } + trimmed,
            )
        }
    }

    fun clearHistory(accountId: String) = update { state ->
        state.copy(history = state.history.filterNot { it.accountId == accountId })
    }

    fun removeHistory(id: String) = update { state ->
        state.copy(history = state.history.filterNot { it.id == id })
    }

    // -- Settings ------------------------------------------------------------

    fun updateSettings(transform: (Settings) -> Settings) = update { state ->
        state.copy(settings = transform(state.settings))
    }

    // -- Export / import (metadata only, never cookies) ----------------------

    fun exportJson(): String {
        val root = JSONObject()
        root.put("app", "MB Account")
        root.put("version", 1)
        root.put(
            "accounts",
            JSONArray().apply {
                _state.value.accounts.forEach { account ->
                    put(
                        JSONObject()
                            .put("name", account.name)
                            .put("startUrl", account.startUrl)
                            .put("colorIndex", account.colorIndex)
                            .put("tag", account.tag)
                            .put("pinned", account.pinned)
                            .put("ephemeral", account.ephemeral),
                    )
                }
            },
        )
        return root.toString(2)
    }

    /** Returns how many accounts were imported. New ids = fresh sessions. */
    fun importJson(raw: String): Int {
        val accounts = runCatching {
            val array = JSONObject(raw).optJSONArray("accounts") ?: JSONArray()
            List(array.length()) { index ->
                val item = array.getJSONObject(index)
                Account(
                    name = item.optString("name").ifBlank { "Akun" },
                    startUrl = UrlResolver.normalizeHome(item.optString("startUrl")),
                    colorIndex = item.optInt("colorIndex", 0),
                    tag = item.optString("tag"),
                    pinned = item.optBoolean("pinned", false),
                    ephemeral = item.optBoolean("ephemeral", false),
                )
            }
        }.getOrDefault(emptyList())
        if (accounts.isNotEmpty()) addAccounts(accounts)
        return accounts.size
    }

    // -- JSON codec ----------------------------------------------------------

    private fun encode(state: AppState): String {
        val root = JSONObject()
        root.put("accounts", JSONArray().apply {
            state.accounts.forEach { a ->
                put(
                    JSONObject()
                        .put("id", a.id).put("name", a.name).put("startUrl", a.startUrl)
                        .put("colorIndex", a.colorIndex).put("tag", a.tag)
                        .put("pinned", a.pinned).put("ephemeral", a.ephemeral)
                        .put("createdAt", a.createdAt).put("lastOpenedAt", a.lastOpenedAt)
                        .put("lastUrl", a.lastUrl).put("lastTitle", a.lastTitle),
                )
            }
        })
        root.put("tabs", JSONArray().apply {
            state.tabs.forEach { t ->
                put(
                    JSONObject()
                        .put("id", t.id).put("accountId", t.accountId)
                        .put("url", t.url).put("title", t.title)
                        .put("createdAt", t.createdAt),
                )
            }
        })
        root.put("activeTabs", JSONObject(state.activeTabByAccount))
        root.put("bookmarks", JSONArray().apply {
            state.bookmarks.forEach { b ->
                put(
                    JSONObject()
                        .put("id", b.id).put("accountId", b.accountId)
                        .put("url", b.url).put("title", b.title)
                        .put("createdAt", b.createdAt),
                )
            }
        })
        root.put("history", JSONArray().apply {
            state.history.forEach { h ->
                put(
                    JSONObject()
                        .put("id", h.id).put("accountId", h.accountId)
                        .put("url", h.url).put("title", h.title)
                        .put("visitedAt", h.visitedAt),
                )
            }
        })
        val s = state.settings
        root.put(
            "settings",
            JSONObject()
                .put("themeMode", s.themeMode.name)
                .put("dynamicColor", s.dynamicColor)
                .put("searchEngine", s.searchEngine.name)
                .put("homepage", s.homepage)
                .put("javaScript", s.javaScript)
                .put("cookies", s.cookies)
                .put("thirdPartyCookies", s.thirdPartyCookies)
                .put("desktopDefault", s.desktopDefault)
                .put("userAgentMode", s.userAgentMode.name)
                .put("customUserAgent", s.customUserAgent)
                .put("forceDarkWebV2", s.forceDarkWeb)
                .put("adBlock", s.adBlock)
                .put("disableAutoAppRedirect", s.disableAutoAppRedirect)
                .put("textZoom", s.textZoom)
                .put("appLock", s.appLock)
                .put("secureScreen", s.secureScreen)
                .put("clearCacheOnExit", s.clearCacheOnExit)
                .put("autoUpdate", s.autoUpdate)
                .put(
                    "extensions",
                    org.json.JSONArray().apply {
                        s.extensions.forEach { ext ->
                            put(
                                org.json.JSONObject()
                                    .put("id", ext.id)
                                    .put("name", ext.name)
                                    .put("match", ext.match)
                                    .put("code", ext.code)
                                    .put("css", ext.css)
                                    .put("enabled", ext.enabled),
                            )
                        }
                    },
                )
                .put("gridView", s.gridView)
                .put("sortMode", s.sortMode.name),
        )
        return root.toString()
    }

    private fun decode(raw: String?): AppState {
        if (raw.isNullOrBlank()) return AppState()
        return runCatching {
            val root = JSONObject(raw)
            fun array(name: String): JSONArray = root.optJSONArray(name) ?: JSONArray()
            val accounts = List(array("accounts").length()) { i ->
                val o = array("accounts").getJSONObject(i)
                Account(
                    id = o.optString("id").ifBlank { newId() },
                    name = o.optString("name").ifBlank { "Akun" },
                    startUrl = o.optString("startUrl").ifBlank { DEFAULT_HOME },
                    colorIndex = o.optInt("colorIndex", 0),
                    tag = o.optString("tag"),
                    pinned = o.optBoolean("pinned", false),
                    ephemeral = o.optBoolean("ephemeral", false),
                    createdAt = o.optLong("createdAt", System.currentTimeMillis()),
                    lastOpenedAt = o.optLong("lastOpenedAt", 0L),
                    lastUrl = o.optString("lastUrl"),
                    lastTitle = o.optString("lastTitle"),
                )
            }
            val tabs = List(array("tabs").length()) { i ->
                val o = array("tabs").getJSONObject(i)
                TabItem(
                    id = o.optString("id").ifBlank { newId() },
                    accountId = o.optString("accountId"),
                    url = o.optString("url").ifBlank { DEFAULT_HOME },
                    title = o.optString("title"),
                    createdAt = o.optLong("createdAt", System.currentTimeMillis()),
                )
            }
            val active = mutableMapOf<String, String>()
            root.optJSONObject("activeTabs")?.let { obj ->
                obj.keys().forEach { key -> active[key] = obj.optString(key) }
            }
            val bookmarks = List(array("bookmarks").length()) { i ->
                val o = array("bookmarks").getJSONObject(i)
                Bookmark(
                    id = o.optString("id").ifBlank { newId() },
                    accountId = o.optString("accountId"),
                    url = o.optString("url"),
                    title = o.optString("title"),
                    createdAt = o.optLong("createdAt", System.currentTimeMillis()),
                )
            }
            val history = List(array("history").length()) { i ->
                val o = array("history").getJSONObject(i)
                HistoryItem(
                    id = o.optString("id").ifBlank { newId() },
                    accountId = o.optString("accountId"),
                    url = o.optString("url"),
                    title = o.optString("title"),
                    visitedAt = o.optLong("visitedAt", System.currentTimeMillis()),
                )
            }
            val so = root.optJSONObject("settings") ?: JSONObject()
            val settings = Settings(
                themeMode = enumOr(so.optString("themeMode"), ThemeMode.SYSTEM),
                dynamicColor = so.optBoolean("dynamicColor", false),
                searchEngine = enumOr(so.optString("searchEngine"), SearchEngine.GOOGLE),
                homepage = so.optString("homepage").ifBlank { DEFAULT_HOME },
                javaScript = so.optBoolean("javaScript", true),
                cookies = so.optBoolean("cookies", true),
                thirdPartyCookies = so.optBoolean("thirdPartyCookies", false),
                desktopDefault = so.optBoolean("desktopDefault", false),
                userAgentMode = enumOr(so.optString("userAgentMode"), UserAgentMode.DEFAULT),
                customUserAgent = so.optString("customUserAgent"),
                forceDarkWeb = so.optBoolean("forceDarkWebV2", false),
                adBlock = so.optBoolean("adBlock", so.optBoolean("blockTrackers", true)),
                disableAutoAppRedirect = so.optBoolean("disableAutoAppRedirect", false),
                textZoom = so.optInt("textZoom", 100).coerceIn(50, 200),
                appLock = so.optBoolean("appLock", false),
                secureScreen = so.optBoolean("secureScreen", false),
                clearCacheOnExit = so.optBoolean("clearCacheOnExit", false),
                autoUpdate = so.optBoolean("autoUpdate", true),
                extensions = buildList {
                    val array = so.optJSONArray("extensions")
                    if (array != null) {
                        for (i in 0 until array.length()) {
                            val o = array.optJSONObject(i) ?: continue
                            add(
                                Extension(
                                    id = o.optString("id"),
                                    name = o.optString("name"),
                                    match = o.optString("match", "*"),
                                    code = o.optString("code"),
                                    css = o.optString("css"),
                                    enabled = o.optBoolean("enabled", true),
                                ),
                            )
                        }
                    }
                },
                gridView = so.optBoolean("gridView", false),
                sortMode = enumOr(so.optString("sortMode"), SortMode.RECENT),
            )
            AppState(
                accounts = accounts,
                tabs = tabs,
                activeTabByAccount = active,
                bookmarks = bookmarks,
                history = history,
                settings = settings,
            )
        }.getOrDefault(AppState())
    }

    private inline fun <reified T : Enum<T>> enumOr(name: String, fallback: T): T =
        runCatching { enumValueOf<T>(name) }.getOrDefault(fallback)
}
