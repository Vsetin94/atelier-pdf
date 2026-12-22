const fs = require('node:fs'), path = require('node:path');
const { randomUUID, randomBytes } = require('node:crypto');
const { clean } = require('./notes');

/** Notes, réglages et positions des fenêtres, dans un seul fichier JSON. */
class Store {
  constructor(dir) {
    this.dir = dir;
    this.file = path.join(dir, 'postit.json');
    this.bak = this.file + '.bak';
    this.data = null;
  }

  load() {
    fs.mkdirSync(this.dir, { recursive: true });
    const raw = this.#read(this.file) || this.#read(this.bak) || {};
    this.data = {
      id: raw.id || randomUUID(),
      key: raw.key || randomBytes(32).toString('base64url'),
      port: raw.port || 47821,
      lastSync: raw.lastSync || 0,
      autoStartSet: raw.autoStartSet === true,
      reminded: raw.reminded || {}, // idNote -> dernier rappel signalé
      windows: raw.windows || {}, // idNote -> { pinned, onTop, x, y, width, height }
      notes: (raw.notes || []).map(clean).filter(Boolean),
    };
    this.save();
  }

  #read(file) {
    let text;
    try { text = fs.readFileSync(file, 'utf8'); } catch { return null; }
    try {
      const d = JSON.parse(text);
      if (d && Array.isArray(d.notes)) return d;
    } catch { /* fichier abîmé : mis de côté ci-dessous */ }
    fs.renameSync(file, `${file}.corrompu-${Date.now()}`);
    return null;
  }

  save() {
    const tmp = this.file + '.tmp';
    const fd = fs.openSync(tmp, 'w');
    try { fs.writeFileSync(fd, JSON.stringify(this.data)); fs.fsyncSync(fd); } finally { fs.closeSync(fd); }
    if (fs.existsSync(this.file)) fs.copyFileSync(this.file, this.bak);
    fs.renameSync(tmp, this.file);
  }

  newKey() { this.data.key = randomBytes(32).toString('base64url'); this.data.lastSync = 0; this.save(); }
}
module.exports = { Store };
