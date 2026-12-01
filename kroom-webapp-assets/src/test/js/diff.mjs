// What diff.js makes of two texts. Not part of `gradle test`: `./smoke.sh` here (node runs in docker).

import { JSDOM } from 'jsdom';
import { readFileSync } from 'node:fs';

const STATIC = '../../main/resources/static';

let failures = 0;
const check = (what, got, want) => {
    const ok = JSON.stringify(got) === JSON.stringify(want);
    if (!ok) failures++;
    console.log(`${ok ? 'ok  ' : 'FAIL'} ${what}${ok ? '' : `\n     got  ${JSON.stringify(got)}\n     want ${JSON.stringify(want)}`}`);
};

const { window } = new JSDOM('<!doctype html><body></body>', { runScripts: 'outside-only', url: 'http://localhost/' });
for (const file of ['lib/diff-match-patch/diff_match_patch.js', 'js/diff.js']) window.eval(readFileSync(`${STATIC}/${file}`, 'utf8'));
const html = (left, right) => [...window.kroomDiff(left, right).children].map(p => p.outerHTML.replace(/^<p>|<\/p>$/g, ''));
const left = fragment => [...fragment.children].map(p => { p.querySelectorAll('ins').forEach(e => e.remove()); return p.textContent; }).filter(t => t !== '');
const right = fragment => [...fragment.children].map(p => { p.querySelectorAll('del').forEach(e => e.remove()); return p.textContent; }).filter(t => t !== '');

check('the same text', html(['One.', 'Two.'], ['One.', 'Two.']), ['One.', 'Two.']);
check('a word changed, whole', html(['The quick brown fox.', 'Two.'], ['The quick brawn fox.', 'Two.']),
    ['The quick <del>brown</del><ins>brawn</ins> fox.', 'Two.']);
check('an accented word is one word', html(['un été chaud'], ['un étang chaud']), ['un <del>été</del><ins>étang</ins> chaud']);
check('a paragraph come', html(['One.', 'Three.'], ['One.', 'Two.', 'Three.']), ['One.', '<ins>Two.</ins>', 'Three.']);
check('a paragraph gone', html(['One.', 'Two.', 'Three.'], ['One.', 'Three.']), ['One.', '<del>Two.</del>', 'Three.']);
check('from nothing, to nothing', [html([], ['One.']), html(['One.'], []), html([], [])], [['<ins>One.</ins>'], ['<del>One.</del>'], []]);
check('two paragraphs with nothing in common are not one rewritten', html(['Same.', 'Apples and pears.'], ['Same.', 'Votes close tonight.']),
    ['Same.', '<del>Apples and pears.</del>', '<ins>Votes close tonight.</ins>']);
check('a paragraph come before one rewritten', html(['Every member of the circle votes.', 'End.'], ['A preamble.', 'Every member of the council votes.', 'End.']),
    ['<ins>A preamble.</ins>', 'Every member of the <del>circle</del><ins>council</ins> votes.', 'End.']);
check('one paragraph each: always one, rewritten', html(['## Titre\n\nle mien'], ['## Titre\n\nle leur']), ['## Titre\n\nle <del>mien</del><ins>leur</ins>']);
check('blank lines count', html(['a\n\nb'], ['a\nb']), ['a<del>\n\n</del><ins>\n</ins>b']);
check('an empty text against one', html([''], ['One.']), ['<ins>One.</ins>']);
check('data, never markup', html(['a'], ['<b>a</b>'])[0].includes('<b>'), false);
check('a word named as an object\'s own', html(['constructor here'], ['__proto__ here']), ['<del>constructor</del><ins>__proto__</ins> here']);

// whatever the texts, both can be read back: nothing lost, nothing invented
{
    let seed = 7;
    const random = n => (seed = (seed * 1103515245 + 12345) % 2147483648) % n;
    const words = 'a b c d 👍🏽 été un deux, trois. ( ) --'.split(' ');
    const some = n => Array.from({ length: 1 + random(n) }, () => words[random(words.length)]).join(random(4) ? ' ' : '\n');
    let lost = 0;
    for (let i = 0; i < 500; i++) {
        const a = Array.from({ length: 1 + random(6) }, () => some(9)), b = a.flatMap(p => random(3) ? [p] : random(2) ? [] : [some(9), p + ' ' + some(3)]);
        if (JSON.stringify(left(window.kroomDiff(a, b))) !== JSON.stringify(a) || JSON.stringify(right(window.kroomDiff(a, b))) !== JSON.stringify(b)) lost++;
    }
    check('500 texts read back whole, both sides', lost, 0);
}

console.log(failures ? `\n${failures} FAILED` : '\nall green');
process.exit(failures ? 1 : 0);
