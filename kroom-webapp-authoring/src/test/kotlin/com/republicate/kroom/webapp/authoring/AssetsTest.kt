package com.republicate.kroom.webapp.authoring

import com.republicate.kroom.webapp.assets.KroomAssets
import com.republicate.kroom.webapp.assets.kroomAssets
import com.republicate.kroom.webapp.core.installCore
import io.ktor.client.request.*
import io.ktor.client.statement.*
import io.ktor.http.*
import io.ktor.server.routing.*
import io.ktor.server.testing.*
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * The editor is three files under this jar's `static/` plus one template at the classpath root, and no
 * route of authoring's own — core's static routes already serve any jar; its toolbar is kroom-webapp-assets'
 * markdown.js and markdown.css, under `kroomAssets()` as a site mounts it. So what a test can catch here is
 * the packaging: a file moved out of reach, or tags pointing where nothing is served.
 */
class AssetsTest {

    private val served = mapOf(
        "/js/authoring.js" to ContentType.Application.JavaScript,
        "/js/kroom/markdown.js" to ContentType.Application.JavaScript,
        "/css/kroom/markdown.css" to ContentType.Text.CSS,
        "/css/authoring.css" to ContentType.Text.CSS,
        "/js/kroom/diff.js" to ContentType.Application.JavaScript,
        "/lib/diff-match-patch/diff_match_patch.js" to ContentType.Application.JavaScript
    )

    @Test
    fun `the editor's files are served, with their type, by the core static routes and kroomAssets`() = testApplication {
        application {
            installCore()
            routing { kroomAssets() }
        }

        served.forEach { (path, expected) ->
            val response = client.get("$path?v=${AuthoringAssets.VERSION}")
            assertEquals(HttpStatusCode.OK, response.status, path)
            assertEquals(expected.contentType, response.contentType()?.contentType, path)
            assertEquals(expected.contentSubtype, response.contentType()?.contentSubtype, path)
            assertTrue(response.bodyAsText().isNotEmpty(), path)
        }

        // not the editor's: the stock rules of a text written by several, served beside the toolbar's
        assertTrue(KroomAssets.textStyle().contains("/css/kroom/text.css?v="), KroomAssets.textStyle())
        val text = client.get("/css/kroom/text.css?v=${KroomAssets.VERSION}")
        assertEquals(HttpStatusCode.OK, text.status, "/css/kroom/text.css")
        assertEquals(ContentType.Text.CSS.contentSubtype, text.contentType()?.contentSubtype, "/css/kroom/text.css")
        assertTrue(text.bodyAsText().contains(".kroom-text"), "/css/kroom/text.css")

        // the markdown editor's bundle and rules, for pages with no Kotlin of their own
        for ((tag, path) in listOf(KroomAssets.editorScript() to "/js/kroom/editor.js", KroomAssets.editorStyle() to "/css/kroom/editor.css")) {
            assertTrue(tag.contains("$path?v="), tag)
            val response = client.get("$path?v=${KroomAssets.VERSION}")
            assertEquals(HttpStatusCode.OK, response.status, path)
            assertTrue(response.bodyAsText().contains(if (path.endsWith(".js")) "kroomEditor" else ".kroom-editor"), path)
        }
    }

    @Test
    fun `the tags a layout emits name the files that are served`() {
        val tags = AuthoringAssets().tags()
        served.keys.forEach { path -> assertTrue(tags.contains("$path?v="), "$path missing from $tags") }
        assertTrue("kroomAuthoring" !in tags, "no strings, no script for them")
        assertTrue(tags.indexOf("/css/kroom/markdown.css") < tags.indexOf("/css/authoring.css"), "the toolbar's rules first: $tags")
        assertTrue(tags.indexOf("/js/kroom/markdown.js") < tags.indexOf("/js/authoring.js"), "the toolbar's script first: $tags")
    }

    @Test
    fun `the plugins' words reach the admin bar, safe inside a script`() {
        val tags = AuthoringAssets().stringTags("kroomAdmin", mapOf("probe.name" to "Sonde", "evil" to "</script><b>"))
        assertTrue("\"probe.name\":\"Sonde\"" in tags, tags)
        assertTrue("</script><b>" !in tags, tags)
    }

    @Test
    fun `a chosen language reaches both scripts ahead of them, auto emits nothing`() {
        assertTrue("language" !in AuthoringAssets().stringTags("kroomAdmin"), "auto is the scripts' own default")
        val tags = AuthoringAssets(language = "fr").tags()
        assertTrue(tags.indexOf("\"language\":\"fr\"") in 0 until tags.indexOf("/js/authoring.js"), tags)
        assertTrue("window.kroomAdmin" in AuthoringAssets(language = "fr").stringTags("kroomAdmin"))
    }

    @Test
    fun `the default wrapper sits where every engine shape looks for it`() {
        val wrapper = Thread.currentThread().contextClassLoader.getResourceAsStream("kroom/block_wrapper.html")
        assertNotNull(wrapper, "kroom/block_wrapper.html must sit at the classpath root")
        val source = wrapper.reader().readText()
        assertTrue(source.contains("\$authoring.canEdit(\$logged, \$path)"))
        assertTrue(source.contains("data-content=\"\$path\""))
        assertTrue(source.contains("\$html"))
    }
}
