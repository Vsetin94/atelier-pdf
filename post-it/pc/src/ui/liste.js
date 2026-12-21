/* global postit, $, el, NS, boot, drawShape, placeText */
function card(n) {
  const svg = document.createElementNS(NS, 'svg');
  drawShape(svg, n);
  const text = el('span', { textContent: n.text });
  placeText(text, n, 0.72);
  const pinLabel = n.pinned ? 'Retirer du bureau' : 'Épingler';
  const mini = el('button', { className: 'mini', label: 'Ouvrir le post-it', onclick: () => postit.pin(n.id) }, svg, text);
  return el('article', {}, mini, el('div', { className: 'acts' },
    el('button', { textContent: pinLabel, onclick: () => (n.pinned ? postit.unpin(n.id) : postit.pin(n.id)) }),
    el('button', { textContent: 'Aa', label: 'Forme, couleurs et police', onclick: () => postit.style(n.id) }),
    el('button', { textContent: '✕', className: 'danger', label: 'Supprimer', onclick: () => postit.remove(n.id) })));
}
function show(s) {
  $('#grid').replaceChildren(...s.notes.map(card));
  $('#empty').hidden = s.notes.length > 0;
  const when = new Date(s.lastSync);
  const today = when.toDateString() === new Date().toDateString();
  $('#status').textContent = !s.serverOk ? 'Liaison avec le téléphone indisponible'
    : !s.lastSync ? 'Aucun téléphone relié'
      : `Téléphone relié, dernière liaison ${today ? 'à' : 'le ' + when.toLocaleDateString('fr') + ' à'} ${when.toLocaleTimeString('fr', { hour: '2-digit', minute: '2-digit' })}`;
}
async function qr() {
  const url = await postit.qr();
  $('#qr').hidden = !url; $('#qrError').hidden = !!url;
  if (url) $('#qr').src = url;
}
$('#new').onclick = () => postit.create();
$('#phone').onclick = async () => { await qr(); $('#link').showModal(); };
$('#done').onclick = () => $('#link').close();
$('#unlink').onclick = async () => { await postit.newKey(); qr(); };
boot().then(s => { show(s); postit.onState(show); });
