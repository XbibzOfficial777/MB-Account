package app.mb.account

import app.mb.account.data.SearchEngine
import app.mb.account.data.UrlResolver
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UrlResolverTest {

    @Test
    fun `full urls pass through`() {
        assertEquals(
            "https://www.google.com/search?q=x",
            UrlResolver.resolve("https://www.google.com/search?q=x"),
        )
        assertEquals("http://example.com", UrlResolver.resolve("http://example.com"))
    }

    @Test
    fun `bare domains open directly`() {
        assertEquals("https://google.com", UrlResolver.resolve("google.com"))
        assertEquals("https://www.youtube.com", UrlResolver.resolve("www.youtube.com"))
        assertEquals(
            "https://mail.google.com/inbox",
            UrlResolver.resolve("mail.google.com/inbox"),
        )
        assertEquals("https://tokopedia.com", UrlResolver.resolve("tokopedia.com"))
        assertEquals("https://example.co.id/path?a=1", UrlResolver.resolve("example.co.id/path?a=1"))
    }

    @Test
    fun `localhost and ips use http`() {
        assertEquals("http://localhost:8080", UrlResolver.resolve("localhost:8080"))
        assertEquals("http://192.168.1.1", UrlResolver.resolve("192.168.1.1"))
        assertEquals("http://192.168.1.1:3000/app", UrlResolver.resolve("192.168.1.1:3000/app"))
    }

    @Test
    fun `plain text becomes a search`() {
        assertTrue(UrlResolver.resolve("cara membuat akun").contains("google.com/search"))
        assertTrue(
            UrlResolver.resolve("halo dunia", SearchEngine.DUCKDUCKGO)
                .startsWith("https://duckduckgo.com/?q="),
        )
        assertFalse(UrlResolver.isUrl("apa itu kotlin"))
        assertFalse(UrlResolver.isUrl("999.999.999.999"))
    }

    @Test
    fun `display host is short`() {
        assertEquals("google.com", UrlResolver.displayHost("https://www.google.com/search"))
        assertEquals("mail.google.com", UrlResolver.displayHost("https://mail.google.com/inbox"))
    }

    @Test
    fun `home normalization falls back to google`() {
        assertEquals("https://www.google.com", UrlResolver.normalizeHome(""))
        assertEquals("https://www.google.com", UrlResolver.normalizeHome("bukan url"))
        assertEquals("https://example.com", UrlResolver.normalizeHome("example.com"))
    }
}
