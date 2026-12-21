const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs'), os = require('node:os'), path = require('node:path');
const { merge, mergeAll, edit, remove, create, clean } = require('../src/notes');
const { Store } = require('../src/store');
const V = require('../../partage/vecteurs.json');

for (const c of V.merge) test('fusion : ' + c.name, () => {
  assert.deepEqual(merge(c.a, c.b), c[c.win]);
  assert.deepEqual(merge(c.b, c.a), c[c.win]);
});
test('une édition bat la version remplacée même si l’horloge retarde', () => {
  const n = { ...create({}, 1000), updatedAt: 9000 };
  assert.equal(edit(n, { text: 'x' }, 2000).updatedAt, 9001);
  assert.equal(remove(n, 2000).updatedAt, 9001);
});
test('une note supprimée ne revient pas par un appareil resté hors ligne', () => {
  const n = create({ text: 'a' }, 1000);
  const r = mergeAll([remove(n, 2000)], [n]);
  assert.equal(r.length, 1); assert.equal(r[0].deleted, true); assert.equal(r[0].text, '');
});
test('mergeAll réunit les notes des deux côtés', () => {
  const a = create({ text: 'a' }, 1), b = create({ text: 'b' }, 2);
  assert.deepEqual(new Set(mergeAll([a], [b]).map(n => n.id)), new Set([a.id, b.id]));
});
test('clean rejette ou répare ce qui est invalide', () => {
  const ok = create({ text: 'a' }, 5);
  assert.deepEqual(clean(ok), ok);
  for (const bad of [null, 3, {}, { ...ok, id: '../x' }, { ...ok, updatedAt: 'x' }, { ...ok, text: 4 }]) assert.equal(clean(bad), null);
  const r = clean({ ...ok, paper: 'url(x)', shape: 'nope', font: 'nope', size: 9999, extra: 1 });
  assert.equal(r.paper, '#FFE66D'); assert.equal(r.shape, 'square'); assert.equal(r.font, 'patrick'); assert.equal(r.size, 60);
  assert.equal('extra' in r, false);
});
const tmp = () => fs.mkdtempSync(path.join(os.tmpdir(), 'postit-'));
test('Store relit ce qu’il a écrit', () => {
  const d = tmp(), s = new Store(d); s.load(); s.data.notes = [create({ text: 'é' }, 1)]; s.save();
  const t = new Store(d); t.load(); assert.deepEqual(t.data, s.data);
});
test('Store reprend la sauvegarde si le fichier est corrompu, et garde le fichier abîmé', () => {
  const d = tmp(), s = new Store(d); s.load(); s.data.notes = [create({ text: 'garde' }, 1)]; s.save(); s.save();
  fs.writeFileSync(path.join(d, 'postit.json'), '{"notes":[{');
  const t = new Store(d); t.load(); assert.equal(t.data.notes[0].text, 'garde');
  assert.ok(fs.readdirSync(d).some(f => f.includes('corrompu')));
});
test('Store garde la même identité et la même clé d’un lancement à l’autre', () => {
  const d = tmp(), a = new Store(d); a.load(); const b = new Store(d); b.load();
  assert.equal(a.data.id, b.data.id); assert.equal(a.data.key, b.data.key);
  assert.equal(Buffer.from(a.data.key, 'base64url').length, 32);
});
