// diff.js - two texts compared by words, as elements
// Part of kroom-webapp-assets (after lib/diff-match-patch)
//
// Usage:
//   element.replaceChildren(kroomDiff(left, right));   // two arrays of paragraphs

(function () {
    if (window.kroomDiff) return;

    const WORD = /[\p{L}\p{N}_]+/gu;
    const PIECE = /[\p{L}\p{N}_]+|\s+|[^\p{L}\p{N}_\s]/gu;
    /** From how alike two paragraphs are one, rewritten. */
    const ALIKE = .4;
    // one character per distinct item, none of them a surrogate, nor one the library reads as a letter or a blank
    const FIRST = 0x4e00, LAST = 0xd7ff;

    /** The library's diff over whole items, as [op, items]. Null when there are too many to name. */
    function diffOf(left, right, clean) {
        const codes = new Map(), items = [];
        const code = item => {
            if (!codes.has(item)) { codes.set(item, String.fromCharCode(FIRST + items.length)); items.push(item); }
            return codes.get(item);
        };
        const a = left.map(code).join(''), b = right.map(code).join('');
        if (items.length > LAST - FIRST + 1) return null;
        const dmp = new diff_match_patch();
        const diffs = dmp.diff_main(a, b, false);
        if (clean) dmp.diff_cleanupSemantic(diffs);
        // a diff is array-LIKE (diff_match_patch.Diff), not iterable: read it by index, never destructure
        return diffs.map(diff => [diff[0], Array.from(diff[1], c => items[c.charCodeAt(0) - FIRST])]);
    }

    const replaced = (left, right) => [[-1, left], [1, right]].filter(([, items]) => items.length);

    function paragraph(diffs) {
        const p = document.createElement('p');
        diffs.forEach(([op, pieces]) => {
            const text = pieces.join('');
            if (op === 0) return p.append(text);
            p.appendChild(document.createElement(op < 0 ? 'del' : 'ins')).textContent = text;
        });
        return p;
    }

    function rewritten(left, right) {
        const a = left.match(PIECE) || [], b = right.match(PIECE) || [];
        return paragraph(diffOf(a, b, true) || replaced(a, b));
    }

    /** How much two paragraphs have in common, 0 to 1: their words, in any order. */
    function likeness(left, right) {
        if (!left.length || !right.length) return 0;
        const count = new Map();
        left.forEach(word => count.set(word, (count.get(word) || 0) + 1));
        const common = right.filter(word => count.get(word) && count.set(word, count.get(word) - 1)).length;
        return 2 * common / (left.length + right.length);
    }

    /** What stands between two unchanged paragraphs: the pairs most alike, in order, and those that came or went. */
    function rewrites(left, right) {
        const words = text => text.match(WORD) || [];
        const a = left.map(words), b = right.map(words);
        const like = a.map(l => b.map(r => likeness(l, r)));
        // best[i][j]: the most the paragraphs from i and from j can have in common
        const best = Array.from({ length: a.length + 1 }, () => new Array(b.length + 1).fill(0));
        const paired = (i, j) => like[i][j] >= ALIKE ? like[i][j] + best[i + 1][j + 1] : -1;
        for (let i = a.length - 1; i >= 0; i--)
            for (let j = b.length - 1; j >= 0; j--)
                best[i][j] = Math.max(best[i + 1][j], best[i][j + 1], paired(i, j));
        const found = [];
        let i = 0, j = 0;
        while (i < a.length || j < b.length) {
            if (i < a.length && j < b.length && paired(i, j) === best[i][j]) found.push(rewritten(left[i++], right[j++]));
            else if (i < a.length && (j === b.length || best[i + 1][j] === best[i][j])) found.push(paragraph([[-1, [left[i++]]]]));
            else found.push(paragraph([[1, [right[j++]]]]));
        }
        return found;
    }

    /**
     * Two texts, each an array of paragraphs: a fragment of one `p` per paragraph, what went in `del`, what came in
     * `ins`. A paragraph rewritten is compared by words. One paragraph each are always one, rewritten.
     */
    window.kroomDiff = function (left, right) {
        const fragment = document.createDocumentFragment();
        if (left.length === 1 && right.length === 1) {
            fragment.append(rewritten(left[0], right[0]));
            return fragment;
        }
        let gone = [], come = [];
        const flush = () => { fragment.append(...rewrites(gone, come)); gone = []; come = []; };
        (diffOf(left, right, false) || replaced(left, right)).forEach(([op, paragraphs]) => {
            if (op < 0) gone.push(...paragraphs);
            else if (op > 0) come.push(...paragraphs);
            else { flush(); paragraphs.forEach(text => fragment.append(paragraph([[0, [text]]]))); }
        });
        flush();
        return fragment;
    };
})();
