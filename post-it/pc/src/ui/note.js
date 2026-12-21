/* global postit, $, boot, drawShape, placeText */
const id = new URLSearchParams(location.search).get('id');
const text = $('#text');
let seen = -1;

function show(state) {
  const n = state.notes.find(x => x.id === id);
  if (!n) return;
  $('#top').setAttribute('aria-pressed', n.onTop);
  if (n.updatedAt === seen) return;
  seen = n.updatedAt;
  drawShape($('#shape'), n);
  placeText(text, n);
  if (text.value !== n.text) {
    const at = text.selectionStart;
    text.value = n.text;
    text.setSelectionRange(at, at);
  }
}
const setActive = on => document.body.classList.toggle('active', on || document.hasFocus());
addEventListener('focus', () => setActive(true));
addEventListener('blur', () => setActive(false));
document.addEventListener('mouseover', () => setActive(true));
document.documentElement.addEventListener('mouseleave', () => setActive(false));

text.addEventListener('input', () => postit.edit(id, { text: text.value }));
$('#new').onclick = () => postit.create(id);
$('#style').onclick = () => postit.style(id);
$('#top').onclick = () => postit.onTop(id);
$('#delete').onclick = () => postit.remove(id);
const grip = $('#grip');
grip.onpointerdown = e => { grip.setPointerCapture(e.pointerId); postit.gripStart(id); };
grip.onpointermove = e => { if (grip.hasPointerCapture(e.pointerId)) postit.gripMove(); };
grip.onlostpointercapture = () => postit.gripEnd();

boot().then(s => { show(s); postit.onState(show); if (!text.value) text.focus(); });
