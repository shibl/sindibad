// The art island's pictures (web: core/studio/views-1…3.ts, art.ts, games.ts), exported for the native app by
// tools/import-quests.mjs art studio: app/src/main/resources/islands/art-pictures.json.
//
// The web draws them as SVG strings. Here each one becomes a plain list of shapes — an SVG path `d` (rects, circles
// and ellipses turned into paths), its fill and stroke, a 2D matrix — and texts, with what the games need kept as
// tags: the «أتعلّم» spots (data-spot, their hit box and where the found name shows), the parts to colour
// (data-region), the outlines a collage piece is glued into (data-slot) and the stages of a craft (data-from /
// data-until). The app draws them with Compose (ui/art/ArtPicture.kt): no SVG, no HTML. Nothing is drawn by hand.
// The island's own game tables (paint colours, mixes, rhythm tiles, clay marks) are read from games.js itself.
import { readFile, writeFile } from 'node:fs/promises';
import vm from 'node:vm';

const W = '../../Web/';
const r3 = x => Math.round(x * 1000) / 1000;
const compact = o => Object.fromEntries(Object.entries(o).filter(([, v]) => v !== undefined && v !== null && v !== false));

const NAMED = { white: '#ffffff', black: '#000000' };
function color(c) {
    if (c == null) return undefined;
    c = c.trim();
    if (c === 'none' || c === 'transparent') return 'none';
    if (NAMED[c]) return NAMED[c];
    const u = /^url\(#([\w-]+)\)$/.exec(c);
    if (u) return `url:${u[1]}`;
    const m = /^#([0-9a-f]{3}|[0-9a-f]{6}|[0-9a-f]{8})$/i.exec(c);
    if (m) return '#' + (m[1].length === 3 ? [...m[1]].map(x => x + x).join('') : m[1]).toLowerCase();
    const a = /^rgba\((\d+),\s*(\d+),\s*(\d+),\s*([\d.]+)\)$/.exec(c);
    if (a) return '#' + [a[1], a[2], a[3]].map(v => Number(v).toString(16).padStart(2, '0')).join('') + Math.round(Number(a[4]) * 255).toString(16).padStart(2, '0');
    throw new Error(`colour "${c}"`);
}
const mul = (a, b) => [a[0] * b[0] + a[2] * b[1], a[1] * b[0] + a[3] * b[1], a[0] * b[2] + a[2] * b[3], a[1] * b[2] + a[3] * b[3],
    a[0] * b[4] + a[2] * b[5] + a[4], a[1] * b[4] + a[3] * b[5] + a[5]];
const I = [1, 0, 0, 1, 0, 0];
function transformOf(s) {
    if (!s) return I;
    let m = I;
    for (const [, fn, args] of s.matchAll(/(\w+)\(([^)]*)\)/g)) {
        const a = args.split(/[\s,]+/).filter(Boolean).map(Number);
        if (fn === 'rotate') {
            const r = a[0] * Math.PI / 180, cx = a[1] ?? 0, cy = a[2] ?? 0, c = Math.cos(r), sn = Math.sin(r);
            m = mul(m, [c, sn, -sn, c, cx - c * cx + sn * cy, cy - sn * cx - c * cy]);
        } else if (fn === 'translate') m = mul(m, [1, 0, 0, 1, a[0], a[1] ?? 0]);
        else if (fn === 'scale') m = mul(m, [a[0], 0, 0, a[1] ?? a[0], 0, 0]);
        else throw new Error(`transform ${fn}`);
    }
    return m;
}
const attrs = tag => Object.fromEntries([...tag.matchAll(/([\w:-]+)="([^"]*)"/g)].map(m => [m[1], m[2]]));
const unescape = s => s.replace(/&nbsp;/g, ' ').replace(/&lt;/g, '<').replace(/&gt;/g, '>').replace(/&quot;/g, '"').replace(/&amp;/g, '&');
// What CSS gives the island's classes (style.css: .sv-t, .sv-emo, .sv-lab, .lx-hit, .sg-hole__…).
const INK = '#3b2414';
const INHERITED = ['fill', 'stroke', 'stroke-width', 'stroke-linecap', 'stroke-linejoin', 'stroke-dasharray', 'fill-rule', 'fill-opacity'];

/**
 * An SVG string → { w, h, shapes, patterns }. `w`/`h` are the root viewBox's size (its origin must be 0 0).
 * A shape: { d, f, s, w, cap, join, dash, eo, o, m, + tags }; a text: { t, x, y, size, bold, italic, anchor, f, kind, m, + tags }.
 * Tags: spot, region, slot, part ('hit' | 'fill' | 'art' | 'line' of a collage hole), from, until.
 */
export function shapesOf(svg) {
    const out = [], patterns = {};
    let w, h, depth = 0;
    const stack = [{ m: I, style: { fill: '#000000' }, o: 1, tags: {}, into: out }];
    const re = /<(\/?)([\w]+)([^>]*?)(\/?)>|([^<]+)/g;
    let pendingText = null;
    for (const m of svg.matchAll(re)) {
        const top = stack[stack.length - 1];
        if (m[5] != null) { if (pendingText) pendingText.t += m[5]; continue; }
        const [tag, close, name, , self] = m;
        if (close) {
            if (name === 'text' && pendingText) {
                pendingText.t = unescape(pendingText.t).trim();
                if (pendingText.t || pendingText.kind === 'lab') top.into.push(compact(pendingText));
                pendingText = null; continue;
            }
            if (['svg', 'g', 'pattern', 'defs'].includes(name)) stack.pop();
            continue;
        }
        const a = attrs(tag);
        if (a.style) for (const [k, v] of a.style.split(';').map(x => x.split(':').map(y => y.trim())).filter(x => x[0])) a[k] = v;
        if (name === 'animateTransform' || name === 'title' || name === 'desc') continue;
        const style = { ...top.style };
        for (const k of INHERITED) if (a[k] != null) style[k] = a[k];
        const cls = (a.class || '').split(/\s+/).filter(Boolean);
        const tags = { ...top.tags };
        if (a['data-spot']) tags.spot = a['data-spot'];
        if (a['data-region']) tags.region = a['data-region'];
        if (a['data-slot']) tags.slot = a['data-slot'];
        if (a['data-from'] != null) tags.from = Number(a['data-from']);
        if (a['data-until'] != null) tags.until = Number(a['data-until']);
        if (cls.includes('sg-hole__fill')) tags.part = 'fill';
        if (cls.includes('sg-hole__art')) tags.part = 'art';
        if (cls.includes('sg-hole__line')) { tags.part = 'line'; Object.assign(style, { fill: '#ffffff73', stroke: INK, 'stroke-width': '2', 'stroke-dasharray': '5 4' }); }
        if (cls.includes('lx-hit')) tags.part = 'hit';
        const o = top.o * (a.opacity != null ? Number(a.opacity) : 1);
        if (name === 'svg') {
            const vb = (a.viewBox || `0 0 ${a.width} ${a.height}`).split(/[\s,]+/).map(Number);
            if (depth++ === 0) {
                if (vb[0] || vb[1]) throw new Error('viewBox origin');
                [w, h] = [vb[2], vb[3]];
                stack.push({ ...top, style, tags, o });
            } else {
                const sw = Number(a.width ?? vb[2]), sh = Number(a.height ?? vb[3]);
                const mm = mul(top.m, [sw / vb[2], 0, 0, sh / vb[3], Number(a.x ?? 0) - vb[0] * sw / vb[2], Number(a.y ?? 0) - vb[1] * sh / vb[3]]);
                stack.push({ ...top, m: mm, style, tags, o });
            }
            continue;
        }
        if (name === 'defs') { stack.push({ ...top }); continue; }
        if (name === 'pattern') {
            if (a.patternUnits !== 'userSpaceOnUse') throw new Error('pattern units');
            const p = { w: Number(a.width), h: Number(a.height), shapes: [] };
            patterns[a.id] = p;
            stack.push({ m: I, style: { fill: '#000000' }, o: 1, tags: {}, into: p.shapes });
            continue;
        }
        if (name === 'g') { if (!self) stack.push({ ...top, m: mul(top.m, transformOf(a.transform)), style, tags, o }); continue; }
        const mm = mul(top.m, transformOf(a.transform));
        const mat = mm.every((v, i) => Math.abs(v - I[i]) < 1e-9) ? undefined : mm.map(r3);
        if (name === 'text') {
            const kind = cls.includes('sv-lab') ? 'lab' : cls.includes('sv-emo') ? 'emo' : cls.includes('sv-t') ? 't' : undefined;
            const size = Number(a['font-size'] ?? (kind === 'lab' ? 13 : kind === 't' ? (cls.includes('sv-small') ? 10 : 12) : 16));
            pendingText = { t: '', x: Number(a.x ?? 0), y: Number(a.y ?? 0), size, kind,
                bold: kind === 'lab' || kind === 't' || Number(a['font-weight']) >= 600 || a['font-weight'] === 'bold',
                italic: a['font-style'] === 'italic',
                anchor: kind || a['text-anchor'] === 'middle' ? undefined : 'start',
                f: kind === 'lab' ? '#6a3fb0' : kind === 't' ? (cls.includes('sv-t--red') ? '#c7373f' : INK) : color(style.fill),
                o: o === 1 ? undefined : o, m: mat, ...tags };
            if (self) { pendingText = null; }
            continue;
        }
        let d;
        if (name === 'rect') {
            const x = +(a.x ?? 0), y = +(a.y ?? 0), rw = +a.width, rh = +a.height;
            let rx = a.rx != null ? +a.rx : a.ry != null ? +a.ry : 0, ry = a.ry != null ? +a.ry : rx;
            rx = Math.min(rx, rw / 2); ry = Math.min(ry, rh / 2);
            d = rx || ry ? `M${x + rx},${y}h${rw - 2 * rx}a${rx},${ry} 0 0 1 ${rx},${ry}v${rh - 2 * ry}a${rx},${ry} 0 0 1 ${-rx},${ry}h${-(rw - 2 * rx)}a${rx},${ry} 0 0 1 ${-rx},${-ry}v${-(rh - 2 * ry)}a${rx},${ry} 0 0 1 ${rx},${-ry}z`
                : `M${x},${y}h${rw}v${rh}h${-rw}z`;
        } else if (name === 'circle' || name === 'ellipse') {
            const cx = +(a.cx ?? 0), cy = +(a.cy ?? 0), rx = +(a.r ?? a.rx), ry = +(a.r ?? a.ry);
            d = `M${cx - rx},${cy}a${rx},${ry} 0 1,0 ${2 * rx},0a${rx},${ry} 0 1,0 ${-2 * rx},0z`;
        } else if (name === 'path') d = a.d;
        else if (name === 'line') d = `M${a.x1},${a.y1}L${a.x2},${a.y2}`;
        else if (name === 'polygon' || name === 'polyline') { const p = a.points.trim().split(/[\s,]+/).map(Number); d = 'M' + p.reduce((s, v, i) => s + (i % 2 ? `,${v}` : `${i ? 'L' : ''}${v}`), '') + (name === 'polygon' ? 'z' : ''); }
        else throw new Error(`element <${name}>`);
        const fill = color(style.fill), stroke = color(style.stroke);
        const sw = Number(style['stroke-width'] ?? 1);
        const fo = style['fill-opacity'] != null ? Number(style['fill-opacity']) : 1;
        top.into.push(compact({
            d, f: fill === 'none' ? undefined : fill, fo: fo === 1 ? undefined : fo,
            s: stroke === 'none' || stroke == null || sw === 0 ? undefined : stroke, w: stroke && stroke !== 'none' && sw !== 1 ? sw : undefined,
            cap: style['stroke-linecap'], join: style['stroke-linejoin'],
            dash: style['stroke-dasharray'] && style['stroke-dasharray'] !== 'none' ? style['stroke-dasharray'].split(/[\s,]+/).map(Number) : undefined,
            eo: style['fill-rule'] === 'evenodd', o: o === 1 ? undefined : r3(o), m: mat, ...tags,
        }));
    }
    if (w == null) { w = 0; h = 0; }
    return compact({ w, h, shapes: out, patterns: Object.keys(patterns).length ? patterns : undefined });
}

/** A table defined as `const NAME = {...};` in a built web module (not exported there), read as data. */
async function constOf(file, name) {
    const src = await readFile(new URL(W + file, import.meta.url), 'utf8');
    const m = src.match(new RegExp(`^const ${name} = ([\\s\\S]*?);$`, 'm'));
    if (!m) throw new Error(`${file}: no const ${name}`);
    return vm.runInNewContext(`(${m[1]})`, {});
}

export async function exportArt(book, directory, iconSvgs = {}) {
    const { VIEWS, PIECES, STAGES } = await import(W + 'core/studio/views.js');
    const { ART, LESSON_ART } = await import(W + 'core/studio/art.js');
    const { COLORS, TILES } = await import(W + 'core/studio/games.js');
    const steps = book.QUESTS.flatMap(q => q.steps);
    // Each picture as its step draws it (a view used twice must draw the same).
    const views = {};
    for (const st of steps) {
        const name = st.kind === 'choice' ? st.pic : st.view;
        if (!name || name === 'art') continue;
        if (!VIEWS[name]) throw new Error(`no view ${name}`);
        const pic = shapesOf(VIEWS[name].html(st));
        if (views[name] && JSON.stringify(views[name]) !== JSON.stringify(pic)) throw new Error(`view ${name} differs between steps`);
        views[name] = pic;
    }
    const arts = Object.fromEntries(Object.entries(ART).map(([k, shapes]) => [k, shapes.map(s => compact({
        d: s.d, f: s.f ? color(s.f) : undefined, s: s.s ? color(s.s) : undefined, w: s.s ? s.w : undefined, cap: s.s ? 'round' : undefined, join: s.s ? 'round' : undefined, o: s.o,
    }))]));
    const pieces = Object.fromEntries(Object.entries(PIECES).map(([v, ps]) => [v, Object.entries(ps).map(([id, p]) => compact({
        id, label: p.label, say: p.say, box: p.box,
        shapes: shapesOf(`<svg viewBox="0 0 ${p.box[2]} ${p.box[3]}"><g transform="translate(${-p.box[0]} ${-p.box[1]})">${p.art}</g></svg>`).shapes,
    }))]));
    const stages = Object.fromEntries(Object.entries(STAGES).map(([k, list]) => [k, list.map(s => compact({
        sheet: shapesOf(`<svg viewBox="0 0 200 200">${s.sheet}</svg>`).shapes, say: s.say,
        lines: s.lines?.map(l => compact({ d: l.d, ok: !!l.ok })),
    }))]));
    const tiles = Object.fromEntries(Object.entries(TILES).map(([k, t]) => [k, shapesOf(`<svg viewBox="0 0 40 40">${t}</svg>`).shapes]));
    const marks = await constOf('core/studio/games.js', 'MARKS');
    const toolIcons = await constOf('core/studio/games.js', 'TOOL_ICON');
    const mix = await constOf('core/studio/games.js', 'MIX');
    const mud = (await readFile(new URL(W + 'core/studio/games.js', import.meta.url), 'utf8')).match(/^const MUD = '(#[0-9a-f]{6})';$/m)[1];
    const colors = Object.entries(COLORS).map(([id, c]) => compact({ id, c: color(c.c), name: c.name, icon: c.icon, tags: c.tags }));
    for (const st of steps) {
        if (st.kind === 'collage' && !pieces[st.view]) throw new Error(`no pieces for ${st.view}`);
        if (st.kind === 'pattern') for (const t of [...st.seq, ...(st.extra || [])]) if (!tiles[t]) throw new Error(`no tile ${t}`);
        if (st.kind === 'gallery') for (const f of st.frames) if (!arts[f.art]) throw new Error(`no art ${f.art}`);
        if (st.kind === 'press') for (const t of st.tasks) if (!marks[t.tool]) throw new Error(`no mark ${t.tool}`);
    }
    const icons = Object.fromEntries(Object.entries(iconSvgs).map(([k, svg]) => [k, shapesOf(svg)]));
    const out = { views, arts, lessonArt: LESSON_ART, pieces, stages, tiles, marks, toolIcons, icons, colors, mix, mud };
    await writeFile(new URL('art-pictures.json', directory), JSON.stringify(out) + '\n');
}
