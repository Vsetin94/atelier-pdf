/* global postit, $, boot, drawShape, placeText, when, Cases */
const id = new URLSearchParams(location.search).get('id');
const text = $('#text');
let seen = -1, note;

function show(state) {
  const n = state.notes.find(x => x.id === id);
  if (!n) return;
  $('#top').setAttribute('aria-pressed', n.onTop);
  if (n.updatedAt === seen) return;
  seen = n.updatedAt;
  note = n;
  text.readOnly = n.locked;
  $('#info').textContent = (n.locked ? '🔒' : '') + (n.remind > Date.now() ? '⏰' : '');
  $('#info').title = n.remind ? 'Rappel : ' + when(n.remind) : '';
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

const save = () => postit.edit(id, { text: text.value });
function apply(r) {
  if (!r || note.locked) return false;
  text.value = r.text;
  text.setSelectionRange(r.pos, r.pos);
  save();
  return true;
}
text.addEventListener('input', save);
text.addEventListener('keydown', e => {
  if (e.key === 'Enter' && !e.shiftKey && !e.isComposing && text.selectionStart === text.selectionEnd
    && apply(Cases.enter(text.value, text.selectionStart))) e.preventDefault();
});
text.addEventListener('click', () => { if (text.selectionStart === text.selectionEnd) apply(Cases.tick(text.value, text.selectionStart)); });
$('#list').onclick = () => { apply(Cases.list(text.value, text.selectionStart, text.selectionEnd)); text.focus(); };
postit.onRing(() => document.body.classList.add('ring'));
// Un clic suffit à arrêter le rappel ; sur le papier, il n'arrive que sous forme de « focus ».
function calm() { if (document.body.classList.contains('ring')) { document.body.classList.remove('ring'); postit.calm(id); } }
addEventListener('pointerdown', calm, true);
addEventListener('focus', calm);
new ResizeObserver(() => note && drawShape($('#shape'), note)).observe($('#shape'));
$('#new').onclick = () => postit.create(id);
$('#style').onclick = () => postit.style(id);
$('#top').onclick = () => postit.onTop(id);
$('#delete').onclick = () => postit.remove(id);
const grip = $('#grip');
grip.onpointerdown = e => { grip.setPointerCapture(e.pointerId); postit.gripStart(id); };
grip.onpointermove = e => { if (grip.hasPointerCapture(e.pointerId)) postit.gripMove(); };
grip.onlostpointercapture = () => postit.gripEnd();

boot().then(s => { show(s); postit.onState(show); if (!text.value) text.focus(); });
