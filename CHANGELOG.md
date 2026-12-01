# Changelog

All notable changes to kroom will be documented in this file.

## [Unreleased]

### Added

#### kroom-client (new module)
- A page that follows a room: Velocity templates redrawn as events arrive
- `data-kroom-intent`, buttons and forms that post the room's intents
- `report()`, the tab's presence
- Reconnection, the page marked offline meanwhile
- A template that fails is outlined, the others go on
- `localized()`, templates in the page's language

#### kroom-markdown-editor (new module)
- Editor for a text written by several people

#### kroom-velocity-markdown (new module)
- `#markdown()`, markdown blocks in pages
- Blocks written in Velocity with `%` directives, sandboxed

#### kroom-webapp-authoring (new module)
- `installContentSite()`, a site edited in its own pages
- Block editor: toolbar, completion, preview, drafts, history
- Pages created, moved and published from the admin bar; their tree is the menu
- `Storage`: content, settings, records and media, in memory or in files
- `IdentityProvider` and `Roles`, who may do what
- `Plugin`, switched on and off from the admin bar
- `Theme` and `Skin`
- Mail, redirects and Open Graph settings
- Not found page
- English and French

#### kroom-webapp-authoring-git (new module)
- `GitResourceStore`, content in a git repository

#### kroom-webapp-authoring-starter (new module)
- Creates a new site

#### kroom-plugin-webmaster (new module)
- Robots, sitemap, broken links

#### kroom-plugin-forms (new module)
- Contact form

#### kroom-plugin-gallery (new module)
- Picture galleries

#### kroom-velocity-l10n (new module)
- Gradle plugin, templates translated at build

#### kroom-webapp-velocity
- `KroomAppScope`, for compiled templates

#### kroom-webapp-l10n
- `TemplateTranslator` and `translateTree()`, templates translated at build
- `title`, `alt` and `aria-label` attributes are translated
- `KroomL10nRequestScope`, for compiled templates

#### kroom-webapp-assets
- `editor.js`, `editor.css` and `text.css`, the editor of a text written by several people
- `diff.js`, two texts compared

### Changed

#### kroom-server (BREAKING)
- `on()` refuses an event already handled, a parent's included

#### kroom-view (BREAKING)
- Velocity 3
- Templates not compiled at build need `velocity-engine-scripting` at runtime

#### kroom-webapp-velocity (BREAKING)
- Velocity 3
- Templates not compiled at build need `velocity-engine-scripting` at runtime
- Values are escaped in HTML pages, a tool answers HTML as a `SafeText`

#### kroom-webapp-l10n (BREAKING)
- `$jsTranslations` is an object, no longer its JSON text

#### kroom-examples
- `chifoumi`: pages on kroom-client

#### Dependencies
- velocity 3.0.0-BETA-20261126-01

### Fixed

#### kroom-server
- `Table`: a player's first state did not say their seat
- `Table`: spectators were given a seat
- `Table`: `onSpectatorLeft` was gone
- `Rooms`: a stopped room was still there

#### kroom-webapp-velocity
- `templatePath` ignored in production

#### kroom-webapp-l10n
- Text between tags, references or scripts was sometimes not translated

## [0.26] - 2026-11-30

### Security

#### kroom-webapp-session
- `validateReturnTo` let `/\example.org` through

#### kroom-webapp-l10n
- With `SESSION`, `/fr//example.org` redirected to another site

### Added

#### kroom-common
- Rooms declared in common Kotlin: `State`, `Event`, `RoomEvents`, `Logic`
- Chat: `ChatState`, `ChatEvents`, `ChatLogic`
- Text written by several people: `TextState`, `TextEvents`, `TextLogic`
- Lobby, who is in which room: `LobbyState`, `LobbyEvents`, `LobbyLogic`
- `Store`, the same state rebuilt from the events received
- Presence of users, count of guests
- `PathTemplate`, paths with placeholders

#### kroom-server
- `LogicRoom`, a room run by its `Logic`
- `room()` and `rooms()` routes: stream, intents, event catalog, chat history
- Rooms built on demand, closed once idle
- `Room.role()`, who may act, watch or not enter
- `Room.persist()`, every event in order, off the room's loop
- `leaveGrace` and `lostGrace`, how long a dropped connection is not a departure
- `ChatHistory`, a chat's storage
- `Lobby`, a room of rooms
- User avatars

#### kroom-webapp-core
- `respondError()`: optional `code` and `args`
- `StaticConfig.devDirs`, several directories in dev mode
- `Mailer`, moved from kroom-webapp-auth (which keeps an alias)

#### kroom-webapp-velocity
- `placeholderPages()`: `pages/city/_name_.html` serves `/city/{name}`
- `pages()` serves a directory's `index.html`
- `resolvePage()` and `pageCatalog()`
- `privateSegments`, directories never served as pages (default `inc`)
- `properties`, extra Velocity properties

#### kroom-webapp-l10n
- `addCatalog()`, a library's own translations
- `call.language` can be set
- `PoWriter`, `PsvParser`, `PsvWriter`

#### kroom-webapp-session
- `localPath()`: a redirect target that stays on the site

#### kroom-webapp-oauth
- `Profile.claims`, everything the provider said

#### kroom-webapp-assets
- `intents.js`, buttons that post a room's intents
- `keys.js`, keyboard shortcuts
- `markdown.js` and `markdown.css`, a markdown toolbar
- `i18n.js`, `t()` for scripts
- `api.act()`, `api.tabId()`, `api.base`
- `sse.js`: `into(store, ...names)`

#### kroom-webapp-images (new module)
- Images resized by imgproxy, cached on disk

#### kroom-markdown-core (new module)
- Markdown to sanitized HTML

### Changed

#### kroom-server (BREAKING)
- `handleAction` and `ActionResult` are replaced by `Logic`, or by `on()` handlers in the room
- `onActorJoined`, `onActorLeft`, `onSpectatorJoined` and `onSpectatorLeft` are replaced by the `Join` and `Leave` events
- `Lobby` singleton renamed `Rooms`
- `Rooms.getOrCreate()` is `suspend`, and its `build` may answer null
- Only rooms built on demand close when empty
- No more replay: `needsHistory`, `historyBufferSize`, `historicizableEvents` and `lastEventId` are gone, a reconnection gets the state
- `sendStateTo()` is replaced by `stateToJson(actor)`
- `broadcastToActors()`, `broadcastToSpectators()` and `sendTo()` are replaced by `emit()`
- `Actor.id` is the user's id, no longer the connection's; `Actor.userId` is gone
- `actorCount` is gone, use `userCount`
- `ChatRoom`, `ChatState`: a line is a `Chat`, with an `author` instead of `from`; `ChatMessage` is gone
- `sendChat()` is `suspend` and takes an `Author`
- `Table`: hooks are no longer `suspend`, `handleStatusAction()` is replaced by the `seat_status` event

#### kroom-webapp-oauth (BREAKING)
- `onAuthenticated` takes the claims as third argument

#### kroom-webapp-l10n (BREAKING)
- `GET /api/i18n/js` is gone, use `$jsTranslations`
- With `URL_PREFIX`, `/fr/about` serves `pages/about.html`, no longer `pages/fr/about.html`
- With `URL_PREFIX`, an address without language follows `Accept-Language`
- `loadBundle()` adds to the language's translations instead of replacing them

#### kroom-webapp-velocity
- `pages()` leaves unknown paths to the application's fallbacks

#### kroom-webapp-assets
- `api.js` sends the page's language
- `KroomAssets.VERSION` is no longer `const`

#### kroom-examples
- `chifoumi` rewritten on rooms over events

#### Dependencies
- Kotlin 2.4.21, Gradle 9.4.1, AGP 9.2.1, Dokka 2.2.0
- ktor 3.6.1, essential-kson 2.18, kotlin-logging 8.0.4, slf4j 2.0.20
- bouncycastle 1.86, nimbus oauth2-oidc-sdk 11.38.2, web-push 5.1.2
- kroom-view: `compileSdk` 36, androidx core 1.18.0, appcompat 1.8.0, webkit 1.18.0, material 1.14.0

### Fixed

#### kroom-server
- A slow client blocked the room
- A client closing its stream left the room late
- An event could reach a client before its first state

#### kroom-webapp-core
- Static files cached by the browser in dev mode

#### kroom-webapp-velocity
- `#translate` not found with some class loaders

#### kroom-webapp-l10n
- `logMissing` and `i18nPath` ignored
- `logMissing` logged every phrase of a language without translations
- `skipPrefixes`: `/events/` did not skip `/events`
- `Translator.current` leaked to the thread's next request

#### kroom-webapp-assets
- domhelper: `click()` did not bubble
- sse.js: `on()` after `off()` received every event twice
- Scripts of a snapshot version cached by the browser across restarts

#### kroom-examples
- `chifoumi` did not run

## [0.25] - 2026-11-24

### Fixed

#### kroom-view
- `KroomActivity`: page drawn under the system bars and the keyboard on API 35+

## [0.24] - 2026-11-18

### Changed

#### kroom-view
- Velocity starts with the first template rendered

## [0.23] - 2026-11-18

### Added

#### kroom-view
- `KroomActivity.isImmersiveMode()` (Android)

#### kroom-webapp-assets
- domhelper: `.first()`, `.last()`, `.has(selector)`

### Fixed

#### kroom-webapp-core
- A 500 no longer shows the exception's message
- A 404 keeps its body
- A bad request is a 400, no longer a 500
- A call closed by its client is no longer logged as an error

#### kroom-webapp-l10n
- `PoParser`: literal backslash before `n`, `t` or `"`
- `PoParser`: header read as the translation of the empty string

## [0.22] - 2026-06-19

### Added

#### kroom-webapp-velocity
- `VelocityConfig.pageRenderer`, how `pages()` renders

#### kroom-webapp-assets
- `api.js`: `post`, `put` and `delete` accept a `FormData`

## [0.21] - 2026-06-19

### Added

#### kroom-webapp-velocity
- `servePage()`, the lookup behind `pages()`

## [0.20] - 2026-06-19

### Added

#### kroom-webapp-velocity
- Template scopes: `application`, `session`, `request` values available in every template
- `pages()`: `/legal/terms` serves `pages/legal/terms.html`

#### kroom-webapp-l10n
- `$lang`, `$languages`, `$jsTranslations` available in every template
- `pages()` are translated

## [0.19] - 2026-06-18

### Changed

- ktor 3.5.0

## [0.18] - 2026-06-13

### Added

#### kroom-webapp-l10n
- `localeStrategy`: language in the URL (`URL_PREFIX`, default) or in the session (`SESSION`, requires `installSessions`)

#### kroom-webapp-session
- `call.sessionLocale`, kept in a `locale` cookie

## [0.17] - 2026-06-12

### Added

#### kroom-webapp-auth
- Email verification
- Password reset
- Guest upgrade to an email account
- `Mailer`, with overridable `verifyEmail` and `resetEmail`
- `AuthCodeStore`, pending codes storage
- Rate limit per IP, resend cooldown and daily cap per address

### Changed

#### kroom-webapp-auth (BREAKING)
- `AuthStore` must implement `setPassword` and `setEmail`
- `Route.authRoutes` takes an `Argon2Hasher` (`installAuth` is unchanged)

#### Dependencies
- essential-kson 2.14 (binary incompatible since 2.13), kddl 0.24

## [0.16] - 2026-06-11

### Added

#### kroom-webapp-oauth
- Apple, GitHub and LinkedIn providers
- `OAuth2Provider`, for providers without OIDC
- `OidcProvider`: `scope`, `extraAuthParams`, `clientSecretSupplier`, `clientSecretPost`, `requireNonce`
- `POST /oauth/callback`, for `form_post` responses

### Changed

#### kroom-webapp-oauth
- `OAuthConfig.providers` is a list of `OAuthProvider`

#### kroom-webapp-session
- `auth_flow` cookie is `SameSite=None` over https

## [0.15] - 2026-06-10

### Added

#### kroom-webapp-session (new module)
- Encrypted session shared by the authentication modules, extracted from kroom-webapp-oauth

#### kroom-webapp-auth (new module)
- Email and password authentication, argon2id hashing
- `AuthStore`, the application's own users
- `linkOidc()`, links an OIDC login to an account by email

### Changed

#### kroom-webapp-oauth (BREAKING)
- Call `installSessions` before `installOAuth`
- `sessionSecret`, `externalUrl`, `cookieDomain` and `cookieSecure` move to `installSessions`
- `UserSession`, `validateReturnTo`, `call.userSession` and `call.isAuthenticated` move to `com.republicate.kroom.webapp.session`

## [0.14] - 2026-06-09

### Fixed

#### kroom-webapp-assets
- sse.js: pre-connect event handlers now bind on connect; one EventSource listener per event (was dropping `.onJson(...).connect()` handlers and double-binding later ones)

## [0.13] - 2026-06-09

### Changed

- IgnoreTrailingSlash installed by default

### Fixed

- webapp/$path should be static/$path
- l0n should ignore /oauth/, /events/

## [0.12] - 2026-06-05

### Added

#### kroom-webapp-oauth
- Working OIDC authorization-code flow (Google, generic OIDC, custom providers) — replaces the skeleton routes
- Encrypted + signed session cookies, keys derived from `sessionSecret` (previously plaintext, client-forgeable)
- `externalUrl`, `cookieDomain`, `cookieSecure` config for multi-subdomain deployments behind a reverse proxy
- `onAuthenticated` hook to enrich the session (e.g. `appId` for the app's own user id) or reject the login
- `returnTo` post-login redirect with open-redirect validation
- Cookies sent with `SameSite=Lax`

### Changed

#### kroom-webapp-oauth
- Dropped pac4j (no Ktor binding) in favor of direct `com.nimbusds:oauth2-oidc-sdk`

---

## [0.11] - 2026-02-24

### Fixed

#### kroom-view
- `ViewHandler.serve()` (Android): removed spurious `assets/` prefix that caused double-nesting (`assets/assets/...`). Now tries the path directly against Android assets, then falls back to `static/` for JAR resources.

---

## [0.10] - 2026-02-20

### Changed

#### kroom-server
- **Per-connection heartbeat** — replaced room-level keepalive with Ktor's per-session `heartbeat { period = 15.seconds }`, which writes directly to the socket and detects dead connections regardless of room activity
- Removed `keepAlive()`, `KEEPALIVE_DELAY`, `lastEventTime` from `Room`
- Simplified event loop to plain `eventQueue.receive()`

---

## [0.9] - 2026-02-07

### Added

#### kroom-webapp-l10n
- `#translate` Velocity directive — like `#parse`, but applies translation to included templates
  - Extends `Parse`, overrides `getTemplate()` to run through active `Translator`
  - Requires `Translator.current` ThreadLocal to be set

#### kroom-webapp-velocity
- Auto-registers `TranslateDirective` when l10n module is on the classpath

---

## [0.8] - 2026-02-06

### Added

#### kroom-server
- **User-centric architecture** for multi-tab support
  - `User` class: persistent identity with connections-per-room tracking
  - `Users` global registry: single `User` instance per userId across the application
  - `Actor` now references `User` instead of bare `userId`
  - `sendToSeat()` reaches all user connections, not just one
  - `onActorLeft(actor, userFullyLeft)` — `userFullyLeft=true` when user's last connection closes
- **Player status tracking** (online/idle/away/offline)
  - `PlayerStatus` enum with ONLINE, IDLE, AWAY, OFFLINE states
  - `Seat.status` and `Seat.statusChangedAt` fields
  - `updatePlayerStatus()` / `updatePlayerStatusByConnection()` methods
  - `handleStatusAction()` for client-initiated status changes
  - `player_status` SSE event broadcast
  - Automatic ONLINE/OFFLINE broadcast on reconnect/disconnect
- **Full history replay on fresh connect** — new connections without Last-Event-ID now receive the entire history buffer

#### kroom-webapp-assets
- `status.js` — client-side idle/away detection via Page Visibility API
  - `StatusTracker` class with configurable idle timeout
  - `PlayerStatus` constants (ONLINE, IDLE, AWAY, OFFLINE)
- `api.js`: configurable API base URL via `window.kroomApiBase` (for native apps with bundled assets)

#### kroom-view
- `KroomWebView` (iOS): injects `window.kroomApiBase` via `WKUserScript` for native apps

### Changed

#### kroom-server (BREAKING)
- `Actor` constructor takes `User` instead of `userId` string
- `Table.Seat` references `User` instead of `connectionId`
- `Seat.isConnected` now takes `roomId` parameter
- `onActorLeft(actor, userFullyLeft)` replaces `onActorLeft(actor)`
- Deprecated shims provided for old API signatures

### Fixed

#### kroom-server
- `handleStatusAction`: use `userId` to find seat, not ephemeral `connectionId`

---

## [0.7] - 2026-02-04

### Added

#### kroom-server
- **Last-Event-ID replay support** for SSE reconnection
  - `Room.needsHistory()` - override to enable event buffering (default: false)
  - `Room.historyBufferSize` - configurable buffer size (default: 50)
  - `Room.historicizableEvents` - mutable set of event names to buffer (configurable at runtime)
  - `Room.join(actor, lastEventId)` - accepts optional Last-Event-ID header
  - Server restart detection: stale client IDs are ignored
  - Selective replay: only events in `historicizableEvents` are buffered (e.g., "chat" but not "rolled")
- `ChatRoom` now enables history replay for chat messages

#### kroom-webapp-assets
- `Element.isVisible()` / `NodeList.isVisible()` - checks if element is visible (not hidden, not display:none)

---

## [0.6] - 2026-01-26

### Added

#### kroom-webapp-velocity
- `devDir` configuration for template hot reload in dev mode
- Dev mode uses both file and classpath loaders for macro library support

### Fixed

#### kroom-webapp-l10n
- Fall back to English for empty translations

---

## [0.5] - 2026-01-25

### Added

#### kroom-webapp-core
- **Configurable static routes** via `installCore { static { ... } }`
  - `prefixes`: list of path prefixes to serve (default: `css`, `js`, `img`, `fonts`, `lib`, `snd`)
  - `devMode`: when true, serves from filesystem first with classpath fallback
  - `devDir`: filesystem directory for dev mode hot-reload
- Added `fonts` to default static prefixes (was missing, causing 404 for font files)

### Changed
- `staticRoutes()` now accepts `StaticConfig` parameter (backward compatible, defaults work)
- Dev/prod static serving unified: single configuration point instead of duplicate route definitions
- Removed unused kotlinx-serialization dependency

### Fixed

#### kroom-webapp-l10n
- Fixed missing translation auto-insert bug

---

## [0.4] - 2026-01-24

### Changed
- Ktor upgraded to 3.4.0

---

## [0.3] - 2026-01-24

### Added

#### kroom-webapp-push (new module)
- Web Push notifications support via `nl.martijndwars:web-push`

#### kroom-webapp-assets
- `domhelper.js`: `toggleClass(className, force)` now supports force parameter
- `api.js`: Error objects now include `status` and `data` properties
- `sse.js` - SSE client with platform abstraction
  - Browser uses native `EventSource`
  - Native WebView can inject `window.kroomSSE` to delegate to app
  - Auto-reconnect with configurable delay
  - `onJson(eventName, handler)` for automatic JSON parsing
- `store.js` enhancements:
  - `createSelector(...inputSelectors, resultFn)` - memoized selectors
  - `subscribeToSlice(store, selector, callback)` - selective subscriptions
  - `createAction(type, payloadCreator)` - action creator factory

#### kroom-webapp-core
- `kroomServer()` helper with HTTP/2 cleartext (h2c) support
  - `KroomServerConfig` with `h2c = true` by default
  - Solves browser's 6-connection limit for SSE via multiplexing

#### kroom-view
- iOS WKWebView support
  - `ViewHandler` for serving bundle resources
  - `KroomURLSchemeHandler` for intercepting kroom:// scheme
  - `createKroomWebView(config)` factory function
- Android `KroomActivity` enhancements
  - `onNetworkError()` / `onHttpError()` callbacks for custom error pages
  - Configurable static prefixes instead of passthrough logic

#### kroom-server
- `Actor` identity model: `connectionId` (ephemeral) + `userId` (persistent) + `name`
  - `connectionId` = unique per SSE connection (changes on reconnect)
  - `userId` = persistent identity for seat matching (e.g. `dudeId#token`)
  - `isAuthenticated` property (true when `userId` is set)
- `Table.Seat` tracks `userId`, `playerName`, `connectionId` separately
  - Reconnection matches by `userId` instead of name
  - `assignSeat(connectionId, userId, playerName, requestedSeat?)` new signature
- `Table.stateToJsonForSeat()` now includes `spectators` list by default

### Changed
- Kotlin upgraded to 2.3.0
- Ktor upgraded to 3.3.0 (h2c support)
- essential-kson upgraded to 2.12
- kddl upgraded to 0.18
- Removed `slf4j-simple` from library modules (applications should provide their own SLF4J implementation)
- **kroom-webapp-assets**: JS assets moved from `webapp/js/` to `static/js/` (now served by `staticRoutes()`)
- `Actor.id` deprecated, use `connectionId` instead

### Fixed

#### kroom-server
- `Table.sendStateTo()` now looks up seat by `userId` first, fixing `mySeat` for multi-tab and reconnect scenarios
- `Room.join()` now calls `onActorJoined()` before `sendStateTo()`, ensuring seats are assigned before initial state is sent

#### kroom-webapp-l10n
- Preserve query string during language redirect

---

## [0.2] - 2025-12-08

### Added

#### kroom-server
- `Table<S>` class for seat-based games
  - Seat assignment with reconnect by name
  - `mySeat` included in state payload
  - `assignSeat(actorId, playerName, requestedSeat?)` for explicit seat selection
- `Room.sendStateTo()` now open for override

#### kroom-webapp-assets (new module)
- `domhelper.js` - lightweight jQuery-like DOM manipulation
- `api.js` - fetch wrapper for REST APIs with error handling
- `store.js` - minimal Redux-like state management
  - `createStore(reducer, initialState, enhancer?)`
  - `applyMiddleware(...middlewares)`
  - `combineReducers(reducers)`
  - Built-in `logMiddleware` and `thunkMiddleware`
- `kroomAssets()` Ktor route for serving assets
- `KroomAssets.coreScripts()` helper for script tags with versioning

### Changed
- Documentation expanded with module overview and API references

---

## [0.1] - 2024-12-05

Initial release.

### Added

#### kroom-server
- `Room<S>` base class for SSE-based real-time rooms
- `Lobby` singleton for room lifecycle (register/get/remove)
- `Actor` representing connected clients
- `Spectator` for non-participating viewers
- `ActionResult` sealed class (Success/Error) for action responses
- Keep-alive mechanism (configurable interval)

#### kroom-webapp-core
- Ktor webapp foundation
- `staticRoutes()` for serving static assets from classpath
- `respondJson {}` DSL for JSON responses

#### kroom-webapp-velocity
- Velocity template engine integration for Ktor

#### kroom-webapp-l10n
- Gettext-based i18n
- `L10nPlugin` for Ktor

#### kroom-webapp-oauth
- OAuth2 authentication plugin

#### kroom-common
- Multiplatform core types

#### kroom-view
- Client-side SSE handling (JS/Wasm targets)

#### kroom-examples
- `chifoumi` - Rock-paper-scissors game demonstrating lobby/matchmaking
