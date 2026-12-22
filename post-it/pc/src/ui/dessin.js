/* global postit, $, el, STYLE, boot, drawShape */
const id = new URLSearchParams(location.search).get('id');
const c = $('#c'), g = c.getContext('2d');
let ink, rub = false, last = null;
const undo = [];
const keep = () => { undo.push(g.getImageData(0, 0, c.width, c.height)); if (undo.length > 15) undo.shift(); };
const at = e => [e.offsetX / c.clientWidth * c.width, e.offsetY / c.clientHeight * c.height];
function pick(color) {
  ink = color; rub = color === null;
  $('#rub').setAttribute('aria-pressed', rub);
  for (const b of document.querySelectorAll('#inks button')) b.setAttribute('aria-pressed', b.dataset.v === color);
}
function line(a, b) {
  g.globalCompositeOperation = rub ? 'destination-out' : 'source-over';
  Object.assign(g, { strokeStyle: ink || '#000', lineWidth: +$('#w').value, lineCap: 'round', lineJoin: 'round' });
  g.beginPath(); g.moveTo(...a); g.lineTo(...b); g.stroke();
}
c.onpointerdown = e => { c.setPointerCapture(e.pointerId); keep(); last = at(e); line(last, last); };
c.onpointermove = e => { if (last) for (const p of e.getCoalescedEvents()) { const q = at(p); line(last, q); last = q; } };
c.onlostpointercapture = () => { last = null; };
$('#undo').onclick = () => { const i = undo.pop(); if (i) g.putImageData(i, 0, 0); };
$('#clear').onclick = () => { keep(); g.clearRect(0, 0, c.width, c.height); };
$('#rub').onclick = () => pick(null);
$('#ok').onclick = async () => {
  const empty = !g.getImageData(0, 0, c.width, c.height).data.some(v => v);
  const blob = empty ? null : await new Promise(ok => c.toBlob(ok, 'image/png'));
  if (await postit.setImage(id, 'drawing', blob && new Uint8Array(await blob.arrayBuffer()))) close();
  else alert('Le dessin n’a pas pu être enregistré. Le post-it est peut-être verrouillé ou supprimé.');
};
boot().then(async s => {
  const n = s.notes.find(x => x.id === id);
  if (!n) return close();
  drawShape($('#shape'), { ...n, drawing: '' });
  for (const v of STYLE.inks) { const b = el('button', { label: v, onclick: () => pick(v) }); b.style.background = v; b.dataset.v = v; $('#inks').append(b); }
  pick(STYLE.inks.includes(n.ink) ? n.ink : STYLE.inks[0]);
  const url = n.drawing && await postit.image(n.drawing);
  if (url) { const i = new Image(); i.onload = () => g.drawImage(i, 0, 0, c.width, c.height); i.src = url; }
});
