package com.republicate.kroom.webapp.authoring

import io.ktor.http.Parameters
import io.ktor.http.parametersOf
import kotlin.test.Test
import kotlin.test.assertEquals

/** Where a redirect rule leads is the admin's word: what the request fills in never changes the host. */
class RedirectTargetTest {

    private fun target(from: String, to: String, path: String, parameters: Parameters = Parameters.Empty) =
        RedirectRule(from, to, 301).let { it.target(it.match(path, parameters)!!, emptyMap()) }

    @Test
    fun `a rest that begins with slashes stays on the site`() {
        assertEquals("/example.org/x", target("/old/*", "/*", "/old//example.org/x"))
        assertEquals("/example.org/x", target("/old/*", "/*", "/old/\\example.org/x"))
        assertEquals("/example.org", target("/old*", "*", "/old//example.org"))
        assertEquals("/new//x", target("/old/*", "/new/*", "/old//x"))
    }

    @Test
    fun `a capture left empty does not make a host of the next`() {
        assertEquals("/example.org", target("/p.php?a={a}&b={b}", "/{a}/{b}", "/p.php", parametersOf("a" to listOf(""), "b" to listOf("example.org"))))
    }

    @Test
    fun `a rest does not extend the host it follows`() {
        assertEquals("https://blog.example/2026", target("/blog*", "https://blog.example*", "/blog/2026"))
        assertEquals("https://blog.example/.evil.com", target("/blog*", "https://blog.example*", "/blog.evil.com"))
        assertEquals("https://blog.example/@evil.com", target("/blog*", "https://blog.example*", "/blog@evil.com"))
        assertEquals("https://blog.example", target("/blog*", "https://blog.example*", "/blog"))
    }

    @Test
    fun `an admin's own target is left as written`() {
        assertEquals("//cdn.example/x", target("/a", "//cdn.example/x", "/a"))
        assertEquals("https://new.example/x/7", target("/t?id={id}", "https://new.example/x/{id}", "/t", parametersOf("id", "7")))
    }
}
