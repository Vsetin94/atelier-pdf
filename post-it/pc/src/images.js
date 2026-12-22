const fs = require('node:fs'), path = require('node:path');
const { createHash } = require('node:crypto');
const MAX = 2 * 1024 * 1024; // une image
const BUDGET = 2.5 * 1024 * 1024; // images d'un même message
const HASH = /^[0-9a-f]{64}$/;

/** Photos et dessins, un fichier par image, nommé par son empreinte. */
class Images {
  constructor(dir) { this.dir = dir; fs.mkdirSync(dir, { recursive: true }); }
  #file(h) { return path.join(this.dir, h); }

  put(buf) {
    const jpg = buf[0] === 0xFF && buf[1] === 0xD8, png = buf.subarray(0, 4).toString('latin1') === '\x89PNG';
    if (buf.length > MAX || !(jpg || png)) return null;
    const h = createHash('sha256').update(buf).digest('hex');
    if (!this.has(h)) { fs.writeFileSync(this.#file(h) + '.tmp', buf); fs.renameSync(this.#file(h) + '.tmp', this.#file(h)); }
    return h;
  }
  has(h) { return HASH.test(h) && fs.existsSync(this.#file(h)); }
  get(h) { return this.has(h) ? fs.readFileSync(this.#file(h)) : null; }
  list() { return fs.readdirSync(this.dir).filter(f => HASH.test(f)); }
  /** Efface les images dont plus aucune note ne se sert. */
  gc(notes) {
    const used = refs(notes);
    for (const f of fs.readdirSync(this.dir)) if (!used.has(f)) fs.rmSync(path.join(this.dir, f), { force: true });
  }

  /** Range les images reçues, puis prépare celles qui manquent à l'autre appareil. */
  receive(blobs) {
    if (!blobs || typeof blobs !== 'object') return;
    for (const [h, b64] of Object.entries(blobs)) {
      if (!HASH.test(h) || typeof b64 !== 'string' || b64.length > MAX * 1.4) continue;
      const buf = Buffer.from(b64, 'base64');
      if (createHash('sha256').update(buf).digest('hex') === h) this.put(buf);
    }
  }
  reply(notes, have) {
    if (!Array.isArray(have)) return {}; // version 1.0 : pas d'images
    const theirs = new Set(have), blobs = {}, need = [];
    let total = 0;
    for (const h of refs(notes)) {
      if (!this.has(h)) { if (theirs.has(h)) need.push(h); continue; }
      if (theirs.has(h)) continue;
      const buf = this.get(h);
      if (total && total + buf.length > BUDGET) continue;
      total += buf.length;
      blobs[h] = buf.toString('base64');
    }
    return { need, blobs };
  }
}
const refs = notes => new Set(notes.filter(n => !n.deleted).flatMap(n => [n.photo, n.drawing]).filter(Boolean));
module.exports = { Images, HASH };
