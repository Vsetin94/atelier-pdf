// Règles communes aux deux applis : voir Note.kt côté Android et partage/vecteurs.json.
const { randomUUID } = require('node:crypto');
const style = require('./style');
const { HASH } = require('./images');

const HEX = /^#[0-9A-F]{6}$/;
const MAX_TEXT = 20000;

// Ordre fixe, identique dans Note.kt : il départage deux versions de même date.
const FIELDS = ['text', 'paper', 'shape', 'font', 'size', 'ink', 'bold', 'underline', 'strike', 'align', 'pattern', 'pin', 'alpha',
  'photo', 'drawing', 'category', 'remind', 'locked', 'trashed'];
const styleKey = n => FIELDS.map(f => n[f]).join('|');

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

const trash = (note, now) => edit(note, { trashed: true }, now);
/** Effacement définitif : il ne reste qu'une trace vide, pour que l'autre appareil efface aussi. */
const remove = (note, now) => edit(note, { deleted: true, text: '', photo: '', drawing: '', category: '', remind: 0 }, now);

function clean(raw) {
  if (!raw || typeof raw !== 'object') return null;
  if (typeof raw.id !== 'string' || !/^[\w-]{1,64}$/.test(raw.id)) return null;
  if (!Number.isSafeInteger(raw.updatedAt) || raw.updatedAt < 0 || typeof raw.text !== 'string') return null;
  const d = style.defaults;
  const color = (v, def) => (typeof v === 'string' && HEX.test(v.toUpperCase()) ? v.toUpperCase() : def);
  const int = (v, def, { min, max }) => Math.min(max, Math.max(min, Number.isInteger(v) ? v : def));
  const one = (v, set, def) => (typeof v === 'string' && Object.hasOwn(set, v) ? v : def);
  const hash = v => (typeof v === 'string' && HASH.test(v) ? v : '');
  return {
    id: raw.id,
    text: raw.text.slice(0, MAX_TEXT),
    paper: color(raw.paper, d.paper),
    shape: one(raw.shape, style.shapes, d.shape),
    font: style.fonts.some(f => f.id === raw.font) ? raw.font : d.font,
    size: int(raw.size, d.size, style.sizes),
    ink: color(raw.ink, d.ink),
    bold: raw.bold === true,
    underline: raw.underline === true,
    strike: raw.strike === true,
    align: one(raw.align, style.aligns, d.align),
    pattern: one(raw.pattern, style.patterns, d.pattern),
    pin: one(raw.pin, style.pins, d.pin),
    alpha: int(raw.alpha, d.alpha, style.alpha),
    photo: hash(raw.photo),
    drawing: hash(raw.drawing),
    category: typeof raw.category === 'string' ? raw.category.replace(/\s+/g, ' ').trim().slice(0, 30) : '',
    remind: Number.isSafeInteger(raw.remind) && raw.remind > 0 ? raw.remind : 0,
    locked: raw.locked === true,
    trashed: raw.trashed === true,
    updatedAt: raw.updatedAt,
    deleted: raw.deleted === true,
  };
}

module.exports = { merge, mergeAll, create, edit, trash, remove, clean, MAX_TEXT };
