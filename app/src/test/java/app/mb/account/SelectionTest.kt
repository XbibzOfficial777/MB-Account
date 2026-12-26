package app.mb.account

import app.mb.account.ui.allVisibleSelected
import app.mb.account.ui.pruneSelection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SelectionTest {

    @Test
    fun `selection is pruned to visible accounts`() {
        // Accounts hidden by search/tag filter must not stay selected,
        // otherwise batch delete/clear would hit unseen accounts.
        assertEquals(
            setOf("b"),
            pruneSelection(setOf("a", "b", "c"), setOf("b", "d")),
        )
        assertEquals(
            emptySet<String>(),
            pruneSelection(setOf("a"), emptySet()),
        )
    }

    @Test
    fun `select all compares sets not counts`() {
        // Same size but different members is NOT "all selected".
        assertFalse(allVisibleSelected(setOf("a", "x"), setOf("a", "b")))
        assertTrue(allVisibleSelected(setOf("a", "b"), setOf("a", "b")))
        assertTrue(allVisibleSelected(setOf("a", "b", "c"), setOf("a", "b")))
        assertFalse(allVisibleSelected(emptySet(), setOf("a")))
        assertFalse(allVisibleSelected(setOf("a"), emptySet()))
    }
}
