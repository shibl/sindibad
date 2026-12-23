// A build-time adapter for the small Canvas subset used by the web's static
// island-ground painter. It records the original drawing as an SVG we rasterize
// once. Only the PNG is shipped in the native APK.
import { runInNewContext } from 'node:vm';

class Path {
  data = [];
  moveTo(x, y) { this.data.push(`M${x},${y}`); }
  lineTo(x, y) { this.data.push(`L${x},${y}`); }
  quadraticCurveTo(x, y, endX, endY) { this.data.push(`Q${x},${y} ${endX},${endY}`); }
  arc(x, y, r, from, to) { this.ellipse(x, y, r, r, 0, from, to); }
  ellipse(x, y, rx, ry, angle, from, to) {
    const point = t => [x + rx * Math.cos(t) * Math.cos(angle) - ry * Math.sin(t) * Math.sin(angle),
      y + rx * Math.cos(t) * Math.sin(angle) + ry * Math.sin(t) * Math.cos(angle)];
    const [sx, sy] = point(from), deg = angle * 180 / Math.PI;
    if (this.data.length) this.lineTo(sx, sy); else this.moveTo(sx, sy);
    if (to - from >= Math.PI * 2) {
      this.data.push(`A${rx},${ry} ${deg} 1 1 ${point(from + Math.PI).join(',')} A${rx},${ry} ${deg} 1 1 ${sx},${sy} Z`);
    } else this.data.push(`A${rx},${ry} ${deg} ${to - from > Math.PI ? 1 : 0} 1 ${point(to).join(',')}`);
  }
  toString() { return this.data.join(' '); }
}

function colorAttr(attr, color, alpha = 1) {
  const rgba = /rgba\(\s*(\d+)\s*,\s*(\d+)\s*,\s*(\d+)\s*,\s*([.\d]+)\s*\)/.exec(color);
  return rgba
    ? `${attr}="rgb(${rgba.slice(1, 4).join(',')})" ${attr}-opacity="${Number(rgba[4]) * alpha}"`
    : `${attr}="${color}" ${attr}-opacity="${alpha}"`;
}

function recorder() {
  const shapes = [], defs = [], stack = [];
  let state = { globalAlpha: 1, fillStyle: '#000', strokeStyle: '#000', lineCap: 'butt', lineWidth: 1,
    transform: '', clip: '' };
  let path = new Path();
  function add(shape, stroke) {
    const paint = stroke
      ? `fill="none" ${colorAttr('stroke', state.strokeStyle, state.globalAlpha)} stroke-width="${state.lineWidth}" stroke-linecap="${state.lineCap}"`
      : colorAttr('fill', state.fillStyle, state.globalAlpha);
    shapes.push(`<g ${state.clip ? `clip-path="url(#${state.clip})"` : ''}><${shape} ${paint} transform="${state.transform}"/></g>`);
  }
  function gradient(kind, fields) {
    const id = 'g' + defs.length, stops = [];
    defs.push(() => `<${kind} id="${id}" gradientUnits="userSpaceOnUse" ${fields}>${stops.join('')}</${kind}>`);
    return { toString: () => `url(#${id})`, addColorStop: (offset, color) => stops.push(`<stop offset="${offset}" ${colorAttr('stop-color', color).replace(' stop-color-opacity', ' stop-opacity')}/>`) };
  }
  const context = {
    save: () => stack.push({ ...state }), restore: () => { state = stack.pop(); },
    translate: (x, y) => { state.transform += ` translate(${x} ${y})`; },
    scale: (x, y) => { state.transform += ` scale(${x} ${y})`; },
    beginPath: () => { path = new Path(); },
    moveTo: (...a) => path.moveTo(...a), lineTo: (...a) => path.lineTo(...a),
    quadraticCurveTo: (...a) => path.quadraticCurveTo(...a), arc: (...a) => path.arc(...a), ellipse: (...a) => path.ellipse(...a),
    clip: p => {
      const id = 'c' + defs.length, transform = state.transform;
      defs.push(() => `<clipPath id="${id}"><path d="${p}" transform="${transform}"/></clipPath>`);
      state.clip = id;
    },
    fill: (p = path) => add(`path d="${p}"`, false),
    stroke: () => add(`path d="${path}"`, true),
    fillRect: (x, y, w, h) => add(`rect x="${x}" y="${y}" width="${w}" height="${h}"`, false),
    createLinearGradient: (x1,y1,x2,y2) => gradient('linearGradient', `x1="${x1}" y1="${y1}" x2="${x2}" y2="${y2}"`),
    createRadialGradient: (_x, _y, _r, x, y, r) => gradient('radialGradient', `cx="${x}" cy="${y}" r="${r}"`),
  };
  for (const prop of ['globalAlpha','fillStyle','strokeStyle','lineCap','lineWidth']) {
    Object.defineProperty(context, prop, { get: () => state[prop], set: value => { state[prop] = value; } });
  }
  return { context, output: (width, height) =>
    `<svg xmlns="http://www.w3.org/2000/svg" width="${width}" height="${height}"><defs>${defs.map(fn => fn()).join('')}</defs>${shapes.join('')}</svg>` };
}

export function groundSvg(webSource, island) {
  const start = webSource.indexOf('function rand(');
  const stop = webSource.indexOf('// ---------- Loop', start);
  if (start < 0 || stop < start) throw new Error('The browser ground painter moved. Update the extraction.');
  const canvas = recorder();
  const screen = { width: 0, height: 0, getContext: () => canvas.context };
  runInNewContext(webSource.slice(start, stop) + '\nbuildGround();', {
    island, ground: null, GROUND_RES: 1, TILE: 48, dpr: 1, Path2D: Path,
    document: { createElement: () => screen },
    WATER: new Set(['~', 'w']),
    tileAt: (x, y) => island.tiles[Math.floor(y)]?.[Math.floor(x)] ?? '~',
  });
  return canvas.output(screen.width, screen.height);
}
