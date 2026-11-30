# kroom-webapp-authoring

A site whose pages are made by developers and whose words are written by authors, in the page itself.

```kotlin
fun Application.site() {
    installContentSite {
        storage = FileStorage(Path.of("data"))
        identity = MemoryIdentityProvider().user("admin", "admin", Roles.ADMIN)
        loginPage = "pages/login.html"
        sessionSecret = System.getenv("SESSION_SECRET")
    }
}
```

```velocity
## templates/pages/club.html
#set($title = "The club")
#define($content)
<h1>The club</h1>
#markdown("intro")
#end
#layout("article")
```

Logged in, hover the block and click the pencil. [The demo](demo/README.md) shows it all, and
[the starter](starter/README.md) makes a site of your own.

## Pages

A page is a template, and its path is its address:

| template | address |
|---|---|
| `pages/index.html` | `/` |
| `pages/club/rules.html` | `/club/rules` |
| `pages/club/_code_.html` | `/club/13Ma`, with `$code` |

Editors add pages of their own from the admin bar, as drafts until published. The tree of pages is the menu: editors order
it, label it and describe it there. A page in the tree always has an address that answers, so kroom makes the missing
ones, listing what is under them.

`hiddenPages += "pages/player/_id_.html"` keeps a template out of the menu.

## Blocks

`#markdown("intro")` in `pages/club.html` shows `pages/club/intro.md`, written in
[%-markdown](../kroom-velocity-markdown/README.md). A block is hidden from visitors until written.

The editor has a toolbar, completion of what the block may use, a preview in the page, pictures by paste or drop, drafts
kept in the browser. One author at a time writes a block, and a change made meanwhile is never overwritten.

With [kroom-webapp-authoring-git](git), every write is a commit, and the editor shows the block's history:

```kotlin
fun store() = GitResourceStore(Path.of("data/content"))
```

## Storage

| | in `FileStorage` | |
|---|---|---|
| `content` | `content/pages/club/intro.md` | the blocks |
| `settings(plugin)` | `settings/forms.properties` | what an admin sets |
| `records(plugin, name)` | `records/forms/messages/<id>.json` | rows |
| `media` | `media/<name>` | uploaded pictures and PDFs |

Implement `Storage` to keep any of them elsewhere, such as a database.

## Who may do what

The identity provider says who has which role, a table says what a role may do:

```kotlin
class Directory : IdentityProvider {
    override fun roles(session: UserSession) = if (session.name == "ann") setOf("moderator") else emptySet()
    override suspend fun authenticate(login: String, password: String) = UserSession(login, login, "", "directory")
}

fun ContentSiteConfig.rights() {
    identity = Directory()
    roles.grant("moderator", "forms.*")
}
```

| role | may |
|---|---|
| `admin` | everything |
| `editor` | pages, the menu, blocks |
| `author` | blocks |

With OIDC or passwords in a database, see [kroom-webapp-oauth](../kroom-webapp-oauth/README.md) and
[kroom-webapp-auth](../kroom-webapp-auth/README.md).

## Plugins

A plugin is one object that registers what it brings:

```kotlin
class Seo : Plugin {
    override val id = "seo"
    override val settings = listOf(Setting.text("keywords", "Keywords"))

    override fun install(site: Site) {
        site.head { """<meta name="keywords" content="${htmlEscape(site.settings(this)["keywords"]!!)}">""" }
        site.routes { get("/sitemap.txt") { call.respondText(site.urls().joinToString("\n")) } }
    }
}

fun ContentSiteConfig.extras() { plugins += Seo() }
```

Its settings appear in the admin bar, where it is switched on and off.

| on `Site` | |
|---|---|
| `head { }` `foot { }` | html in every page |
| `routes { }` | addresses of its own |
| `tool(name, value)` `requestTool(name) { call -> }` | `$name` in pages, and in blocks with `blocks = true` |
| `settings(plugin)` `records(plugin, name)` | its storage |
| `admin(entry)` | a link, a table or a framed application in the admin bar |
| `grant(role, permission)` | its permissions |
| `onPublish { block, author -> }` | after each block written |
| `every(period) { }` | a periodic task |
| `intercept { call -> }` `notFound { call -> }` | before routing, and when nothing answered |
| `seed(layout) { page -> }` | what a new page with that layout starts with |

Kroom comes with three: [webmaster](plugins/webmaster) (robots, sitemap, broken links), [forms](plugins/forms) (a contact
form: `$forms.contact()`) and [gallery](plugins/gallery) (pictures: `$gallery.show("k7f3a")`).

## Themes

A page fills regions, a theme lays them out:

| region | unless the page defines it |
|---|---|
| `$content` | |
| `$east` `$top` | absent |
| `$west` | the section's menu |
| `$header` `$footer` | the site's |

| layout | |
|---|---|
| `article` | a reading column, the menu beside it |
| `wide` | the whole width |
| `gallery` | the menu, and all the width beside it |

A skin is stylesheets over kroom's own html:

```kotlin
class Night : Skin {
    override val id = "night"
    override val stylesheets = listOf("/css/night/theme.css")
}
```

It may rewrite a region in `themes/night/regions/header.html`. A theme that wants all the html implements `Theme`, with its
layouts in `themes/<id>/layouts/`. `article` is required and stands for those it lacks:

```velocity
<!doctype html>
<html lang="$site.lang">
<head>
  <title>$title — $site.name</title>
  $site.head()
</head>
<body>
  <nav>#nav($nav.items)</nav>
  <main>$content</main>
  #if($east)<aside>$east</aside>#end
  $site.foot()
</body>
</html>
```

`$site.head()` and `$site.foot()` are required: plugins and the admin bar come through them. Partials go in
`themes/<id>/inc/`, files in `static/{css,js,img,fonts}/<id>/`. Themes are installed like plugins; one is active, chosen in
the admin bar, where `?theme=<id>` previews another.

## Values in a page

What a template inserts is escaped for where it lands:

```velocity
<a href="$item.href">$item.label</a>
<script>const user = $logged.name;</script>
```

A tool that answers html answers a `SafeText`.

## The site's settings

Name, languages, mail, redirects and the like are in the admin bar. Add yours, and read them as `$site.settings.motto`:

```kotlin
fun ContentSiteConfig.words() { settings += Setting.text("motto", "Motto", default = "Festina lente") }
```

Redirects are one rule per line, such as `/old/{name} /new/{name} 301`.
