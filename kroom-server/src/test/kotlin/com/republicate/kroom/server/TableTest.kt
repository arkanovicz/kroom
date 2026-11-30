package com.republicate.kroom.server

import com.republicate.kroom.event.Leave
import com.republicate.kson.Json
import io.ktor.sse.*
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlin.test.*

/** Pins a table's seats: given before the snapshot, to actors alone, and left. */
class TableTest {

    private class TestTable(id: String) : Table<Json.MutableObject>(id, 2) {
        override var state = Json.MutableObject()
        override fun stateToJson(): Json.Object = Json.Object()
        override val leaveGrace = 20L
        val told = mutableListOf<String>()
        var assign: (Actor) -> Unit = {}
        override fun assignActorToSeat(actor: Actor): Int? { assign(actor); return super.assignActorToSeat(actor) }
        override fun onPlayerSeated(actor: Actor, seatNumber: Int) { told += "seated ${actor.name} $seatNumber" }
        override fun onPlayerDisconnected(actor: Actor, seatNumber: Int) { told += "disconnected ${actor.name} $seatNumber" }
        override fun onSpectatorJoined(actor: Actor) { told += "watches ${actor.name}" }
        override fun onSpectatorLeft(actor: Actor) { told += "unwatches ${actor.name}" }
    }

    private var n = 0
    private val table = TestTable("table-${System.nanoTime()}-${n++}")
    private fun user(name: String) = User("${table.id}-$name", name)
    private fun actor(user: User, tab: String = "t") = Actor(Actor.connectionId(user, tab), user)
    private fun spectator(user: User, tab: String = "w") = Spectator(Actor.connectionId(user, tab), user)
    private suspend fun Channel<ServerSentEvent>.frames(): List<ServerSentEvent> { delay(100); return generateSequence { tryReceive().getOrNull() }.toList() }
    private fun ServerSentEvent.json() = Json.parse(data!!) as Json.Object

    @AfterTest fun stop() = table.stop()

    @Test fun `a newcomer is told its seat in its first state`() = runBlocking {
        val frames = table.join(actor(user("ann"))).frames()
        assertEquals("state", frames.first().event)
        assertEquals(1, frames.first().json().getInt("mySeat"))
        assertEquals("online", (frames.first().json().getArray("playerStatuses")!!.single() as Json.Object).getString("status"))
        assertEquals(listOf("seated ann 1"), table.told)
    }

    @Test fun `what is announced while seating reaches the others and not the newcomer`() = runBlocking {
        val ann = user("ann")
        val bob = table.join(actor(user("bob")))
        val gone = actor(ann)
        table.join(gone); table.leave(gone); delay(100)
        assertEquals(PlayerStatus.OFFLINE, table.getSeatForUser(ann)!!.status)
        bob.frames()
        table.assign = { table.broadcast("player_returned", Json.Object("name" to it.name)) }
        val frames = table.join(actor(ann)).frames()
        assertEquals(listOf("state", "join"), frames.map { it.event })
        assertEquals(2, frames.first().json().getInt("mySeat"))
        assertEquals(listOf("player_returned", "player_status", "join"), bob.frames().map { it.event })
    }

    @Test fun `a spectator takes no seat and is heard leaving`() = runBlocking {
        val watcher = spectator(user("eve"))
        val frames = table.joinAsSpectator(watcher).frames()
        assertTrue(frames.first().json().containsKey("mySeat")); assertNull(frames.first().json()["mySeat"])
        assertTrue(table.getOccupiedSeats().isEmpty())
        table.leave(watcher); delay(100)
        assertEquals(listOf("watches eve", "unwatches eve"), table.told)
    }

    @Test fun `an actor without a seat is heard leaving as it was heard coming`() = runBlocking {
        table.join(actor(user("ann"))); table.join(actor(user("bob")))
        val third = actor(user("cid"))
        assertNull(table.join(third).frames().first().json()["mySeat"])
        table.leave(third); delay(100)
        assertEquals(listOf("watches cid", "unwatches cid"), table.told.takeLast(2))
    }

    @Test fun `a player gone keeps the seat`() = runBlocking {
        val ann = user("ann"); val first = actor(ann)
        table.join(first); table.leave(first); delay(100)
        assertEquals(listOf("seated ann 1", "disconnected ann 1"), table.told)
        assertEquals(1, table.join(actor(ann)).frames().first().json().getInt("mySeat"))
    }

    @Test fun `a seat that cannot be given is no join, and the state still comes`() = runBlocking {
        table.assign = { error("no database") }
        assertEquals(listOf("state"), table.join(actor(user("ann"))).frames().map { it.event })
        assertTrue(table.told.isEmpty())
    }

    private class Twice(id: String) : Table<Json.MutableObject>(id, 2) {
        override var state = Json.MutableObject()
        override fun stateToJson(): Json.Object = Json.Object()
        init { on(::Leave) { _, _ -> null } }
    }

    @Test fun `an event the table handles is not handled a second time`() {
        val refused = assertFailsWith<IllegalArgumentException> { Twice("twice") }
        assertEquals("'leave' handled twice", refused.message)
    }
}
