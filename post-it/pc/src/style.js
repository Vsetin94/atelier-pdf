const fs = require('node:fs'), path = require('node:path');
// Installé : à côté de l'appli (extraResources). En développement : post-it/partage.
const packaged = path.join(process.resourcesPath || '', 'partage');
const dir = process.resourcesPath && fs.existsSync(packaged) ? packaged : path.join(__dirname, '../../partage');
module.exports = { ...JSON.parse(fs.readFileSync(path.join(dir, 'style.json'), 'utf8')), dir };
