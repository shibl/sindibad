// Content parity report (issue #15): for every island, the web book's counts (the source of truth) against
// the JSON the app bundles. Run from Android/:  node tools/parity-report.mjs
//
// It prints one table and lists every gap. Gaps that are known and documented (docs/RELEASE-READINESS.md, README
// «Not yet») are listed in KNOWN below; any other difference (a quest, step, place or sticker lost or added since
// the last import) makes the script exit with code 1, so CI catches an importer that fell behind the web.
// It reads only data: the web's built `.js` books and the app's resources/islands/*.json. Nothing is written.
import { readFile } from 'node:fs/promises';

const W = '../../Web/';
const islands = new URL('../app/src/main/resources/islands/', import.meta.url);
const read = async name => JSON.parse(await readFile(new URL(name, islands), 'utf8'));
// core/stickers.js wires the web's sound to `document` when it loads; a stub is enough to read the data.
globalThis.document ??= { addEventListener() {}, hidden: true };
const { STICKERS } = await import(`${W}core/stickers.js`);

/** Gaps that are known and documented; each one is reported but does not fail the run. */
const KNOWN = new Set([
    // Stickers are imported for science, atlas (social), art and English only. The farm and music islands'
    // stickers and the Arabic, math and treasure stickers are not in the app yet (README «Not yet»).
    'farm:stickers', 'music:stickers', 'arabic:stickers', 'math:stickers', 'treasure:stickers',
]);

const rows = [];
const gaps = [];
function compare(region, what, web, app) {
    rows.push({ region, what, web, app });
    if (web !== app) gaps.push({ key: `${region}:${what}`, region, what, web, app });
}
const kinds = steps => new Set(steps.map(s => s.kind));
const artKind = k => k.replace(/^art-/, '');

// The five quest islands imported step by step (tools/import-quests.mjs).
for (const [region, source] of [['music', 'tunes'], ['science', 'lab'], ['social', 'atlas'], ['english', 'english'], ['art', 'studio']]) {
    const book = await import(`${W}worlds/grade6/${source}.js`);
    const app = await read(`${region}-quests.json`);
    compare(region, 'quests', book.QUESTS.length, app.quests.length);
    compare(region, 'steps', book.QUESTS.reduce((n, q) => n + q.steps.length, 0), app.quests.reduce((n, q) => n + q.steps.length, 0));
    const webKinds = kinds(book.QUESTS.flatMap(q => q.steps)), appKinds = new Set([...kinds(app.quests.flatMap(q => q.steps))].map(artKind));
    const missing = [...webKinds].filter(k => !appKinds.has(k));
    compare(region, 'step kinds', webKinds.size, appKinds.size);
    if (missing.length) gaps.push({ key: `${region}:kinds`, region, what: 'kinds missing', web: missing.join(' '), app: '' });
    compare(region, 'places', Object.keys(book.STATIONS ?? {}).length, app.stations.length);
    // Every web quest is in the app, under the same id and station.
    const appIds = new Map(app.quests.map(q => [q.id, q]));
    for (const q of book.QUESTS) {
        const a = appIds.get(q.id);
        if (!a) gaps.push({ key: `${region}:quest:${q.id}`, region, what: `quest ${q.id}`, web: 'present', app: 'missing' });
        else if (a.steps.length !== q.steps.length) gaps.push({ key: `${region}:quest:${q.id}`, region, what: `quest ${q.id} steps`, web: q.steps.length, app: a.steps.length });
    }
    compare(region, 'review questions', book.QUESTS.reduce((n, q) => n + book.reviewOf(q.id).length, 0),
        (await read(`${region}.json`)).reduce((n, t) => n + t.questions.length, 0));
}

// The farm: its quests are played in the native farm scene (barn.json), their reviews in farm.json.
{
    const book = await import(`${W}worlds/grade6/farm.js`);
    const barn = await read('barn.json');
    compare('farm', 'quests', book.QUESTS.length, barn.quests.length);
    const task = q => book.CROPS[q.crop] ?? book.TASKS[q.id];
    compare('farm', 'steps', book.QUESTS.reduce((n, q) => n + task(q).steps.length, 0), barn.quests.reduce((n, q) => n + q.steps.length, 0));
    compare('farm', 'helpers', Object.keys(book.HELPERS).length, Object.keys(barn.helpers).length);
    compare('farm', 'decorations', Object.keys(book.DECOR).length, Object.keys(barn.decorations).length);
    compare('farm', 'orders', book.ORDERS.length, barn.orders.length);
    compare('farm', 'products', Object.keys(book.PRODUCTS).length, Object.keys(barn.products).length);
    compare('farm', 'tools', Object.keys(book.TOOLS).length, Object.keys(barn.tools).length);
}

// The walkable 3D islands (tools/import-places.mjs): one landmark per web station, every quest reachable.
{
    const places = await read('places.json');
    for (const [region, source] of [['farm', 'farm'], ['music', 'tunes'], ['science', 'lab'], ['social', 'atlas'], ['art', 'studio'], ['english', 'english']]) {
        const isle = places.find(p => p.region === region);
        const book = await import(`${W}worlds/grade6/${source}.js`);
        const reachable = new Set(isle?.places.flatMap(p => p.topics) ?? []);
        const lost = book.QUESTS.filter(q => !reachable.has(`${region}-${q.id}`)).map(q => q.id);
        compare(region, '3D quests reachable', book.QUESTS.length, book.QUESTS.length - lost.length);
    }
}

// Stickers, for all nine regions of the web's album.
const quests = { science: 'science', social: 'social', art: 'art', english: 'english' };
for (const [region, list] of Object.entries(STICKERS)) {
    const file = quests[region];
    const app = file ? (await read(`${file}-quests.json`)).stickers ?? [] : [];
    compare(region, 'stickers', list.length, app.length);
}

const pad = (s, n) => String(s).padEnd(n);
console.log(`${pad('island', 10)}${pad('what', 22)}${pad('web', 8)}app`);
for (const r of rows) console.log(`${pad(r.region, 10)}${pad(r.what, 22)}${pad(r.web, 8)}${r.app}${r.web === r.app ? '' : '   ≠'}`);
const unknown = gaps.filter(g => !KNOWN.has(g.key));
console.log(`\n${gaps.length} gap(s); ${gaps.length - unknown.length} known and documented.`);
for (const g of gaps) console.log(`${KNOWN.has(g.key) ? 'known  ' : 'NEW    '}${g.region} ${g.what}: web ${g.web}, app ${g.app}`);
if (unknown.length) process.exitCode = 1;
