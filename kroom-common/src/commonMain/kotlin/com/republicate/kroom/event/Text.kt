package com.republicate.kroom.event

import com.republicate.kson.Json

/**
 * A part of a text: what one writer holds at a time. Free, it is a paragraph, a list, a fenced block; held, it is
 * whatever its holder writes, blank lines and all, until the release cuts it again. Held by a client (a tab, not a
 * user: the text being typed is in one page).
 */
class Part(json: Json.MutableObject = Json.MutableObject()) : JsonView(json) {
    constructor(id: String, text: String) : this(Json.MutableObject("id" to id, "text" to text))

    val id by string().required
    var text by string().required
    var holder by string()
    var client by string()
    /** Where its holder is in it, for the others to see; gone with the hold. */
    var caret by int()
    /** Its holder is there still, and writes no more: anyone may take it, until its next [Write]. */
    var idle by bool()

    val free: Boolean get() = holder == null
    fun heldBy(actor: Actor): Boolean = holder == actor.id && client == actor.client

    /** The text up to the caret, and from it: a page shows the holder's mark between the two. */
    val head: String get() = text.take(at)
    val tail: String get() = text.drop(at)
    private val at: Int get() = (caret ?: text.length).coerceIn(0, text.length)

    companion object {
        /** A text cut into parts: at its blank lines, a fenced block kept whole. */
        fun cut(text: String): List<String> {
            val parts = ArrayList<String>()
            val lines = ArrayList<String>()
            var fence: String? = null
            fun close() { if (lines.isNotEmpty()) { parts += lines.joinToString("\n"); lines.clear() } }
            for (line in text.lines()) {
                val mark = FENCE.find(line)?.groupValues?.get(1)
                val open = fence
                when {
                    open != null -> {
                        lines += line
                        if (mark != null && mark[0] == open[0] && mark.length >= open.length && line.trim() == mark) fence = null
                    }
                    line.isBlank() -> close()
                    else -> { lines += line; if (mark != null) fence = mark }
                }
            }
            close()
            return parts
        }

        private val FENCE = Regex("""^ {0,3}(`{3,}|~{3,})""")
    }
}

/**
 * A text several people write, its parts in order, one writer per part. A page computes nothing: an intent names
 * parts a frame told it of and says what was done — taken, written, given back — and the fold alone decides what
 * the text is made of: the parts taken become one, the part given back is cut into its paragraphs. So a view that
 * is late is refused at the check, never applied askew, and a frame is a state, never a difference: nothing to
 * replay, a snapshot is the text. A text is never without a part: it is born with an empty one. A room with more
 * extends it.
 *
 * [cut] is where a part given back is cut, [Part.cut] by default; the server's State and the browser's must cut
 * alike: a subclass passing its own says it once for both.
 */
open class TextState(json: Json.MutableObject = Json.MutableObject(), val cut: (String) -> List<String> = Part::cut) : State(json) {
    val parts by seq(::Part)
    /** How many parts were ever born: the next one is `last + 1`. */
    var last by long().required
    init { if (json["last"] == null) { last = 1; parts.splice(0, 0, listOf(Part("1", ""))) } }

    /** A text as a store kept it ([text]), cut again into its parts, all free: what a room is rebuilt from. */
    constructor(text: String, cut: (String) -> List<String> = Part::cut) : this(cut(text).ifEmpty { listOf("") }.let { parts ->
        Json.MutableObject("parts" to Json.MutableArray(parts.mapIndexed { i, part -> Part((i + 1).toString(), part).json }), "last" to parts.size.toLong())
    }, cut)

    /** The text its parts make; a blank part says nothing. */
    val text: String get() = join(parts.map { it.text })

    override fun reduce(event: Event) {
        super.reduce(event)
        when (event) {
            is Take -> take(event)
            is Write -> parts[event.id]?.let {
                if (it.text != event.text) it.text = event.text
                if (it.caret != event.caret) it.caret = event.caret
                if (it.idle != null) it.idle = null
            }
            is Rest -> parts[event.id]?.idle = true
            is Release -> release(event.id)
            else -> {}
        }
    }

    /**
     * A client goes there: a part born after [Take.after], or the parts [Take.ids], next to each other, become one —
     * the first, saying what they all said. It is held; what the client held before is given back, as a release does.
     */
    private fun take(take: Take) {
        val left = take.user?.let { user -> parts.firstOrNull { it.holder == user && it.client == take.client } }?.id
        val after = take.after
        val held = if (after != null) {
            val at = parts.indexOf(after).takeIf { it >= 0 } ?: return
            last += 1
            Part(last.toString(), "").also { parts.splice(at + 1, 0, listOf(it)) }
        } else {
            val ids = strings(take.ids).orEmpty()
            val at = ids.firstOrNull()?.let { parts.indexOf(it) }?.takeIf { it >= 0 } ?: return
            val first = parts[at]
            if (ids.size > 1) {
                val all = join(ids.mapNotNull { parts[it]?.text })
                if (first.text != all) first.text = all
                parts.splice(at + 1, ids.size - 1)
            }
            first
        }
        held.holder = take.user
        held.client = take.client
        // an idle holder's
        held.caret = null
        held.idle = null
        // after the part taken is there: what was left is cut between itself and a part born after it, and goes if blank
        left?.let { release(it) }
    }

    /** The part is free again, and cut: its first paragraph keeps the id, the others are born after it; left blank, it goes — the last one stays. */
    private fun release(id: String) {
        val at = parts.indexOf(id).takeIf { it >= 0 } ?: return
        val part = parts[at]
        val pieces = cut(part.text)
        if (pieces.isEmpty() && parts.size > 1) { parts.splice(at, 1); return }
        part.holder = null
        part.client = null
        part.caret = null
        part.idle = null
        val text = pieces.firstOrNull() ?: ""
        if (part.text != text) part.text = text
        if (pieces.size > 1) {
            parts.splice(at + 1, 0, pieces.drop(1).mapIndexed { i, more -> Part((last + 1 + i).toString(), more) })
            last += pieces.size - 1
        }
    }

    private fun join(texts: List<String>) = texts.filter { it.isNotBlank() }.joinToString("\n\n")
}

/**
 * A client goes there, to write: the parts [ids] as one (free or idle, next to each other, in the text's order), or a part
 * born after [after] (a paragraph begun). What it held before is given back by the same frame: going from one
 * paragraph to the next is one step. The page waits for the frame: it is the take, folded, that gives it something
 * to write in. Who may write is a room's to say: its own take, a subclass, adds a check on its State (the editors,
 * a text closed), run after this one, in the browser before the post and on the loop.
 */
open class Take(json: Json.MutableObject = Json.MutableObject()) : Event("take", json = json) {
    val ids by array()
    val after by string()
    var user by string().out
    var client by string().out
    init {
        check { state: TextState, actor ->
            val next = after
            val named = strings(ids)
            if ((ids == null) == (next == null) || (ids != null && named.isNullOrEmpty())) return@check Reason("invalid", Json.Object("field" to "ids"))
            if (next != null) return@check if (next in state.parts) null else Reason("gone", Json.Object("id" to next))
            val at = named!!.map { id ->
                val part = state.parts[id] ?: return@check Reason("gone", Json.Object("id" to id))
                val takeable = part.free || part.idle == true && !part.heldBy(actor)
                if (!takeable) return@check Reason("held", state.users[part.holder!!]?.name?.let { Json.Object("id" to id, "by" to it) } ?: Json.Object("id" to id))
                state.parts.indexOf(id)
            }
            if (at.indices.any { it > 0 && at[it] != at[it - 1] + 1 }) Reason("scattered") else null
        }
    }
}

/** What the part its client holds says now, whole, and where its holder is in it. */
class Write(json: Json.MutableObject = Json.MutableObject()) : Event("write", json = json) {
    val id by string().required
    val text by string().required
    val caret by int()
    init { check { state: TextState, actor -> held(state, actor, id) } }
}

/** The part idle: its client's still, and anyone's to take until it writes again. What it says is said: a host saves it, as at a [Release]. */
class Rest(json: Json.MutableObject = Json.MutableObject()) : Event("rest", json = json) {
    val id by string().required
    init { check { state: TextState, actor -> held(state, actor, id) } }
}

/** The part given back. Born by the logic too, when a connection's leave is heard: what a tab held does not outlive it. */
class Release(json: Json.MutableObject = Json.MutableObject()) : Event("release", json = json) {
    constructor(id: String) : this(Json.MutableObject("id" to id))

    val id by string().required
    init { check { state: TextState, actor -> held(state, actor, id) } }
}

/** A text's alphabet: `take` (over [take], a room's own when it says who may write), `write`, `rest`, `release`, beside kroom's. A room with more extends it. */
open class TextEvents(take: (Json.MutableObject) -> Take = ::Take) : RoomEvents() {
    val take = intent(take)
    val write = intent(::Write)
    val rest = intent(::Rest)
    val release = intent(::Release)
}

/**
 * A take is signed; what a client still held is released when its leave is heard (every connection's: a tab closed
 * beside another gives back its own). The rest is the fold's. A room with more extends it: a text that closes
 * emits a [Release] for each part still held, as the leave does.
 */
open class TextLogic<S : TextState>(events: TextEvents = TextEvents()) : Logic<S>(events) {
    init {
        on(events.take) { _, actor, take -> take.user = actor.id; take.client = actor.client; done }
        on(events.write) { _, _, _ -> done }
        on(events.rest) { _, _, _ -> done }
        on(events.release) { _, _, _ -> done }
        on(events.leave) { state, actor, _ -> Emit(state.parts.filter { it.heldBy(actor) }.map { Release(it.id) }) }
    }
}

/** The strings of an array field, null when it is absent or holds anything else. */
private fun strings(array: Json.Array?): List<String>? = array?.map { it as? String ?: return null }

private fun held(state: TextState, actor: Actor, id: String): Reason? {
    val part = state.parts[id] ?: return Reason("gone", Json.Object("id" to id))
    return if (part.heldBy(actor)) null else Reason("not_held", Json.Object("id" to id))
}
