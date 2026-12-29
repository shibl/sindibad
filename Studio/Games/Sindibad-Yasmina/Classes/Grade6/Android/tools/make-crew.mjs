// The moving parts of the child and Hudhud aboard the 3D ship (ui/sea/Crew.kt), cut from the very drawings of the game:
//   CHROME=<a Chrome or Chromium program> node tools/make-crew.mjs && uv run tools/pack-pictures.py
// Each part is a piece of the drawing's own view box, three pixels to a unit. Crew.kt has the same boxes.
import { mkdir, mkdtemp, readFile, rm, writeFile } from 'node:fs/promises';
import { execFile } from 'node:child_process';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import { fileURLToPath } from 'node:url';
import { promisify } from 'node:util';

const SCALE = 3;
const out = fileURLToPath(new URL('../art/png/crew/', import.meta.url));
const parts = [];
const cut = (text, from, to) => {
  const a = text.indexOf(from), b = to ? text.indexOf(to, a) : text.length;
  if (a < 0 || b < a) throw new Error('The drawing has changed: ' + from);
  return text.slice(a, b);
};
async function drawing(id) {
  const svg = await readFile(new URL(`../../Shared/Art/svg/heroes/${id}.svg`, import.meta.url), 'utf8');
  const defs = cut(svg, '<defs>', '</defs>') + '</defs>';
  const body = svg.slice(svg.indexOf('</defs>') + 7, svg.lastIndexOf('</g></svg>')).replace(/^\s*<g class="[^"]*">/, '')
    .replace(/<ellipse [^>]*fill="#000" opacity="[^"]*"\/>/, ''); // the shadow lies on no deck
  return { body, add: (name, [x, y, w, h], art) => parts.push([`${id}-${name}`, w * SCALE, h * SCALE,
    `<svg xmlns="http://www.w3.org/2000/svg" width="${w * SCALE}" height="${h * SCALE}" viewBox="${x} ${y} ${w} ${h}">${defs}${art}</svg>`]) };
}

for (const id of ['yasmina', 'sindbad']) {
  const { body, add } = await drawing(id);
  const braid = id === 'yasmina' ? cut(body, '<g class="braid">', '<!-- waving arm') : '';
  const arm = cut(body, '<g class="wave-arm">', '<!-- head').split('\n');
  const head = cut(body, '<!-- head');
  // The arm is a sleeve (two lines of art) and, from the wrist on, the hand (three).
  const strokes = arm.filter(line => line.includes('<path'));
  if (strokes.length !== 5) throw new Error('The arm has changed');
  add('body', [30, 74, 120, 218], body.slice(0, body.indexOf('<!-- head')).replace(braid, '').replace(cut(body, '<g class="wave-arm">', '<!-- head'), ''));
  if (braid) add('braid', [48, 106, 32, 96], braid);
  add('sleeve', [112, 94, 56, 58], strokes.slice(0, 2).join(''));
  add('hand', [138, 70, 40, 54], strokes.slice(2).join(''));
  add('head', [46, 26, 120, 108], head);
  // The lids are the face itself over the open eyes, with the lashes lying low.
  const face = cut(head, '<ellipse cx="100" cy="80" rx="40"', '<g class="eyes">');
  add('lids', [70, 70, 60, 32], `<defs><clipPath id="lids"><ellipse cx="84" cy="86" rx="10.7" ry="12.7"/><ellipse cx="116" cy="86" rx="10.7" ry="12.7"/></clipPath></defs>
    <g clip-path="url(#lids)">${face}</g>
    <path d="M74 88 Q84 97 94 88 M106 88 Q116 97 126 88" fill="none" stroke="#3b2414" stroke-width="3" stroke-linecap="round"/>`);
}
{
  const { body, add } = await drawing('hudhud');
  const wing = cut(body, '<g class="wing">', '<g class="crest">');
  add('body', [0, 0, 160, 132], body.replace(wing, ''));
  add('wing', [66, 58, 74, 50], wing);
  add('lids', [36, 42, 24, 24], '<circle cx="48" cy="54" r="9.2" fill="#eb9f61"/><path d="M40 55 Q48 62 56 55" fill="none" stroke="#3b2414" stroke-width="2.6" stroke-linecap="round"/>');
}

await mkdir(out, { recursive: true });
const scratch = await mkdtemp(join(tmpdir(), 'sindibad-crew-'));
const run = promisify(execFile);
try {
  await Promise.all(Array.from({ length: 4 }, async (_, lane) => {
    while (parts.length) {
      const [name, w, h, svg] = parts.shift();
      const page = join(scratch, name + '.html');
      await writeFile(page, `<!doctype html><style>html,body{margin:0;background:transparent}svg{display:block}</style>${svg}`);
      await run(process.env.CHROME || 'chromium', ['--headless=new', '--hide-scrollbars', '--force-device-scale-factor=1', '--default-background-color=00000000',
        '--user-data-dir=' + join(scratch, 'chrome' + lane), `--window-size=${w},${h}`, '--screenshot=' + join(out, name + '.png'), 'file://' + page]);
    }
  }));
} finally { await rm(scratch, { recursive: true, force: true, maxRetries: 5 }); }
