/* global postit, $, el, STYLE, NS, boot, drawShape, fontOf, when */
const id = new URLSearchParams(location.search).get('id');
const all = s => document.querySelectorAll(s);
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
function choices(box, map, prop) {
  for (const [k, label] of Object.entries(map)) {
    const b = el('button', { textContent: label, onclick: () => change({ [prop]: k }) });
    b.dataset.v = k; box.append(b);
  }
}
function press(box, v) {
  let hit = false;
  for (const b of all(box + ' button')) { const on = b.dataset.v === v; hit ||= on; b.setAttribute('aria-pressed', on); }
  const free = document.querySelector(box + ' input');
  if (free) { free.value = v; free.setAttribute('aria-pressed', !hit); }
}
/** Date locale au format attendu par le champ de saisie. */
const local = ms => { const d = new Date(ms); return new Date(ms - d.getTimezoneOffset() * 60000).toISOString().slice(0, 16); };
function mark() {
  press('#shapes', note.shape); press('#papers', note.paper); press('#fonts', note.font); press('#inks', note.ink);
  press('#patterns', note.pattern); press('#pins', note.pin); press('#aligns', note.align);
  for (const b of all('#marks button')) b.setAttribute('aria-pressed', note[b.dataset.k]);
  $('#size').value = note.size; $('#sizeOut').textContent = note.size;
  $('#alpha').value = note.alpha; $('#alphaOut').textContent = note.alpha;
  for (const b of all('#shapes button')) drawShape(b.firstChild, { shape: b.dataset.v, paper: note.paper, ink: note.ink });
  $('#photo').textContent = note.photo ? 'Enlever la photo' : '🖼️ Photo';
  $('#draw').textContent = note.drawing ? '✏️ Modifier le dessin' : '✏️ Dessiner';
  if (document.activeElement !== $('#category')) $('#category').value = note.category;
  if (document.activeElement !== $('#remind')) $('#remind').value = note.remind ? local(note.remind) : '';
  $('#noRemind').hidden = !note.remind;
  $('#remindInfo').textContent = !note.remind ? 'Le PC et le téléphone te préviendront. Le post-it reste affiché.'
    : (note.remind > Date.now() ? 'Prévu ' : 'Passé : ') + when(note.remind);
  $('#lock').textContent = note.locked ? '🔓 Déverrouiller' : '🔒 Verrouiller (ni modification, ni suppression)';
  $('#locked').hidden = !note.locked;
  document.body.classList.toggle('locked', note.locked);
}
function tab(name) {
  for (const b of all('nav button')) b.setAttribute('aria-selected', b.dataset.tab === name);
  for (const s of all('section')) s.hidden = s.id !== 'tab-' + name;
}
/** Réduit la photo, la remet à l'endroit et retire ses données cachées (lieu, appareil). */
async function addPhoto(file) {
  try {
    const bmp = await createImageBitmap(file, { imageOrientation: 'from-image' });
    const k = Math.min(1, 1000 / Math.max(bmp.width, bmp.height));
    const c = el('canvas', { width: Math.round(bmp.width * k), height: Math.round(bmp.height * k) });
    c.getContext('2d').drawImage(bmp, 0, 0, c.width, c.height);
    const blob = await new Promise(ok => c.toBlob(ok, 'image/jpeg', .82));
    if (!await postit.setImage(id, 'photo', new Uint8Array(await blob.arrayBuffer()))) throw new Error('refusée');
  } catch (e) { console.error('photo', e.message); alert('Cette image ne peut pas être ouverte. Essaie avec un fichier JPG ou PNG.'); }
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
  choices($('#patterns'), STYLE.patterns, 'pattern'); choices($('#pins'), STYLE.pins, 'pin'); choices($('#aligns'), STYLE.aligns, 'align');
  for (const b of all('#marks button')) b.onclick = () => change({ [b.dataset.k]: !note[b.dataset.k] });
  Object.assign($('#size'), { min: STYLE.sizes.min, max: STYLE.sizes.max });
  Object.assign($('#alpha'), { min: STYLE.alpha.min, max: STYLE.alpha.max, step: 5 });
  $('#size').oninput = e => change({ size: +e.target.value });
  $('#alpha').oninput = e => change({ alpha: +e.target.value });
  $('#photo').onclick = () => (note.photo ? postit.setImage(id, 'photo', null) : $('#file').click());
  $('#file').onchange = e => { if (e.target.files[0]) addPhoto(e.target.files[0]); e.target.value = ''; };
  $('#draw').onclick = () => postit.draw(id);
  $('#remind').onchange = e => { const t = new Date(e.target.value).getTime(); if (t) change({ remind: t }); };
  $('#noRemind').onclick = () => change({ remind: 0 });
  $('#category').onchange = e => change({ category: e.target.value.replace(/\s+/g, ' ').trim() });
  $('#cats').append(...[...new Set(s.notes.map(n => n.category).filter(Boolean))].map(c => el('option', { value: c })));
  $('#lock').onclick = () => change({ locked: !note.locked });
  $('#delete').onclick = () => postit.remove(id);
  for (const b of all('nav button')) b.onclick = () => tab(b.dataset.tab);
  tab('paper');
  mark();
  postit.onState(st => { const n = st.notes.find(x => x.id === id); if (n) { note = n; mark(); } });
});
