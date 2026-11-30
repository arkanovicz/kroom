package com.republicate.kroom.webapp.velocity

import io.ktor.client.request.*
import io.ktor.client.statement.*
import io.ktor.http.*
import io.ktor.server.routing.*
import io.ktor.server.testing.*
import kotlin.test.Test
import kotlin.test.assertEquals

/** Pins `templatePath` in production: where templates are read from on the classpath, its root after it. */
class TemplatePathTest {

    private fun serving(template: String, check: (String) -> Unit) = testApplication {
        application {
            installVelocity { templatePath = "templates/"; session("user") { "alice" } }
            routing { get("/") { call.respondVelocity(template) } }
        }
        val response = client.get("/")
        assertEquals(HttpStatusCode.OK, response.status)
        check(response.bodyAsText().trim())
    }

    @Test
    fun `a template is found under it, what it parses too, and kroom's macros`() =
        serving("greeting.html") { assertEquals("hello alice from inc /x.css?v=", it) }

    @Test
    fun `it goes before the root`() = serving("auth.vm") { assertEquals("under templates", it) }

    @Test
    fun `the root is still there, full paths included`() = serving("templates/inc/from.html") { assertEquals("from inc", it) }

    @Test
    fun `pages are served from it`() = testApplication {
        application {
            installVelocity { templatePath = "templates" }
            routing { placeholderPages("site"); pages("site") }
        }
        assertEquals("about", client.get("/about").bodyAsText())
        assertEquals("city lyon", client.get("/city/lyon").bodyAsText())
    }
}
