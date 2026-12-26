package app.mb.account.browser

import android.app.Activity
import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Environment
import android.os.Message
import android.view.View
import android.view.ViewGroup
import android.webkit.GeolocationPermissions
import android.webkit.HttpAuthHandler
import android.webkit.JsPromptResult
import android.webkit.JsResult
import android.webkit.PermissionRequest
import android.webkit.SslErrorHandler
import android.webkit.URLUtil
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewFeature
import app.mb.account.data.ignoreFailure
import app.mb.account.data.Account
import app.mb.account.data.Settings
import app.mb.account.data.Store
import app.mb.account.data.TabItem
import app.mb.account.data.UrlResolver
import java.io.ByteArrayInputStream

data class ConsoleEntry(
    val level: String,
    val message: String,
    val source: String,
    val line: Int,
    val time: Long = System.currentTimeMillis(),
)

data class TabUiState(
    val url: String = "",
    val title: String = "",
    val progress: Int = 0,
    val loading: Boolean = false,
    val canBack: Boolean = false,
    val canForward: Boolean = false,
    val error: String? = null,
    val faviconVersion: Int = 0,
)

/** Requests a web page makes that need native UI. The screen renders these. */
sealed interface WebRequest {
    data class Alert(val message: String, val result: JsResult) : WebRequest
    data class Confirm(val message: String, val result: JsResult) : WebRequest
    data class Prompt(val message: String, val default: String, val result: JsPromptResult) : WebRequest
    data class HttpAuth(val host: String, val handler: HttpAuthHandler) : WebRequest
    data class Ssl(val handler: SslErrorHandler) : WebRequest
    data class Geolocation(
        val origin: String,
        val callback: GeolocationPermissions.Callback,
    ) : WebRequest

    data class Permission(val request: PermissionRequest) : WebRequest
    data class FileChooser(
        val callback: ValueCallback<Array<Uri>>,
        val params: WebChromeClient.FileChooserParams,
    ) : WebRequest
}

/**
 * Owns the live WebViews of one account (LRU-capped) and wires every
 * WebView callback to the Compose screen through plain lambdas.
 * WebViews survive leaving the browser screen, so returning to an
 * account is instant; they are destroyed on account delete / app exit.
 */
/** Debug-only render test overrides, set from intent extras. */
object RenderOverrides {
    var disableAdBlock: Boolean = false
    var disableInject: Boolean = false
}

class BrowserSession(
    val account: Account,
    private val store: Store,
    private val settingsProvider: () -> Settings,
    private val darkProvider: () -> Boolean,
) {
    class Entry(
        val tabId: String,
        val webView: WebView,
        var state: TabUiState,
        var desktop: Boolean,
        var favicon: Bitmap? = null,
        var lastUsed: Long = System.currentTimeMillis(),
        val console: MutableList<ConsoleEntry> = mutableListOf(),
    )

    private val entries = LinkedHashMap<String, Entry>()

    var onUiState: ((tabId: String, TabUiState) -> Unit)? = null
    var onRequest: ((WebRequest) -> Unit)? = null
    var onPopupTab: ((TabItem) -> Unit)? = null
    var onCloseTab: ((tabId: String) -> Unit)? = null
    var onFullscreen: ((View?, WebChromeClient.CustomViewCallback?) -> Unit)? = null
    var onTabMeta: ((TabItem) -> Unit)? = null
    var onConsole: ((tabId: String) -> Unit)? = null
    var onPullTouch: ((WebView, android.view.MotionEvent) -> Boolean)? = null

    fun entry(tabId: String): Entry? = entries[tabId]

    fun liveWebViews(): List<WebView> = entries.values.map { it.webView }

    fun obtain(activity: Activity, tab: TabItem): Entry {
        entries[tab.id]?.let { entry ->
            entry.lastUsed = System.currentTimeMillis()
            applySettings(entry.webView, entry.desktop)
            return entry
        }
        val settings = settingsProvider()
        val webView = WebView(activity).apply {
            // Explicit MATCH_PARENT: wrap_content makes 100vh pages
            // measure a 0-height container and render blank.
            layoutParams = android.view.ViewGroup.LayoutParams(
                android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                android.view.ViewGroup.LayoutParams.MATCH_PARENT,
            )
        }
        ensureServiceWorkerFilter()
        Profiles.attach(webView, account)
        val entry = Entry(
            tabId = tab.id,
            webView = webView,
            state = TabUiState(url = tab.url, title = tab.title, loading = true),
            desktop = settings.desktopDefault,
        )
        entries[tab.id] = entry
        configure(activity, entry, tab)
        applySettings(webView, entry.desktop)
        if (tab.url != "about:blank") webView.loadUrl(tab.url)
        evictOld(keep = tab.id)
        return entry
    }

    fun destroyTab(tabId: String) {
        entries.remove(tabId)?.let { destroy(it.webView) }
    }

    fun destroyAll() {
        entries.values.forEach { destroy(it.webView) }
        entries.clear()
    }

    fun setDesktop(tabId: String, desktop: Boolean) {
        val entry = entries[tabId] ?: return
        entry.desktop = desktop
        applySettings(entry.webView, desktop)
        entry.webView.reload()
    }

    fun isDesktop(tabId: String): Boolean =
        entries[tabId]?.desktop ?: settingsProvider().desktopDefault

    fun applySettingsToAll() {
        entries.values.forEach { applySettings(it.webView, it.desktop) }
    }

    private fun evictOld(keep: String) {
        while (entries.size > MAX_LIVE_WEBVIEWS) {
            val victim = entries.values
                .filter { it.tabId != keep }
                .minByOrNull { it.lastUsed } ?: return
            destroyTab(victim.tabId)
        }
    }

    private fun destroy(webView: WebView) {
        ignoreFailure {
            (webView.parent as? ViewGroup)?.removeView(webView)
            webView.stopLoading()
            webView.webChromeClient = null
            webView.webViewClient = WebViewClient()
            webView.removeAllViews()
            webView.destroy()
        }
    }

    private fun emit(entry: Entry) {
        entry.lastUsed = System.currentTimeMillis()
        onUiState?.invoke(entry.tabId, entry.state)
    }

    private fun updateMeta(entry: Entry, url: String, title: String) {
        val tab = TabItem(id = entry.tabId, accountId = account.id, url = url, title = title)
        store.updateTab(tab)
        onTabMeta?.invoke(tab)
    }

    private fun configure(activity: Activity, entry: Entry, tab: TabItem) {
        val webView = entry.webView

        webView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(
                view: WebView,
                request: WebResourceRequest,
            ): Boolean {
                val scheme = request.url.scheme?.lowercase() ?: return false
                val disableRedirect = settingsProvider().disableAutoAppRedirect
                if (scheme in setOf("http", "https")) {
                    // App links (t.me, wa.me, ...) open their app when
                    // installed, like Chrome/Brave — unless disabled.
                    if (!disableRedirect && request.isForMainFrame &&
                        tryAppRedirect(activity, request.url, request.hasGesture())
                    ) {
                        return true
                    }
                    return false
                }
                if (scheme in setOf("about", "data", "blob", "file")) {
                    return false
                }
                // tg://, whatsapp://, intent://, tel:, mailto:, ...
                if (disableRedirect) {
                    Toast.makeText(
                        activity,
                        "Redirect ke app diblokir",
                        Toast.LENGTH_SHORT,
                    ).show()
                    return true
                }
                openExternal(activity, request.url)
                return true
            }

            override fun shouldInterceptRequest(
                view: WebView,
                request: WebResourceRequest,
            ): WebResourceResponse? {
                return runCatching { interceptRequest(view, request) }.getOrNull()
            }

            private fun interceptRequest(
                view: WebView,
                request: WebResourceRequest,
            ): WebResourceResponse? {
                if (!RenderOverrides.disableAdBlock && settingsProvider().adBlock &&
                    AdBlocker.shouldBlock(request.url, request.isForMainFrame, view.url)
                ) {
                    return WebResourceResponse(
                        "text/plain",
                        "utf-8",
                        ByteArrayInputStream(ByteArray(0)),
                    )
                }
                return null
            }

            override fun onRenderProcessGone(
                view: WebView,
                detail: android.webkit.RenderProcessGoneDetail,
            ): Boolean {
                // Renderer died (heavy page / OOM): recover instead of
                // force-closing the whole app.
                destroyTab(entry.tabId)
                onCloseTab?.invoke(entry.tabId)
                return true
            }

            override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) {
                entry.state = entry.state.copy(
                    url = url,
                    loading = true,
                    error = null,
                    canBack = view.canGoBack(),
                    canForward = view.canGoForward(),
                )
                emit(entry)
            }

            override fun onPageFinished(view: WebView, url: String) {
                val title = view.title.orEmpty()
                entry.state = entry.state.copy(
                    url = url,
                    title = title,
                    loading = false,
                    progress = 100,
                    canBack = view.canGoBack(),
                    canForward = view.canGoForward(),
                )
                emit(entry)
                updateMeta(entry, url, title)
                store.recordHistory(account.id, url, title)
                store.touchAccount(account.id, url, title)
                Profiles.flushCookies(account)
                if (!RenderOverrides.disableInject) {
                    if (!entry.desktop) {
                        view.evaluateJavascript(VIEWPORT_FIX_SCRIPT, null)
                    }
                    if (settingsProvider().adBlock) {
                        view.evaluateJavascript(AD_HIDE_SCRIPT, null)
                    }
                    injectExtensions(view)
                }
            }

            override fun doUpdateVisitedHistory(view: WebView, url: String, isReload: Boolean) {
                entry.state = entry.state.copy(
                    url = url,
                    canBack = view.canGoBack(),
                    canForward = view.canGoForward(),
                )
                emit(entry)
            }

            override fun onReceivedError(
                view: WebView,
                request: WebResourceRequest,
                error: WebResourceError,
            ) {
                if (request.isForMainFrame) {
                    entry.state = entry.state.copy(
                        loading = false,
                        error = error.description?.toString() ?: "Gagal memuat",
                    )
                    emit(entry)
                }
            }

            override fun onReceivedSslError(
                view: WebView,
                handler: SslErrorHandler,
                error: android.net.http.SslError,
            ) {
                val callback = onRequest
                if (callback == null) handler.cancel() else callback(WebRequest.Ssl(handler))
            }

            override fun onReceivedHttpAuthRequest(
                view: WebView,
                handler: HttpAuthHandler,
                host: String,
                realm: String,
            ) {
                val callback = onRequest
                if (callback == null) handler.cancel() else callback(WebRequest.HttpAuth(host, handler))
            }
        }

        webView.webChromeClient = object : WebChromeClient() {
            override fun onConsoleMessage(
                consoleMessage: android.webkit.ConsoleMessage,
            ): Boolean {
                entry.console.add(
                    ConsoleEntry(
                        level = consoleMessage.messageLevel().name,
                        message = consoleMessage.message(),
                        source = consoleMessage.sourceId().orEmpty(),
                        line = consoleMessage.lineNumber(),
                    ),
                )
                while (entry.console.size > 300) entry.console.removeAt(0)
                if (app.mb.account.BuildConfig.DEBUG) {
                    android.util.Log.d(
                        "MBConsole",
                        consoleMessage.messageLevel().name + ": " +
                            consoleMessage.message(),
                    )
                }
                onConsole?.invoke(entry.tabId)
                return true
            }

            override fun onProgressChanged(view: WebView, newProgress: Int) {
                entry.state = entry.state.copy(
                    progress = newProgress,
                    loading = newProgress in 1..99,
                    canBack = view.canGoBack(),
                    canForward = view.canGoForward(),
                )
                emit(entry)
            }

            override fun onReceivedTitle(view: WebView, title: String?) {
                entry.state = entry.state.copy(title = title.orEmpty())
                emit(entry)
            }

            override fun onReceivedIcon(view: WebView, icon: Bitmap?) {
                entry.favicon = icon
                entry.state = entry.state.copy(
                    faviconVersion = entry.state.faviconVersion + 1,
                )
                emit(entry)
            }

            override fun onJsAlert(
                view: WebView,
                url: String,
                message: String,
                result: JsResult,
            ): Boolean {
                val callback = onRequest ?: return false
                callback(WebRequest.Alert(message, result))
                return true
            }

            override fun onJsConfirm(
                view: WebView,
                url: String,
                message: String,
                result: JsResult,
            ): Boolean {
                val callback = onRequest ?: return false
                callback(WebRequest.Confirm(message, result))
                return true
            }

            override fun onJsPrompt(
                view: WebView,
                url: String,
                message: String,
                defaultValue: String?,
                result: JsPromptResult,
            ): Boolean {
                val callback = onRequest ?: return false
                callback(WebRequest.Prompt(message, defaultValue.orEmpty(), result))
                return true
            }

            override fun onGeolocationPermissionsShowPrompt(
                origin: String,
                callback: GeolocationPermissions.Callback,
            ) {
                val handler = onRequest
                if (handler == null) {
                    callback.invoke(origin, false, false)
                } else {
                    handler(WebRequest.Geolocation(origin, callback))
                }
            }

            override fun onPermissionRequest(request: PermissionRequest) {
                val handler = onRequest
                if (handler == null) request.deny() else handler(WebRequest.Permission(request))
            }

            override fun onShowFileChooser(
                view: WebView,
                callback: ValueCallback<Array<Uri>>,
                params: FileChooserParams,
            ): Boolean {
                val handler = onRequest ?: return false
                handler(WebRequest.FileChooser(callback, params))
                return true
            }

            override fun onCreateWindow(
                view: WebView,
                isDialog: Boolean,
                isUserGesture: Boolean,
                resultMsg: Message,
            ): Boolean {
                val newTab = TabItem(accountId = account.id, url = "about:blank")
                val popup = obtain(activity, newTab)
                val transport = resultMsg.obj as? WebView.WebViewTransport ?: return false
                transport.webView = popup.webView
                resultMsg.sendToTarget()
                onPopupTab?.invoke(newTab)
                return true
            }

            override fun onCloseWindow(window: WebView) {
                onCloseTab?.invoke(entry.tabId)
            }

            override fun onShowCustomView(view: View, callback: CustomViewCallback) {
                onFullscreen?.invoke(view, callback)
            }

            override fun onHideCustomView() {
                onFullscreen?.invoke(null, null)
            }
        }

        webView.setDownloadListener { url, userAgent, contentDisposition, mimeType, _ ->
            download(activity, url, userAgent, contentDisposition, mimeType)
        }

        webView.setOnTouchListener { view, event ->
            onPullTouch?.invoke(view as WebView, event) ?: false
        }
        webView.isNestedScrollingEnabled = true
        webView.isLongClickable = true
        webView.isHapticFeedbackEnabled = true
    }

    private fun applySettings(webView: WebView, desktop: Boolean) {
        val settings = settingsProvider()
        AdBlocker.enabled = settings.adBlock
        val web = webView.settings
        web.javaScriptEnabled = settings.javaScript
        web.domStorageEnabled = true
        web.loadsImagesAutomatically = true
        web.mediaPlaybackRequiresUserGesture = false
        web.setSupportZoom(true)
        web.builtInZoomControls = true
        web.displayZoomControls = false
        // Responsive pages: wide viewport + overview + text autosizing,
        // so sites adapt to the screen like in Chrome/Brave.
        web.useWideViewPort = true
        web.loadWithOverviewMode = true
        web.layoutAlgorithm = WebSettings.LayoutAlgorithm.NORMAL
        webView.setInitialScale(0)
        web.defaultFontSize = 16
        web.minimumFontSize = 8
        web.setGeolocationEnabled(true)
        web.setOffscreenPreRaster(true)
        web.blockNetworkImage = false
        web.blockNetworkLoads = false
        web.textZoom = settings.textZoom
        web.cacheMode = WebSettings.LOAD_DEFAULT
        web.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
        web.safeBrowsingEnabled = true
        web.setSupportMultipleWindows(true)
        web.javaScriptCanOpenWindowsAutomatically = true
        web.allowFileAccess = false
        web.allowContentAccess = true
        web.userAgentString = when {
            desktop -> DESKTOP_UA
            settings.userAgentMode == app.mb.account.data.UserAgentMode.CUSTOM ->
                settings.customUserAgent.trim().ifBlank { null }
            else -> settings.userAgentMode.userAgent
        }

        ignoreFailure {
            val cookies = Profiles.cookieManager(account)
            cookies.setAcceptCookie(settings.cookies)
            cookies.setAcceptThirdPartyCookies(webView, settings.thirdPartyCookies)
        }
        // Darken web content with the app theme when the site has no dark mode.
        if (WebViewFeature.isFeatureSupported(WebViewFeature.ALGORITHMIC_DARKENING)) {
            ignoreFailure {
                WebSettingsCompat.setAlgorithmicDarkeningAllowed(
                    web,
                    settings.forceDarkWeb && darkProvider(),
                )
            }
        }
    }

    private fun injectExtensions(view: WebView) {
        val host = view.url?.let { android.net.Uri.parse(it).host.orEmpty() }
            ?: return
        settingsProvider().extensions
            .filter { it.enabled }
            .filter { ext ->
                ext.match.isBlank() || ext.match == "*" ||
                    host.contains(ext.match.trim().removePrefix("*."))
            }
            .forEach { ext ->
                if (ext.css.isNotBlank()) {
                    val escaped = ext.css
                        .replace("\\", "\\\\")
                        .replace("'", "\\'")
                        .replace("\n", " ")
                    view.evaluateJavascript(
                        "(function(){try{var s=document.createElement('style');" +
                            "s.textContent='$escaped';" +
                            "(document.head||document.documentElement)" +
                            ".appendChild(s)}catch(e){}})()",
                        null,
                    )
                }
                if (ext.code.isNotBlank()) {
                    view.evaluateJavascript(
                        "(function(){try{\n" + ext.code + "\n}catch(e){}})()",
                        null,
                    )
                }
            }
    }

    private fun download(
        context: Context,
        url: String,
        userAgent: String?,
        contentDisposition: String?,
        mimeType: String?,
    ) {
        runCatching {
            val fileName = URLUtil.guessFileName(url, contentDisposition, mimeType)
            val request = DownloadManager.Request(Uri.parse(url))
                .setTitle(fileName)
                .setMimeType(mimeType)
                .setNotificationVisibility(
                    DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED,
                )
                .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, fileName)
                .setAllowedOverMetered(true)
                .setAllowedOverRoaming(true)
            userAgent?.let { request.addRequestHeader("User-Agent", it) }
            Profiles.cookieManager(account).getCookie(url)?.let {
                request.addRequestHeader("Cookie", it)
            }
            val manager = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
            manager.enqueue(request)
            Toast.makeText(context, fileName, Toast.LENGTH_SHORT).show()
        }.onFailure {
            Toast.makeText(context, "Unduhan gagal", Toast.LENGTH_SHORT).show()
        }
    }

    /**
     * Open a known app link (Telegram, WhatsApp, ...) in its app when
     * installed. Messenger deep links always redirect; full websites
     * only on a user tap, so browsing them in-account still works.
     */
    private fun tryAppRedirect(context: Context, uri: Uri, hasGesture: Boolean): Boolean {
        val host = uri.host?.lowercase() ?: return false
        val entry = APP_LINKS.entries.firstOrNull { (domain, _) ->
            host == domain || host.endsWith(".$domain")
        } ?: return false
        val (packages, requiresGesture) = entry.value
        if (requiresGesture && !hasGesture) return false
        for (packageName in packages) {
            val installed = runCatching {
                context.packageManager.getPackageInfo(packageName, 0)
            }.isSuccess
            if (!installed) continue
            val intent = Intent(Intent.ACTION_VIEW, uri).apply {
                setPackage(packageName)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (runCatching { context.startActivity(intent) }.isSuccess) {
                return true
            }
        }
        return false
    }

    private fun openExternal(context: Context, uri: Uri) {
        try {
            val intent = if (uri.scheme == "intent") {
                Intent.parseUri(uri.toString(), Intent.URI_INTENT_SCHEME)
            } else {
                Intent(Intent.ACTION_VIEW, uri)
            }
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        } catch (_: Throwable) {
            // intent:// fallback URL, when the target app is missing.
            val fallback = uri.getQueryParameter("browser_fallback_url")
                ?: Regex("S\\.browser_fallback_url=([^;]+)")
                    .find(uri.toString())?.groupValues?.get(1)
                    ?.let { Uri.decode(it) }
            if (fallback != null) {
                entries.values.firstOrNull()?.webView?.loadUrl(
                    UrlResolver.resolve(fallback),
                )
            } else {
                Toast.makeText(context, "Tidak ada aplikasi untuk tautan ini", Toast.LENGTH_SHORT)
                    .show()
            }
        }
    }

    companion object {
        private const val MAX_LIVE_WEBVIEWS = 4

        // host -> (app packages, only redirect on user tap)
        private val APP_LINKS: Map<String, Pair<List<String>, Boolean>> = mapOf(
            "t.me" to (listOf("org.telegram.messenger", "org.telegram.messenger.web") to false),
            "telegram.me" to (listOf("org.telegram.messenger") to false),
            "telegram.dog" to (listOf("org.telegram.messenger") to false),
            "wa.me" to (listOf("com.whatsapp", "com.whatsapp.w4b") to false),
            "api.whatsapp.com" to (listOf("com.whatsapp", "com.whatsapp.w4b") to false),
            "chat.whatsapp.com" to (listOf("com.whatsapp", "com.whatsapp.w4b") to false),
            "discord.gg" to (listOf("com.discord") to false),
            "shope.ee" to (listOf("com.shopee.id") to false),
            "youtu.be" to (listOf("com.google.android.youtube") to true),
            "youtube.com" to (listOf("com.google.android.youtube") to true),
            "instagram.com" to (listOf("com.instagram.android") to true),
            "facebook.com" to (listOf("com.facebook.katana") to true),
            "fb.com" to (listOf("com.facebook.katana") to true),
            "twitter.com" to (listOf("com.twitter.android") to true),
            "x.com" to (listOf("com.twitter.android") to true),
            "tiktok.com" to (listOf("com.zhiliaoapp.musically", "com.ss.android.ugc.trill") to true),
            "discord.com" to (listOf("com.discord") to true),
            "open.spotify.com" to (listOf("com.spotify.music") to true),
            "shopee.co.id" to (listOf("com.shopee.id") to true),
            "tokopedia.com" to (listOf("com.tokopedia.tkpd") to true),
            "gojek.com" to (listOf("com.gojek.app") to true),
            "grab.com" to (listOf("com.grabtaxi.passenger") to true),
            "dana.id" to (listOf("id.dana") to true),
            "zoom.us" to (listOf("us.zoom.videomeetings") to true),
            "meet.google.com" to (listOf("com.google.android.apps.meetings") to true),
            "play.google.com" to (listOf("com.android.vending") to true),
            "linkedin.com" to (listOf("com.linkedin.android") to true),
            "reddit.com" to (listOf("com.reddit.frontpage") to true),
            "twitch.tv" to (listOf("tv.twitch.android.app") to true),
            "netflix.com" to (listOf("com.netflix.mediaclient") to true),
            "github.com" to (listOf("com.github.android") to true),
        )
        // Hide leftover ad slots with targeted, layout-safe selectors.
        private const val AD_HIDE_SCRIPT = """
            (function(){
              try{
                var css='ins.adsbygoogle,iframe[src*="doubleclick"],'+
                'iframe[src*="googlesyndication"],iframe[src*="amazon-adsystem"],'+
                '[id^="google_ads"],[id^="div-gpt-ad"],[class*="adsbygoogle"],'+
                '[data-ad-slot],[data-ad-client]{display:none!important}';
                var s=document.createElement('style');
                s.textContent=css;
                (document.head||document.documentElement).appendChild(s);
              }catch(e){}
            })();
        """

        // Add a responsive viewport to pages that forgot one.
        private const val VIEWPORT_FIX_SCRIPT = """
            (function(){
              try{
                if(!document.querySelector('meta[name=viewport]')){
                  var m=document.createElement('meta');
                  m.name='viewport';
                  m.content='width=device-width, initial-scale=1';
                  (document.head||document.documentElement).appendChild(m);
                }
                var st=document.createElement('style');
                st.textContent='html{-webkit-text-size-adjust:100%}'+
                'img,video,iframe,table{max-width:100%!important}'+
                'body{overflow-x:hidden}';
                (document.head||document.documentElement).appendChild(st);
              }catch(e){}
            })();
        """

        private const val DESKTOP_UA =
            "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 " +
                "(KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
    }
}

/** Live sessions by account id, kept while the process lives. */
object SessionRegistry {
    private val sessions = HashMap<String, BrowserSession>()

    fun get(
        account: Account,
        store: Store,
        settingsProvider: () -> Settings,
        darkProvider: () -> Boolean,
    ): BrowserSession = sessions.getOrPut(account.id) {
        BrowserSession(account, store, settingsProvider, darkProvider)
    }

    fun peek(accountId: String): BrowserSession? = sessions[accountId]

    fun destroy(accountId: String) {
        sessions.remove(accountId)?.destroyAll()
    }

    fun destroyAll() {
        sessions.values.forEach { it.destroyAll() }
        sessions.clear()
    }
}
