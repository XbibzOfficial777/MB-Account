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

    /** True when this account really has its own isolated profile. */
    fun isolated(account: Account): Boolean = profile(account) != null

    /**
     * Bind [webView] to the account profile. Call before the first load.
     * Returns false when multi-profile is unsupported or binding failed:
     * the WebView then falls back to the shared default profile, so its
     * cookies/storage are shared with every other account. Callers must
     * surface that instead of pretending isolation holds.
     */
    fun attach(webView: WebView, account: Account): Boolean {
        if (!supported) return false
        return runCatching {
            ProfileStore.getInstance().getOrCreateProfile(account.profileName)
            WebViewCompat.setProfile(webView, account.profileName)
            true
        }.getOrDefault(false)
    }

    // Fallback is the SHARED default profile: only accurate (and only
    // safe to read/flush) when isolation is unavailable. Never wipe it
    // for a single account; see clearData.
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
        // Without an isolated profile a throwaway WebView would clear the
        // shared default profile cache, i.e. every account's cache.
        if (!isolated(account)) return
        withTempWebView(context, account) { it.clearCache(true) }
    }

    /**
     * Wipe one account's site data: cookies, web storage, geolocation
     * grants, cache, history and form data. The account itself stays.
     *
     * Returns false when the account has no isolated profile: the global
     * cookie/storage wipe is then skipped on purpose, because
     * [CookieManager.getInstance] / [WebStorage.getInstance] are shared by
     * ALL accounts and wiping them would log every account out. Only the
     * live WebViews' own cache/history/form data is cleared in that case.
     */
    fun clearData(context: Context, account: Account, live: List<WebView>): Boolean {
        val profile = profile(account)
        if (profile != null) {
            ignoreFailure {
                profile.cookieManager.removeAllCookies(null)
                profile.cookieManager.flush()
            }
            ignoreFailure { profile.webStorage.deleteAllData() }
            ignoreFailure { profile.geolocationPermissions.clearAll() }
        }
        if (live.isNotEmpty()) {
            live.forEach { webView ->
                ignoreFailure {
                    webView.clearCache(true)
                    webView.clearHistory()
                    webView.clearFormData()
                    webView.clearMatches()
                }
            }
        } else if (profile != null) {
            withTempWebView(context, account) { webView ->
                webView.clearCache(true)
                webView.clearHistory()
                webView.clearFormData()
            }
        }
        return profile != null
    }

    /**
     * Wipe the SHARED default profile. Only for an explicit
     * "delete data of ALL accounts" action when isolation is
     * unavailable; never call this for a single account.
     */
    fun clearSharedData() {
        ignoreFailure {
            CookieManager.getInstance().removeAllCookies(null)
            CookieManager.getInstance().flush()
        }
        ignoreFailure { WebStorage.getInstance().deleteAllData() }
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
