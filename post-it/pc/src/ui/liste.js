/* global postit, $, el, NS, boot, drawShape, placeText, when */
let state, bin = false;
const plain = t => t.normalize('NFD').replace(/\p{M}/gu, '').toLowerCase();

function card(n) {
  const svg = document.createElementNS(NS, 'svg');
  const text = el('span', { textContent: n.text });
  placeText(text, n, 0.72);
  const mini = el('button', { className: 'mini', label: bin ? 'Restaurer' : 'Ouvrir le post-it', onclick: () => (bin ? postit.restore(n.id) : postit.pin(n.id)) }, svg, text);
  const tags = [n.locked && '🔒', n.remind && '⏰ ' + when(n.remind), n.category].filter(Boolean).join(' · ');
  const acts = bin
    ? [el('button', { textContent: 'Restaurer', onclick: () => postit.restore(n.id) }),
      el('button', { textContent: 'Effacer', className: 'danger', onclick: () => postit.purge(n.id) })]
    : [el('button', { textContent: n.pinned ? 'Retirer' : 'Épingler', onclick: () => (n.pinned ? postit.unpin(n.id) : postit.pin(n.id)) }),
      el('button', { textContent: '🎨', label: 'Style : forme, couleurs, police, options', onclick: () => postit.style(n.id) }),
      el('button', { textContent: '✕', className: 'danger', label: 'Supprimer', onclick: () => postit.remove(n.id) })];
  const art = el('article', {}, mini, el('div', { className: 'tags', textContent: tags }), el('div', { className: 'acts' }, ...acts));
  art.draw = () => drawShape(svg, n); // une fois dans la page, quand sa taille est connue
  return art;
}
function show(s = state) {
  state = s;
  if (bin && !s.trash.length) bin = false;
  const cats = [...new Set(s.notes.map(n => n.category).filter(Boolean))].sort((a, b) => a.localeCompare(b, 'fr'));
  const cat = cats.includes($('#cat').value) ? $('#cat').value : '';
  $('#cat').replaceChildren(el('option', { value: '', textContent: 'Toutes les catégories' }), ...cats.map(c => el('option', { value: c, textContent: c })));
  $('#cat').value = cat; $('#cat').hidden = bin || !cats.length;
  $('#bin').textContent = bin ? 'Retour aux post-it' : `Corbeille (${s.trash.length})`;
  $('#bin').setAttribute('aria-pressed', bin); $('#bin').hidden = !bin && !s.trash.length;
  $('#empty-bin').hidden = !bin;
  const q = plain($('#search').value.trim());
  const list = (bin ? s.trash : s.notes).filter(n => (!cat || bin || n.category === cat) && plain(n.text + ' ' + n.category).includes(q));
  const cards = list.map(card);
  $('#grid').replaceChildren(...cards);
  cards.forEach(c => c.draw());
  $('#empty').hidden = list.length > 0;
  $('#empty').textContent = s.notes.length || bin ? 'Aucun post-it ne correspond.' : 'Aucun post-it pour l’instant. Crée le premier : il s’affichera sur ton bureau.';
  const last = new Date(s.lastSync);
  const today = last.toDateString() === new Date().toDateString();
  $('#status').textContent = !s.serverOk ? 'Liaison avec le téléphone indisponible'
    : !s.lastSync ? 'Aucun téléphone relié'
      : `Téléphone relié, dernière liaison ${today ? 'à' : 'le ' + last.toLocaleDateString('fr') + ' à'} ${last.toLocaleTimeString('fr', { hour: '2-digit', minute: '2-digit' })}`;
}
async function qr() {
  const url = await postit.qr();
  $('#qr').hidden = !url; $('#qrError').hidden = !!url;
  if (url) $('#qr').src = url;
}
$('#search').oninput = $('#cat').onchange = () => show();
$('#bin').onclick = () => { bin = !bin; show(); };
$('#empty-bin').onclick = () => postit.purge();
$('#new').onclick = () => postit.create();
$('#phone').onclick = async () => { await qr(); $('#link').showModal(); };
$('#done').onclick = () => $('#link').close();
$('#unlink').onclick = async () => { await postit.newKey(); qr(); };
boot().then(s => { show(s); postit.onState(show); });
