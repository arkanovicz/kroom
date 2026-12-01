# kroom-webapp-assets

Browser scripts, with no build step.

```kotlin
fun Application.module() {
    routing { kroomAssets() }                                                // /js/kroom/*, /css/kroom/*
}
```

| | |
|---|---|
| `domhelper.js` | DOM `$()` helpers |
| `api.js` | API requests |
| `keys.js` | keyboard shortcuts |
| `i18n.js` | [translated scripts](../kroom-webapp-l10n/README.md#scripts) |
| `markdown.js` | a markdown toolbar for a textarea |
| `diff.js` | two texts compared |
| `editor.js` | [a text several people write](../kroom-markdown-editor/README.md) |
| `push.js` | push notifications |
| `sse.js`, `intents.js`, `store.js` | a room's page in plain JavaScript, without [kroom-client](../kroom-client/README.md) |

`KroomAssets` answers their tags, versioned: `KroomAssets.apiScript()`, `KroomAssets.coreScripts()` and so on.

## domhelper.js

```js
$('#save').on('click', save)                    // one element, or all that match
$$('.item')                                     // always a list

$('.item').addClass('new').removeClass('old').toggleClass('open')
$('#name').text('Ann')
$('#card').html('<b>Ann</b>')
$('#photo').attr('src', url)
$('#row').data('id')                            // data-id
$('#details').show()
$('#details').hide()
$('form')[0].field('email', 'ann@example.com')  // set, or get without a value
$('#panel').load('/api/fragment')
$('#save').busy(true)
$('dialog').showModal()
```

Nothing found is not an error: `$('#nowhere').addClass('x')` does nothing.

## api.js

Addresses are under `/api/`.

```js
await api.getJson('users')
await api.postJson('users', { name: 'Ann' })
await api.putJson('users/1', { name: 'Ann' })
await api.deleteJson('users/1')
await api.getHtml('fragment')

await api.act('poll', 'vote', { choice: 'yes' })   // an intent: the answer is the verdict
```

`api.get`, `post`, `put` and `delete` answer the plain `Response`.

## keys.js

```js
const off = kroomKeys.on('my-viewer', ['ArrowLeft', 'Mod+S'], viewer, event => { … })
```

An owner, its keys, where they work, what they do. `off()` takes them back.

| where | the focus is |
|---|---|
| an element | in it |
| `'idle'` | nowhere |
| `'unfielded'` | anywhere but in a field |
| `'anywhere'` | anywhere |

Two owners of one key in one place is an error, at registration. An inner place may take a key from an outer one that
says `{ yields: true }`, and a handler answering `false` passes the key outwards. `Mod` is Ctrl, or Cmd. `kroomKeys.list()`
tells who holds what.

## diff.js

```js
element.replaceChildren(kroomDiff(['Dear all,', 'We meet on Monday.'], ['Dear all,', 'We meet on Tuesday.']))
```

Each text is an array of paragraphs. The result has a `<p>` per paragraph, with what went in `<del>` and what came in
`<ins>`. A paragraph rewritten is compared word by word. Its tags are `KroomAssets.diffScript()`.

## markdown.js

```js
textarea.before(kroomMarkdown.toolbar(textarea))
kroomMarkdown.keys('my-editor', textarea, textarea)   // Ctrl+B, Ctrl+I, Ctrl+K
```

Its tags are `KroomAssets.markdownStyle()` and `KroomAssets.markdownScript()`, after `domhelper.js`.
