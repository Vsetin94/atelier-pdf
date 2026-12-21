/* global postit, $, el, STYLE, NS, boot, drawShape, fontOf */
const id = new URLSearchParams(location.search).get('id');
let note;
function change(patch) { note = { ...note, ...patch }; postit.edit(id, patch); mark(); }

function colors(box, list, prop) {
  for (const c of list) {
    const b = el('button', { className: 'dot', label: c, onclick: () => change({ [prop]: c }) });
    b.style.background = c; b.dataset.v = c; box.append(b);
  }
  const free = el('input', { type: 'color', className: 'dot', label: 'Autre couleur…' });
  free.oninput = () => change({ [prop]: free.value.toUpperCase() });
  box.append(free);
}
function mark() {
  const press = (box, v) => {
    let hit = false;
    for (const b of document.querySelectorAll(box + ' button')) { const on = b.dataset.v === v; hit ||= on; b.setAttribute('aria-pressed', on); }
    const free = document.querySelector(box + ' input');
    if (free) { free.value = v; free.setAttribute('aria-pressed', !hit); }
  };
  press('#shapes', note.shape); press('#papers', note.paper); press('#fonts', note.font); press('#inks', note.ink);
  $('#size').value = note.size; $('#sizeOut').textContent = note.size;
  for (const b of document.querySelectorAll('#shapes button')) drawShape(b.firstChild, { shape: b.dataset.v, paper: note.paper });
}
boot().then(s => {
  note = s.notes.find(n => n.id === id);
  if (!note) return close();
  for (const [k, v] of Object.entries(STYLE.shapes)) {
    const b = el('button', { label: v.label, onclick: () => change({ shape: k }) }, document.createElementNS(NS, 'svg'));
    b.dataset.v = k; $('#shapes').append(b);
  }
  for (const f of STYLE.fonts) {
    const b = el('button', { textContent: f.label, onclick: () => change({ font: f.id }) });
    b.style.fontFamily = fontOf(f.id); b.dataset.v = f.id; $('#fonts').append(b);
  }
  colors($('#papers'), STYLE.papers, 'paper'); colors($('#inks'), STYLE.inks, 'ink');
  Object.assign($('#size'), { min: STYLE.sizes.min, max: STYLE.sizes.max });
  $('#size').oninput = e => change({ size: +e.target.value });
  $('#delete').onclick = () => postit.remove(id);
  mark();
  postit.onState(st => { const n = st.notes.find(x => x.id === id); if (n) { note = n; mark(); } });
});
