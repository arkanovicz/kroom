# Kroom

*Real-time rooms and web applications in Kotlin, on the server and in the browser.*

[Skorm](https://github.com/arkanovicz/skorm) and [Kroom](https://github.com/arkanovicz/kroom) share
one philosophy: separate the **logic** of an application from its **machinery**. Whoever designs the
application expresses its operating principles, without having to deal with the complexity of the
technical layers:

- what the data is: its schema, in [kddl](https://github.com/arkanovicz/kddl);
- how it is queried and changed: its queries and mutations, in ksql (Skorm);
- how the application reacts: its states, events and decisions, in Kotlin (Kroom).

Either library works without the other.

With Kroom, you declare a room once, in common Kotlin: its state, its events, its decisions. Kroom takes
care of the stream, presence and who may see what.

Around the rooms, the `kroom-webapp-*` modules take on the recurring parts of a web application:
pages and static resources served by path, OIDC or password login, sessions, translations, push
notifications, images.

## A room

A poll with a secret ballot, one vote each. This is the whole application logic:

```kotlin
package poll

import com.republicate.kroom.event.*
import com.republicate.kson.Json

class Ballot(json: Json.MutableObject = Json.MutableObject()) : JsonView(json) {
    var id by string()                                // who voted
    var choice by string().visibleTo { it == id }     // what, for their eyes only
}

class PollState : State() {
    val ballots by keyed(::Ballot)
    override fun reduce(event: Event) {
        super.reduce(event)                           // presence
        if (event is Vote) ballots.add(Ballot().also { it.id = event.voter; it.choice = event.choice })
    }
}

class Vote(json: Json.MutableObject = Json.MutableObject()) : Event("vote", json = json) {
    var choice by string().required.visibleTo { it == voter }
    var voter by string().out                         // the logic's to fill, refused from a client
    init { check { poll: PollState, actor -> if (actor.id in poll.ballots) Reason("already_voted") else null } }
}

object PollEvents : RoomEvents() { val vote = intent(::Vote) }

object PollLogic : Logic<PollState>(PollEvents) {
    init { on(PollEvents.vote) { _, actor, vote -> vote.voter = actor.id; done } }
}
```

Serve it, with Ktor:

```kotlin
val poll = LogicRoom("poll", PollState(), PollLogic)
routing { route("/api") { room(poll) { call -> userOf(call) } } }
```

Vote, from a page:

```html
<button data-intent="vote" data-choice="yes">Yes</button>
<button data-intent="vote" data-choice="no">No</button>
```

Alice votes. Everyone learns that she did, only she sees what:

```
alice   POST /api/rooms/poll/vote {"choice":"yes"}  →  200 {}
alice   ◀ event: vote  {"choice":"yes","voter":"alice"}
bob     ◀ event: vote  {"voter":"alice"}
alice   POST /api/rooms/poll/vote {"choice":"no"}   →  400 {"reason":"already_voted","args":{}}
```

## How it works

```
        click ──── POST intent ────▶  check, decide
      verdict ◀─── 200 | 400 ───────  (one loop per room)
       listen ◀─── SSE frames ──────  fold, broadcast
```

- **One truth.** The state is the fold of the frames: the same Kotlin, wherever it runs.
- **No replay.** A stream opens on a snapshot, so a reconnect is a join.
- **Visibility is a field's.** What a viewer may not see never leaves the server.
- **Refused by the rule.** A check is declared with its event, and answered before anything happens.
- **Presence included.** Several tabs, idle users, dropped connections, anonymous guests.

## Modules

Each module's README is its reference.

| | |
|---|---|
| **Rooms** | |
| `kroom-common` | states, events, logic (multiplatform) |
| [`kroom-server`](kroom-server/README.md) | rooms, chat, lobbies, on Ktor |
| `kroom-view` | local pages in a native application's web view |
| **Web application** | |
| [`kroom-webapp-core`](kroom-webapp-core/README.md) | Ktor foundation, static resources, mail |
| `kroom-webapp-velocity` | pages served by path |
| [`kroom-webapp-l10n`](kroom-webapp-l10n/README.md) | translated pages and scripts |
| [`kroom-webapp-session`](kroom-webapp-session/README.md) | sessions |
| [`kroom-webapp-oauth`](kroom-webapp-oauth/README.md) | OIDC login |
| [`kroom-webapp-auth`](kroom-webapp-auth/README.md) | password login |
| [`kroom-webapp-assets`](kroom-webapp-assets/README.md) | browser scripts: DOM, API, keys, markdown toolbar |
| `kroom-webapp-push` | push notifications |
| [`kroom-webapp-images`](kroom-webapp-images/README.md) | resized images |
| `kroom-markdown-core` | markdown to sanitized html |

## Try it

```bash
./gradlew :kroom-examples:chifoumi:run   # a game, :8080, two browsers
```

## License

Apache 2.0

## Disclaimer

Commits co-authored with AI agents.
