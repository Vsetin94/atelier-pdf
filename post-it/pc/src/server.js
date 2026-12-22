const http = require('node:http'), dgram = require('node:dgram');
const { seal, open } = require('./crypto');
const { clean } = require('./notes');
const MAX_BODY = 8 * 1024 * 1024;

/** Reçoit les notes du téléphone. Sans la clé du QR code, on n'obtient qu'un 403 vide. */
async function startServer({ port, getId, getKey, onSync }) {
  const server = http.createServer((req, res) => {
    const end = (code, body = '') => { res.writeHead(code, { 'Content-Type': 'text/plain', Connection: 'close' }); res.end(body); };
    if (req.method !== 'POST' || req.url !== '/sync') return end(404);
    const chunks = []; let size = 0, tooBig = false;
    req.on('data', c => {
      size += c.length;
      if (size <= MAX_BODY) chunks.push(c);
      else if (!tooBig) { tooBig = true; chunks.length = 0; end(413); }
    });
    req.on('error', () => {});
    req.on('end', () => {
      if (tooBig) return;
      let msg;
      try { msg = open(getKey(), Buffer.concat(chunks).toString('latin1'), 'postit-req'); } catch { return end(403); }
      if (!msg || !Array.isArray(msg.notes)) return end(400);
      try { end(200, seal(getKey(), onSync({ ...msg, notes: msg.notes.map(clean).filter(Boolean) }), 'postit-res')); }
      catch (e) { console.error(e); end(500); }
    });
  });
  server.requestTimeout = 20000;
  await new Promise((ok, ko) => { server.once('error', ko); server.listen(port, '0.0.0.0', ok); });
  server.on('error', console.error);
  const actual = server.address().port;

  // Permet au téléphone de retrouver le PC quand son adresse a changé.
  const udp = dgram.createSocket('udp4');
  udp.on('error', e => console.error('découverte', e.message));
  udp.on('message', (m, from) => {
    if (m.toString() === 'POSTIT1?' + getId()) udp.send('POSTIT1!' + getId(), from.port, from.address);
  });
  await new Promise(ok => { udp.once('error', ok); udp.bind(actual, '0.0.0.0', ok); });

  return {
    port: actual,
    close: () => new Promise(ok => { try { udp.close(); } catch { /* déjà fermé */ } server.close(ok); server.closeAllConnections(); }),
  };
}
module.exports = { startServer };
