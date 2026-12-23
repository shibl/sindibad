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
  const out = new URL('../app/src/main/assets/png/opening/', import.meta.url);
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
