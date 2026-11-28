// Export the 3D quest islands' layout (where each landmark stands, the
// walking path, the terrace heights, the camera and the colours) and which
// lessons each landmark holds, as offline data for the native island scene
// (app/.../ui/isle/). Run from Android/:  node tools/import-places.mjs
//
// The web game is the source of truth. Most of it is imported, not copied:
//  - the four islands built on core/isle/island.ts (lab, atlas, studio,
//    english) are imported with island.js replaced by a stub that keeps the
//    config makeIsland() receives (places, camera, look);
//  - every island's ground (path curve, terraces) comes from its models.js;
//  - stations and quests (and so the quest → station mapping) come from
//    worlds/grade6/*.js.
// The music island and the farm keep their places inside their build code,
// not in an exported config, so those few lines are parsed from the .ts
// sources with strict patterns that fail loudly when the code changes.
// Landmark heights (for the labels) are read from the shared GLB files.
//
// Nothing here runs in the app: the app only reads the JSON written below.

import { registerHooks } from 'node:module';
import { readFile, writeFile } from 'node:fs/promises';
import { existsSync, readFileSync } from 'node:fs';

const WEB = new URL('../../Web/', import.meta.url);
const MODELS = new URL('../../Shared/Art/models/', import.meta.url);
const OUT = new URL('../app/src/main/resources/islands/places.json', import.meta.url);

// island.js is replaced by a stub that records the config.
registerHooks({
  resolve(specifier, context, next) {
    if (specifier.endsWith('/isle/island.js') && !context.parentURL?.includes('/isle/')) return {
      shortCircuit: true,
      url: 'data:text/javascript,' + encodeURIComponent(
        'export function makeIsland(cfg) { globalThis.__isle = cfg; return new Proxy({}, { get: () => () => {} }); }\n' +
        'export const solid = () => false;'),
    };
    return next(specifier, context);
  },
});
// The island modules touch the page (sounds, voice) when they load; nothing
// of it is used here.
const any = new Proxy(function () {}, {
  get: (_, k) => (k === Symbol.toPrimitive ? () => '' : k === 'then' ? undefined : any),
  apply: () => any, construct: () => any, set: () => true,
});
for (const k of ['document', 'window', 'localStorage', 'speechSynthesis', 'AudioContext', 'matchMedia', 'addEventListener']) globalThis[k] ??= any;

const r6 = x => Math.round(x * 1e6) / 1e6;
const r3 = x => Math.round(x * 1e3) / 1e3;
const fail = msg => { throw new Error(msg); };

// ---------- GLB: the top of a model (for its label) ----------

function glbTop(id) {
  const buf = readFileSync(new URL(id + '.glb', MODELS));
  const len = buf.readUInt32LE(12);
  const gltf = JSON.parse(buf.toString('utf8', 20, 20 + len));
  const mul = (a, b) => { const o = new Array(16).fill(0); for (let i = 0; i < 4; i++) for (let j = 0; j < 4; j++) for (let k = 0; k < 4; k++) o[j * 4 + i] += a[k * 4 + i] * b[j * 4 + k]; return o; };
  const trs = n => {
    if (n.matrix) return n.matrix;
    const [x, y, z, w] = n.rotation ?? [0, 0, 0, 1], [sx, sy, sz] = n.scale ?? [1, 1, 1], [tx, ty, tz] = n.translation ?? [0, 0, 0];
    return [
      (1 - 2 * (y * y + z * z)) * sx, 2 * (x * y + z * w) * sx, 2 * (x * z - y * w) * sx, 0,
      2 * (x * y - z * w) * sy, (1 - 2 * (x * x + z * z)) * sy, 2 * (y * z + x * w) * sy, 0,
      2 * (x * z + y * w) * sz, 2 * (y * z - x * w) * sz, (1 - 2 * (x * x + y * y)) * sz, 0,
      tx, ty, tz, 1];
  };
  let top = -Infinity;
  const visit = (i, parent) => {
    const n = gltf.nodes[i], m = mul(parent, trs(n));
    if (n.mesh != null) for (const p of gltf.meshes[n.mesh].primitives) {
      const a = gltf.accessors[p.attributes.POSITION];
      for (const x of [a.min[0], a.max[0]]) for (const y of [a.min[1], a.max[1]]) for (const z of [a.min[2], a.max[2]]) top = Math.max(top, m[1] * x + m[5] * y + m[9] * z + m[13]);
    }
    for (const c of n.children ?? []) visit(c, m);
  };
  for (const i of gltf.scenes[gltf.scene ?? 0].nodes) visit(i, [1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1]);
  return Number.isFinite(top) ? r3(top) : fail(`No geometry in ${id}`);
}
const model = (dir, name) => existsSync(new URL(`${dir}/${name}.glb`, MODELS)) ? `${dir}/${name}` : fail(`No shared model ${dir}/${name}.glb`);
const factory = (fn, dir) => model(dir, (String(fn).match(/M\.(\w+)\(/) ?? fail(`Cannot read the model of ${fn}`))[1]);

// ---------- Ground: terraces and the path, from an island's models.js ----------

/** The terraces as [top, below] (levelAt's own table), found by bisection on levelAt. */
function levelsOf(levelAt, from, to) {
  const levels = [[r6(levelAt(from)), null]];
  for (let z = from; z > to; z -= 0.05) {
    if (levelAt(z - 0.05) === levelAt(z)) continue;
    let hi = z, lo = z - 0.05;       // levelAt(hi) is the old level, levelAt(lo) the new one
    for (let i = 0; i < 60; i++) { const mid = (hi + lo) / 2; if (levelAt(mid) === levelAt(z)) hi = mid; else lo = mid; }
    levels.push([r6(levelAt(z - 0.05)), r6(hi)]);
  }
  return levels;
}
async function bookGround(dir) {
  const M = await import(new URL(`core/${dir}/models.js`, WEB));
  const curve = M.pathCurve();
  const path = curve.getSpacedPoints(160).map(p => [r3(p.x), r3(M.pathY(p.z)), r3(p.z)]);
  const { cx, cz, hx, hz } = M.ISLE;
  return {
    isle: { cx, cz, hx, hz },
    levels: levelsOf(M.levelAt, cz + hz + 5, cz - hz - 5),
    paths: [path],
    pathWidth: 2.8,
    pathColors: [M.PAL.path, M.PAL.pathEdge],
  };
}

// ---------- Stations and quests: which lessons each landmark holds ----------

async function world(file, region, places) {
  const book = await import(new URL(`worlds/grade6/${file}.js`, WEB));
  const ids = Object.keys(places);
  for (const id of Object.keys(book.STATIONS)) if (!ids.includes(id)) fail(`${file}: station ${id} has no place`);
  for (const q of book.QUESTS) if (!ids.includes(q.station)) fail(`${file}: quest ${q.id} is at unknown station ${q.station}`);
  return ids.map(id => ({
    id, name: book.STATIONS[id]?.name ?? fail(`${file}: place ${id} is not a station`),
    icon: book.STATIONS[id].icon, unit: book.STATIONS[id].unit ?? 0,
    topics: book.QUESTS.filter(q => q.station === id).map(q => `${region}-${q.id}`),
  }));
}

const look = L => ({ sky: L.fogColor, fog: L.fog, sea: L.sea, sun: L.sun[0] });

// ---------- The four islands on core/isle/island.ts ----------

async function bookIsland(dir, file, region) {
  await import(new URL(`core/${dir}/${dir}.js`, WEB));
  const cfg = globalThis.__isle;
  if (!cfg || cfg.key !== dir) fail(`core/${dir}/${dir}.js did not make its island`);
  delete globalThis.__isle;
  const ground = await bookGround(dir);
  const M = await import(new URL(`core/${dir}/models.js`, WEB));
  const stations = await world(file, region, cfg.places);
  return {
    region, key: dir, title: cfg.title,
    terrain: model(dir, 'terrain'), helper: factory(cfg.helper, dir),
    ...ground,
    camera: { start: cfg.camera.start, dist: cfg.camera.dist, bounds: cfg.camera.bounds, yaw: cfg.look.yaw, pitch: cfg.look.pitch, ...await rigLimits(dir), fov: [34, 30] },
    look: look(cfg.look),
    places: stations.map(s => {
      const p = cfg.places[s.id], m = factory(p.make, dir);
      return { ...s, x: p.at[0], y: r6(M.levelAt(p.at[1])), z: p.at[1], ry: p.ry, r: p.r, height: glbTop(m), model: m };
    }),
    props: [], plots: [],
  };
}
/** The zoom limits island.ts gives its rig (`rig.min = 22; rig.max = 115;`), and its field of view. */
async function rigLimits() {
  const src = await readFile(new URL('core/isle/island.ts', WEB), 'utf8');
  const m = src.match(/rig\.min = ([\d.]+); rig\.max = ([\d.]+);/) ?? fail('island.ts: rig limits not found');
  if (!/fov: \[34, 30\]/.test(src)) fail('island.ts: field of view changed');
  return { min: +m[1], max: +m[2] };
}

// ---------- The music island (core/tunes/tunes.ts) ----------

async function tunes() {
  const src = await readFile(new URL('core/tunes/tunes.ts', WEB), 'utf8');
  const block = (src.match(/const PLACES: Record<string, PlaceDef> = \{\n([\s\S]*?)\n\};/) ?? fail('tunes.ts: PLACES not found'))[1];
  const defs = {};
  for (const line of block.split('\n')) {
    const m = line.match(/^\s+(\w+): \{ at: \[([-\d.]+), ([-\d.]+)\], ry: ([-\d.]+), r: ([\d.]+), make: (.*) \},$/) ?? fail(`tunes.ts: cannot read place line: ${line}`);
    defs[m[1]] = { at: [+m[2], +m[3]], ry: +m[4], r: +m[5], make: m[6] };
  }
  const num = re => +((src.match(re) ?? fail(`tunes.ts: ${re} not found`))[1]);
  const pair = re => { const m = src.match(re) ?? fail(`tunes.ts: ${re} not found`); return [+m[1], +m[2]]; };
  const stage = src.match(/createStage\(els\.host, \{ lite: lite\(\), fov: \[(\d+), (\d+)\], sky: '(#\w+)', fog: \[(\d+), (\d+)\]/) ?? fail('tunes.ts: stage options not found');
  const bounds = src.match(/rig\.bounds = \{ x: ([\d.]+), zMin: ([-\d.]+), zMax: ([-\d.]+) \};/) ?? fail('tunes.ts: bounds not found');
  const sea = src.match(/u\.uShallow\.value\.set\('(#\w+)'\); u\.uDeep\.value\.set\('(#\w+)'\); u\.uFar\.value\.set\('(#\w+)'\);/) ?? fail('tunes.ts: sea colours not found');
  const sun = (src.match(/sun\.color\.set\('(#\w+)'\)/) ?? fail('tunes.ts: sun not found'))[1];
  const start = src.match(/r\.goal\.set\(([-\d.]+), 0, ([-\d.]+)\);/) ?? fail('tunes.ts: start not found');
  const ground = await bookGround('tunes');
  const M = await import(new URL('core/tunes/models.js', WEB));
  const stations = await world('tunes', 'music', defs);
  return {
    region: 'music', key: 'tunes', title: 'جزيرة الأنغام',
    terrain: model('tunes', 'terrain'), helper: factory((src.match(/helperObj = (M\.\w+\(\));/) ?? fail('tunes.ts: helper not found'))[1], 'tunes'),
    ...ground,
    camera: {
      start: [+start[1], +start[2]], dist: pair(/r\.goalDist = r\.dist = portrait\(\) \? ([\d.]+) : ([\d.]+);/),
      bounds: { x: +bounds[1], zMin: +bounds[2], zMax: +bounds[3] },
      yaw: num(/rig\.yaw = ([-\d.]+);/), pitch: num(/rig\.pitch = ([-\d.]+);/),
      min: num(/rig\.min = ([\d.]+);/), max: num(/rig\.max = ([\d.]+);/), fov: [+stage[1], +stage[2]],
    },
    look: { sky: stage[3], fog: [+stage[4], +stage[5]], sea: [sea[1], sea[2], sea[3]], sun },
    places: stations.map(s => {
      const p = defs[s.id], m = factory(p.make, 'tunes');
      return { ...s, x: p.at[0], y: r6(M.levelAt(p.at[1])), z: p.at[1], ry: p.ry, r: p.r, height: glbTop(m), model: m };
    }),
    props: [], plots: [],
  };
}

// ---------- The farm (core/farm/farm.ts) ----------

async function farm() {
  const src = await readFile(new URL('core/farm/farm.ts', WEB), 'utf8');
  const scene = await readFile(new URL('core/farm/scene.ts', WEB), 'utf8');
  const modelsSrc = await readFile(new URL('core/farm/models.ts', WEB), 'utf8');
  const M = await import(new URL('core/farm/models.js', WEB));
  const book = await import(new URL('worlds/grade6/farm.js', WEB));
  const build = (src.match(/\nfunction build\(\) \{\n([\s\S]*?)\n\}\n/) ?? fail('farm.ts: build() not found'))[1];
  const expr = s => /^[-\d.\s+*/()]*(Math\.PI[-\d.\s+*/()]*)*$/.test(s) ? Function(`return (${s});`)() : fail(`farm.ts: not a number: ${s}`);
  const list = s => JSON.parse(s);

  // Where things stand: add(M.x(), x, z, rot?, y?) and the arrays mapped through add().
  const props = [];
  for (const m of build.matchAll(/(?:(\w+) = )?add\(M\.(\w+)\(\)(?:\.\w+)?, ([^,)]+), ([^,)]+)(?:, ([^,)]+))?(?:, ([^,)]+))?\);/g)) {
    if (m[1] === 'bucketObj') continue;            // hidden until the milking step
    if (m[2] === 'plotBase') continue;             // the plots: drawn natively from PLOTS_AT
    props.push({ model: model('farm', m[2]), x: expr(m[3]), y: expr(m[6] ?? '0'), z: expr(m[4]), ry: expr(m[5] ?? '0'), lite: true });
  }
  const hives = build.match(/const hives = (\[\[[^;]*?\]\])\.map\(\(\[x, z, r\]\) => add\(M\.hive\(\), x, z, r\)\);/) ?? fail('farm.ts: hives not found');
  for (const [x, z, ry] of list(hives[1])) props.push({ model: model('farm', 'hive'), x, y: 0, z, ry, lite: true });
  const trees = build.match(/\(\[(\[[^;]*?\])\] as \[M\.TreeKind, number, number\]\[\]\)\s*\.forEach\(\(\[k, x, z\], i\) => add\(M\.tree\(k, i \+ 1\), x, z, i\)\);/) ?? fail('farm.ts: trees not found');
  list(`[${trees[1].replaceAll("'", '"')}]`).forEach(([, x, z], i) => props.push({ model: model('farm', 'tree'), x, y: 0, z, ry: i, lite: false }));
  for (const [name, rot] of [['palm', 'i \\* 1\\.3, 0'], ['rock', 'i'], ['bush', 'i']]) {
    const re = new RegExp(`(\\[\\[[^;]*?\\]\\])\\.forEach\\(\\(\\[x, z\\], i\\) => add\\(M\\.${name}\\(.*?\\), x, z, ${rot}\\)\\);`);
    const m = build.match(re) ?? fail(`farm.ts: ${name}s not found`);
    list(m[1]).forEach(([x, z], i) => props.push({ model: model('farm', name), x, y: 0, z, ry: name === 'palm' ? r3(i * 1.3) : i, lite: false }));
  }

  // The places: plots, and places.x = { kind, task?, anchor, label, radius, top? }.
  const plots = list((src.match(/const PLOTS_AT = (\[\[.*\]\]);/) ?? fail('farm.ts: PLOTS_AT not found'))[1]);
  const defs = [...build.matchAll(/places\.(\w+) = \{ kind: '(\w+)'(?:, task: '(\w+)')?, anchor: new THREE\.Vector3\(([-\d.]+), 0, ([-\d.]+)\), label: '([^']+)', radius: ([\d.]+)(?:, top: ([\d.]+))? \};/g)];
  if (defs.length < 5) fail('farm.ts: places not found');
  // The building that is each place's landmark.
  const landmark = { barn: 'barn', dairy: 'dairy', pen: 'shamiCow', hive: 'hive', board: 'ordersBoard' };
  const places = defs.map(([, id, kind, task, x, z, label, radius]) => {
    const own = props.filter(p => p.model === `farm/${landmark[id] ?? fail(`farm.ts: new place ${id}`)}`)
      .sort((a, b) => Math.hypot(a.x - x, a.z - z) - Math.hypot(b.x - x, b.z - z))[0] ?? fail(`farm.ts: no building for ${id}`);
    own.lite = true;
    const quests = book.QUESTS.filter(q => q.task && q.id === task);
    return {
      id, name: label, icon: quests[0]?.icon ?? '', unit: 0, topics: quests.map(q => q.topic), workshop: !task,
      x: +x, y: 0, z: +z, ry: 0, r: +radius, height: glbTop(own.model), model: own.model,
    };
  });
  // The fields: every crop quest is played on any of the six plots.
  const xs = plots.map(p => p[0]), zs = plots.map(p => p[1]);
  const crops = book.QUESTS.filter(q => q.crop);
  places.unshift({
    id: 'fields', name: 'الحقول', icon: book.TOOLS.plant.icon, unit: 0, topics: crops.map(q => q.topic), workshop: false,
    x: r3((Math.min(...xs) + Math.max(...xs)) / 2), y: 0, z: r3((Math.min(...zs) + Math.max(...zs)) / 2), ry: 0,
    r: r3(Math.max(Math.max(...xs) - Math.min(...xs), Math.max(...zs) - Math.min(...zs)) / 2 + 2.4), height: 1.6, model: null,
  });
  for (const q of book.QUESTS) if (places.filter(p => p.topics.includes(q.topic)).length !== 1) fail(`farm: quest ${q.id} is not at exactly one place`);

  // Paths: dirt segments [x1, z1, x2, z2, width].
  const segs = list((build.match(/scene\.add\(M\.paths\((\[[\s\S]*?\])\)\);/) ?? fail('farm.ts: paths not found'))[1].replace(/,\s*\]$/, ']'));
  const rig = scene.match(/bounds: \{ x: ([\d.]+), zMin: ([-\d.]+), zMax: ([-\d.]+) \},\s*min: ([\d.]+), max: ([\d.]+),/) ?? fail('scene.ts: rig not found');
  const yaw = +(scene.match(/yaw: ([-\d.]+),/) ?? fail('scene.ts: yaw'))[1], pitch = +(scene.match(/pitch: ([-\d.]+),/) ?? fail('scene.ts: pitch'))[1];
  const opts = scene.match(/fov = \[(\d+), (\d+)\], sky = '(#\w+)', fog = \[(\d+), (\d+)\]/) ?? fail('scene.ts: stage defaults not found');
  const start = src.match(/r\.goal\.set\(([-\d.]+), 0, ([-\d.]+)\); r\.target\.copy\(r\.goal\);\n\s+r\.goalDist = r\.dist = portrait\(\) \? ([\d.]+) : ([\d.]+);/) ?? fail('farm.ts: camera start not found');
  const sea = modelsSrc.match(/uShallow: \{ value: C\('(#\w+)'\) \},\s*uDeep: \{ value: C\('(#\w+)'\) \},\s*uFar: \{ value: C\('(#\w+)'\) \}/) ?? fail('farm models.ts: sea colours not found');
  const sun = (scene.match(/sunColor: new THREE\.Color\('(#\w+)'\)/) ?? fail('scene.ts: sun not found'))[1];
  const pathColor = (modelsSrc.match(/path: \{ base: '(#\w+)'/) ?? [null, '#d9b98a'])[1];
  const { w, d, r, beach } = M.ISLAND;
  return {
    region: 'farm', key: 'farm', title: 'مزرعتي السعيدة',
    terrain: null, helper: null,
    ground: { w, d, r, beach },
    isle: { cx: 0, cz: 0, hx: w / 2 + beach, hz: d / 2 + beach },
    levels: [[0, null]],
    paths: segs.map(([x1, z1, x2, z2]) => [[x1, 0, z1], [x2, 0, z2]]),
    pathWidth: Math.max(...segs.map(s => s[4])),
    pathColors: [pathColor, pathColor],
    camera: {
      start: [+start[1], +start[2]], dist: [+start[3], +start[4]],
      bounds: { x: +rig[1], zMin: +rig[2], zMax: +rig[3] }, yaw, pitch, min: +rig[4], max: +rig[5], fov: [+opts[1], +opts[2]],
    },
    look: { sky: opts[3], fog: [+opts[4], +opts[5]], sea: [sea[1], sea[2], sea[3]], sun },
    places,
    props: props.filter(p => !places.some(pl => pl.model === p.model && Math.hypot(pl.x - p.x, pl.z - p.z) < 0.01)),
    plots,
  };
}

const islands = [
  await farm(),
  await tunes(),
  await bookIsland('lab', 'lab', 'science'),
  await bookIsland('atlas', 'atlas', 'social'),
  await bookIsland('studio', 'studio', 'art'),
  await bookIsland('english', 'english', 'english'),
];
await writeFile(OUT, JSON.stringify(islands, null, 1) + '\n');
console.log(islands.map(i => `${i.region}: ${i.places.length} places, ${i.places.reduce((n, p) => n + p.topics.length, 0)} lessons`).join('\n'));
