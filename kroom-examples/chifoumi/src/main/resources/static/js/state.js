// The lobby's state, folded from its frames the way the room folds it (ChifoumiState.reduce): users, queue and
// matches are objects by id, and what the viewer deposited is read there, never kept beside.

const ROOM = 'chifoumi-lobby';
const STREAM = `/api/rooms/${ROOM}/stream`;
const FRAMES = ['state', 'join', 'leave', 'status', 'match', 'play', 'round', 'cancel', 'chat'];

function initialState(me) {
    return { history: [], queue: {}, matches: {}, stats: {}, users: {}, me };
}

const has = (match, user) => match.player1 === user || match.player2 === user;

function reduce(state, { event, data }) {
    switch (event) {
        case 'state':   // the snapshot leaves out what is empty; its `me` is the viewer's entry, ours its id
            return { ...initialState(state.me), ...data, me: state.me };
        case 'join':
            if (data.user) state.users[data.user.id] = data.user;
            break;
        case 'leave':
            if (!data.user) break;
            delete state.users[data.user.id];
            delete state.queue[data.user.id];
            break;
        case 'status':
            if (state.users[data.user]) state.users[data.user].status = data.status;
            break;
        case 'match':
            if (data.match) {
                record(state, data.match);
                delete state.queue[data.match.player1];
                delete state.queue[data.match.player2];
            } else if (data.player) state.queue[data.player.id] = data.player;
            break;
        case 'play': {
            const match = myMatch(state, data.player);
            if (match) deposit(match, data.player, data.move);
            break;
        }
        case 'round':
            record(state, data.match);
            count(state.stats, data.round);
            break;
        case 'cancel': {
            if (data.intent === 'match') delete state.queue[data.user];
            const match = data.intent === 'play' && myMatch(state, data.user);
            if (match) withdraw(match, data.user);
            break;
        }
        case 'chat':
            state.history = [...state.history, data].slice(-50);
            break;
    }
    return state;
}

function record(state, match) {
    if (match.finished) { delete state.matches[match.id]; state.stats.played++; }   // won or forfeited
    else state.matches[match.id] = match;
}

function count(stats, round) {
    [round.move1, round.move2].forEach(move => { if (move in stats) stats[move]++; });
}

const moveKey = (match, user) => user === match.player1 ? 'move1' : 'move2';

function deposit(match, user, move) {
    match.played = { ...match.played, [user]: { id: user } };
    match[moveKey(match, user)] = move;   // the viewer's own only: the others' frames carry none
}

function withdraw(match, user) {
    delete match.played?.[user];
    delete match[moveKey(match, user)];
}

const myMatch = (state, me) => Object.values(state.matches).find(m => !m.finished && has(m, me)) || null;
const searching = (state) => state.me in state.queue;
const played = (state) => state.me in (myMatch(state, state.me)?.played || {});

// Both pages: a trigger in a form sends the form's fields (chat), a cancel names what it withdraws.
function payload(el) {
    const { intent, intentOf, ...rest } = el.dataset;
    if (intent === 'cancel') return { intent: intentOf };
    return el.form ? { ...rest, ...Object.fromEntries(new FormData(el.form)) } : rest;
}

// A sentence held by the template, so that l10n translates it; `{name}` placeholders filled in.
function say(key, vars = {}) {
    const el = document.querySelector(`#messages [data-msg="${key}"]`);
    return (el ? el.textContent : key).replace(/\{(\w+)\}/g, (_, k) => vars[k] ?? '');
}
