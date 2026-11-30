package poll

import com.republicate.kroom.event.*
import com.republicate.kson.Json

class Ballot(json: Json.MutableObject = Json.MutableObject()) : JsonView(json) {
    var id by string()                                // who voted
    var choice by string().visibleTo { it == id }     // what, for their eyes only
}

class PollState : State() {
    val ballots by keyed(::Ballot)
    override fun reduce(event: Event) {
        super.reduce(event)                           // presence
        if (event is Vote) ballots.add(Ballot().also { it.id = event.voter; it.choice = event.choice })
    }
}

class Vote(json: Json.MutableObject = Json.MutableObject()) : Event("vote", json = json) {
    var choice by string().required.visibleTo { it == voter }
    var voter by string().out                         // the logic's to fill, refused from a client
    init { check { poll: PollState, actor -> if (actor.id in poll.ballots) Reason("already_voted") else null } }
}

object PollEvents : RoomEvents() { val vote = intent(::Vote) }

object PollLogic : Logic<PollState>(PollEvents) {
    init { on(PollEvents.vote) { _, actor, vote -> vote.voter = actor.id; done } }
}
