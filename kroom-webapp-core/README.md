# kroom-webapp-core

The ground a Ktor webapp stands on: server, static files, errors, JSON.

```kotlin
fun main() {
    kroomServer({ port = 8080 }) {
        installCore {
            static { devMode = true; devDir = File("src/main/resources/static") }
        }
    }.start(wait = true)
}
```

`kroomServer` speaks HTTP/2 without TLS, so that behind a proxy a browser may hold many streams at once.

## Static files

`/css`, `/js`, `/img`, `/fonts`, `/lib` and `/snd` are served from `resources/static/`. In `devMode`, `devDir` comes
first and nothing is cached.

A versioned address is cached for a year, another for an hour. In a Velocity page, once
`installVelocity { versionCache = WebResourceVersionCache(null) }` says who knows the versions:

```velocity
<script src="#versioned("/js/app.js")"></script>
```

## JSON

```kotlin
fun Route.api() {
    post("/api/greet") {
        val name = receiveJsonObject().getString("name")
        if (name == null) respondError("No name", code = "noName")
        else respondJson { set("greeting", "Hello $name") }
    }
}
```
