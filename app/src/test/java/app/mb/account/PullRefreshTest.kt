package app.mb.account

import app.mb.account.browser.PullRefreshGesture
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PullRefreshTest {

    @Test
    fun `downward drag deep in page scrolls, never refreshes`() {
        // Regression: old code checked webView.scrollY (always 0 for
        // internal WebView scrolling), so this drag reloaded the page.
        val gesture = PullRefreshGesture()
        gesture.onDown(100f, 100f, canScrollUp = true, probeInnerScroll = false)
        assertFalse(gesture.onMove(100f, 200f, canScrollUp = true))
        assertFalse(gesture.onMove(100f, 400f, canScrollUp = true))
        assertEquals(0f, gesture.pullDistance)
        assertFalse(gesture.onUp())
    }

    @Test
    fun `pull at very top still refreshes past threshold`() {
        val gesture = PullRefreshGesture()
        gesture.onDown(100f, 100f, canScrollUp = false, probeInnerScroll = false)
        assertTrue(gesture.onMove(100f, 160f, canScrollUp = false))
        assertTrue(gesture.onMove(100f, 340f, canScrollUp = false))
        assertTrue(gesture.onUp())
    }

    @Test
    fun `short pull at top does not refresh`() {
        val gesture = PullRefreshGesture()
        gesture.onDown(100f, 100f, canScrollUp = false, probeInnerScroll = false)
        assertTrue(gesture.onMove(100f, 180f, canScrollUp = false))
        assertFalse(gesture.onUp())
    }

    @Test
    fun `scrolling down the page cancels pull for the gesture`() {
        val gesture = PullRefreshGesture()
        gesture.onDown(100f, 300f, canScrollUp = false, probeInnerScroll = false)
        // Finger up: user wants content below.
        assertFalse(gesture.onMove(100f, 200f, canScrollUp = false))
        // Reversing later in the same gesture must not refresh.
        assertFalse(gesture.onMove(100f, 600f, canScrollUp = false))
        assertFalse(gesture.onUp())
    }

    @Test
    fun `sideways drag is not a pull`() {
        val gesture = PullRefreshGesture()
        gesture.onDown(100f, 100f, canScrollUp = false, probeInnerScroll = false)
        assertFalse(gesture.onMove(220f, 130f, canScrollUp = false))
        assertFalse(gesture.onMove(220f, 400f, canScrollUp = false))
        assertFalse(gesture.onUp())
    }

    @Test
    fun `page leaving the top mid-gesture cancels pull`() {
        val gesture = PullRefreshGesture()
        gesture.onDown(100f, 100f, canScrollUp = false, probeInnerScroll = false)
        assertFalse(gesture.onMove(100f, 160f, canScrollUp = true))
        assertFalse(gesture.onUp())
    }

    @Test
    fun `inner scroller that can scroll up owns the drag`() {
        val gesture = PullRefreshGesture()
        gesture.onDown(100f, 100f, canScrollUp = false, probeInnerScroll = true)
        // While the probe is pending the drag is not consumed, so the
        // inner scroller keeps moving.
        assertFalse(gesture.onMove(100f, 200f, canScrollUp = false))
        gesture.onProbeResult(innerCanScrollUp = true)
        assertFalse(gesture.onMove(100f, 400f, canScrollUp = false))
        assertFalse(gesture.onUp())
    }

    @Test
    fun `pull engages after probe clears inner scroll`() {
        val gesture = PullRefreshGesture()
        gesture.onDown(100f, 100f, canScrollUp = false, probeInnerScroll = true)
        assertFalse(gesture.onMove(100f, 160f, canScrollUp = false))
        gesture.onProbeResult(innerCanScrollUp = false)
        assertTrue(gesture.onMove(100f, 340f, canScrollUp = false))
        assertTrue(gesture.onUp())
    }

    @Test
    fun `dragging back past start releases the gesture`() {
        val gesture = PullRefreshGesture()
        gesture.onDown(100f, 100f, canScrollUp = false, probeInnerScroll = false)
        assertTrue(gesture.onMove(100f, 300f, canScrollUp = false))
        assertFalse(gesture.onMove(100f, 90f, canScrollUp = false))
        assertEquals(0f, gesture.pullDistance)
        assertFalse(gesture.onUp())
    }
}
