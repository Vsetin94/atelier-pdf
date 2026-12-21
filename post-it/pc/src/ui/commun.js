/* global postit */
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
/** Dessine la forme dans un <svg viewBox="0 0 100 100"> étiré. */
function drawShape(svg, note) {
  const s = STYLE.shapes[note.shape];
  svg.setAttribute('viewBox', '0 0 100 100');
  svg.setAttribute('preserveAspectRatio', 'none');
  const p = document.createElementNS(NS, 'path');
  p.setAttribute('d', s.path); p.setAttribute('fill', note.paper);
  svg.replaceChildren(p);
  if (s.fold) {
    const f = document.createElementNS(NS, 'path');
    f.setAttribute('d', s.fold); f.setAttribute('fill', 'rgba(0,0,0,.16)');
    svg.append(f);
  }
}
function placeText(node, note, scale = 1) {
  const [l, t, r, b] = STYLE.shapes[note.shape].box;
  Object.assign(node.style, { left: l + '%', top: t + '%', width: r - l + '%', height: b - t + '%',
    fontFamily: fontOf(note.font), fontSize: note.size * scale + 'px', color: note.ink,
    textAlign: note.shape === 'square' || note.shape === 'rounded' || note.shape === 'bubble' ? 'left' : 'center' });
}
