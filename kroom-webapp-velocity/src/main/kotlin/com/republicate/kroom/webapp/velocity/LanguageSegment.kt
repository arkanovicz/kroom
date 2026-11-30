package com.republicate.kroom.webapp.velocity

import io.ktor.http.Parameters
import io.ktor.server.application.ApplicationCall
import io.ktor.server.request.path
import io.ktor.server.routing.Route
import io.ktor.server.routing.RouteSelector
import io.ktor.server.routing.RouteSelectorEvaluation
import io.ktor.server.routing.RoutingResolveContext
import io.ktor.server.routing.application

/**
 * Where the pages are mounted: under an address's language when it opens with one ([VelocityPlugin.pageLanguages]), as
 * `route("/{lang}")` would, at the root otherwise. Asked per request: what installs l10n, and when, is the application's.
 */
internal fun Route.language(): Route = createChild(LanguageSegment(application.velocity))

private class LanguageSegment(private val velocity: VelocityPlugin) : RouteSelector() {
    override suspend fun evaluate(context: RoutingResolveContext, segmentIndex: Int) =
        // an address's first segment alone: under an application's own `/{lang}`, the language is taken already.
        // `/{lang}`'s own quality, so an application's routes win, or not, as they would beside it
        if (segmentIndex == 0 && context.segments.firstOrNull() in velocity.pageLanguages)
            RouteSelectorEvaluation.Success(RouteSelectorEvaluation.qualityPathParameter, Parameters.Empty, 1)
        else RouteSelectorEvaluation.Transparent

    override fun toString() = "(language?)"
}

/** [path] without the language it opens with, if it does: what the pages' own names know. */
internal fun VelocityPlugin.withoutLanguage(path: String): String {
    val whole = path.trim('/')
    return if (whole.substringBefore('/') in pageLanguages) whole.substringAfter('/', "") else whole
}

internal val ApplicationCall.pagePath: String get() = velocity.withoutLanguage(request.path())
