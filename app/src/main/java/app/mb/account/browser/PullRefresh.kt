package app.mb.account.browser

import kotlin.math.abs

/**
 * Pull-to-refresh gesture state machine for the WebView.
 *
 * The old handler checked `webView.scrollY <= 0`, but a WebView scrolls
 * its content internally, so `scrollY` stays 0 even deep in a page.
 * Any downward drag anywhere was therefore treated as pull-to-refresh:
 * the page reloaded and jumped back to the top instead of scrolling.
 *
 * Correct rule: a pull may only engage when the page truly cannot
 * scroll up any further (`WebView.canScrollVertically(-1) == false`)
 * at the start of the gesture, the drag is dominantly vertical and
 * downward, and no inner scroll container under the finger can still
 * scroll up (probed via JS, see BrowserScreen). Scrolling the page
 * down (finger up), dragging sideways, or a second finger cancels
 * pull-to-refresh for the rest of that gesture.
 */
class PullRefreshGesture(
    private val touchSlopPx: Float = 24f,
    private val refreshThresholdPx: Float = 170f,
    private val maxPullPx: Float = 320f,
) {
    var pullDistance: Float = 0f
        private set
    var pulling: Boolean = false
        private set

    private var startX = 0f
    private var startY = 0f
    private var eligible = false
    private var cancelled = false

    /** True while waiting for the inner-scroll JS probe to answer. */
    var probePending: Boolean = false
        private set

    /**
     * @param canScrollUp `webView.canScrollVertically(-1)`: true when the
     * page is not at its top, so a downward drag must scroll the page
     * back up, never refresh.
     */
    fun onDown(x: Float, y: Float, canScrollUp: Boolean, probeInnerScroll: Boolean) {
        startX = x
        startY = y
        pulling = false
        pullDistance = 0f
        cancelled = false
        eligible = !canScrollUp
        probePending = eligible && probeInnerScroll
    }

    /** JS probe result: an inner scroller can still scroll up. */
    fun onProbeResult(innerCanScrollUp: Boolean) {
        probePending = false
        if (innerCanScrollUp) cancel()
    }

    /**
     * @return true when the move is consumed by pull-to-refresh and must
     * not reach the WebView; false lets the page scroll normally.
     */
    fun onMove(x: Float, y: Float, canScrollUp: Boolean): Boolean {
        if (!eligible || cancelled) return false
        val dx = x - startX
        val dy = y - startY
        if (pulling) {
            if (dy <= 0f) {
                // Dragged back past the start: hand the gesture back.
                cancel()
                return false
            }
            pullDistance = (dy - touchSlopPx).coerceIn(0f, maxPullPx)
            return true
        }
        // Finger moving up = scrolling down the page. Never refresh,
        // and do not reconsider later in this same gesture.
        if (dy < -touchSlopPx) {
            cancel()
            return false
        }
        // Sideways drag (carousel, swipe UI): not a pull.
        if (abs(dx) > touchSlopPx && abs(dx) > abs(dy)) {
            cancel()
            return false
        }
        if (dy > touchSlopPx) {
            if (canScrollUp) {
                // Page moved away from the top since touch-down.
                cancel()
                return false
            }
            if (probePending) {
                // Do not consume yet: if an inner scroller owns this
                // drag it keeps scrolling seamlessly; once the probe
                // clears, the next move engages the pull.
                return false
            }
            pulling = true
            pullDistance = (dy - touchSlopPx).coerceIn(0f, maxPullPx)
            return true
        }
        return false
    }

    /** @return true when releasing now should reload the page. */
    fun onUp(): Boolean {
        val shouldRefresh = pulling && pullDistance > refreshThresholdPx
        reset()
        return shouldRefresh
    }

    fun cancel() {
        cancelled = true
        pulling = false
        pullDistance = 0f
        probePending = false
    }

    private fun reset() {
        eligible = false
        cancelled = false
        pulling = false
        pullDistance = 0f
        probePending = false
    }
}
