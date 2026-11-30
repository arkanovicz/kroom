package poll

import com.republicate.kroom.server.Actor
import com.republicate.kroom.server.LogicRoom
import com.republicate.kroom.server.Users
import com.republicate.kroom.server.room
import io.ktor.client.request.*
import io.ktor.client.statement.*
import io.ktor.http.*
import io.ktor.server.application.*
import io.ktor.server.routing.*
import io.ktor.server.testing.*
import io.ktor.sse.*
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.withTimeout
import org.apache.velocity.VelocityContext
import org.apache.velocity.app.VelocityEngine
import java.io.File
import java.io.StringWriter
import kotlin.test.*

/** The README's poll is this package's: what it quotes compiles, and the wire it shows is what the room answers. */
class ReadmeTest {

    /** The fenced blocks of the README's section "A room", in order. */
    private val blocks: List<String> = File("../README.md").readText()
        .substringAfter("\n## A room\n").substringBefore("\n## ")
        .let { Regex("```\\w*\n(.*?)\n```", RegexOption.DOT_MATCHES_ALL).findAll(it).map { m -> m.groupValues[1] }.toList() }

    private val template = File("src/test/resources/poll/poll.html").readText().trimEnd()
    private fun userOf(call: ApplicationCall) = call.request.headers["X-User"]?.let { Users.getOrCreate(it, it) }
    private fun actor(id: String) = Users.getOrCreate(id, id).let { Actor(Actor.connectionId(it, "t1"), it) }
    private suspend fun Channel<ServerSentEvent>.vote(): String = withTimeout(2000) { var e = receive(); while (e.event != "vote") e = receive(); e.data!! }

    @BeforeTest fun clean() = Users.clear()

    @Test fun `the code and the template are quoted verbatim`() {
        assertEquals(4, blocks.size)
        assertEquals(File("src/test/kotlin/poll/Poll.kt").readText().trimEnd(), blocks[0])
        val test = File("src/test/kotlin/poll/ReadmeTest.kt").readLines().map { it.trim() }
        blocks[1].lines().forEach { assertContains(test, it) }
        assertEquals(template, blocks[2])
    }

    @Test fun `the exchange is the room's`() = testApplication {
        val poll = LogicRoom("poll", PollState(), PollLogic)
        routing { route("/api") { room(poll) { call -> userOf(call) } } }
        val alice = poll.join(actor("alice")); val bob = poll.join(actor("bob"))
        suspend fun post(body: String) = client.post("/api/rooms/poll/vote") { header("X-User", "alice"); contentType(ContentType.Application.Json); setBody(body) }
            .let { "${it.status.value} ${it.bodyAsText()}" }
        val yes = """{"choice":"yes"}"""; val no = """{"choice":"no"}"""
        assertEquals(blocks[3].lines().map { it.replace(Regex(" {2,}"), " ") }, listOf(
            "alice POST /api/rooms/poll/vote $yes → ${post(yes)}",
            "alice ◀ event: vote ${alice.vote()}",
            "bob ◀ event: vote ${bob.vote()}",
            "alice POST /api/rooms/poll/vote $no → ${post(no)}",
        ))
    }

    @Test fun `the template renders, without the compat flags too`() {
        val poll = PollState().apply { reduce(Vote().also { it.voter = "alice"; it.choice = "yes" }) }
        for (compat in listOf(true, false)) {
            val engine = VelocityEngine().apply { setProperty("compat.informal_navigation", compat); init() }
            val html = StringWriter().also { engine.evaluate(VelocityContext(mapOf("state" to poll)), it, "poll.html", template) }.toString()
            assertContains(html, "<p>1 voted.</p>")
        }
    }
}
