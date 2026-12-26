// Development-time extraction. The Android walk uses native drawing and PNGs.
import { mkdir, mkdtemp, readFile, rm, writeFile } from 'node:fs/promises';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import { fileURLToPath } from 'node:url';
import { promisify } from 'node:util';
import { execFile } from 'node:child_process';
import arabic from '../../Web/worlds/grade6/arabic.js';
import { objectSprite, villagerSprite, heroSprite, hudhudSprite } from '../../Web/art/sprites.js';
import { groundSvg } from './record-ground.mjs';

globalThis.Image = class {};
const island = JSON.parse(JSON.stringify(arabic)); // the file written below is JSON too
// The native Letters Island differs from the web's on purpose (eight golden letters, one per lesson).
// letters-native.json holds those differences by path; list items are found by id, or by index without one.
const native = JSON.parse(await readFile(new URL('./letters-native.json', import.meta.url), 'utf8'));
for (const [path, value] of Object.entries(native)) {
  const keys = path.split('.'), last = keys.pop();
  const parent = keys.reduce((node, key) => {
    const next = Array.isArray(node) ? node.find(item => item.id === key) ?? node[key] : node[key];
    if (next === undefined) throw new Error('letters-native.json: nothing at ' + path);
    return next;
  }, island);
  parent[last] = value;
}
const dest = fileURLToPath(new URL('../app/src/main/assets/png/walk/', import.meta.url));
const data = fileURLToPath(new URL('../app/src/main/resources/walk/', import.meta.url));
const artwork = {};
const files = [];
function sprite(id, source, height) {
  artwork[id] = { w: source.w, h: source.h, ax: source.ax, ay: source.ay, flat: !!source.flat, height };
  files.push([id, decodeURIComponent(source.img.src.split(',')[1])]);
}
const heights = { boat: 2.2, gate: 4, fountain: 2.4, stall: 2.9, house: 3.4, monument: 3.3, palm: 3.2, bush: .9, rock: .75,
  lamp: 1.8, flowers: .5, sign: 1.1, chest: 1, chestOpen: 1 };
for (const kind of new Set([...island.objects.map(o => o.kind), 'sign', 'chest', 'chestOpen'])) {
  if (!heights[kind]) throw new Error('New scenery kind: ' + kind);
  sprite(`prop-${kind}`, objectSprite(kind), heights[kind]);
}
for (const p of island.people) sprite(`npc-${p.id}`, villagerSprite(p.id, p.look), 1.78);
for (const hero of ['sindbad','yasmina']) sprite(`hero-${hero}`, heroSprite(hero), 1.88);
sprite('hudhud', hudhudSprite(), .75);
await mkdir(data, { recursive: true });
await writeFile(join(data, 'arabic.json'), JSON.stringify({ ...island, artwork }, null, 2) + '\n');

if (process.argv.includes('--art')) {
  await mkdir(dest, { recursive: true });
  const source = await readFile(new URL('../../Web/core/overworld.js', import.meta.url), 'utf8');
  files.push(['ground-arabic', groundSvg(source, island)]);
  const tmp = await mkdtemp(join(tmpdir(), 'sindibad-walk-'));
  const run = promisify(execFile);
  try {
    const worker = async () => {
      for (let item; item = files.shift();) {
        const [name, svg] = item, svgPath = join(tmp, name + '.svg');
        await writeFile(svgPath, svg);
        await run('inkscape', [svgPath, '--export-filename=' + join(dest, name + '.png')]);
      }
    };
    await Promise.all(Array.from({ length: 4 }, worker));
  } finally { await rm(tmp, { recursive: true, force: true }); }
}
