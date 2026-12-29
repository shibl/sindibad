// The voyages chart's native content is generated from the real browser chart.
import { mkdir, readFile, writeFile, mkdtemp, rm } from 'node:fs/promises';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import { execFileSync } from 'node:child_process';
import { fileURLToPath } from 'node:url';
import { STAGES, CHAPTERS } from '../../Web/worlds/chapters.js';
import world from '../../Web/worlds/grade6.js';
import { translate } from '../../Web/core/i18n.js';
import { DEFS, islandSVG } from '../../Web/art/art.js';

const dir = new URL('../app/src/main/resources/opening/', import.meta.url);
const copy = ar => ({ ar, en: translate(ar, 'en') });
const chart = {
  port: copy(world.home.name),
  stops: Object.fromEntries(world.regions.map(region => [region.id, { name: copy(region.name), subject: copy(region.subject) }])),
  stages: STAGES.map(st => ({
    icon: st.icon, color: st.color, name: copy(st.name), from: st.grades[0], to: st.grades[1],
    exam: st.exam ? copy(st.exam) : null,
  })),
  voyages: CHAPTERS.map(chapter => ({
    grade: chapter.grade, open: !!chapter.open, name: copy(chapter.name), gradeName: copy(chapter.gradeName),
  })),
};
await mkdir(dir, { recursive: true });
await writeFile(new URL('voyages.json', dir), JSON.stringify(chart, null, 2) + '\n');

if (process.argv.includes('--art')) {
  const out = new URL('../art/png/opening/', import.meta.url);
  await mkdir(out, { recursive: true });
  const css = await readFile(new URL('../../Web/style.css', import.meta.url), 'utf8');
  const sky = await readFile(new URL('../../Shared/Art/svg/scenery/skyline.svg', import.meta.url), 'utf8');
  const scratch = await mkdtemp(join(tmpdir(), 'sindibad-opening-'));
  function render(svg, name, width) {
    const source = join(scratch, name + '.svg');
    return writeFile(source, svg).then(() => execFileSync('inkscape', [
      source, '--export-width=' + width, '--export-filename=' + fileURLToPath(new URL(name + '.png', out)),
    ], { stdio: 'inherit' }));
  }
  try {
    for (const time of ['day', 'sunset', 'night']) {
      const names = ['sk-far', 'sk-near', 'sk-city', 'sk-win'];
      const rules = names.map(name => {
        const base = css.match(new RegExp('\\.' + name + '\\s*\\{([^}]+)\\}'))?.[1];
        if (!base) throw new Error('Missing skyline style in the web game: ' + name);
        const delta = time === 'day' ? '' :
          css.match(new RegExp('body\\[data-time="' + time + '"\\] \\.' + name + '\\s*\\{([^}]+)\\}'))?.[1] || '';
        return '.' + name + '{' + base + delta + '}';
      }).join('');
      await render(sky.replace(/(<svg[^>]*>)/, '$1<style>' + rules + '</style>'), 'skyline-' + time, 2000);
    }
    const citadel = islandSVG('citadel')
      .replace('<svg ', '<svg xmlns="http://www.w3.org/2000/svg" ')
      .replace(/(<svg[^>]*>)/, '$1<defs>' + DEFS + '</defs>');
    await render(citadel, 'citadel', 480);
  } finally { await rm(scratch, { recursive: true, force: true }); }
}

// The playable opening shows the ship, Letters Island and three of its people much larger than anywhere else.
// `--onboarding` draws those again at that size (ui/opening/Onboarding.kt); set CHROME to a Chrome or Chromium program.
if (process.argv.includes('--onboarding')) {
  const { default: arabic } = await import('../../Web/worlds/grade6/arabic.js');
  globalThis.Image = class {};
  const { villagerSprite } = await import('../../Web/art/sprites.js');
  const chrome = process.env.CHROME || 'chromium';
  const out = new URL('../art/png/opening/', import.meta.url);
  const shared = name => readFile(new URL('../../Shared/Art/svg/' + name + '.svg', import.meta.url), 'utf8');
  const person = id => decodeURIComponent(villagerSprite(id, arabic.people.find(p => p.id === id).look).img.src.split(',')[1]);
  // The ships are drawn with a strip of blue over the bottom of the hull. It never has the colour of the app's own sea, so
  // here the hull fades below the waterline instead, and the sea it is on shows through.
  const wet = '<mask id="wet" maskUnits="userSpaceOnUse" x="-4" y="-6" width="378" height="270"><path fill="#fff" d="M-4 -6H374V264H-4Z"/>' +
    '<path fill="#666" d="M-4 226L40 232Q190 250 336 228L374 222V264H-4Z"/></mask><g mask="url(#wet)">';
  const dry = async name => {
    const strip = /<path d="M40 232[^>]*>/, svg = await shared(name);
    if (!strip.test(svg)) throw Error(name + ' has no strip of sea');
    return svg.replace('</defs>', '</defs>' + wet).replace(strip, '</g>');
  };
  // Hudhud's wing is a picture of its own: it beats while he flies.
  const hudhud = await shared('heroes/hudhud');
  const wing = /<g class="wing">[\s\S]*?<\/g>/;
  const pictures = [
    ...await Promise.all(['crew', 'empty', 'sindbad', 'yasmina'].map(async id => ['../ships/' + id, 720, 514, [await dry('ships/' + id)]])),
    ['../layers/ship/hull', 600, 429, [await dry('layers/ship/hull')]],
    ['hudhud-body', 480, 420, [hudhud.replace(wing, '')]],
    ['hudhud-wing', 480, 420, [hudhud.replace(/<g class="hudhud">[\s\S]*<\/g>/, () => hudhud.match(wing)[0])]],
    ['ship-rig', 1200, 857, [await shared('layers/ship/rigging'), await shared('layers/ship/sail-original'), await shared('layers/ship/flag-original')]],
    ['ship-hull', 1200, 857, [await dry('layers/ship/hull')]],
    ['island-letters', 1000, 833, [await shared('islands/letters')]],
    ...['kid', 'teacher', 'calligrapher'].map(id => ['npc-' + id, 240, 360, [person(id)]]),
  ];
  const scratch = await mkdtemp(join(tmpdir(), 'sindibad-onboarding-'));
  try {
    for (const [name, width, height, layers] of pictures) {
      const page = join(scratch, name.replaceAll('/', '-') + '.html');
      await mkdir(new URL('.', new URL(name + '.png', out)), { recursive: true });
      await writeFile(page, '<style>*{margin:0}img{position:absolute;left:0;top:0;width:' + width + 'px;height:' + height + 'px}</style>' +
        layers.map(svg => '<img src="data:image/svg+xml;base64,' + Buffer.from(svg).toString('base64') + '">').join(''));
      execFileSync(chrome, ['--headless=new', '--hide-scrollbars', '--force-device-scale-factor=1', '--default-background-color=00000000',
        '--user-data-dir=' + join(scratch, 'profile'), `--window-size=${width},${height}`,
        '--screenshot=' + fileURLToPath(new URL(name + '.png', out)), 'file://' + page], { stdio: 'ignore' });
    }
  } finally { await rm(scratch, { recursive: true, force: true, maxRetries: 5, retryDelay: 200 }); }
}
