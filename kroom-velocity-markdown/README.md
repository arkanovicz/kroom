# kroom-velocity-markdown

Pages by developers, words by authors. A page includes blocks, a block is a markdown file beside it:

```velocity
## pages/club/_code_.html
<h1>$club.name</h1>
#markdown("description", {"club": $club})
```

```
## pages/club/13Ma/description.md
**$club.name** meets every Tuesday.

%foreach($member in $club.members)
- $member.name
%end
```

A block is Velocity with `%` in place of `#`, which markdown keeps for its headings. It sees what the page hands it, and
nothing else.

## Setup

With [kroom-webapp-velocity](../kroom-webapp-velocity):

```kotlin
fun Application.module() {
    installVelocity {
        properties["markdown.loader"] = DirectoryLoader(Path("data/content"))
        properties["markdown.tools"] = "math"                                // what every block may also use
    }
}
```

To let authors edit the blocks in the page, see [kroom-webapp-authoring](../kroom-webapp-authoring/README.md).

## What a block may do

Authors are not developers, so a block is sandboxed: no object creation, no writing into your objects, no reflection,
loops stopped at 10,000 turns. Its html is kept, its scripting is not:

| kept | removed |
|---|---|
| `<div class id>`, `<img>`, tables, links | `<script>`, `<style>`, `<iframe>`, forms |
| `http:`, `https:`, `mailto:`, `tel:`, relative addresses | `javascript:` and the rest |
| | `onclick`, `style`, `data-*` |

A value is data: a club named `<b>Lyon</b> *Go*` shows those characters. A tool that answers html answers a `SafeText`:

```kotlin
class Video { fun show(id: String) = SafeText("""<iframe src="https://example.com/${URLEncoder.encode(id, Charsets.UTF_8)}"></iframe>""") }
```

A block that fails is logged, and replaced by a short notice. The page goes on.

## Without Velocity

[kroom-markdown-core](../kroom-markdown-core) is the markdown half alone:

```kotlin
fun comment(source: String): String = Markdown.html(source)                  // sanitized the same way
```
