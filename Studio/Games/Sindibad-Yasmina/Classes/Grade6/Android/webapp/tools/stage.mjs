// Package the exact public game shell, plus the files linked by About.
import { copyFileSync, mkdirSync, readFileSync, readdirSync, rmSync } from 'node:fs';
import { dirname, join, resolve } from 'node:path';
import { fileURLToPath } from 'node:url';
import { shellFiles, shellVersion, renderShell } from '../../../Web/tools/update-shell.ts';

const grade = fileURLToPath(new URL('../../../', import.meta.url));
const [assetsPath, resourcesPath] = process.argv.slice(2);
if (!assetsPath || !resourcesPath) throw new Error('Use: node stage.mjs ASSETS_DIR RES_DIR');
const assets = resolve(assetsPath);
const resources = resolve(resourcesPath);
const runtime = shellFiles();
const worker = readFileSync(join(grade, 'Web/service-worker.js'), 'utf8');
if (worker !== renderShell(worker, runtime, shellVersion(runtime))) throw new Error('Refresh the web offline shell before packaging.');
const files = [
  ...runtime.map(path => `Web/${path}`),
  'Web/service-worker.js', 'Web/fonts/OFL.txt', 'docs/original-project-brief.pdf',
  ...readdirSync(join(grade, 'docs/screens')).filter(name => /\.(?:jpg|png|webp)$/.test(name)).map(name => `docs/screens/${name}`),
];

function copy(source, destination) {
  mkdirSync(dirname(destination), { recursive: true });
  copyFileSync(source, destination);
}

// Only reset the subdirectories that this task owns, never the input tree.
if (assets === resources || [assets, resources].some(path =>
  path === resolve(grade) || path.startsWith(join(grade, 'Web') + '/') ||
  path === join(grade, 'Web') || path.startsWith(join(grade, 'docs') + '/') || path === join(grade, 'docs'))) {
  throw new Error('Choose separate generated assets and resource directories outside the source web game.');
}
for (const directory of ['Web', 'docs']) rmSync(join(assets, directory), { recursive: true, force: true });
for (const path of files) copy(join(grade, path), join(assets, path));
copy(join(grade, 'Web/icons/icon-192.png'), join(resources, 'mipmap-nodpi/ic_game.png'));
console.log(`Bundled ${files.length} original web files (${shellVersion(runtime)})`);
