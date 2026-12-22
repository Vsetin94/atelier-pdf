const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs'), os = require('node:os'), path = require('node:path');
const Cases = require('../src/ui/cases');
const { Images } = require('../src/images');
const { due } = require('../src/reminders');
const { create, trash, remove, clean } = require('../src/notes');
const V = require('../../partage/vecteurs.json');

for (const [i, c] of V.cases.entries()) test(`cases ${i} : ${c.op}`, () => {
  const r = c.op === 'list' ? Cases.list(c.text, c.start, c.end) : Cases[c.op](c.text, c.start);
  if (c.out === null) return assert.equal(r, null);
  assert.deepEqual(r, { text: c.out, pos: c.outEnd });
});
const png = n => Buffer.concat([Buffer.from('\x89PNG', 'latin1'), Buffer.alloc(n, n % 251)]);
const store = () => new Images(fs.mkdtempSync(path.join(os.tmpdir(), 'img-')));
test('les images circulent dans les deux sens, une seule fois', () => {
  const pc = store(), tel = store();
  const a = pc.put(png(10)), b = tel.put(png(20));
  const notes = [create({ photo: a }), create({ drawing: b })];
  const r1 = pc.reply(notes, tel.list());
  assert.deepEqual(r1.need, [b]); assert.deepEqual(Object.keys(r1.blobs), [a]);
  tel.receive(r1.blobs); pc.receive({ [b]: tel.get(b).toString('base64') });
  assert.deepEqual(pc.reply(notes, tel.list()), { need: [], blobs: {} });
});
test('image falsifiée, trop grosse ou d’un autre type refusée', () => {
  const s = store();
  s.receive({ ['a'.repeat(64)]: png(5).toString('base64'), '../x': 'AAAA' });
  assert.deepEqual(s.list(), []);
  assert.equal(s.put(Buffer.from('<svg>')), null); assert.equal(s.put(png(3e6)), null);
});
test('grosses images envoyées en plusieurs fois', () => {
  const s = store(); const notes = [1, 2, 3].map(i => create({ photo: s.put(png(1500000 + i)) }));
  assert.equal(Object.keys(s.reply(notes, []).blobs).length, 1);
});
test('ménage : la corbeille garde ses images, pas les notes effacées', () => {
  const s = store(); const a = s.put(png(1)), b = s.put(png(2));
  s.gc([trash(create({ photo: a })), remove(create({ photo: b }))]);
  assert.deepEqual(s.list(), [a]);
});
test('un téléphone en version 1.0 ne reçoit pas d’images', () => assert.deepEqual(store().reply([], undefined), {}));
test('rappels : une fois, même en retard, jamais pour la corbeille', () => {
  const t = 1e12, n = create({ remind: t }), done = {};
  assert.deepEqual(due([n], done, t - 1), []);
  assert.deepEqual(due([n], done, t + 3600e3), [n]);
  assert.deepEqual(due([n], done, t + 3601e3), []);
  assert.deepEqual(due([{ ...n, remind: t + 5 }], done, t + 10).length, 1);
  assert.deepEqual(due([trash(create({ remind: t }))], {}, t), []);
  assert.deepEqual(due([create({ remind: t })], {}, t + 2 * 86400e3), []);
});
test('une note 1.0 reçoit les réglages par défaut', () => {
  const n = clean({ id: 'a', text: 'x', updatedAt: 1, alpha: 5, category: '  À   faire ', photo: 'x' });
  assert.deepEqual([n.alpha, n.category, n.photo, n.pattern, n.trashed], [30, 'À faire', '', 'none', false]);
});
