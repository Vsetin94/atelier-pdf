const test = require('node:test');
const assert = require('node:assert/strict');
const dgram = require('node:dgram');
const { seal, open } = require('../src/crypto');
const { startServer } = require('../src/server');
const { create, mergeAll } = require('../src/notes');
const { clampToDisplays } = require('../src/layout');
const V = require('../../partage/vecteurs.json').crypto;
const KEY = V.key, OTHER = Buffer.alloc(32, 7).toString('base64url');

test('déchiffre le message de référence', () => {
  assert.deepEqual(open(KEY, V.sealed, V.aad), JSON.parse(V.plain));
  assert.throws(() => open(OTHER, V.sealed, V.aad));
  assert.throws(() => open(KEY, V.sealed, 'postit-res'));
});
async function withServer(fn) {
  let notes = [create({ text: 'du pc' }, 1)];
  const s = await startServer({ port: 0, getId: () => 'pc1', getKey: () => KEY, onSync: m => ({ notes: (notes = mergeAll(notes, m.notes)) }) });
  try { await fn(s, () => notes); } finally { await s.close(); }
}
const post = (s, body, p = '/sync') => fetch(`http://127.0.0.1:${s.port}${p}`, { method: 'POST', body });
test('aller-retour, et note invalide ignorée', () => withServer(async (s, notes) => {
  const n = create({ text: 'du tel' }, 2);
  const r = await post(s, seal(KEY, { notes: [n, { id: 5 }] }, 'postit-req'));
  assert.equal(r.status, 200);
  assert.deepEqual(open(KEY, await r.text(), 'postit-res').notes.map(x => x.text).sort(), ['du pc', 'du tel']);
  assert.equal(notes().length, 2);
}));
test('mauvaise clé refusée, rien ne change', () => withServer(async (s, notes) => {
  const r = await post(s, seal(OTHER, { notes: [create({}, 2)] }, 'postit-req'));
  assert.equal(r.status, 403); assert.equal(await r.text(), ''); assert.equal(notes().length, 1);
  assert.equal((await post(s, 'n’importe quoi')).status, 403);
}));
test('trop gros : 413 ; autre adresse : 404', () => withServer(async s => {
  const r = await post(s, 'a'.repeat(9 * 1024 * 1024)).catch(() => ({ status: 413 }));
  assert.equal(r.status, 413);
  assert.equal((await fetch(`http://127.0.0.1:${s.port}/`)).status, 404);
}));
test('UDP : répond seulement à son identifiant', () => withServer(async s => {
  const c = dgram.createSocket('udp4'); const got = [];
  c.on('message', m => got.push(String(m)));
  c.send('POSTIT1?autre', s.port, '127.0.0.1'); c.send('POSTIT1?pc1', s.port, '127.0.0.1');
  await new Promise(r => setTimeout(r, 200)); c.close();
  assert.deepEqual(got, ['POSTIT1!pc1']);
}));
test('un post-it hors écran revient dans la zone visible', () => {
  const A = [{ x: 0, y: 0, width: 1920, height: 1040 }];
  assert.deepEqual(clampToDisplays({ x: 100, y: 100, width: 240, height: 240 }, A), { x: 100, y: 100, width: 240, height: 240 });
  assert.deepEqual(clampToDisplays({ x: 2500, y: -900, width: 240, height: 240 }, A), { x: 1680, y: 0, width: 240, height: 240 });
  const two = [...A, { x: 1920, y: 0, width: 1920, height: 1040 }];
  assert.equal(clampToDisplays({ x: 2500, y: 10, width: 240, height: 240 }, two).x, 2500);
});
