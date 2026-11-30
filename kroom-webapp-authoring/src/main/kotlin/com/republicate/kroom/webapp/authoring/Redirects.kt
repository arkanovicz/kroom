package com.republicate.kroom.webapp.authoring

import com.republicate.kroom.webapp.core.respondJson
import com.republicate.kroom.webapp.session.localPath
import com.republicate.kson.Json
import io.ktor.http.*
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import java.security.MessageDigest
import java.time.Instant
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong
import kotlin.time.Duration.Companion.days

/**
 * One redirect rule, `from to [status]`:
 *
 * ```
 * /old                              /new
 * /tournoi.php?id={id}              /tournament/{id}            captures, in the path or the query
 * /affichePersonne.php?id={id}      @player                     an application's resolver, given the captures
 * ```
 *
 * and a trailing `*` on both sides carries the rest of the path over.
 */
class RedirectRule(val from: String, val to: String, val status: Int) {
    private val path = from.substringBefore('?')
    private val prefix = path.endsWith("*")
    private val names = CAPTURE.findAll(path).map { it.groupValues[1] }.toList()
    private val pathRegex = Regex(
        path.removeSuffix("*").split(CAPTURE_SPLIT).joinToString("") { part ->
            CAPTURE.matchEntire(part)?.let { "([^/]+)" } ?: Regex.escape(part)
        } + if (prefix) "(.*)" else ""
    )
    // name=literal must be there as is; name={capture} binds whatever value it has
    private val query: List<Pair<String, String>> = from.substringAfter('?', "").split('&').filter { it.isNotEmpty() }
        .map { it.substringBefore('=') to it.substringAfter('=', "") }

    /** What this rule captured from [path] and [parameters], or null when it does not take them. */
    fun match(path: String, parameters: Parameters): Map<String, String>? {
        val found = pathRegex.matchEntire(path) ?: return null
        val values = LinkedHashMap<String, String>()
        names.forEachIndexed { i, name -> values[name] = found.groupValues[i + 1] }
        if (prefix) values["*"] = found.groupValues.last()
        for ((key, expected) in query) {
            val actual = parameters[key] ?: return null
            val capture = CAPTURE.matchEntire(expected)?.groupValues?.get(1)
            if (capture != null) values[capture] = actual else if (actual != expected) return null
        }
        return values
    }

    /** The target, captures filled in, each one encoded: a value never adds a segment, and nothing the request says names a host. */
    fun target(values: Map<String, String>, resolvers: Map<String, (Map<String, String>) -> String?>): String? {
        if (to.startsWith("@")) return resolvers[to.drop(1)]?.invoke(values)
        val head = CAPTURE.replace(to.removeSuffix("*")) { values[it.groupValues[1]]?.encodeURLPathPart() ?: "" }
        val rest = if (to.endsWith("*")) values["*"].orEmpty() else ""
        return when {
            // the rule's own path, its start filled by the request or not: on this site
            !to.startsWith("//") && to.first() in "/*{" -> localPath(head + rest)
            // right after a host, the rest begins a path
            rest.isNotEmpty() && BARE_HOST.matches(head) -> head + localPath(rest)
            else -> head + rest
        }
    }

    companion object {
        private val CAPTURE = Regex("\\{([A-Za-z][A-Za-z0-9]*)}")
        private val BARE_HOST = Regex("([a-zA-Z][a-zA-Z0-9+.-]*:)?//[^/]*")
        private val CAPTURE_SPLIT = Regex("(?=\\{[A-Za-z][A-Za-z0-9]*})|(?<=})")

        /** Rules as understood, and the lines that were not — the admin must see both. */
        fun parse(text: String): Pair<List<RedirectRule>, List<String>> {
            val rules = ArrayList<RedirectRule>()
            val errors = ArrayList<String>()
            text.lines().map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("#") }.forEach { line ->
                val parts = line.split(Regex("\\s+"))
                val status = parts.getOrNull(2)?.toIntOrNull() ?: 301
                if (parts.size !in 2..3 || !parts[0].startsWith("/") || status !in setOf(301, 302, 307, 308)) errors += line
                else rules += RedirectRule(parts[0], parts[1], status)
            }
            return rules to errors
        }
    }
}

private const val MAX_MISSES = 1000

/**
 * The site's `redirects` setting: old URLs answered before routing, so a moved page keeps its links and its
 * search ranking; and what nothing answered, counted by URL — the next rule to write, in plain sight, under
 * the *site* admin entry. [resolvers] map what only the application knows to today's URLs (`@player`).
 */
internal fun Site.installRedirects(resolvers: Map<String, (Map<String, String>) -> String?>) {
    val misses = storage.records(SITE, "misses")
    val hits = ConcurrentHashMap<String, AtomicLong>()
    // parsed once per distinct text: the settings are read per request, and change a few times a year
    var cache: Pair<String, Pair<List<RedirectRule>, List<String>>> = "" to (emptyList<RedirectRule>() to emptyList())
    fun rules(): Pair<List<RedirectRule>, List<String>> {
        val text = settings()["redirects"].orEmpty()
        return cache.takeIf { it.first == text }?.second ?: RedirectRule.parse(text).also { cache = text to it }
    }

    intercept { call ->
        val path = call.request.path()
        for (rule in rules().first) {
            val values = rule.match(path, call.request.queryParameters) ?: continue
            val target = rule.target(values, resolvers) ?: continue
            hits.computeIfAbsent(rule.from) { AtomicLong() }.incrementAndGet()
            call.response.headers.append(HttpHeaders.Location, target)
            call.respond(HttpStatusCode.fromValue(rule.status))
            return@intercept
        }
    }

    notFound { call ->
        val uri = call.request.uri.take(500)
        val id = MessageDigest.getInstance("SHA-256").digest(uri.toByteArray()).take(12).joinToString("") { "%02x".format(it) }
        val seen = misses.get(id)
        if (seen == null && misses.list(MAX_MISSES).size >= MAX_MISSES) return@notFound
        misses.put(id, Json.MutableObject().apply {
            set("uri", uri)
            set("count", (seen?.getLong("count") ?: 0L) + 1)
            set("last", System.currentTimeMillis())
        })
    }
    every(1.days) {
        val cutoff = System.currentTimeMillis() - 30.days.inWholeMilliseconds
        misses.list(Int.MAX_VALUE).forEach { (id, miss) -> if ((miss.getLong("last") ?: 0) < cutoff) misses.delete(id) }
    }

    routes {
        get("$apiPrefix/rules") {
            admin(this@installRedirects) ?: return@get
            val (rules, errors) = rules()
            respondTable(listOf("from", "to", "status", "hits"),
                rules.map { listOf(it.from, it.to, it.status, hits[it.from]?.get() ?: 0L) } +
                    errors.map { listOf(it, "not understood", null, null) })
        }
        get("$apiPrefix/missing") {
            admin(this@installRedirects) ?: return@get
            respondTable(listOf("uri", "count", "last"),
                misses.list(Int.MAX_VALUE).values.sortedByDescending { it.getLong("count") ?: 0 }.take(200)
                    .map { listOf(it.getString("uri"), it.getLong("count"), Instant.ofEpochMilli(it.getLong("last") ?: 0).toString()) })
        }
    }
}

/** A `{columns, rows}` answer, the shape every admin table reads. */
suspend fun RoutingContext.respondTable(columns: List<String>, rows: List<List<Any?>>) = respondJson {
    set("columns", Json.MutableArray().apply { columns.forEach { push(it) } })
    set("rows", Json.MutableArray().apply { rows.forEach { row -> push(Json.MutableArray().apply { row.forEach { push(it) } }) } })
}
