# kroom-server

Rooms, on Ktor. A room holds a state several people share, decides what each may do to it, and tells them all what
happened. The examples go on from the [front page's poll](../README.md#a-room).

## Declaring a room

| | |
|---|---|
| `State` | the data; `reduce` is the one place that writes it |
| `Event` | something that happens: a name and fields |
| `RoomEvents` | the list of them: an `intent` is posted by clients, an `event` emitted by the room alone |
| `Logic` | the decisions, one per intent |

A decision is one of three answers. Here the poll closes at the tenth vote, and a vote can be taken back:

```kotlin
class Closed(json: Json.MutableObject = Json.MutableObject()) : Event("closed", json = json) {
    var votes by int().out
}

object PollEvents : RoomEvents() {
    val vote = intent(::Vote, cancellable = true)
    val closed = event(::Closed)
}

object PollLogic : Logic<PollState>(PollEvents) {
    init {
        on(PollEvents.vote) { poll, actor, vote ->
            vote.voter = actor.id
            when {
                poll.closed -> Reason("closed")                              // refused
                poll.ballots.size < 9 -> done                                // accepted
                else -> emit(Closed().also { it.votes = 10 })                // accepted, and it has consequences
            }
        }
        cancel(PollEvents.vote) { poll, actor, _ -> if (actor.id in poll.ballots) done else Reason("no_vote") }
    }
}
```

What was accepted reaches the state, then everyone:

```kotlin
class PollState : State() {
    val ballots by keyed(::Ballot)
    var closed by bool().required
    init { closed = false }

    override fun reduce(event: Event) {
        super.reduce(event)
        when (event) {
            is Vote -> ballots.add(Ballot().also { it.id = event.voter; it.choice = event.choice })
            is Closed -> closed = true
            is Cancel -> if (event.intent == "vote") event.user?.let { ballots.remove(it) }
            else -> {}
        }
    }
}
```

### Fields

| | |
|---|---|
| `string()` `int()` `long()` `double()` `bool()` `enum<E>()` | a value |
| `obj()` `array()` | plain JSON |
| `obj(::V)` | another declared object |
| `keyed(::V)` | a list of them, found by `id` |
| `log(::V, max)` | a list that only grows, the oldest dropped |
| `seq(::V)` | a list people insert into and reorder |

| | |
|---|---|
| `.required` | refused when absent |
| `.out` | filled by the logic, refused from a client |
| `.visibleTo { viewer -> … }` | sent to those it accepts, by user id |
| `.hidden` | never sent |

## Serving it

```kotlin
routing {
    route("/api") {
        room(poll) { call -> userOf(call) }                                  // one room
        rooms({ id -> findGame(id)?.let { GameRoom(it) } }) { call -> userOf(call) }   // built on demand, closed once idle
    }
}
```

`userOf` names the caller, null when anonymous. Each room answers:

| | |
|---|---|
| `GET /api/rooms/poll/stream` | a snapshot, then every event (SSE) |
| `POST /api/rooms/poll/vote` | an intent: `200 {}`, or `400 {reason, args}` |
| `GET /api/rooms/poll/events` | the declarations, as JSON |
| `GET /api/rooms/poll/history` | older lines, for a chat |

`401` asks for a login, `403` is for whom the room does not admit, `404` for no such room.

## Who may enter

Signed-in users act, anonymous ones stay out, unless the room says otherwise:

```kotlin
class Club(id: String, val members: Set<String>) : LogicRoom<PollState>(id, PollState(), PollLogic) {
    override fun role(user: User?) = when (user?.userId) {
        null -> null                                                         // not admitted
        in members -> Role.ACTOR
        else -> Role.SPECTATOR                                               // sees, posts nothing
    }
}
```

## Presence

Every state has `users`, with a status composed of each user's tabs: `ONLINE`, `IDLE`, `AWAY`. Every room emits `join`,
`status` and `leave` about them, and counts anonymous visitors in `guests`. A logic may react to these events as to any
other:

```kotlin
class Attentive : Logic<PollState>(PollEvents) {
    init { on(PollEvents.leave) { poll, actor, leave -> done } }
}
```

A dropped connection is not a departure yet:

```kotlin
class Patient : LogicRoom<PollState>("patient", PollState(), PollLogic) {
    override val leaveGrace = 3_000L                                         // a page reloaded: nobody notices
    override val lostGrace = 60_000L                                         // a phone in a tunnel: shown LOST, then gone
}
```

## Storing

`persist` receives every event, in order, without making the room wait:

```kotlin
class Stored(val db: Database) : LogicRoom<PollState>("stored", PollState(), PollLogic) {
    override suspend fun persist(event: Event) { if (event is Vote) db.insert(event.voter!!, event.choice!!) }
}
```

## Chat

```kotlin
val lounge = ChatRoom("lounge")
```

Its state carries the last 50 lines, its `history` route the older ones (`?before=`, `?after=`, `&n=`). Lines are kept in
memory unless you implement `ChatHistory` over your database. A line takes fields of your own, stored and sent like the
rest:

```kotlin
class Line(json: Json.MutableObject = Json.MutableObject()) : Chat(json) {
    var pinned by bool().out
}

object LineEvents : ChatEvents<Line>(::Line)

val forum = ChatRoom("forum", DbHistory(), ChatState(line = ::Line), ChatLogic(Clock.System, LineEvents))
```

## A lobby: who is in which room

A lobby shows, live, who is in each room of a group. A page opens one stream, whatever the number of rooms:

```kotlin
val lobby = Lobby("go-club")

class Den(id: String, val secret: Boolean) : LogicRoom<PollState>(id, PollState(), PollLogic, lobby) {
    override fun show(roster: Roster) = !secret
}
```

Serve it like any room. Its state is `{users, rooms: {<id>: {users, guests}}}`, its events:

| | |
|---|---|
| `show {roster}`, `hide {room}` | a room appears, or goes |
| `enter {room, user}`, `exit {room, user}` | someone enters, or leaves |
| `present {room, user, status}` | someone's status changes |

A room whose `show` answers false leaves no trace there. Call its `announce()` when the answer changes. A `Roster` can
carry more, such as who is on a call: extend it, with `LobbyState` and `LobbyEvents`.

## See also

- [kroom-webapp-assets](../kroom-webapp-assets/README.md): what a page needs, `api.act`, `sse.js` and `intents.js`.
- [chifoumi](../kroom-examples/chifoumi): a complete game, its pages in plain JavaScript.
