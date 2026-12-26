package app.mb.account.browser

import android.content.Context
import android.webkit.CookieManager
import android.webkit.WebStorage
import android.webkit.WebView
import androidx.webkit.Profile
import androidx.webkit.ProfileStore
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import app.mb.account.data.ignoreFailure
import app.mb.account.data.Account

/**
 * Per-account session isolation on top of AndroidX WebKit multi-profile.
 *
 * Each account owns one named WebView profile. Cookies, local/session
 * storage, IndexedDB, HTTP cache, service workers and geolocation grants
 * live inside that profile and are never shared with another account.
 */
object Profiles {

    /** True when the installed System WebView supports isolated profiles. */
    val supported: Boolean
        get() = runCatching {
            WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)
        }.getOrDefault(false)

    fun profile(account: Account): Profile? {
        if (!supported) return null
        return runCatching {
            ProfileStore.getInstance().getOrCreateProfile(account.profileName)
        }.getOrNull()
    }

    /** Bind [webView] to the account profile. Call before the first load. */
    fun attach(webView: WebView, account: Account) {
        if (!supported) return
        ignoreFailure {
            ProfileStore.getInstance().getOrCreateProfile(account.profileName)
            WebViewCompat.setProfile(webView, account.profileName)
        }
    }

    fun cookieManager(account: Account): CookieManager =
        profile(account)?.cookieManager ?: CookieManager.getInstance()

    fun webStorage(account: Account): WebStorage =
        profile(account)?.webStorage ?: WebStorage.getInstance()

    /** Delete the account profile and all of its site data. */
    fun delete(account: Account): Boolean {
        if (!supported) return false
        return runCatching {
            val store = ProfileStore.getInstance()
            if (store.getProfile(account.profileName) != null) {
                store.deleteProfile(account.profileName)
            } else {
                false
            }
        }.getOrDefault(false)
    }

    /**
     * Clear only the HTTP/resource cache of one account.
     * Live WebViews are used when present; otherwise a throwaway WebView
     * bound to the profile does the job.
     */
    fun clearCache(context: Context, account: Account, live: List<WebView>) {
        if (live.isNotEmpty()) {
            live.forEach { ignoreFailure { it.clearCache(true) } }
            return
        }
        withTempWebView(context, account) { it.clearCache(true) }
    }

    /**
     * Wipe one account's site data: cookies, web storage, geolocation
     * grants, cache, history and form data. The account itself stays.
     */
    fun clearData(context: Context, account: Account, live: List<WebView>) {
        ignoreFailure {
            cookieManager(account).removeAllCookies(null)
            cookieManager(account).flush()
        }
        ignoreFailure { webStorage(account).deleteAllData() }
        ignoreFailure { profile(account)?.geolocationPermissions?.clearAll() }
        if (live.isNotEmpty()) {
            live.forEach { webView ->
                ignoreFailure {
                    webView.clearCache(true)
                    webView.clearHistory()
                    webView.clearFormData()
                    webView.clearMatches()
                }
            }
        } else {
            withTempWebView(context, account) { webView ->
                webView.clearCache(true)
                webView.clearHistory()
                webView.clearFormData()
            }
        }
    }

    fun flushCookies(account: Account) {
        ignoreFailure { cookieManager(account).flush() }
    }

    fun webViewVersion(context: Context): String {
        val info = runCatching { WebViewCompat.getCurrentWebViewPackage(context) }.getOrNull()
        return info?.versionName ?: "—"
    }

    private fun withTempWebView(
        context: Context,
        account: Account,
        block: (WebView) -> Unit,
    ) {
        val webView = runCatching { WebView(context) }.getOrNull() ?: return
        try {
            attach(webView, account)
            block(webView)
        } catch (_: Throwable) {
            // Profile may already be gone; clearing is best-effort.
        } finally {
            ignoreFailure {
                webView.stopLoading()
                webView.destroy()
            }
        }
    }
}

/** Small built-in tracker blocklist, used only when the setting is on. */
object TrackerBlocker {
    val domains: Set<String> = setOf(
        "doubleclick.net", "googlesyndication.com", "googleadservices.com",
        "google-analytics.com", "googletagmanager.com", "adservice.google.com",
        "connect.facebook.net", "facebook.net", "analytics.twitter.com",
        "ads.twitter.com", "bat.bing.com", "clarity.ms", "hotjar.com",
        "mixpanel.com", "segment.io", "segment.com", "amplitude.com",
        "fullstory.com", "mouseflow.com", "crazyegg.com", "optimizely.com",
        "scorecardresearch.com", "quantserve.com", "adnxs.com", "adsrvr.org",
        "criteo.com", "criteo.net", "taboola.com", "outbrain.com",
        "amazon-adsystem.com", "moatads.com", "pubmatic.com", "rubiconproject.com",
        "openx.net", "casalemedia.com", "smartadserver.com", "teads.tv",
        "yandex.ru", "mc.yandex.ru", "matomo.cloud", "plausible.io",
        "sentry.io", "bugsnag.com", "loggly.com", "newrelic.com",
        "nr-data.net", "appsflyer.com", "adjust.com", "branch.io",
        "kochava.com", "onesignal.com", "pushwoosh.com", "intercom.io",
        "drift.com", "crisp.chat", "tawk.to", "zdassets.com",
    )

    fun isTracker(host: String?): Boolean {
        if (host.isNullOrBlank()) return false
        val lower = host.lowercase()
        return domains.any { lower == it || lower.endsWith(".$it") }
    }
}
