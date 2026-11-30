package com.republicate.kroom.server

import com.republicate.kroom.event.Chat
import com.republicate.kroom.event.ChatLogic
import com.republicate.kroom.event.ChatState
import com.republicate.kroom.event.Event
import com.republicate.kroom.event.Logic
import com.republicate.kroom.event.Reason
import com.republicate.kroom.event.RoomEvents
import com.republicate.kson.Json
import io.ktor.client.plugins.sse.*
import io.ktor.client.request.*
import io.ktor.client.statement.*
import io.ktor.http.*
import io.ktor.server.engine.*
import io.ktor.server.netty.*
import io.ktor.server.routing.*
import io.ktor.server.testing.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlin.test.*

/** Arkad's levels: public reads for anyone and writes for the signed-in, open is the signed-in's, private its members'. */
class Club(id: String, val level: String, val members: Set<String> = emptySet()) : LogicRoom<LogicRoomTest.Counter>(id, LogicRoomTest.Counter(), LogicRoomTest.Rule) {
    override fun role(user: User?) = when (level) {
        "public" -> if (user != null) Role.ACTOR else Role.SPECTATOR
        "open" -> user?.let { Role.ACTOR }
        else -> user?.takeIf { it.userId in members }?.let { Role.ACTOR }
    }
}

class Shutter(json: Json.MutableObject = Json.MutableObject()) : Event("shutter", json = json)
object ShutEvents : RoomEvents() { val shutter = intent(::Shutter) }
class Shutting(decided: () -> Unit) : Logic<LogicRoomTest.Counter>(ShutEvents) { init { on(ShutEvents.shutter) { _, _, _ -> decided(); Reason("closed") } } }

/** A chat alice writes in and everyone signed-in reads. */
class Gallery(id: String) : ChatRoom<Chat, ChatState<Chat>>(id, MemoryChatHistory(), ChatState(), ChatLogic()) {
    override fun role(user: User?) = when (user?.userId) { null -> null; "alice" -> Role.ACTOR; else -> Role.SPECTATOR }
}

/** Pins what a room serves, read from its events: the stream, one route per intent, the catalog, a chat's scroll-back. */
class RouteTest {
    private var n = 0
    private val principal: suspend (io.ktor.server.application.ApplicationCall) -> User? =
        { call -> call.request.headers["X-User"]?.let { Users.getOrCreate(it, it) } }

    @BeforeTest fun clean() = Users.clear()

    @Test fun `an app's own closed is a verdict like any other, decided once`() = testApplication {
        var decided = 0
        val room = LogicRoom("route-${n++}", LogicRoomTest.Counter(), Shutting { decided++ })
        routing { route("/api") { room(room, principal); rooms({ null }, principal) } }
        client.post("/api/rooms/${room.id}/shutter") { header("X-User", "alice"); setBody("{}") }.let {
            assertEquals(HttpStatusCode.BadRequest, it.status)
            assertEquals("closed", (Json.parse(it.bodyAsText()) as Json.Object).getString("reason"))
        }
        assertEquals(1, decided)
    }

    @Test fun `one route per intent, the verdict on the reply`() = testApplication {
        val room = LogicRoom("route-${n++}", LogicRoomTest.Counter(), LogicRoomTest.Rule)
        routing { route("/api") { room(room, principal) } }
        suspend fun post(name: String, body: String, user: String? = "alice") = client.post("/api/rooms/${room.id}/$name") {
            user?.let { header("X-User", it) }
            contentType(ContentType.Application.Json)
            setBody(body)
        }
        post("add", """{"by":3}""").let { assertEquals(HttpStatusCode.OK, it.status); assertEquals("{}", it.bodyAsText()) }
        assertEquals(3, room.state.n)
        post("add", """{"by":20}""").let {
            assertEquals(HttpStatusCode.BadRequest, it.status)
            assertEquals("too_big", (Json.parse(it.bodyAsText()) as Json.Object).getString("reason"))
        }
        assertEquals(HttpStatusCode.Unauthorized, post("add", """{"by":1}""", user = null).status)
        assertEquals(HttpStatusCode.NotFound, post("set", """{"n":1}""").status)   // emitted, not posted: no route
        assertEquals(HttpStatusCode.BadRequest, post("add", """{"by":1,"n":2}""").status)   // the door's shape
        val catalog = Json.parse(client.get("/api/rooms/${room.id}/events") { header("X-User", "alice") }.bodyAsText()) as Json.Object
        assertEquals(listOf("join", "leave", "status", "cancel", "add", "note", "wait", "whisper", "set"),
            catalog.getArray("events")!!.map { (it as Json.Object).getString("name") })
        room.stop()
    }

    @Test fun `the stream opens with the viewer's snapshot, a chat serves its scroll-back`() = testApplication {
        val room = ChatRoom("chat-route-${n++}")
        routing { route("/api") { room(room, principal) } }
        val sse = createClient { install(io.ktor.client.plugins.sse.SSE) }
        sse.sse("/api/rooms/${room.id}/stream?tabId=t1", { header("X-User", "alice") }) {
            val first = incoming.first()
            assertEquals("state", first.event)
            assertEquals("alice", (Json.parse(first.data!!) as Json.Object).getObject("me")!!.getString("id"))
        }
        client.post("/api/rooms/${room.id}/chat") { header("X-User", "alice"); contentType(ContentType.Application.Json); setBody("""{"text":"hi"}""") }
        client.post("/api/rooms/${room.id}/chat") { header("X-User", "alice"); contentType(ContentType.Application.Json); setBody("""{"text":"there"}""") }
        suspend fun texts(query: String) = (Json.parse(client.get("/api/rooms/${room.id}/history$query") { header("X-User", "alice") }.bodyAsText()) as Json.Object)
            .getArray("messages")!!.map { (it as Json.Object).getString("text") }
        withTimeout(2000) { while (texts("").size < 2) delay(10) }
        assertEquals(listOf("hi", "there"), texts(""))
        assertEquals(listOf("hi"), texts("?before=2"))
        assertEquals(listOf("there"), texts("?after=1"))
        assertEquals(emptyList(), texts("?after=1&before=2"))   // strictly between
        client.post("/api/rooms/${room.id}/chat") { header("X-User", "alice"); contentType(ContentType.Application.Json); setBody("""{"text":"all"}""") }
        withTimeout(2000) { while (texts("").size < 3) delay(10) }
        assertEquals(listOf("there"), texts("?after=1&before=3"))
        room.stop()
    }

    /** Netty alone (the test host has no connection to lose): the socket closed, the room hears the leave now, not at the heartbeat. */
    @Test fun `a stream the client closes is left at once`() {
        val room = object : LogicRoom<LogicRoomTest.Counter>("route-${n++}", LogicRoomTest.Counter(), LogicRoomTest.Rule) { override val leaveGrace = 0L }
        val server = embeddedServer(Netty, port = 0) { routing { route("/api") { room(room, principal) } } }.start(wait = false)
        try {
            val port = runBlocking { server.engine.resolvedConnectors().first().port }
            java.net.Socket("127.0.0.1", port).use { socket ->
                socket.soTimeout = 3000
                socket.getOutputStream().run {
                    write("GET /api/rooms/${room.id}/stream?tabId=t1 HTTP/1.1\r\nHost: localhost\r\nX-User: alice\r\nAccept: text/event-stream\r\n\r\n".toByteArray())
                    flush()
                }
                val reader = socket.getInputStream().bufferedReader()
                while (reader.readLine() != "event: state") { /* the headers, then the snapshot */ }
                assertEquals(1, room.userCount.value)
            }
            val left = System.nanoTime()
            runBlocking { withTimeout(5000) { room.userCount.first { it == 0 } } }   // the heartbeat is 15 s away
            assertTrue((System.nanoTime() - left) < 2_000_000_000L)
        } finally {
            server.stop(100, 500)
            room.stop()
        }
    }

    @Test fun `the history's other query parameters are the store's`() = testApplication {
        val asked = ArrayList<String>()
        val store = object : ChatHistory<Chat> by MemoryChatHistory<Chat>() {
            override suspend fun between(after: Long?, before: Long?, n: Int, params: Map<String, String>): List<Chat> =
                emptyList<Chat>().also { asked += "$after/$before/$n/${params.toSortedMap()}" }
        }
        val room = ChatRoom("chat-route-${n++}", store)
        routing { route("/api") { room(room, principal) } }
        client.get("/api/rooms/${room.id}/history?after=1&before=9&n=7&span=1h&curate=off") { header("X-User", "alice") }
        client.get("/api/rooms/${room.id}/history") { header("X-User", "alice") }
        assertEquals(listOf("1/9/7/{curate=off, span=1h}", "null/null/50/{}"), asked)
        room.stop()
    }

    @Test fun `the scroll-back serves an app's lines as the reader's snapshot would`() = testApplication {
        val room = lineRoom("chat-route-${n++}")
        routing { route("/api") { room(room, principal) } }
        client.post("/api/rooms/${room.id}/chat") { header("X-User", "alice"); contentType(ContentType.Application.Json); setBody("""{"text":"hi"}""") }
        assertEquals(HttpStatusCode.BadRequest, client.post("/api/rooms/${room.id}/chat") { header("X-User", "alice"); contentType(ContentType.Application.Json); setBody("""{"text":"x","mood":"faked"}""") }.status)
        suspend fun line(user: String) = ((Json.parse(client.get("/api/rooms/${room.id}/history") { header("X-User", user) }.bodyAsText()) as Json.Object).getArray("messages")!!.single() as Json.Object)
        line("alice").let { assertEquals("calm", it.getString("mood")); assertEquals("to self", it.getString("note")) }
        line("bob").let { assertEquals("calm", it.getString("mood")); assertNull(it["note"]) }
        room.stop()
    }

    private suspend fun ApplicationTestBuilder.send(path: String, body: String, user: String?) = client.post("/api/rooms/$path") {
        user?.let { header("X-User", it) }
        contentType(ContentType.Application.Json)
        setBody(body)
    }
    private suspend fun ApplicationTestBuilder.read(path: String, user: String?) = client.get("/api/rooms/$path") { user?.let { header("X-User", it) } }
    private suspend fun HttpResponse.reason() = (Json.parse(bodyAsText()) as Json.Object).getString("reason")

    @Test fun `every room of a kind, built on first use, none for an unknown id`() = testApplication {
        val tag = "kind-${System.nanoTime()}"
        val built = mutableListOf<String>()
        routing { route("/api") { rooms({ id -> if (id.startsWith(tag)) Club(id, "open").also { built += id } else null }, principal) } }
        assertEquals(HttpStatusCode.OK, send("$tag-a/add", """{"by":2}""", "alice").status)
        assertEquals(HttpStatusCode.OK, read("$tag-a/events", "alice").status)
        assertEquals(HttpStatusCode.OK, send("$tag-b/add", """{"by":1}""", "alice").status)
        assertEquals(listOf("$tag-a", "$tag-b"), built)
        assertEquals(2, (Rooms.get<LogicRoomTest.Counter>("$tag-a") as Club).state.n)
        send("nope/add", "{}", "alice").let { assertEquals(HttpStatusCode.NotFound, it.status); assertEquals("no_room", it.reason()) }
        assertEquals(HttpStatusCode.NotFound, send("$tag-a/set", """{"n":1}""", "alice").status)   // emitted, not posted
        assertEquals(HttpStatusCode.NotFound, read("$tag-a/history", "alice").status)   // no chat, no scroll-back
        Rooms.remove("$tag-a"); Rooms.remove("$tag-b")
    }

    @Test fun `arkad's levels, the room's role decides, before the stream starts`() = testApplication {
        val tag = "level-${System.nanoTime()}"
        routing { route("/api") { rooms({ id -> Club(id, id.substringAfterLast('-'), setOf("alice")) }, principal) } }
        val sse = createClient { install(io.ktor.client.plugins.sse.SSE) }

        // public: an anonymous reader is a spectator, the signed-in act
        sse.sse("/api/rooms/$tag-public/stream") {
            val first = incoming.first()
            assertEquals("state", first.event)
            assertNull((Json.parse(first.data!!) as Json.Object)["me"])
        }
        assertEquals(HttpStatusCode.Unauthorized, send("$tag-public/add", """{"by":1}""", null).status)
        assertEquals(HttpStatusCode.OK, send("$tag-public/add", """{"by":1}""", "bob").status)

        // open: the signed-in only
        read("$tag-open/stream", null).let { assertEquals(HttpStatusCode.Unauthorized, it.status); assertEquals("unauthenticated", it.reason()) }
        assertEquals(HttpStatusCode.Unauthorized, read("$tag-open/events", null).status)
        assertEquals(HttpStatusCode.OK, send("$tag-open/add", """{"by":1}""", "bob").status)

        // private: its members only
        read("$tag-private/stream", "bob").let { assertEquals(HttpStatusCode.Forbidden, it.status); assertEquals("forbidden", it.reason()) }
        send("$tag-private/add", """{"by":1}""", "bob").let { assertEquals(HttpStatusCode.Forbidden, it.status); assertEquals("forbidden", it.reason()) }
        assertEquals(HttpStatusCode.Unauthorized, read("$tag-private/stream", null).status)
        assertEquals(HttpStatusCode.OK, send("$tag-private/add", """{"by":1}""", "alice").status)
        sse.sse("/api/rooms/$tag-private/stream?tabId=t1", { header("X-User", "alice") }) { assertEquals("state", incoming.first().event) }
        listOf("public", "open", "private").forEach { Rooms.remove("$tag-$it") }
    }

    @Test fun `a spectator reads the stream and the scroll-back, its intents are refused`() = testApplication {
        val room = Gallery("gallery-${n++}")
        routing { route("/api") { room(room, principal) } }
        assertEquals(HttpStatusCode.OK, send("${room.id}/chat", """{"text":"hi"}""", "alice").status)
        send("${room.id}/chat", """{"text":"me too"}""", "bob").let { assertEquals(HttpStatusCode.Forbidden, it.status); assertEquals("spectator", it.reason()) }
        val history = Json.parse(read("${room.id}/history", "bob").bodyAsText()) as Json.Object
        assertEquals(listOf("hi"), history.getArray("messages")!!.map { (it as Json.Object).getString("text") })
        assertEquals(HttpStatusCode.Unauthorized, read("${room.id}/history", null).status)
        val sse = createClient { install(io.ktor.client.plugins.sse.SSE) }
        sse.sse("/api/rooms/${room.id}/stream?tabId=t1", { header("X-User", "bob") }) {
            assertEquals("bob", (Json.parse(incoming.first().data!!) as Json.Object).getObject("me")!!.getString("id"))
        }
        room.stop()
    }

    @Test fun `an anonymous stream is refused before it starts by default`() = testApplication {
        val room = ChatRoom("anon-${n++}")
        routing { route("/api") { room(room, principal) } }
        read("${room.id}/stream", null).let { assertEquals(HttpStatusCode.Unauthorized, it.status); assertEquals("unauthenticated", it.reason()) }
        room.stop()
    }
}
