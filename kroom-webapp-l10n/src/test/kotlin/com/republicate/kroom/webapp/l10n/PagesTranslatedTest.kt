package com.republicate.kroom.webapp.l10n

import com.republicate.kroom.webapp.session.installSessions
import com.republicate.kroom.webapp.velocity.installVelocity
import com.republicate.kroom.webapp.velocity.pages
import com.republicate.kroom.webapp.velocity.placeholderPages
import com.republicate.kroom.webapp.velocity.resolvePage
import com.republicate.kroom.webapp.velocity.velocity
import io.ktor.client.request.*
import io.ktor.client.statement.*
import io.ktor.http.*
import io.ktor.server.application.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import io.ktor.server.testing.*
import kotlin.test.Test
import kotlin.test.assertEquals

class PagesTranslatedTest {

    private val source = object : TranslationSource {
        override fun getTranslation(en: String, iso: String): String? =
            if (en == "Hello" && iso == "fr") "Bonjour" else null
        override fun getAllTranslations(iso: String): Map<String, String> =
            if (iso == "fr") mapOf("Hello" to "Bonjour") else emptyMap()
        override fun isLoaded(iso: String): Boolean = true
    }

    // SESSION strategy keeps clean (prefix-less) URLs so pages() resolves pages/about.html directly.
    private fun ApplicationTestBuilder.app() = application {
        installSessions { sessionSecret = "test-secret" }
        installVelocity { templatePath = null; session("user") { "alice" } }
        installL10n {
            sourceLanguage = "en"; defaultLanguage = "en"
            languages = mapOf("en" to "English", "fr" to "French")
            localeStrategy = LocaleStrategy.SESSION
            useSource(source)
        }
        routing { pages() }
    }

    @Test
    fun `installing l10n makes pages() render translated`() = testApplication {
        app()
        val res = client.get("/about") { header(HttpHeaders.AcceptLanguage, "fr") }
        assertEquals("<p>Bonjour</p>alice", res.bodyAsText())
    }

    @Test
    fun `source language pages still get the base context`() = testApplication {
        app()
        assertEquals("<p>Hello</p>alice", client.get("/about").bodyAsText())
    }

    private fun ApplicationTestBuilder.prefixed(mount: Route.() -> Unit) = application {
        installVelocity { templatePath = null; session("user") { "alice" } }
        installL10n {
            languages = mapOf("en" to "English", "fr" to "French")
            useSource(source)
        }
        routing(mount)
    }

    @Test
    fun `a page is found under its language's address`() = testApplication {
        prefixed { pages() }
        assertEquals("<p>Bonjour</p>alice", client.get("/fr/about").bodyAsText())
        assertEquals("<p>Hello</p>alice", client.get("/en/about").bodyAsText())
        assertEquals(HttpStatusCode.NotFound, client.get("/fr/fr/about").status)
        assertEquals(HttpStatusCode.NotFound, client.get("/fr/inc/about").status)
    }

    @Test
    fun `a placeholder page too, a concrete one over it, whoever mounts the language`() {
        for (mount in listOf<Route.() -> Unit>({ placeholderPages(); pages() }, { route("/{lang}") { placeholderPages(); pages() } })) testApplication {
            prefixed(mount)
            assertEquals("<p>Bonjour</p>13Ma", client.get("/fr/club/13Ma").bodyAsText())
            assertEquals("<p>Hello</p>13Ma", client.get("/en/club/13Ma").bodyAsText())
            assertEquals("<p>Bonjour</p>concrete", client.get("/fr/club/lyon").bodyAsText())
            assertEquals(HttpStatusCode.NotFound, client.get("/fr/fr/club/13Ma").status)
        }
    }

    @Test
    fun `a page renderer of the application's renders a placeholder page too, its values in the context`() = testApplication {
        prefixed { placeholderPages() }
        application { velocity.pageRenderer = { respondVelocityTranslated(it, mapOf("extra" to "x")) } }
        assertEquals("<p>Bonjour</p>13Ma", client.get("/fr/club/13Ma").bodyAsText())
    }

    @Test
    fun `with the language in the session, a placeholder page is translated`() = testApplication {
        application {
            installSessions { sessionSecret = "test-secret" }
            installVelocity { templatePath = null }
            installL10n { languages = mapOf("en" to "English", "fr" to "French"); localeStrategy = LocaleStrategy.SESSION; useSource(source) }
            routing { placeholderPages(); pages() }
        }
        assertEquals("<p>Bonjour</p>13Ma", client.get("/club/13Ma") { header(HttpHeaders.AcceptLanguage, "fr") }.bodyAsText())
        assertEquals("<p>Hello</p>13Ma", client.get("/club/13Ma").bodyAsText())
    }

    @Test
    fun `an application's own routes win over the pages as they would beside them`() = testApplication {
        prefixed {
            pages()
            get("/{lang}/about") { call.respondText("mine") }
            get("/fr/{x}") { call.respondText("literal") }
        }
        assertEquals("mine", client.get("/en/about").bodyAsText())
        assertEquals("literal", client.get("/fr/club").bodyAsText())
    }

    @Test
    fun `pages mounted before l10n is installed`() = testApplication {
        application {
            installVelocity { templatePath = null; session("user") { "alice" } }
            routing { pages() }
            installL10n { languages = mapOf("en" to "English", "fr" to "French"); useSource(source) }
        }
        assertEquals("<p>Bonjour</p>alice", client.get("/fr/about").bodyAsText())
    }

    @Test
    fun `a page resolved by its address is found under its language`() = testApplication {
        prefixed { pages() }
        application {
            assertEquals("pages/about.html" to emptyMap(), resolvePage("/fr/about"))
            assertEquals("pages/club/_code_.html" to mapOf("code" to "13Ma"), resolvePage("/fr/club/13Ma"))
            assertEquals("pages/about.html" to emptyMap(), resolvePage("/about"))
        }
        startApplication()
    }

    @Test
    fun `a route that takes the language itself is left alone`() = testApplication {
        prefixed { route("/{lang}") { pages() } }
        assertEquals("<p>Bonjour</p>alice", client.get("/fr/about").bodyAsText())
        assertEquals(HttpStatusCode.NotFound, client.get("/fr/fr/about").status)
    }

    @Test
    fun `what the block says of the source holds wherever it says it`() = testApplication {
        application {
            installL10n { usePo(); languages = mapOf("en" to "English", "fr" to "French"); i18nPath = "/catalog/host"; logMissing = true }
            val read = PoTranslationSource::class.java.getDeclaredField("logMissing").apply { isAccessible = true }
            assertEquals(true, read.get(l10nConfig.translationSource))
            assertEquals("Bienvenue", l10nConfig.translationSource.getTranslation("Welcome", "fr"))
        }
        startApplication()
    }
}
