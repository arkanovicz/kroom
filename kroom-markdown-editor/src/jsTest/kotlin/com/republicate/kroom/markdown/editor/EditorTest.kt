package com.republicate.kroom.markdown.editor

import com.republicate.kroom.client.Room
import com.republicate.kroom.event.TextEvents
import com.republicate.kroom.event.TextState
import kotlinx.browser.document
import kotlinx.browser.window
import org.apache.velocity.engine.Config
import org.apache.velocity.engine.VelocityEngine
import org.apache.velocity.engine.resource.StockResourceLoader
import org.w3c.dom.HTMLElement
import velocity.templates.kroom.VelocityTemplates
import kotlin.js.Promise
import kotlin.test.*

/** Pins the editor around the writer: the compiled region merged in the frame, the toolbar, `data-writing`, the preview asked where the page says. */
class EditorTest {

    private fun tick(ms: Int = 0): Promise<Unit> = Promise { resolve, _ -> window.setTimeout({ resolve(Unit) }, ms) }

    @Test fun theFrameGetsTheRegionTheToolbarWhileAPartIsHeldAndThePreviewFromItsUrl(): Promise<Unit> {
        js("""
            window.posted = []; window.fetched = [];
            window.api = { base: '/api/', tabId: function() { return 't1'; },
                           act: function(room, type, payload) { window.posted.push(type); return Promise.resolve({}); } };
            window.kroomMarkdown = { toolbar: function(target) { var d = document.createElement('div'); d.className = 'kroom-format'; window.target = target; return d; },
                                     keys: function(owner, root) { window.claimed.push(owner + ' ' + root.className + ' Mod+…'); } };
            window.claimed = [];
            window.kroomKeys = { on: function(owner, key, root) { window.claimed.push(owner + ' ' + root.className + ' ' + key); return function() {}; } };
            window.fetch = function(url) { window.fetched.push(url); return Promise.resolve({ text: function() { return Promise.resolve('<p>One.</p>'); } }); };
        """)
        val frame = (document.createElement("section") as HTMLElement).also { document.body!!.appendChild(it) }
        frame.className = "kroom-editor"
        frame.innerHTML = """<nav class="kroom-editor-bar"><button class="kroom-editor-preview-toggle">Preview</button></nav>""" +
            """<div class="kroom-text"></div><article class="kroom-editor-preview" hidden></article>"""
        val engine = VelocityEngine(null, Config(informalNavigation = true)).apply { addResourceLoader("stock", StockResourceLoader(VelocityTemplates::resolve)) }
        val room = Room("draft", TextState(), TextEvents(), engine)
        room.edit(frame, "/api/draft/html")

        assertEquals(listOf("ArrowUp", "ArrowDown", "PageUp", "PageDown", "Enter", "Char", "Mod+…").map { "kroom-markdown-editor kroom-text $it" },
            (js("window.claimed") as Array<String>).toList())   // the writer's keys, then the shortcuts, the focus in the text
        js("delete window.kroomKeys")
        val bar = frame.querySelector(".kroom-editor-bar")!!
        assertEquals("kroom-format", bar.firstElementChild?.className)   // the toolbar heads the bar
        room.frame("state", """{"parts":[{"id":"1","text":"One."}],"last":1,"me":{"id":"a","name":"Alice"}}""")
        assertEquals("One.", frame.querySelector(".kroom-text p")?.textContent)
        assertFalse(frame.hasAttribute("data-writing"))

        room.frame("take", """{"ids":["1"],"user":"a","client":"t1"}""")
        val area = frame.querySelector(".kroom-text textarea[data-kroom-part='1']")
        assertNotNull(area)
        assertTrue(frame.hasAttribute("data-writing"))
        assertSame(area, js("window.target()"))                         // the toolbar acts on the part held

        room.frame("rest", """{"id":"1"}""")                             // idle: the bar fades, nothing else moves
        assertSame(area, frame.querySelector(".kroom-text textarea[data-kroom-part='1']"))
        assertSame(area, document.activeElement)
        assertTrue(frame.hasAttribute("data-idle"))
        assertFalse(frame.hasAttribute("data-writing"))
        room.frame("write", """{"id":"1","text":"One.","caret":4}""")
        assertTrue(frame.hasAttribute("data-writing"))
        assertFalse(frame.hasAttribute("data-idle"))

        room.offline = true                                              // the stream down: the text says so
        assertTrue(frame.querySelector(".kroom-text")!!.hasAttribute("data-kroom-offline"))
        room.offline = false
        assertFalse(frame.querySelector(".kroom-text")!!.hasAttribute("data-kroom-offline"))

        (frame.querySelector(".kroom-editor-preview-toggle") as HTMLElement).click()
        assertEquals(listOf("/api/draft/html"), (js("window.fetched") as Array<String>).toList())
        return tick().then {
            assertEquals("<p>One.</p>", frame.querySelector(".kroom-editor-preview")?.innerHTML)
            room.frame("release", """{"id":"1"}""")
            assertFalse(frame.hasAttribute("data-writing"))
            frame.remove()
        }
    }

    @Test fun anIdlePartOfSomeoneElseIsShownTheirsAndAClickTakesIt() {
        js("window.api = { base: '/api/', tabId: function() { return 't1'; }, act: function(room, type, payload) { window.asked = type + JSON.stringify(payload); return Promise.resolve({}); } }; window.asked = null;")
        val frame = (document.createElement("section") as HTMLElement).also { document.body!!.appendChild(it) }
        frame.innerHTML = """<div class="kroom-text"></div>"""
        val engine = VelocityEngine(null, Config(informalNavigation = true)).apply { addResourceLoader("stock", StockResourceLoader(VelocityTemplates::resolve)) }
        val room = Room("draft2", TextState(), TextEvents(), engine)
        room.edit(frame)
        room.frame("state", """{"parts":[{"id":"1","text":"One.","holder":"b","client":"t9","caret":2}],"last":1,"users":{"b":{"id":"b","name":"Bob"}},"me":{"id":"a","name":"Alice"}}""")
        val part = { frame.querySelector(".kroom-text > p") as HTMLElement }
        part().click()
        assertNull(js("window.asked"))
        room.frame("rest", """{"id":"1"}""")
        assertEquals("Bob", part().getAttribute("data-holder"))
        assertTrue(part().hasAttribute("data-idle"))
        assertEquals("On<i></i>e.", part().innerHTML)
        part().click()
        assertEquals("take{\"ids\":[\"1\"]}", js("window.asked"))
        room.frame("write", """{"id":"1","text":"One!","caret":4}""")     // its holder is back
        assertFalse(part().hasAttribute("data-idle"))
        assertFalse(part().hasAttribute("data-kroom-intent"))
        frame.remove()
    }

    @Test fun aLinkedModuleRunsNoEntry() {
        assertEquals(undefined, window.asDynamic().kroomEditor)        // the bundle's main is the bundle's
    }
}
