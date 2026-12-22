/* global postit */
/* exported svg, drawShape, placeText, when */
const $ = s => document.querySelector(s);
const NS = 'http://www.w3.org/2000/svg';
let STYLE;

function el(tag, props = {}, ...kids) {
  const e = Object.assign(document.createElement(tag), props);
  if (props.label) { e.title = props.label; e.setAttribute('aria-label', props.label); }
  e.append(...kids);
  return e;
}
async function boot() {
  const r = await postit.init();
  STYLE = r.style;
  for (const f of STYLE.fonts) {
    const face = new FontFace('n-' + f.id, `url("${r.fontsUrl}${f.file}")`);
    document.fonts.add(face);
    face.load().catch(e => console.error('police', f.id, e.message));
  }
  return r.state;
}
const fontOf = id => `"n-${id}", "Segoe UI Emoji", sans-serif`;
const images = new Map(); // empreinte -> { url, w, h }, ou null pendant le chargement
function image(hash, ready) {
  if (images.has(hash)) return images.get(hash);
  images.set(hash, null);
  postit.image(hash).then(url => {
    if (!url) return images.delete(hash); // pas encore reçue du téléphone
    const i = new Image();
    i.onload = () => { images.set(hash, { url, w: i.naturalWidth, h: i.naturalHeight }); ready(); };
    i.src = url;
  });
  return null;
}
let serial = 0;
function svg(tag, attrs, ...kids) {
  const e = document.createElementNS(NS, tag);
  for (const [k, v] of Object.entries(attrs)) e.setAttribute(k, v);
  e.append(...kids);
  return e;
}
/** Dessine le papier dans un <svg> étiré : forme, motif, photo, dessin, punaise. Même ordre que NoteRenderer.kt. */
function drawShape(node, note) {
  const s = STYLE.shapes[note.shape], id = 'f' + ++serial;
  const again = () => { if (node.isConnected && node.shown === note) drawShape(node, note); };
  node.shown = note;
  node.setAttribute('viewBox', '0 0 100 100');
  node.setAttribute('preserveAspectRatio', 'none');
  const W = node.clientWidth || 100, H = node.clientHeight || 100;
  const defs = svg('defs', {}, svg('clipPath', { id }, svg('path', { d: s.path })));
  const paper = svg('g', { opacity: (note.alpha ?? 100) / 100 }, svg('path', { d: s.path, fill: note.paper }));
  const inside = svg('g', { 'clip-path': `url(#${id})` });
  if (note.pattern === 'gradient') {
    defs.append(svg('linearGradient', { id: id + 'g', x1: 0, y1: 0, x2: 0, y2: 1 },
      svg('stop', { offset: 0, 'stop-color': '#fff', 'stop-opacity': .55 }), svg('stop', { offset: 1, 'stop-color': '#000', 'stop-opacity': .18 })));
    inside.append(svg('rect', { width: 100, height: 100, fill: `url(#${id}g)` }));
  }
  const stroke = { stroke: note.ink, 'stroke-opacity': .22, 'stroke-width': 1, 'vector-effect': 'non-scaling-stroke' };
  for (let v = 9; v < 100 && (note.pattern === 'lines' || note.pattern === 'grid'); v += 9) {
    inside.append(svg('line', { x1: 0, x2: 100, y1: v, y2: v, ...stroke }));
    if (note.pattern === 'grid') inside.append(svg('line', { y1: 0, y2: 100, x1: v, x2: v, ...stroke }));
  }
  const photo = note.photo && image(note.photo, again);
  if (photo) { // remplit la forme sans déformer
    const k = Math.max(W / photo.w, H / photo.h), w = photo.w * k / W * 100, h = photo.h * k / H * 100;
    inside.append(svg('image', { href: photo.url, x: (100 - w) / 2, y: (100 - h) / 2, width: w, height: h, preserveAspectRatio: 'none' }));
  }
  if (s.fold) inside.append(svg('path', { d: s.fold, fill: 'rgba(0,0,0,.16)' }));
  paper.append(inside);
  node.replaceChildren(defs, paper);
  const drawing = note.drawing && image(note.drawing, again);
  if (drawing) node.append(svg('image', { href: drawing.url, width: 100, height: 100, preserveAspectRatio: 'none' }));
  const m = Math.min(W, H), kx = m / W, ky = m / H;
  if (note.pin === 'pin') node.append(
    svg('ellipse', { cx: 50 + kx, cy: s.top + 6 * ky, rx: 4.5 * kx, ry: 4.5 * ky, fill: 'rgba(0,0,0,.25)' }),
    svg('ellipse', { cx: 50, cy: s.top + 4.5 * ky, rx: 4.5 * kx, ry: 4.5 * ky, fill: '#D7263D' }),
    svg('ellipse', { cx: 50 - 1.4 * kx, cy: s.top + 3.1 * ky, rx: 1.4 * kx, ry: 1.4 * ky, fill: 'rgba(255,255,255,.75)' }));
  if (note.pin === 'tape') node.append(svg('path', { fill: 'rgba(235,225,190,.82)', stroke: 'rgba(0,0,0,.14)', 'stroke-width': 1, 'vector-effect': 'non-scaling-stroke',
    d: `M${50 - 17 * kx} ${s.top - 1 * ky} L${50 + 16 * kx} ${s.top - 2.5 * ky} L${50 + 17 * kx} ${s.top + 6 * ky} L${50 - 16 * kx} ${s.top + 7.5 * ky} Z` }));
}
function placeText(node, note, scale = 1) {
  const [l, t, r, b] = STYLE.shapes[note.shape].box;
  const left = ['square', 'rounded', 'bubble', 'tag'].includes(note.shape);
  Object.assign(node.style, { left: l + '%', top: t + '%', width: r - l + '%', height: b - t + '%',
    fontFamily: fontOf(note.font), fontSize: note.size * scale + 'px', color: note.ink, fontWeight: note.bold ? 700 : 400,
    textDecoration: [note.underline && 'underline', note.strike && 'line-through'].filter(Boolean).join(' ') || 'none',
    textAlign: note.align === 'auto' ? (left ? 'left' : 'center') : note.align });
}
const when = ms => new Date(ms).toLocaleString('fr', { weekday: 'short', day: 'numeric', month: 'short', hour: '2-digit', minute: '2-digit' });
