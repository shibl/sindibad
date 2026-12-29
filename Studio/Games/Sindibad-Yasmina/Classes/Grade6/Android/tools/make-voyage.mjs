#!/usr/bin/env node
// Builds the models of the voyage to Arwad, all in code, as assets/models/sea/{ship,arwad,dolphin,skyline}.glb:
//   node tools/make-voyage.mjs
// They follow the 2D pictures: the ship is ships/crew.png, Arwad is islands/port.png, the skyline is opening/skyline-day.png.
// Made for phones with 4 GB: few triangles, one mesh for each moving part, colours and soft shadows in the vertices, so
// no textures and no shadows to draw. The ship points to +x, y is up; one unit is about one metre.
import fs from 'node:fs';
import { fileURLToPath } from 'node:url';
import * as THREE from '../../Web/vendor/three/three.module.min.js';

const out = fileURLToPath(new URL('../app/src/main/assets/models/sea/', import.meta.url));
const V = (x, y, z) => new THREE.Vector3(x, y, z);
const { PI, sin, cos, min, max, abs, sqrt, hypot } = Math;
const mix = (a, b, t) => a + (b - a) * t;
const ease = (a, b, x) => { const t = min(1, max(0, (x - a) / (b - a))); return t * t * (3 - 2 * t); };
let seed = 7;
const random = () => (seed = (seed * 16807) % 2147483647) / 2147483647;
const shade = (hex, k) => new THREE.Color(hex).multiplyScalar(k);

// ---------- One mesh of many coloured shapes ----------

class Kit {
  tris = []; glow = [];
  /** A three.js geometry: placed by position, rotation, scale. `colour` may depend on the point. */
  add(geometry, colour, { p = [0, 0, 0], r = [0, 0, 0], s = [1, 1, 1], at: fixed, glow = false } = {}) {
    const g = geometry.index ? geometry.toNonIndexed() : geometry;
    const place = fixed ?? new THREE.Matrix4().compose(V(...p), new THREE.Quaternion().setFromEuler(new THREE.Euler(...r)), V(...(Array.isArray(s) ? s : [s, s, s])));
    const turn = new THREE.Matrix3().getNormalMatrix(place);
    const flip = place.determinant() < 0;
    const { position, normal } = g.attributes;
    for (let i = 0; i < position.count; i += 3) {
      const corner = [0, 1, 2].map(k => {
        const at = V().fromBufferAttribute(position, i + k).applyMatrix4(place);
        return { at, n: V().fromBufferAttribute(normal, i + k).applyMatrix3(turn).normalize(), c: typeof colour === 'function' ? new THREE.Color(colour(at)) : new THREE.Color(colour) };
      });
      if (V().crossVectors(corner[1].at.clone().sub(corner[0].at), corner[2].at.clone().sub(corner[0].at)).lengthSq() < 1e-12) continue;
      (glow ? this.glow : this.tris).push(flip ? [corner[0], corner[2], corner[1]] : corner);
    }
    return this;
  }
  box(w, h, d, colour, p, o = {}) { return this.add(new THREE.BoxGeometry(w, h, d), colour, { p, ...o }); }
  cyl(top, bottom, h, colour, p, o = {}) { return this.add(new THREE.CylinderGeometry(top, bottom, h, o.n ?? 10, 1), colour, { p, ...o }); }
  ball(r, colour, p, o = {}) { return this.add(new THREE.SphereGeometry(r, o.n ?? 12, o.m ?? 8), colour, { p, ...o }); }
  /** A surface through rows of points, smooth along both ways; `both` shows its other side too. */
  sheet(rows, colour, { flip = false, both = false, glow = false } = {}) {
    const w = rows[0].length, at = rows.flat(), index = [];
    for (let i = 0; i + 1 < rows.length; i++) for (let j = 0; j + 1 < w; j++) {
      const a = i * w + j, b = a + 1, c = a + w, d = c + 1;
      index.push(...(flip ? [a, c, b, b, c, d] : [a, b, c, b, d, c]));
    }
    const g = new THREE.BufferGeometry();
    g.setAttribute('position', new THREE.Float32BufferAttribute(at.flatMap(p => [p.x, p.y, p.z]), 3));
    g.setIndex(index);
    g.computeVertexNormals();
    this.add(g, colour, { glow });
    if (both) this.sheet(rows, colour, { flip: !flip, glow });
    return this;
  }
  /** A round bar along points; its radius may change on the way. */
  tube(points, radius, colour, n = 6, o = {}) {
    const rows = points.map((p, i) => {
      const along = points[min(i + 1, points.length - 1)].clone().sub(points[max(i - 1, 0)]).normalize();
      const side = V().crossVectors(along, abs(along.y) > .9 ? V(0, 0, 1) : V(0, 1, 0)).normalize();
      const up = V().crossVectors(side, along);
      const r = typeof radius === 'function' ? radius(i / (points.length - 1)) : radius;
      return Array.from({ length: n + 1 }, (_, k) => p.clone().addScaledVector(side, r * cos(2 * PI * k / n)).addScaledVector(up, r * sin(2 * PI * k / n)));
    });
    return this.sheet(rows, colour, o);
  }
}
const line = (a, b, n = 2, sag = 0) => Array.from({ length: n }, (_, i) => { const t = i / (n - 1); return a.clone().lerp(b, t).add(V(0, -sag * 4 * t * (1 - t), 0)); });
/** Flat shape from outline points, a little thick. */
const plate = (outline, depth) => new THREE.ExtrudeGeometry(new THREE.Shape(outline.map(p => new THREE.Vector2(...p))), { depth, bevelEnabled: false });
const arch = (w, h, depth) => plate([[-w / 2, 0], [w / 2, 0], ...Array.from({ length: 7 }, (_, i) => [w / 2 * cos(PI * i / 6), h - w / 2 + w / 2 * sin(PI * i / 6)])], depth);

// ---------- Soft shadows in the corners, painted into the colours ----------

function soften(kits, { reach = 1.1, cell = .07, dark = .42, ground = null } = {}) {
  const solid = new Set();
  const key = (x, y, z) => (Math.round(x / cell) + 512) * 1048576 + (Math.round(y / cell) + 512) * 1024 + Math.round(z / cell) + 512;
  for (const t of kits.flatMap(k => k.tris)) {
    const [a, b, c] = t.map(v => v.at);
    const n = Math.ceil(max(a.distanceTo(b), a.distanceTo(c), b.distanceTo(c)) / cell * 1.5) + 1;
    for (let i = 0; i <= n; i++) for (let j = 0; j <= n - i; j++) {
      const u = i / n, v = j / n, w = 1 - u - v;
      solid.add(key(a.x * w + b.x * u + c.x * v, a.y * w + b.y * u + c.y * v, a.z * w + b.z * u + c.z * v));
    }
  }
  const rays = Array.from({ length: 36 }, (_, i) => { const y = .22 + .78 * (i + .5) / 36, r = sqrt(1 - y * y), a = i * 2.39996; return V(r * cos(a), y, r * sin(a)); });
  const seen = new Map();
  for (const v of kits.flatMap(k => k.tris).flat()) {
    const id = [v.at.x, v.at.y, v.at.z, v.n.x, v.n.y, v.n.z].map(x => x.toFixed(2)).join();
    if (!seen.has(id)) {
      const turn = new THREE.Quaternion().setFromUnitVectors(V(0, 1, 0), v.n);
      let open = 0, all = 0;
      for (const ray of rays) {
        const d = ray.clone().applyQuaternion(turn), weight = ray.y;
        let light = 1;
        for (let s = cell * 2.4; s < reach; s += cell) {
          const x = v.at.x + v.n.x * cell + d.x * s, y = v.at.y + v.n.y * cell + d.y * s, z = v.at.z + v.n.z * cell + d.z * s;
          if (solid.has(key(x, y, z)) || (ground != null && y < ground)) { light = (s / reach) ** 1.3; break; }
        }
        open += light * weight; all += weight;
      }
      seen.set(id, open / all);
    }
    v.c.multiplyScalar(mix(dark, 1.04, seen.get(id) ** 1.1));
  }
}

// ---------- The file ----------

function write(name, parts) {
  const chunks = [], views = [], accessors = [], nodes = [], meshes = [];
  let size = 0;
  const pack = (data, target, type, kind, count, extra = {}) => {
    const bytes = Buffer.from(data.buffer);
    const gap = (4 - size % 4) % 4;
    chunks.push(Buffer.alloc(gap), bytes);
    views.push({ buffer: 0, byteOffset: size + gap, byteLength: bytes.length, target });
    size += gap + bytes.length;
    accessors.push({ bufferView: views.length - 1, componentType: kind, count, type, ...extra });
    return accessors.length - 1;
  };
  let triangles = 0;
  for (const { id, kit, at = [0, 0, 0] } of parts) {
    const primitives = [];
    for (const [tris, material] of [[kit.tris, 0], [kit.glow, 1]]) {
      if (!tris.length) continue;
      triangles += tris.length;
      const seen = new Map(), xyz = [], n = [], rgb = [], index = [];
      for (const v of tris.flat()) {
        const p = [v.at.x - at[0], v.at.y - at[1], v.at.z - at[2]], c = [v.c.r, v.c.g, v.c.b].map(x => Math.round(min(1, max(0, x)) * 65535));
        const k = [...p.map(x => x.toFixed(4)), ...v.n.toArray().map(x => x.toFixed(2)), ...c].join();
        if (!seen.has(k)) { seen.set(k, seen.size); xyz.push(...p); n.push(...v.n.toArray()); rgb.push(...c, 65535); }
        index.push(seen.get(k));
      }
      const edge = pick => [0, 1, 2].map(a => { let e = xyz[a]; for (let i = a; i < xyz.length; i += 3) e = pick(e, xyz[i]); return Math.fround(e); });
      primitives.push({ material, attributes: {
        POSITION: pack(new Float32Array(xyz), 34962, 'VEC3', 5126, seen.size, { min: edge(min), max: edge(max) }),
        NORMAL: pack(new Float32Array(n), 34962, 'VEC3', 5126, seen.size),
        COLOR_0: pack(new Uint16Array(rgb), 34962, 'VEC4', 5123, seen.size, { normalized: true }),
      }, indices: pack(new Uint16Array(index), 34963, 'SCALAR', 5123, index.length) });
      if (seen.size > 65535) throw new Error(`${id} is too large`);
    }
    meshes.push({ primitives });
    nodes.push({ name: id, mesh: meshes.length - 1, translation: at });
  }
  const look = (n, extra) => ({ name: n, pbrMetallicRoughness: { metallicFactor: 0, roughnessFactor: .9 }, ...extra });
  const json = Buffer.from(JSON.stringify({ asset: { version: '2.0', generator: 'make-voyage.mjs' }, extensionsUsed: ['KHR_materials_unlit'], scene: 0,
    scenes: [{ nodes: [nodes.length] }], nodes: [...nodes, { name, children: nodes.map((_, i) => i) }], meshes,
    materials: [look('paint', {}), look('glow', { extensions: { KHR_materials_unlit: {} } })],
    accessors, bufferViews: views, buffers: [{ byteLength: size + (4 - size % 4) % 4 }] }));
  const pad = (b, fill) => Buffer.concat([b, Buffer.alloc((4 - b.length % 4) % 4, fill)]);
  const head = (n, type) => { const b = Buffer.alloc(8); b.writeUInt32LE(n, 0); b.writeUInt32LE(type, 4); return b; };
  const j = pad(json, 0x20), b = pad(Buffer.concat(chunks), 0);
  const top = Buffer.alloc(12); top.writeUInt32LE(0x46546C67, 0); top.writeUInt32LE(2, 4); top.writeUInt32LE(28 + j.length + b.length, 8);
  fs.writeFileSync(`${out}${name}.glb`, Buffer.concat([top, head(j.length, 0x4E4F534A), j, head(b.length, 0x004E4942), b]));
  console.log(`${name}.glb ${triangles} triangles, ${Math.round((28 + j.length + b.length) / 1024)} KB`);
}

// ---------- The ship ----------

const WOOD = '#9a5527', DARK = '#5b2e14', TEAL = '#1fa79b', CREAM = '#fbf0d8', GOLD = '#f4b93c', PINK = '#d4517f', LIGHT = '#c98d52';
const beam = t => t < .45 ? mix(.66, 1.02, ease(0, .45, t)) : 1.02 * max(0, 1 - ((t - .45) / .55) ** 2.5) ** .8;
const sheer = t => 1.02 + .95 * max(0, (.34 - t) / .34) ** 2 + .82 * max(0, (t - .58) / .42) ** 2.1;
const keel = t => -.55 + 1.75 * max(0, (t - .68) / .32) ** 2 + .3 * max(0, (.14 - t) / .14) ** 1.6;
/** A point of the hull: t from stern to bow, v from keel to rail. */
function hull(t, v, side = 1, off = 0) {
  const lift = sheer(t) - keel(t);
  return V(-3.1 + 6.4 * t - .28 * v * (1 - t) ** 5, keel(t) + lift * v, side * (beam(t) * sin(PI / 2 * min(1, max(0, v)) ** .6) + off));
}
const width = (t, y) => abs(hull(t, (y - keel(t)) / (sheer(t) - keel(t))).z);
const span = (a, b, n) => Array.from({ length: n + 1 }, (_, i) => mix(a, b, i / n));

/**
 * The sail: hung from the yard, drawn together at its lower corner, full of wind, on the side of the mast that is seen when
 * the ship sails west, as it does to Arwad. SailLettering.kt has the same shape.
 */
const FORE = V(2.6, 3.25, 0), AFT = V(-2.55, 5.15, 0), CLEW = V(-.85, 1.75, 0), WIND = .62;
function sailAt(s, v) {
  const p = FORE.clone().lerp(AFT, s).add(V(0, .3 * sin(PI * s), 0)).lerp(CLEW, v);
  return V(p.x, p.y, bulge(p.x, p.y));
}
function bulge(x, y) {
  const area = (AFT.x - FORE.x) * (CLEW.y - FORE.y) - (CLEW.x - FORE.x) * (AFT.y - FORE.y);
  const b = ((x - FORE.x) * (CLEW.y - FORE.y) - (CLEW.x - FORE.x) * (y - FORE.y)) / area;
  const c = ((AFT.x - FORE.x) * (y - FORE.y) - (x - FORE.x) * (AFT.y - FORE.y)) / area;
  return -(.1 + WIND * max(0, 27 * b * max(0, c) * (1 - b - c)) ** .75);
}

function ship() {
  const k = new Kit(), along = span(0, 1, 26);
  const planks = [0, .14, .27, .39, .5, .6, .7, .8], browns = ['#6d3817', '#7a4019', '#86481d', '#8f4e21', '#9a5626', '#92511f', '#a05c2a'];
  for (const side of [1, -1]) {
    const o = { flip: side > 0 };
    planks.slice(0, -1).forEach((v, i) => {
      k.sheet(along.map(t => [hull(t, v, side, 0), hull(t, v, side, .035), hull(t, planks[i + 1], side, .008)]), browns[i], o);
    });
    k.sheet(along.map(t => [hull(t, .8, side, .02), hull(t, 1, side, .02)]), TEAL, o);
    k.tube(along.map(t => hull(t, .8, side, .03)), .032, GOLD, 5);
    k.tube(along.map(t => hull(t, 1, side, .01).add(V(0, .03, 0))), .065, DARK, 6);
    const zig = span(.03, .95, 44).map((t, i) => hull(t, i % 2 ? .97 : .85, side, .04));
    k.tube(zig, .022, '#fff8ea', 3);
    k.sheet(along.map(t => [hull(t, .35, side, -.07), hull(t, 1, side, -.05)]), '#7d441f', { flip: side < 0 });
    for (const t of [.27, .36, .45, .54, .63, .72]) k.box(.09, sheer(t) - .62, .06, '#6b3817', [hull(t, 1).x, (sheer(t) + .62) / 2, side * (width(t, .95) - .12)]);
    for (const t of [.085, .185]) { // the cabin's lit windows, as in the picture
      const at = hull(t, .56, side, .05), turn = side > 0 ? -.12 : .12;
      k.box(.4, .3, .05, DARK, at.toArray(), { r: [side * -.12, turn, 0] });
      k.box(.3, .2, .06, '#ffcf57', at.clone().add(V(0, 0, side * .008)).toArray(), { r: [side * -.12, turn, 0], glow: true });
      k.box(.03, .2, .075, DARK, at.toArray(), { r: [side * -.12, turn, 0] });
    }
  }
  // The stern: a carved board with a gold star, and the rudder.
  k.sheet(span(0, 1, 8).map(v => span(-1, 1, 6).map(z => { const p = hull(0, v); return V(p.x, p.y, p.z * z); })), v => v.y > 1.62 ? TEAL : '#8a4a20', { both: true });
  for (const a of [0, PI / 4]) k.box(.05, .36, .36, GOLD, [-3.36, 1.28, 0], { r: [a, 0, 0] });
  k.box(.3, 1.5, .08, DARK, [-3.42, .2, 0]);
  // Decks, plank by plank.
  const deck = (a, b, y, n) => { for (let i = 0; i < n; i++) k.sheet(span(a, b, 12).map(t => [0, 1].map(e => V(hull(t, 1).x, y, (width(t, y) - .04) * (2 * (i + e * .97) / n - 1)))), [LIGHT, '#bd8147', '#d29a5f'][i % 3]); };
  deck(.13, .86, .62, 9); deck(.004, .2, 1.24, 7); deck(.8, .97, 1.2, 5);
  k.box(.07, .66, 1.72, '#8a4a20', [hull(.2, 1).x, .92, 0]).box(.09, .5, .36, DARK, [hull(.2, 1).x + .02, .87, 0]);
  k.box(.07, .6, width(.8, 1) * 1.9, '#8a4a20', [hull(.8, 1).x, .9, 0]);
  for (const x of [-.95, .35]) k.box(.3, .07, 1.9, '#b87a40', [x, .9, 0]);
  // The curled prow.
  const curl = Array.from({ length: 15 }, (_, i) => { const a = -.75 + i * .36, r = .36 - i * .0165; return V(3.36 + r * sin(a), 2.12 - r * cos(a), 0); });
  k.tube([V(2.95, 1.42, 0), V(3.12, 1.66, 0), ...curl], t => mix(.1, .035, t), DARK, 6);
  // Mast, yard, sail and ropes.
  const top = V(-.12, 6.05, 0);
  k.tube(line(V(-.35, .3, 0), top, 4), t => mix(.115, .07, t), '#74401d', 8).ball(.13, GOLD, top.toArray());
  const yard = span(-.05, 1.05, 12).map(s => FORE.clone().lerp(AFT, s).add(V(0, .3 * sin(PI * min(1, max(0, s))) + .02, -.06)));
  k.tube(yard, t => mix(.055, .095, sin(PI * t)), WOOD, 7);
  for (const s of [.52, .56, .6]) { const p = sailAt(s, 0); k.add(new THREE.TorusGeometry(.12, .022, 4, 9), '#d9bd8a', { p: [p.x, p.y + .02, -.03], r: [PI / 2, .35, 0] }); }
  const cloth = [...span(0, 1, 14)].map(s => span(0, .985, 9).map(v => sailAt(s, v)));
  const paint = p => { const low = ease(1.6, 5, p.y); return new THREE.Color('#ecd7ae').lerp(new THREE.Color('#fff6e2'), low); };
  k.sheet(cloth, paint, { both: true });
  for (const s of [.2, .4, .6, .8]) k.tube(span(0, .98, 9).map(v => sailAt(s, v)), .034, '#d9b878', 4);
  for (const s of [0, 1]) k.tube(span(0, 1, 7).map(v => sailAt(s, v)), .03, '#c8a566', 5);
  const patch = (e) => [[1.62, 3.12], [2.02, 3.3]].map(([x, y]) => [0, 1].map(i => { const px = x - i * .16, py = y + i * .34; return V(px, py, bulge(px, py) + e); }));
  k.sheet(patch(.05), '#d9b878', { both: true }).sheet(patch(-.05), '#d9b878', { both: true });
  const rope = (a, b, sag = 0) => k.tube(line(a, b, sag ? 6 : 2, sag), .017, '#8d7350', 3);
  rope(top, V(3.05, 1.62, 0)); rope(AFT, V(-3.05, 2.1, 0), .12); rope(V(CLEW.x, CLEW.y, -.1), V(-2.3, 1.3, -.35), .06);
  for (const side of [1, -1]) for (const t of [.33, .43, .53]) rope(V(-.16, 5.55, 0), hull(t, 1, side).add(V(0, .05, 0)));
  // The stern lantern.
  k.tube([V(-3.12, 1.9, 0), V(-3.2, 2.5, 0), V(-3.16, 2.72, 0)], .045, DARK, 6);
  k.cyl(.17, .13, .06, DARK, [-3.16, 2.74, 0], { n: 6 }).cyl(.14, .14, .3, '#ffe59a', [-3.16, 2.92, 0], { n: 6, glow: true });
  for (let i = 0; i < 6; i++) k.box(.025, .32, .025, DARK, [-3.16 + .15 * sin(i * PI / 3), 2.92, .15 * cos(i * PI / 3)]);
  k.cyl(.03, .22, .16, DARK, [-3.16, 3.15, 0], { n: 6 }).ball(.045, GOLD, [-3.16, 3.25, 0], { n: 6, m: 4 });
  // What a trading dhow carries.
  const crate = (x, z, s, turn, y = .62) => { k.box(s, s, s, '#c98f55', [x, y + s / 2, z], { r: [0, turn, 0] }); for (const h of [.12, .88]) k.box(s * 1.05, s * .12, s * 1.05, '#9a6230', [x, y + s * h, z], { r: [0, turn, 0] }); };
  crate(-1.45, .42, .46, .2); crate(-1.4, -.45, .4, -.3); crate(-1.43, .4, .3, .7, 1.08);
  const barrel = (x, z) => { k.add(new THREE.LatheGeometry([[0, 0], [.17, 0], [.215, .14], [.225, .25], [.215, .36], [.17, .5], [0, .5]].map(p => new THREE.Vector2(...p)), 10), '#a5672f', { p: [x, .62, z] }); for (const h of [.13, .37]) k.cyl(.228, .228, .035, '#4b4a4a', [x, .62 + h, z]); };
  barrel(-1.95, .3); barrel(-1.92, -.25);
  const jar = (x, z, c) => k.add(new THREE.LatheGeometry([[0, 0], [.07, 0], [.17, .2], [.18, .32], [.08, .45], [.07, .52], [.11, .56], [.05, .56]].map(p => new THREE.Vector2(...p)), 10), c, { p: [x, .62, z] });
  jar(.02, .62, '#cf7547'); jar(.32, .66, '#d98a56'); jar(.1, -.66, '#c86a3f');
  k.ball(.24, '#e6d2a4', [-.62, .75, -.55], { s: [1, .75, .85] }).ball(.2, '#dcc48f', [-.95, .73, -.6], { s: [1, .7, .9] });
  k.cyl(.24, .17, .2, '#b98546', [-.62, .72, .6]);
  for (const [x, z] of [[-.7, .55], [-.55, .54], [-.62, .68], [-.6, .6]]) k.ball(.085, '#f59331', [x, .85 + (x === -.6 ? .08 : 0), z], { n: 7, m: 5 });
  for (const y of [.65, .71]) k.add(new THREE.TorusGeometry(.17, .035, 4, 10), '#d9bd8a', { p: [2.05, y, .18], r: [PI / 2, 0, 0] });
  // The pennant streams from the masthead; it is its own part, so that it can flutter.
  const flag = new Kit();
  flag.sheet(span(0, 1, 9).map(t => [-1, 1].map(e => V(top.x - .05 - 1.45 * t, 5.75 + .08 * sin(t * 6) + e * .22 * (1 - t) + .06 * t, .11 * sin(t * 7.5) * t))), PINK, { both: true });
  soften([k], { reach: 1.3, dark: .4 });
  write('ship', [{ id: 'hull', kit: k }, { id: 'flag', kit: flag, at: [top.x, 5.75, 0] }]);
}

// ---------- Hudhud, on the bow ----------

function dolphin() {
  const k = new Kit(), back = '#4f8fc4', belly = '#eef7fb';
  const spine = t => V(1.05 - 2.1 * t, .16 * sin(PI * t) - .1 * t * t, 0);
  const round = [[0, .035], [.05, .07], [.11, .085], [.16, .15], [.24, .225], [.38, .275], [.52, .255], [.68, .175], [.84, .085], [1, .04]];
  k.sheet(round.map(([t, r]) => Array.from({ length: 13 }, (_, i) => { const a = 2 * PI * i / 12; return spine(t).add(V(0, r * 1.05 * cos(a), r * .9 * sin(a))); })), p => p.y < .16 * sin(PI * (1.05 - p.x) / 2.1) - .06 ? belly : back, { flip: true });
  const fin = (o, s, z) => k.sheet(o.map(row => row.map(([x, y]) => V(x, y, 0))), back, { both: true });
  fin([[[.12, .36], [-.32, .3]], [[-.08, .52], [-.3, .47]], [[-.28, .64], [-.31, .63]]]);
  for (const s of [1, -1]) {
    k.sheet([[V(.42, .02, s * .2), V(.18, -.02, s * .2)], [V(.24, -.18, s * .42), V(.1, -.17, s * .38)], [V(.05, -.28, s * .52), V(.03, -.27, s * .5)]], back, { both: true });
    k.sheet([[V(-.95, -.09, 0), V(-1.12, -.1, 0)], [V(-1.12, -.1, s * .22), V(-1.22, -.11, s * .2)], [V(-1.32, -.12, s * .42), V(-1.3, -.12, s * .38)]], back, { both: true });
    k.ball(.035, '#1d2b38', [.68, .13, s * .155], { n: 6, m: 5 }).ball(.012, '#ffffff', [.695, .145, s * .185], { n: 4, m: 3 });
  }
  write('dolphin', [{ id: 'dolphin', kit: k }]);
}

// ---------- Arwad: a stone town round its citadel, with a harbour ----------

const R = 4.2;
const STONE = '#ecd3a2', ROOF = '#ee7d56', DOOR = '#2f8fd0', LEAF = '#4fae4c';
const shore = a => 1 + .035 * sin(3 * a + 1) + .03 * sin(5 * a + 2.2) + .015 * sin(9 * a);

function house(k, x, z, turn, w, d, h, wall, roof, y) {
  const m = new THREE.Matrix4().makeRotationY(turn).setPosition(x, y, z);
  const put = (g, c, p = [0, 0, 0], r = [0, 0, 0], s = [1, 1, 1], glow) => k.add(g, c, { at: m.clone().multiply(new THREE.Matrix4().compose(V(...p), new THREE.Quaternion().setFromEuler(new THREE.Euler(...r)), V(...s))), glow });
  const box = (a, b, c, col, p, r) => put(new THREE.BoxGeometry(a, b, c), col, p, r);
  box(w, h, d, p => p.y < y + .12 ? shade(wall, .86) : wall, [0, h / 2, 0]);
  if (roof === 'tiles') put(new THREE.ConeGeometry(.78, h * .55, 4), ROOF, [0, h + h * .275, 0], [0, PI / 4, 0], [w * .98, 1, d * .98]);
  else if (roof === 'dome') put(new THREE.SphereGeometry(min(w, d) * .4, 12, 6, 0, 2 * PI, 0, PI / 2), '#fdfaf2', [0, h, 0]);
  if (roof !== 'tiles') for (const s of [1, -1]) { box(w + .05, .09, .06, shade(wall, .95), [0, h + .03, s * d / 2]); box(.06, .09, d + .05, shade(wall, .95), [s * w / 2, h + .03, 0]); }
  put(arch(.2, .36, .03), DOOR, [-w * .18, 0, d / 2]);
  put(arch(.12, .19, .03), '#6b4423', [w * .24, h * .5, d / 2]);
  box(.2, .03, .06, '#fff7e6', [w * .24, h * .5 - .015, d / 2 + .02]);
  if (h > .8) put(arch(.12, .19, .03), '#6b4423', [-w * .18, h * .62, d / 2]);
  for (const s of [1, -1]) put(arch(.12, .19, .03), '#6b4423', [s * w / 2 - (s < 0 ? .03 : 0), h * .52, -d * .1], [0, PI / 2, 0]);
}

function palm(k, x, z, y, h, lean) {
  const trunk = span(0, 1, 5).map(t => V(x + lean * t * t, y + h * t, z));
  k.tube(trunk, t => mix(.075, .045, t), '#a9743f', 6);
  const c = trunk.at(-1);
  for (let i = 0; i < 8; i++) {
    const a = i * PI / 4 + x, reach = .62 + .1 * (i % 2);
    k.sheet(span(0, 1, 4).map(t => [-1, 0, 1].map(e => { const w = .13 * sin(PI * min(1, t * .85 + .12)); return V(c.x + cos(a) * reach * t - sin(a) * w * e, c.y + .2 * sin(PI * t * .8) - .32 * t * t - abs(e) * .045, c.z + sin(a) * reach * t + cos(a) * w * e); })), i % 2 ? '#3f9f45' : '#5cbd52', { both: true });
  }
  for (let i = 0; i < 4; i++) k.ball(.045, '#b4622a', [c.x + .07 * cos(i * 1.6), c.y - .05, c.z + .07 * sin(i * 1.6)], { n: 5, m: 4 });
}

function person(k, x, y, z, coat, hat, turn, wave) {
  const m = new THREE.Matrix4().makeRotationY(turn).setPosition(x, y, z);
  const put = (g, c, p, r = [0, 0, 0]) => k.add(g, c, { at: m.clone().multiply(new THREE.Matrix4().compose(V(...p), new THREE.Quaternion().setFromEuler(new THREE.Euler(...r)), V(1, 1, 1))) });
  put(new THREE.CylinderGeometry(.055, .1, .27, 8), coat, [0, .135, 0]);
  put(new THREE.SphereGeometry(.078, 9, 7), '#d9a27a', [0, .335, 0]);
  if (hat === 'red') put(new THREE.CylinderGeometry(.045, .058, .075, 8), '#b8322f', [0, .425, 0]);
  else put(new THREE.SphereGeometry(.088, 9, 5, 0, 2 * PI, 0, PI * .56), hat, [0, .345, -.012]);
  for (const s of [1, -1]) { put(new THREE.SphereGeometry(.012, 5, 4), '#2b211d', [s * .028, .345, .072]); put(new THREE.CylinderGeometry(.02, .024, .16, 5), coat, [s * .1, wave && s > 0 ? .33 : .2, 0], [0, 0, wave && s > 0 ? -.35 : s * .4]); }
}

function boat(colour, trim) {
  const k = new Kit(), side = (t, v, s) => V(-.62 + 1.24 * t, .02 + .22 * v + .12 * v * (abs(2 * t - 1)) ** 2.4, s * .23 * v ** .5 * (1 - abs(2 * t - 1) ** 2.6) ** .7);
  const along = span(0, 1, 10);
  for (const s of [1, -1]) {
    k.sheet(along.map(t => [side(t, 0, s), side(t, .7, s), side(t, 1, s)]), colour, { flip: s > 0 });
    k.sheet(along.map(t => [side(t, .3, s * .8), side(t, 1, s * .9)]), '#a86b38', { flip: s < 0 });
    k.tube(along.map(t => side(t, 1, s)), .022, trim, 4);
  }
  k.sheet(along.map(t => [side(t, .4, -.85), side(t, .4, .85)]), '#c08a50', { flip: false });
  for (const x of [-.25, .2]) k.box(.09, .025, .4, '#d9a765', [x, .2, 0]);
  k.tube([V(-.05, .1, 0), V(-.03, .95, 0)], .022, '#7a451f', 5).tube([V(.32, .5, .02), V(-.35, 1.05, .02)], .035, CREAM, 6);
  return k;
}

function arwad() {
  const k = new Kit();
  // The island: rock under the water, a beach, a stone quay round the town and a grassy hill for the citadel.
  const rim = [[1.06, -1.1, '#c29b62'], [1.03, -.35, '#d9b478'], [.985, .03, '#efd192'], [.93, .2, '#f8e2ab'], [.84, .3, '#fbe9b9'], [.815, .32, '#f3d79c']];
  const ring = (r, y) => Array.from({ length: 49 }, (_, i) => { const a = 2 * PI * i / 48; return V(R * r * shore(a) * cos(a), y, R * r * shore(a) * sin(a)); });
  for (let i = 0; i + 1 < rim.length; i++) k.sheet([ring(...rim[i]), ring(...rim[i + 1])], rim[i + 1][2], { flip: true });
  const Q = .58; // the quay's height
  const wall = ring(.8, .3).map((p, i) => [p, V(p.x * .99, Q, p.z * .99)]);
  for (let i = 0; i < 48; i++) for (const [a, b] of [[0, .5], [.5, 1]]) k.sheet([wall[i], wall[i + 1]].map(([lo, hi]) => [lo.clone().lerp(hi, a), lo.clone().lerp(hi, b)]), shade('#d8b983', .9 + .16 * random()));
  k.tube(ring(.795, Q + .01), .05, '#f3dcae', 5);
  const HILL = 1.08, cx = -.35, cz = -.75;
  const paved = (p) => { const r = hypot(p.x, p.z); return r > 2.75 ? '#efd9ad' : random() > .5 ? '#e9cf9d' : '#f1dcb2'; };
  k.sheet(span(.8, .02, 7).map(r => ring(r, Q)), paved, { flip: true });
  const hill = (r, y) => Array.from({ length: 33 }, (_, i) => { const a = 2 * PI * i / 32, q = r * (1 + .06 * sin(3 * a)); return V(cx + q * cos(a), y, cz + q * .86 * sin(a)); });
  k.sheet([hill(1.95, Q - .02), hill(1.82, Q + .2), hill(1.62, HILL - .06), hill(1.5, HILL), hill(.9, HILL + .03), hill(.05, HILL + .03)], p => p.y > HILL - .1 ? '#93d36a' : '#6cb653', { flip: true });
  // The citadel.
  const course = p => shade(STONE, .93 + .1 * ((Math.floor(p.y * 7) * 7 + Math.floor((p.x + p.z) * 3)) & 1));
  const notch = (x, z, w, d, y, c) => k.box(w, .17, d, c, [x, y + .085, z]);
  const block = (w, h, d, x, y, z) => {
    k.box(w, h, d, STONE, [x, y + h / 2, z]);
    for (let i = 0; i < 9; i++) { const s = random() > .4, u = (random() - .5) * .8, v = .12 + random() * .76; k.box(s ? .2 : .03, .09, s ? .03 : .2, shade(STONE, random() > .5 ? .86 : 1.05), s ? [x + u * w, y + v * h, z + d / 2] : [x + w / 2, y + v * h, z + u * d]); }
    k.box(w + .1, .08, d + .1, '#f6e3bb', [x, y + h, z]);
    for (const s of [1, -1]) { for (let i = 0; i < Math.round(w / .34); i++) notch(x - w / 2 + .1 + i * (w - .2) / (Math.round(w / .34) - 1), z + s * d / 2, .17, .1, y + h + .03, '#f3deb2'); for (let i = 1; i + 1 < Math.round(d / .34); i++) notch(x + s * w / 2, z - d / 2 + .1 + i * (d - .2) / (Math.round(d / .34) - 1), .1, .17, y + h + .03, '#f3deb2'); }
  };
  block(1.7, 1.15, 1.35, cx, HILL, cz); block(.95, 2.05, .85, cx - .1, HILL, cz - .15);
  for (const [sx, sz] of [[1, 1], [-1, 1], [1, -1], [-1, -1]]) {
    const x = cx + sx * .86, z = cz + sz * .68;
    k.cyl(.25, .3, 1.42, course, [x, HILL + .71, z], { n: 12 }).cyl(.31, .27, .12, '#f6e3bb', [x, HILL + 1.45, z], { n: 12 });
    for (let i = 0; i < 6; i++) k.box(.11, .15, .09, '#f3deb2', [x + .26 * cos(i * PI / 3), HILL + 1.58, z + .26 * sin(i * PI / 3)], { r: [0, -i * PI / 3 + PI / 2, 0] });
    k.add(arch(.09, .26, .03), '#5b3a1f', { p: [x, HILL + .75, z + .265] });
  }
  const front = cz + .675;
  k.add(arch(.62, .82, .06), '#f8e8c4', { p: [cx, HILL, front] }).add(arch(.46, .7, .08), '#6d3f1c', { p: [cx, HILL, front] });
  for (const x of [-.12, 0, .12]) k.box(.02, .5, .1, '#4e2c12', [cx + x, HILL + .27, front + .04]);
  for (const x of [-.55, .55]) k.add(arch(.15, .32, .04), '#5b3a1f', { p: [cx + x, HILL + .5, front] });
  for (const x of [-.24, .24]) k.add(arch(.15, .34, .04), '#5b3a1f', { p: [cx - .1 + x, HILL + 1.45, cz - .15 + .42] });
  for (let i = 0; i < 6; i++) k.box(.62, .09, .14, i % 2 ? '#f0dcb0' : '#e6cc98', [cx, HILL - .045 - i * .09, front + .5 + i * .12]);
  k.box(.62, .06, .5, '#f0dcb0', [cx, HILL, front + .24]);
  k.tube([V(cx - .1, HILL + 2, cz - .15), V(cx - .1, HILL + 3.55, cz - .15)], .03, DARK, 5).ball(.055, GOLD, [cx - .1, HILL + 3.58, cz - .15], { n: 7, m: 5 });
  // The wall stands in the sand, with no gap between them.
  k.sheet([ring(.85, .29), ring(.77, .31)], '#f3d79c', { flip: true });
  // The little mosque.
  k.box(.85, .62, .75, '#f8efdc', [-2.3, Q + .31, -.75]).add(new THREE.SphereGeometry(.34, 14, 7, 0, 2 * PI, 0, PI / 2), '#38b0a5', { p: [-2.3, Q + .68, -.75], s: [1, 1.1, 1] }).cyl(.36, .36, .08, '#fffaf0', [-2.3, Q + .66, -.75], { n: 14 });
  k.add(arch(.2, .38, .03), DOOR, { p: [-2.3, Q, -.375] }).cyl(.01, .02, .2, GOLD, [-2.3, Q + 1.13, -.75], { n: 5 });
  k.cyl(.11, .14, 1.7, '#fbf3e0', [-2.85, Q + .85, -.45]).cyl(.2, .13, .1, '#fffaf0', [-2.85, Q + 1.55, -.45]).cyl(.09, .09, .3, '#fbf3e0', [-2.85, Q + 1.85, -.45]).cyl(0, .14, .36, '#38b0a5', [-2.85, Q + 2.15, -.45]);
  // The town: houses shoulder to shoulder, all looking to the harbour.
  const wash = ['#fdf8ec', '#f8e4bf', '#fbd9c6', '#dcecf1', '#fdf8ec'];
  const homes = [[-2.55, .35, .3, .72], [-1.95, .95, .1, .95], [-2.3, 1.45, .35, .66], [-1.3, 1.2, 0, .8], [-1.55, 1.95, .15, .62], [-.95, 1.95, 0, .72], [.5, 1.35, -.1, .86], [1.05, 1.75, -.1, .66], [.45, 2.1, 0, .6], [1.3, .95, -.2, 1.0], [1.95, 1.35, -.3, .7], [1.75, .2, -.25, .8], [1.55, -.55, -.3, 1.02], [2.35, -1.0, -.5, .72], [1.75, -1.4, -.4, .9], [1.0, -2.1, .1, .8], [.2, -2.45, 0, .7], [-.75, -2.45, 0, .85], [-1.6, -2.0, .2, .74], [-2.35, -1.6, .3, .82]];
  homes.forEach(([x, z, turn, h], i) => house(k, x, z, turn, .58 + .12 * random(), .52 + .1 * random(), h, wash[i % 5], ['tiles', 'flat', 'tiles', 'dome', 'flat'][(i * 2) % 5], Q));
  // The market on the quay.
  for (const [x, z, a, b, turn] of [[2.55, .55, PINK, CREAM, -.5], [2.35, 1.55, TEAL, CREAM, -.75], [-.2, 2.75, GOLD, CREAM, 0]]) {
    const m = new THREE.Matrix4().makeRotationY(-turn).setPosition(x, Q, z);
    const at = (g, c, p, r = [0, 0, 0]) => k.add(g, c, { at: m.clone().multiply(new THREE.Matrix4().compose(V(...p), new THREE.Quaternion().setFromEuler(new THREE.Euler(...r)), V(1, 1, 1))) });
    for (let i = 0; i < 6; i++) at(new THREE.BoxGeometry(.1, .025, .5), i % 2 ? a : b, [-.25 + i * .1, .52, 0], [.28, 0, 0]);
    for (const px of [-.27, .27]) for (const pz of [-.2, .2]) at(new THREE.CylinderGeometry(.015, .015, .5, 4), '#7a451f', [px, .25, pz]);
    at(new THREE.BoxGeometry(.52, .2, .22), '#b9793f', [0, .1, .05]);
    for (let i = 0; i < 6; i++) at(new THREE.SphereGeometry(.045, 6, 4), ['#f59331', '#d6463a', '#7cc04f'][i % 3], [-.2 + i * .08, .23, .05 + .05 * (i % 2)]);
  }
  for (const [x, z, h, l] of [[-3.0, .95, 1.5, -.25], [2.95, -.35, 1.45, .25], [.95, 2.65, 1.25, .2], [-1.95, -2.35, 1.5, -.2], [-2.6, 2.05, 1.2, -.25], [1.35, 2.35, 1.0, .1]]) palm(k, x, z, Q - .05, h, l);
  for (const [x, z] of [[.75, -.35], [.72, -1.25], [-1.55, -.25]]) k.cyl(.0, .15, .75, '#3c8f49', [x, Q + .62, z], { n: 8 });
  for (let i = 0; i < 16; i++) { const a = i * 2.4 + .4, r = R * (.95 + .07 * random()) * shore(a); if (abs(sin(a)) < .3 && cos(a) > 0) continue; k.add(new THREE.IcosahedronGeometry(.13 + .13 * random(), 0), i % 2 ? '#cbb48d' : '#b7a07c', { p: [r * cos(a), .06, r * sin(a)], r: [a, a, 0], s: [1.2, .8, 1] }); }
  // The pier, where the ship comes in.
  for (let i = 0; i < 17; i++) k.box(.17, .06, .74, ['#c98d52', '#b97d43', '#d39b60'][i % 3], [3.15 + i * .19, .5, -.62 + .015 * sin(i * 5)]);
  for (const x of [3.6, 4.5, 5.4, 6.2]) for (const s of [1, -1]) { k.cyl(.06, .07, 1.5, '#7a4a24', [x, .05, -.62 + s * .36], { n: 7 }); k.cyl(.075, .075, .05, '#f3dcae', [x, .81, -.62 + s * .36], { n: 7 }); }
  for (const s of [1, -1]) k.tube([3.6, 4.5, 5.4, 6.2].flatMap((x, i, a) => i + 1 < a.length ? line(V(x, .74, -.62 + s * .36), V(a[i + 1], .74, -.62 + s * .36), 5, .1).slice(0, -1) : [V(x, .74, -.62 + s * .36)]), .017, '#d9bd8a', 3);
  for (const [x, z] of [[3.3, .15], [6.2, -.98], [3.2, -1.5]]) { k.tube([V(x, .4, z), V(x, 1.18, z)], .025, DARK, 5).box(.13, .17, .13, '#ffe08a', [x, 1.27, z], { glow: true }).cyl(.01, .12, .1, DARK, [x, 1.4, z], { n: 4, r: [0, PI / 4, 0] }); }
  k.cyl(.12, .12, .24, '#a5672f', [5.9, .65, -.85]).box(.22, .22, .22, '#c98f55', [5.62, .64, -.86]).box(.16, .16, .16, '#d6a066', [5.65, .83, -.86], { r: [0, .5, 0] });
  // Flags across the harbour front, for the guest.
  const string = (a, b, n) => { const rope = line(a, b, n + 1, .22); k.tube(rope, .01, '#8d7350', 3); rope.slice(1, -1).forEach((p, i) => k.sheet([[p.clone().add(V(-.075, 0, .02)), p.clone().add(V(0, -.19, .03))], [p.clone().add(V(.075, 0, .02)), p.clone().add(V(.002, -.19, .03))]], [PINK, GOLD, TEAL, CREAM][i % 4], { both: true })); };
  string(V(cx + .86, HILL + 1.6, cz + .68), V(3.3, 1.4, .15), 11); string(V(cx - .86, HILL + 1.6, cz + .68), V(-2.85, Q + 1.6, -.45), 7);
  // Boats and people move, so each is its own part.
  const flag = new Kit();
  flag.sheet(span(0, 1, 7).map(t => [-1, 1].map(e => V(cx - .1 + .03 + 1.05 * t, HILL + 3.25 + e * .24 * (1 - .75 * t), cz - .15 + .09 * sin(t * 7) * t))), PINK, { both: true });
  const early = new Kit(), late = new Kit();
  person(early, 4.35, .53, -.45, PINK, '#fff3d6', .9, true); person(late, 4.75, .53, -.75, TEAL, 'red', .7, true); person(early, 5.15, .53, -.42, '#4a78c2', '#e9c36a', 1.0, true);
  person(late, 3.85, .53, -.55, '#e08a3c', '#8a4fa0', .8, true); person(early, 3.0, Q, .35, '#7fb24a', 'red', .9, false); person(late, 2.95, Q, 1.05, '#f3eee2', TEAL, .8, true);
  soften([k, early, late], { reach: .9, cell: .06, dark: .45, ground: -1.2 });
  const boats = [boat('#2f8fd0', '#fff8ea'), boat('#fdf8ec', '#d6463a'), boat('#1fa79b', '#f4b93c')];
  write('arwad', [{ id: 'town', kit: k }, { id: 'flag', kit: flag, at: [cx - .1, HILL + 3.25, cz - .15] }, { id: 'early', kit: early }, { id: 'late', kit: late }, ...boats.map((b, i) => ({ id: `boat${i}`, kit: b }))]);
}

// ---------- The far shore: pink hills and minarets, in a half circle round the sea ----------

function skyline() {
  const k = new Kit(), far = 300;
  const on = (a, y, d = 0) => V((far - d) * cos(a), y, (far - d) * sin(a));
  const band = (height, colour, d, n) => k.sheet(span(PI * .9, PI * 2.05, n).map(a => [on(a, -2, d), on(a, height(a), d)]), colour, { glow: true, flip: true });
  band(a => 15 + 6 * sin(a * 7) + 3 * sin(a * 17 + 1), '#efc3c6', 0, 90);
  band(a => 9.5 + 3 * sin(a * 9 + 2) + 2 * sin(a * 23), '#e2abb7', 6, 90);
  const wide = (a, w, h, d) => k.sheet([[on(a - w / far / 2, -2, d), on(a - w / far / 2, h, d)], [on(a + w / far / 2, -2, d), on(a + w / far / 2, h, d)]], '#c58fae', { glow: true, flip: true });
  const roundTop = (a, w, y, h, d) => { const n = 10; for (let i = 0; i < n; i++) { const p = [i, i + 1].map(j => [a + w / far / 2 * -cos(PI * j / n), y + h * sin(PI * j / n)]); k.sheet(p.map(([b, top]) => [on(b, y - .1, d), on(b, max(y, top), d)]), '#c58fae', { glow: true, flip: true }); } };
  for (let a = PI * .92; a < PI * 2.03; a += (4 + 3 * random()) / far) wide(a, 5 + 4 * random(), 3 + 3.5 * random(), 12);
  for (const [a, s] of [[1.08, 1], [1.22, .7], [1.36, .85], [1.5, 1.15], [1.68, .8], [1.86, 1]]) {
    roundTop(PI * a, 12 * s, 6.5 * s, 8 * s, 13); wide(PI * a, 14 * s, 6.6 * s, 13);
    for (const e of [-1, 1]) { const b = PI * a + e * 10.5 * s / far; wide(b, 1.7 * s, 17 * s, 13); wide(b, 2.8 * s, 12.5 * s + .1, 13.1); k.sheet([[on(b - 1.1 * s / far, 17 * s, 13), on(b, 21 * s, 13)], [on(b + 1.1 * s / far, 17 * s, 13), on(b, 21 * s, 13)]], '#c58fae', { glow: true, flip: true }); }
  }
  write('skyline', [{ id: 'far', kit: k }]);
}

ship(); dolphin(); arwad(); skyline();
