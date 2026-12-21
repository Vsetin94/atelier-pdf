// Règles communes aux deux applis : voir Note.kt côté Android et partage/vecteurs.json.
const { randomUUID } = require('node:crypto');
const style = require('./style');

const HEX = /^#[0-9A-F]{6}$/;
const MAX_TEXT = 20000;

const styleKey = n => [n.text, n.paper, n.shape, n.font, n.size, n.ink].join('|');

function merge(a, b) {
  if (a.updatedAt !== b.updatedAt) return a.updatedAt > b.updatedAt ? a : b;
  if (a.deleted !== b.deleted) return a.deleted ? a : b;
  return styleKey(a) >= styleKey(b) ? a : b;
}

function mergeAll(listA, listB) {
  const byId = new Map(listA.map(n => [n.id, n]));
  for (const n of listB) byId.set(n.id, byId.has(n.id) ? merge(byId.get(n.id), n) : n);
  return [...byId.values()];
}

const create = (patch, now = Date.now()) =>
  ({ id: randomUUID(), ...style.defaults, ...patch, updatedAt: now, deleted: false });

const edit = (note, patch, now = Date.now()) =>
  ({ ...note, ...patch, id: note.id, updatedAt: Math.max(now, note.updatedAt + 1) });

const remove = (note, now) => edit(note, { deleted: true, text: '' }, now);

function clean(raw) {
  if (!raw || typeof raw !== 'object') return null;
  if (typeof raw.id !== 'string' || !/^[\w-]{1,64}$/.test(raw.id)) return null;
  if (!Number.isSafeInteger(raw.updatedAt) || raw.updatedAt < 0 || typeof raw.text !== 'string') return null;
  const d = style.defaults;
  const color = (v, def) => (typeof v === 'string' && HEX.test(v.toUpperCase()) ? v.toUpperCase() : def);
  const size = Number.isInteger(raw.size) ? raw.size : d.size;
  return {
    id: raw.id,
    text: raw.text.slice(0, MAX_TEXT),
    paper: color(raw.paper, d.paper),
    shape: Object.hasOwn(style.shapes, raw.shape) ? raw.shape : d.shape,
    font: style.fonts.some(f => f.id === raw.font) ? raw.font : d.font,
    size: Math.min(style.sizes.max, Math.max(style.sizes.min, size)),
    ink: color(raw.ink, d.ink),
    updatedAt: raw.updatedAt,
    deleted: raw.deleted === true,
  };
}

module.exports = { merge, mergeAll, create, edit, remove, clean, MAX_TEXT };
