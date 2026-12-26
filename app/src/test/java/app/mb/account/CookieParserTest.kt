package app.mb.account

import app.mb.account.data.CookieParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CookieParserTest {

    @Test
    fun `parses simple cookies`() {
        val cookies = CookieParser.parse("session=abc123; theme=dark; lang=id")
        assertEquals(3, cookies.size)
        assertEquals("abc123", cookies[0].value)
        assertEquals("dark", cookies[1].value)
    }

    @Test
    fun `values may contain equals signs`() {
        val cookies = CookieParser.parse("token=abc=def=ghi; a=1")
        assertEquals("abc=def=ghi", cookies[0].value)
    }

    @Test
    fun `quoted and empty values`() {
        val cookies = CookieParser.parse("""name="hello world"; empty=; x=1""")
        assertEquals("hello world", cookies[0].value)
        assertEquals("", cookies[1].value)
    }

    @Test
    fun `duplicate names last wins and junk is skipped`() {
        val cookies = CookieParser.parse("a=1; junk; =nope; a=2;; b = 3 ")
        assertEquals(2, cookies.size)
        assertEquals("2", cookies.first { it.name == "a" }.value)
        assertEquals("3", cookies.first { it.name == "b" }.value)
    }

    @Test
    fun `percent encoded values are decoded but raw is kept`() {
        val cookies = CookieParser.parse("q=hello%20world")
        assertEquals("hello world", cookies[0].value)
        assertEquals("hello%20world", cookies[0].rawValue)
    }

    @Test
    fun `round trip header and json`() {
        val cookies = CookieParser.parse("a=1; b=two")
        assertEquals("a=1; b=two", CookieParser.toHeader(cookies))
        val json = CookieParser.toJson(cookies, "example.com")
        assertTrue(json.contains("\"name\": \"a\""))
        assertTrue(json.contains("\"domain\": \"example.com\""))
    }

    @Test
    fun `null and blank give empty`() {
        assertTrue(CookieParser.parse(null).isEmpty())
        assertTrue(CookieParser.parse("   ").isEmpty())
    }
}
