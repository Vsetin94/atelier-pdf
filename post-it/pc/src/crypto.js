const { createCipheriv, createDecipheriv, randomBytes } = require('node:crypto');

function seal(key, obj, aad) {
  const iv = randomBytes(12);
  const c = createCipheriv('aes-256-gcm', Buffer.from(key, 'base64url'), iv);
  c.setAAD(Buffer.from(aad));
  return Buffer.concat([iv, c.update(JSON.stringify(obj), 'utf8'), c.final(), c.getAuthTag()]).toString('base64');
}

function open(key, b64, aad) {
  const buf = Buffer.from(b64, 'base64');
  if (buf.length < 28) throw new Error('message trop court');
  const d = createDecipheriv('aes-256-gcm', Buffer.from(key, 'base64url'), buf.subarray(0, 12), { authTagLength: 16 });
  d.setAAD(Buffer.from(aad));
  d.setAuthTag(buf.subarray(-16));
  return JSON.parse(Buffer.concat([d.update(buf.subarray(12, -16)), d.final()]).toString('utf8'));
}
module.exports = { seal, open };
