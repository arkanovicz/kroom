# kroom-markdown-editor

A markdown text several people write at once, each in a paragraph of their own.

## On the server

A room over a text:

```kotlin
val room = LogicRoom("proposal", TextState("First paragraph.\n\nSecond one."), TextLogic())
```

Its state gives the text back (`state.text`). Storing it is up to you, in the room's
[`persist`](../kroom-server/README.md#storing), at each `Release` and each `Rest`.

## In the page

```html
<section class="kroom-editor" data-room="proposal" data-preview="/api/proposal/html">
  <nav class="kroom-editor-bar">
    <button type="button" class="kroom-editor-preview-toggle">Preview</button>
  </nav>
  <div class="kroom-editor-panes">
    <div class="kroom-text" data-placeholder="Write your text here"></div>
    <article class="kroom-editor-preview" hidden></article>
  </div>
</section>
```

Only `.kroom-text` is required. `data-placeholder` shows while the text is empty. With `data-begin` beside it, an empty
text opens for writing as the page loads, unless someone is in it or the reader is in another field. `data-preview` is an
address of yours that answers the text as html. The tags, in this order, come from
[kroom-webapp-assets](../kroom-webapp-assets/README.md):

```kotlin
fun tags() = listOf(
    KroomAssets.markdownStyle(), KroomAssets.textStyle(), KroomAssets.editorStyle(),
    KroomAssets.domhelperScript(), KroomAssets.apiScript(), KroomAssets.markdownScript(), KroomAssets.editorScript()
)
```

A page with a Kotlin/JS bundle of its own depends on this module instead of loading `editor.js`:

```kotlin
fun open(room: Room<TextState>, frame: Element) { room.edit(frame, preview = "/api/proposal/html") }
```

## How it writes

A click on a paragraph takes it. Others see it follow, and cannot take it. A blank line begins another paragraph. Leaving
it gives it back. The arrows and `PageUp` / `PageDown` go from one paragraph to the next.

After five idle seconds a paragraph stays its writer's, and anyone may take it. A click takes a paragraph no one writes,
and so does `Enter` once it has the focus. Its writer has only to go on to keep it. What they type as it is taken is lost.

On the wire:

| | |
|---|---|
| `take {ids}` | write in these paragraphs, which become one |
| `take {after}` | begin one after that one |
| `write {id, text, caret}` | its text, whole |
| `rest {id}` | idle: theirs still, anyone's to take until their next `write` |
| `release {id}` | give it back, cut at its blank lines |

## Who may write

A check of yours on `take`, and an event that ends the writing:

```kotlin
class Proposal(json: Json.MutableObject = Json.MutableObject()) : TextState(json) {
    var closed by bool()
    override fun reduce(event: Event) { super.reduce(event); if (event is Close) closed = true }
}

class Draft(json: Json.MutableObject = Json.MutableObject()) : Take(json) {
    init { check { state: Proposal, _ -> if (state.closed == true) Reason("closed") else null } }
}

class Close(json: Json.MutableObject = Json.MutableObject()) : Event("close", json = json)

object ProposalEvents : TextEvents(::Draft) { val close = intent(::Close) }

object ProposalLogic : TextLogic<Proposal>(ProposalEvents) {
    init { on(ProposalEvents.close) { state, _, _ -> Emit(state.parts.filter { !it.free }.map { Release(it.id) }) } }
}
```

The [scratchpad plugin](../kroom-webapp-authoring/plugins/scratchpad) is a complete example.
