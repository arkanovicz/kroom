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

    private val shared = """{"id":"2","text":"Two."}],"last":2,"users":{"b":{"id":"b","name":"Bob"}},"me":{"id":"a","name":"Alice"}}"""
    private val theirs = """{"parts":[{"id":"1","text":"One.","holder":"b","client":"t9","caret":2},$shared"""
    private val free = """{"parts":[{"id":"1","text":"One."},$shared"""
    private val Blank.part get() = frame.querySelector(".kroom-text > [data-kroom-ids='1']") as HTMLElement

    @Test fun aPartKeepsTheFocusAsItsHolderRestsGoesOnLeavesItAndComesBack() {
        val page = Blank(begin = false)
        page.room.frame("state", theirs)
        val part = page.part
        part.focus()
        val frames = listOf("rest" to """{"id":"1"}""", "write" to """{"id":"1","text":"One!","caret":4}""", "release" to """{"id":"1"}""",
            "take" to """{"ids":["1"],"user":"b","client":"t9"}""", "rest" to """{"id":"1"}""", "release" to """{"id":"1"}""")
        val shown = frames.map { (name, data) ->
            page.room.frame(name, data)
            assertSame(part, document.activeElement, name)
            listOf("class", "data-holder", "data-idle", "data-kroom-intent").filter(part::hasAttribute) + part.innerHTML
        }
        val held = listOf("class", "data-holder")
        val idle = held + "data-idle" + "data-kroom-intent"
        assertEquals(listOf(idle + "On<i></i>e.", held + "One!<i></i>", listOf("data-kroom-intent", "One!"),
            held + "One!<i></i>", idle + "One!<i></i>", listOf("data-kroom-intent", "One!")), shown)
        page.frame.remove()
    }

    @Test fun aFreeBlankPartIsEmptyForItsPlaceholder() {
        val page = Blank(begin = false)
        page.snapshot("""{"id":"1","text":"","holder":"b","client":"t9"}""")
        assertFalse(page.part.matches(":empty"))
        page.room.frame("release", """{"id":"1"}""")
        assertTrue(page.part.matches(":empty"))
        page.frame.remove()
    }

    /** Two go to the same part: the one refused sees it held, neither busy nor with a reason under it, whichever comes first. */
    @Test fun aTakeLostLeavesNothingOnThePart(): Promise<Unit> {
        fun lost(replyFirst: Boolean): Promise<Unit> {
            val page = Blank(begin = false)
            lateinit var refuse: (Throwable) -> Unit
            window.asDynamic().api.act = { _: String, _: String, _: dynamic -> Promise<Any> { _, reject -> refuse = reject } }
            fun refused() = refuse(js("({data: {reason: 'held'}})").unsafeCast<Throwable>())
            fun taken() { page.room.frame("take", """{"ids":["1"],"user":"b","client":"t9"}""") }
            page.room.frame("state", free)
            page.part.click()
            return tick().then { if (replyFirst) refused() else taken() }.then { tick() }.unsafeCast<Promise<Unit>>().then {
                if (replyFirst) assertNotNull(page.frame.querySelector(".intent-reason"))
                if (replyFirst) taken() else refused()
            }.then { tick() }.unsafeCast<Promise<Unit>>().then {
                assertNull(page.frame.querySelector("[aria-busy], [disabled], .intent-reason"), "reply first: $replyFirst")
                page.frame.remove()
            }
        }
        return lost(true).then { lost(false) }.unsafeCast<Promise<Unit>>()
    }

    @Test fun aClickOnAPartThatStillGlowsTakesItOnceItsHolderRests(): Promise<Unit> {
        val page = Blank(begin = false)
        page.room.frame("state", theirs)
        page.part.click()
        assertTrue(page.part.hasAttribute("data-refused"))
        page.room.frame("rest", """{"id":"1"}""")
        page.part.click()
        return tick().then { assertEquals(took, page.asked); page.frame.remove() }
    }

    /** A text's frame, `data-begin` on its text or not, and what its page asks. */
    private class Blank(begin: Boolean = true) {
        val asked = ArrayList<String>()
        val frame = (document.createElement("section") as HTMLElement).also { document.body!!.appendChild(it) }
        val room: Room<TextState>
        init {
            (document.activeElement as? HTMLElement)?.blur()
            val api: dynamic = js("({base: '/api/', tabId: function() { return 't1'; }})")
            api.act = { _: String, type: String, payload: dynamic ->
                asked += type + JSON.stringify(payload.unsafeCast<Any>())
                Promise.resolve<Any>(Unit)
            }
            window.asDynamic().api = api
            frame.innerHTML = """<div class="kroom-text"${if (begin) " data-begin" else ""}></div>"""
            val engine = VelocityEngine(null, Config(informalNavigation = true)).apply { addResourceLoader("stock", StockResourceLoader(VelocityTemplates::resolve)) }
            room = Room("blank", TextState(), TextEvents(), engine)
            room.edit(frame)
        }
        fun snapshot(part: String = """{"id":"1","text":""}""", me: String = ""","me":{"id":"a","name":"Alice"}""") { room.frame("state", """{"parts":[$part],"last":1$me}""") }
        fun taken() { room.frame("take", """{"ids":["1"],"user":"a","client":"t1"}""") }
        val area get() = frame.querySelector("textarea[data-kroom-part]") as HTMLElement?
        fun field() = (document.createElement("input") as HTMLElement).also { frame.appendChild(it); it.focus() }
    }

    private val took = listOf("take{\"ids\":[\"1\"]}")

    @Test fun anEmptyTextOpensForWritingOnceWithoutAScroll(): Promise<Unit> {
        val page = Blank()
        (document.createElement("div") as HTMLElement).also { it.style.height = "5000px"; page.frame.prepend(it) }
        window.scrollTo(0.0, 0.0)
        page.snapshot()
        return tick().then {
            assertEquals(took, page.asked)
            page.taken()
            assertSame(page.area, document.activeElement)
            assertEquals(0.0, window.scrollY)
            page.room.frame("release", """{"id":"1"}""")
            page.snapshot()                                              // a reconnect, or a text emptied
        }.then { tick() }.unsafeCast<Promise<Unit>>().then {
            assertTrue(page.asked.count { it in took } == 1, page.asked.toString())
            page.frame.remove()
        }
    }

    @Test fun nothingOpensUnaskedOnATextBegunHeldOrIdleNorForAGuestNorFromAField(): Promise<Unit> {
        val pages = listOf<Pair<String, () -> Blank>>(
            "no data-begin" to { Blank(begin = false).also { it.snapshot() } },
            "a text begun" to { Blank().also { it.snapshot("""{"id":"1","text":"One."}"""); it.snapshot() } },
            "held" to { Blank().also { it.snapshot("""{"id":"1","text":"","holder":"b","client":"t9"}""") } },
            "idle" to { Blank().also { it.snapshot("""{"id":"1","text":"","holder":"b","client":"t9","idle":true}""") } },
            "a guest" to { Blank().also { it.snapshot(me = "") } },
            "from a field" to { Blank().also { it.field(); it.snapshot() } },
        )
        return pages.fold(Promise.resolve(Unit)) { p, (name, open) ->
            p.then { open() }.then { page -> tick().then { assertEquals(emptyList(), page.asked, name); page.frame.remove() } }.unsafeCast<Promise<Unit>>()
        }
    }

    @Test fun aFieldReachedBeforeThePartComesKeepsTheFocusAndThePartIsGivenBack(): Promise<Unit> {
        val page = Blank()
        lateinit var field: HTMLElement
        page.snapshot()
        return tick().then {
            field = page.field()
            page.taken()
        }.then { tick() }.unsafeCast<Promise<Unit>>().then { tick() }.unsafeCast<Promise<Unit>>().then {
            assertSame(field, document.activeElement)
            assertEquals("release{\"id\":\"1\"}", page.asked.last())
            page.frame.remove()
        }
    }

    @Test fun aLinkedModuleRunsNoEntry() {
        assertEquals(undefined, window.asDynamic().kroomEditor)        // the bundle's main is the bundle's
    }
}
