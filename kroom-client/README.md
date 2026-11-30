# kroom-client

A page that follows a room. Each event updates the room's state in the browser, then the parts of the page that show
it. The examples go on from the [front page's poll](../README.md#a-room).

## A page

```velocity
##@ state: poll.PollState
##@output web
<p>${state.ballots.size} voted.</p>
<button data-kroom-intent="vote" data-kroom-choice="yes">Yes</button>
```

```kotlin
val engine = VelocityEngine(null, Config()).apply {
    addResourceLoader("stock", StockResourceLoader(VelocityTemplates::resolve))
}

fun main() {
    val room = Room("poll", PollState(), PollEvents, engine)
    room.attach("poll.html", document.getElementById("poll")!!)
    room.connect()
}
```

The template is a region: kroom keeps what is under `#poll` up to date. The page also loads `domhelper.js` and `api.js`
from [kroom-webapp-assets](../kroom-webapp-assets/README.md). Templates are compiled at build: see
[chifoumi-common](../kroom-examples/chifoumi-common/build.gradle.kts).

## What a region sees

| | |
|---|---|
| `state` | the room's state, as this viewer may see it |
| `me` | the viewer's own entry in `users`, null for a spectator |
| `page` | what the page alone knows |

Declare each one you read (`##@ page: poll.PollPage`): a region is redrawn when one of those it declares has changed.
In a list, an item with an `id` is redrawn when something in that item has changed. `room.merge()` redraws everything,
for a clock or a "5 minutes ago".

`page` is a state of your own, fed by the same events:

```kotlin
class PollPage(private val room: Room<PollState>) : State() {
    var latest by string()
    val voted get() = room.state.ballots.any { it.id == room.me?.id }

    override fun reduce(event: Event) { if (event is Vote) latest = event.voter }
}

fun remember(room: Room<PollState>) { room.page = PollPage(room) }
```

## Posting

```html
<button data-kroom-intent="vote" data-kroom-choice="yes">Yes</button>

<form>
  <input name="choice">
  <button data-kroom-intent="vote">Vote</button>
</form>

<button data-kroom-intent="cancel" data-kroom-intent-of="vote">Take my vote back</button>
```

The button is busy until the answer. A refusal shows next to it, in the words the page holds for it:

```html
<ul id="messages" hidden>
  <li data-kroom-msg="vote:already_voted">You have voted already.</li>
</ul>
```

`{name}` in a sentence is filled from the refusal's `args`. From code:

```kotlin
fun vote(room: Room<PollState>) { room.act(Vote().also { it.choice = "yes" }) }
```

## Reacting

For what is not drawing, such as scrolling, navigating or playing a sound:

```kotlin
fun react(room: Room<PollState>) {
    room.on(PollEvents.vote) { vote -> console.log("${vote.voter} voted") }   // one event
    room.react { name, event -> console.log(name) }                           // all of them
}
```

## Presence

`room.report()` tells the room when the tab is hidden (`AWAY`), or idle for two minutes (`IDLE`).

## When something breaks

| | marked on the region | by default |
|---|---|---|
| the connection is lost | `data-kroom-offline` | dimmed, nothing can be posted, reconnects by itself |
| a template fails | `data-kroom-broken` | outlined in red, the other regions go on |

A rule of your stylesheet on either attribute replaces the default look.

## Languages

Regions compiled per language are named through the page's, read from `<html lang>`:

```kotlin
fun localized(room: Room<PollState>, root: Element) {
    room.attach(engine.localized(pageLanguage()) { "$it/poll.html" }, root)
}
```

## From plain JavaScript

Once the bundle has called `kroom.attach(room)` and exposed it (`window.asDynamic().kroom = kroom`):

```js
kroom.connect()
kroom.act('vote', { choice: 'yes' })
kroom.on('vote', vote => console.log(vote.voter))
kroom.say('vote:already_voted')
```
