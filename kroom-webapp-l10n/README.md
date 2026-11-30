# kroom-webapp-l10n

Write your pages in one language, serve them in several. The text itself is the key:

```html
<h1>Welcome</h1>
<input name="login" placeholder="Your name">
```

```po
msgid "Welcome"
msgstr "Bienvenue"

msgid "Your name"
msgstr "Votre nom"
```

A French visitor gets `<h1>Bienvenue</h1>`. What has no translation stays as written.

## Setup

```kotlin
fun Application.module() {
    installVelocity()
    installL10n {
        languages = mapOf("en" to "English", "fr" to "Français")
    }
    routing { pages() }
}
```

Translations are read from [`.po` files](https://www.gnu.org/software/gettext/manual/html_node/PO-Files.html), one per
language: `resources/i18n/fr.po`. An application or a library can add its own:

```kotlin
fun Application.forum() {
    monitor.subscribe(ApplicationStarted) { it.addCatalog("/forum/i18n") }
}
```

## Fragments

```velocity
#translate("header.inc")   ## in the visitor's language
#parse("header.inc")       ## as written
```

## Which language

A page's language comes from the narrowest scope that names a configured one, listed here from wide to narrow:

| Scope | Set by | Holds for |
|---|---|---|
| application | `defaultLanguage` (`"en"`) | everyone |
| browser | `Accept-Language` | the visitor |
| session | visiting `/fr/…`, with `SESSION` | the session (a cookie, one week by default) |
| URL | `/fr/…`, with `URL_PREFIX` | the page |
| request | `call.language` | the call |

`localeStrategy` chooses between session and URL:

- `URL_PREFIX`, the default: every address carries its language. `/about` redirects to `/fr/about`.
- `SESSION`: addresses carry none. `/fr/about` sets the session's language and redirects to `/about`.

```kotlin
installSessions { … }
installL10n {
    languages = mapOf("en" to "English", "fr" to "Français")
    localeStrategy = LocaleStrategy.SESSION
}
```

Calls made with [api.js](../kroom-webapp-assets/README.md#apijs) are in the language of their page.

A page that exists in one language pins it:

```kotlin
get("/mentions-legales") {
    call.language = "fr"
    call.respondVelocityTranslated("legal.html")
}
```

## Scripts

```velocity
<script>window.i18n = $jsTranslations;</script>
<script src="/js/kroom/i18n.js"></script>
```

```js
t('Welcome')
t('Hello {name}', { name: 'Ann' })
```
