// Art layers for native animation, extracted from the shared character illustrations.
import { mkdir, writeFile, mkdtemp, rm } from 'node:fs/promises';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import { fileURLToPath } from 'node:url';
import { promisify } from 'node:util';
import { execFile } from 'node:child_process';
import { DEFS, HEROES, hudhudBody, OUT, OUT_THIN, LINE } from '../../Web/art/art.js';
import { villagerBody } from '../../Web/art/sprites.js';
import arabic from '../../Web/worlds/grade6/arabic.js';

const destination = fileURLToPath(new URL('../app/src/main/assets/png/rig/', import.meta.url));
const layers = [];
function layer(name, body, w = 200, h = 300) {
    layers.push([name, `<svg xmlns="http://www.w3.org/2000/svg" width="${w}" height="${h}" viewBox="0 0 ${w} ${h}"><defs>${DEFS}</defs>${body}</svg>`]);
}
function segment(body, start, end) {
    const a = body.indexOf(start), b = body.indexOf(end, a);
    if (a < 0 || b < a) throw new Error('Character artwork structure changed');
    return body.slice(a, b);
}
// Rear and profile artwork follows the same dimensions, colors and outlines as the front.
function rearHero(id) {
    const girl = id === 'yasmina';
    const skin = girl ? '#eab38a' : '#e3a878';
    const hair = girl ? '#2e1a10' : '#3a2215';
    const tunic = girl ? '#d0507e' : '#b3303a';
    const robe = girl
        ? '<path d="M70 130 Q100 121 130 130 Q142 180 144 236 H56 Q58 180 70 130Z" fill="' + tunic + '" ' + OUT + '/><path d="M60 222 H140 L142 236 H58Z" fill="#fbf1dc" ' + OUT_THIN + '/>'
        : '<path d="M70 130 Q100 121 130 130 Q139 162 133 200 H67 Q61 162 70 130Z" fill="' + tunic + '" ' + OUT + '/><path d="M83 134 Q80 164 83 188 M117 134 Q120 164 117 188" stroke="#f2c14e" stroke-width="2.5" stroke-dasharray="2 5" fill="none"/>';
    const band = girl
        ? '<path d="M60 63 Q100 49 140 63" stroke="#3b2414" stroke-width="10" fill="none"/><path d="M60 63 Q100 49 140 63" stroke="#1f9aa0" stroke-width="6" fill="none"/>'
        : '<path d="M60 62 Q100 49 140 62 L140 73 Q100 60 60 73Z" fill="#c7373f" ' + OUT + '/><path d="M95 70 Q83 89 80 104 Q92 100 103 79 M104 70 Q122 83 120 104 Q110 91 98 77" fill="#c7373f" ' + OUT + '/><circle cx="100" cy="70" r="7" fill="#a82c34" ' + OUT + '/>';
    const braid = girl ? Array.from({length: 6}, (_, i) =>
        '<ellipse cx="' + (106 - i * 2) + '" cy="' + (113 + i * 13) + '" rx="10" ry="9" fill="' + hair + '" ' + OUT_THIN + '/>').join('') +
        '<path d="M88 184 h17 l-4 7 h-9Z" fill="#1f9aa0" ' + OUT_THIN + '/><path d="M91 191 Q98 207 102 191Z" fill="' + hair + '" ' + OUT_THIN + '/>' : '';
    return robe + '<path d="M68 186 Q100 194 132 186 L134 199 Q100 207 66 199Z" fill="#7a4520" ' + OUT + '/>' +
        '<rect x="91" y="110" width="18" height="20" rx="6" fill="' + skin + '" ' + OUT + '/>' +
        '<path d="M78 124 Q100 137 122 124 Q118 138 100 142 Q82 138 78 124Z" fill="' + (girl ? '#f2c14e' : '#2f8a5f') + '" ' + OUT + '/>' +
        '<circle cx="61" cy="84" r="9" fill="' + skin + '" ' + OUT + '/><circle cx="139" cy="84" r="9" fill="' + skin + '" ' + OUT + '/>' +
        '<path d="M60 84 Q54 36 100 34 Q146 36 140 84 Q139 115 100 123 Q61 115 60 84Z" fill="' + hair + '" ' + OUT + '/>' +
        '<path d="M77 46 Q100 34 125 47" stroke="#fff" stroke-opacity=".12" stroke-width="4" fill="none" stroke-linecap="round"/>' +
        band + braid;
}
function sideHero(id) {
    const girl = id === 'yasmina';
    const skin = girl ? '#eab38a' : '#e3a878';
    const hair = girl ? '#2e1a10' : '#3a2215';
    const tunic = girl ? '#d0507e' : '#b3303a';
    const scarf = girl ? '#f2c14e' : '#2f8a5f';
    const body = girl
        ? '<path d="M83 127 Q104 121 120 133 Q127 177 132 236 H66 Q70 179 83 127Z" fill="' + tunic + '" ' + OUT + '/><path d="M70 222 H128 L132 236 H66Z" fill="#fbf1dc" ' + OUT_THIN + '/><path d="M76 230 l4 -4 l4 4 l-4 4Z M90 230 l4 -4 l4 4 l-4 4Z M104 230 l4 -4 l4 4 l-4 4Z M118 230 l4 -4 l4 4 l-4 4Z" fill="#b3303a"/>'
        : '<path d="M81 130 Q100 123 121 132 Q131 164 122 201 H75 Q70 158 81 130Z" fill="#fbf1dc" ' + OUT + '/><path d="M93 128 Q108 125 121 132 Q131 164 122 201 H89 Q97 166 93 128Z" fill="' + tunic + '" ' + OUT + '/><path d="M95 138 Q100 164 94 188" stroke="#f2c14e" stroke-width="2.5" stroke-dasharray="1 5" fill="none"/>';
    const braid = girl ? Array.from({length: 5}, (_, i) => '<ellipse cx="' + (125 - i) + '" cy="' + (116 + 13*i) + '" rx="8.5" ry="8" fill="' + hair + '" ' + OUT_THIN + '/>').join('') + '<path d="M114 178 h13 l-3 7 h-7Z" fill="#1f9aa0" ' + OUT_THIN + '/><path d="M117 185 Q123 198 126 185Z" fill="' + hair + '" ' + OUT_THIN + '/>' : '';
    return body + '<path d="M76 185 Q100 192 126 185 L127 199 Q100 205 74 199Z" fill="#7a4520" ' + OUT + '/><rect x="105" y="194" width="19" height="24" rx="5" fill="#94562a" ' + OUT + '/>' +
        '<rect x="92" y="110" width="17" height="22" rx="6" fill="' + skin + '" ' + OUT + '/><path d="M79 124 Q101 136 122 124 L117 141 Q97 143 78 133Z" fill="' + scarf + '" ' + OUT + '/>' +
        '<path d="M61 82 Q58 39 104 34 Q142 38 142 83 Q143 119 110 123 Q65 124 60 102 L48 98 Q45 94 56 88Z" fill="' + skin + '" ' + OUT + '/>' +
        '<path d="M60 79 Q54 40 104 34 Q145 38 143 84 L132 102 Q124 86 113 79 Q109 61 92 60 Q74 66 60 79Z" fill="' + hair + '" ' + OUT + '/>' +
        '<ellipse cx="111" cy="89" rx="8" ry="10" fill="' + skin + '" ' + OUT_THIN + '/><path d="M110 86 Q117 88 111 92" fill="none" ' + OUT_THIN + '/>' +
        '<ellipse cx="73" cy="86" rx="9.5" ry="11.5" fill="#fff" ' + OUT_THIN + '/><circle cx="70" cy="88" r="6.5" fill="#5a3218"/><circle cx="69" cy="88" r="3.5" fill="#1b0f08"/><circle cx="68" cy="84" r="2.2" fill="#fff"/><path d="M65 70 Q73 66 81 71" stroke="' + hair + '" stroke-width="3.5" stroke-linecap="round" fill="none"/><path d="M62 108 Q72 115 81 106" stroke="#8a2c2c" stroke-width="2.5" stroke-linecap="round" fill="none"/>' +
        (girl ? '<path d="M61 62 Q104 43 141 62" stroke="#3b2414" stroke-width="10" fill="none"/><path d="M61 62 Q104 43 141 62" stroke="#1f9aa0" stroke-width="6" fill="none"/><g transform="translate(80 58)"><circle cx="-5" r="5" fill="#fff" ' + OUT_THIN + '/><circle cy="-5" r="5" fill="#fff" ' + OUT_THIN + '/><circle cx="5" r="5" fill="#fff" ' + OUT_THIN + '/><circle cy="5" r="5" fill="#fff" ' + OUT_THIN + '/><circle r="3" fill="#f2c14e"/></g>'
            : '<path d="M60 64 Q104 46 141 64 L140 75 Q104 56 61 75Z" fill="#c7373f" ' + OUT + '/><path d="M136 67 Q157 61 162 72 L147 76 L157 92 L137 81Z" fill="#c7373f" ' + OUT + '/><circle cx="140" cy="69" r="5" fill="#a82c34" ' + OUT + '/>') + braid;
}
for (const [id, hero] of Object.entries(HEROES)) {
    const source = hero.body();
    const torso = id === 'sindbad' ? '<!-- torso -->' : '<!-- tunic -->';
    const held = segment(source, '<!-- left arm', torso);
    const prop = held.match(/<g transform="rotate[^"]*">[\s\S]*?<\/g>/)?.[0];
    const body = source.slice(source.indexOf(torso)).replace(segment(source, '<!-- waving arm -->', '<!-- head -->'), '');
    const hair = id === 'yasmina' ? segment(source, '<!-- back hair', '<!-- legs -->') : '';
    layer('hero-' + id, hair + body);
    layer('hero-' + id + '-back', rearHero(id));
    layer('hero-' + id + '-side', sideHero(id));
    if (prop) layer('hero-' + id + '-prop', prop);
}
for (const person of arabic.people) {
    const look = person.look;
    const original = villagerBody(look);
    const bare = villagerBody({ ...look, prop: null });
    // The prop is a single insertion in the original artwork.
    if (look.prop) {
        let first = 0, last = 0;
        while (first < bare.length && original[first] === bare[first]) first++;
        while (last < bare.length - first && original[original.length - 1 - last] === bare[bare.length - 1 - last]) last++;
        layer('npc-' + person.id + '-prop', original.slice(first, original.length - last));
    }
    const torso = bare.slice(bare.indexOf('<path d="M70 130'));
    layer('npc-' + person.id, torso
        .replace(/<path d="M87 106[^>]*\/>/g, '')
        .replace(/<path d="M90 107\.2[^>]*\/>/g, '')
        .replace(/<path d="M94 114\.5[^>]*\/>/g, ''));
}
// Keep the original stone and basin; water is drawn and animated by the native scene.
layer('prop-fountain-base', `
  <ellipse cx="80" cy="112" rx="76" ry="16" fill="#000" opacity=".15"/>
  <path d="M8 88 Q8 118 80 118 Q152 118 152 88 Z" fill="#d9c4a0" ${OUT}/>
  <ellipse cx="80" cy="88" rx="72" ry="20" fill="#e8d7b8" ${OUT}/>
  <ellipse cx="80" cy="88" rx="60" ry="14" fill="#5cc6dd" ${OUT_THIN}/>
  <path d="M70 88 V50 H90 V88Z" fill="#e8d7b8" ${OUT}/>
  <ellipse cx="80" cy="50" rx="24" ry="8" fill="#e8d7b8" ${OUT}/>`, 160, 130);
const bird = hudhudBody();
const wing = bird.match(/<g class="wing">[\s\S]*?<\/g>/)[0];
layer('hudhud-wing', wing, 160, 140);
layer('hudhud', bird.replace(wing, '')
    .replace(/<ellipse cx="86" cy="134"[^>]*\/>/, '')
    .replace(/<path d="M72 106[^>]*\/>/, ''), 160, 140);

await mkdir(destination, { recursive: true });
const scratch = await mkdtemp(join(tmpdir(), 'sindibad-rigs-'));
const run = promisify(execFile);
try {
    const worker = async () => {
        while (layers.length) {
            const [id, svg] = layers.shift();
            const path = join(scratch, id + '.svg');
            await writeFile(path, svg);
            await run('inkscape', [path, '--export-filename=' + join(destination, id + '.png')]);
        }
    };
    await Promise.all(Array.from({ length: 4 }, worker));
} finally {
    await rm(scratch, { recursive: true, force: true });
}
