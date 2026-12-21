const { app, BrowserWindow, Tray, Menu, ipcMain, screen, nativeImage, dialog } = require('electron');
const os = require('node:os'), path = require('node:path');
const { pathToFileURL } = require('node:url');
const QRCode = require('qrcode');
const style = require('./style');
const { Store } = require('./store');
const { startServer } = require('./server');
const { clampToDisplays } = require('./layout');
const notes = require('./notes');

const BAR = 38; // hauteur de la barre d'outils, sous la forme
const MIN = 130;
const AT_LOGIN = '--demarrage';
const ICON = path.join(__dirname, '../icon.png');

// Rien ne sort du réseau local : le navigateur intégré (dictionnaires, composants…) n'a aucun accès au réseau.
// La liaison avec le téléphone passe par Node et n'est pas concernée.
app.commandLine.appendSwitch('host-resolver-rules', 'MAP * ~NOTFOUND');
app.commandLine.appendSwitch('no-proxy-server');
app.commandLine.appendSwitch('disable-component-update');

if (process.env.POSTIT_DATA) app.setPath('userData', process.env.POSTIT_DATA);
if (!app.requestSingleInstanceLock()) app.quit();
else app.whenReady().then(start).catch(e => { dialog.showErrorBox('Post-it', String(e.stack || e)); app.exit(1); });

let store, server, tray, listWin, styleWin, styleId, saveTimer, quitting = false;
const noteWins = new Map();

const active = () => store.data.notes.filter(n => !n.deleted);
const find = id => store.data.notes.find(n => n.id === id && !n.deleted);
const winState = id => (store.data.windows[id] ||= { pinned: false });

function saveNow() {
  clearTimeout(saveTimer); saveTimer = null;
  try { store.save(); } catch (e) { console.error('enregistrement impossible', e); }
}
const saveSoon = () => { saveTimer ||= setTimeout(saveNow, 300); };

async function start() {
  Menu.setApplicationMenu(null);
  store = new Store(app.getPath('userData'));
  store.load();
  for (let i = 0; i <= 10 && !server; i++) {
    try {
      server = await startServer({ port: store.data.port + i, getId: () => store.data.id, getKey: () => store.data.key, onSync });
      store.data.port = server.port;
    } catch (e) { console.error('port occupé', e.message); }
  }
  if (app.isPackaged && !store.data.autoStartSet) {
    app.setLoginItemSettings({ openAtLogin: true, args: [AT_LOGIN] });
    store.data.autoStartSet = true;
  }
  saveNow();

  tray = new Tray(nativeImage.createFromPath(ICON).resize({ width: 32, height: 32 }));
  tray.setToolTip('Post-it');
  tray.on('click', showList);
  updateTray();

  for (const n of active()) if (winState(n.id).pinned) openNote(n.id);
  if (!process.argv.includes(AT_LOGIN)) showList();
  screen.on('display-removed', reclamp);
  screen.on('display-metrics-changed', reclamp);
}

app.on('second-instance', () => store && showList());
app.on('window-all-closed', () => {}); // l'appli reste dans la zone de notification
app.on('before-quit', () => { quitting = true; if (store?.data) saveNow(); });

const loginSettings = () => app.getLoginItemSettings({ args: [AT_LOGIN] }).openAtLogin;
function updateTray() {
  tray.setContextMenu(Menu.buildFromTemplate([
    { label: 'Nouveau post-it', click: () => newNote() },
    { label: 'Mes post-it', click: showList },
    { type: 'separator' },
    { label: 'Lancer au démarrage de Windows', type: 'checkbox', checked: loginSettings(), enabled: app.isPackaged,
      click: i => app.setLoginItemSettings({ openAtLogin: i.checked, args: [AT_LOGIN] }) },
    { label: 'Quitter', click: () => app.quit() },
  ]));
}

const web = () => ({ preload: path.join(__dirname, 'preload.js'), contextIsolation: true, sandbox: true, spellcheck: false });
function lock(win) {
  win.webContents.setWindowOpenHandler(() => ({ action: 'deny' }));
  win.webContents.on('will-navigate', e => e.preventDefault());
}

// ---------- Fenêtres ----------
function showList() {
  if (listWin) { if (listWin.isMinimized()) listWin.restore(); listWin.show(); return listWin.focus(); }
  listWin = new BrowserWindow({ width: 860, height: 640, minWidth: 460, minHeight: 420, title: 'Mes post-it', icon: ICON, backgroundColor: '#ECEEF2', webPreferences: web() });
  lock(listWin);
  listWin.loadFile(path.join(__dirname, 'ui/liste.html'));
  listWin.on('closed', () => { listWin = null; });
}

const areas = () => screen.getAllDisplays().map(d => d.workArea);
function firstPlace() {
  const a = screen.getPrimaryDisplay().workArea, i = noteWins.size;
  return { x: a.x + a.width - 270 - (Math.floor(i / 3) % 5) * 260, y: a.y + 24 + (i % 3) * 290, width: 240, height: 240 + BAR };
}
function openNote(id, focus = false) {
  if (noteWins.has(id)) { const w = noteWins.get(id); w.show(); if (focus) w.focus(); return; }
  const s = winState(id);
  s.pinned = true;
  const b = clampToDisplays(s.width ? { x: s.x, y: s.y, width: s.width, height: s.height } : firstPlace(), areas());
  Object.assign(s, b);
  const w = new BrowserWindow({
    ...b, frame: false, transparent: true, hasShadow: false, resizable: false, maximizable: false, minimizable: false,
    fullscreenable: false, skipTaskbar: true, show: false, alwaysOnTop: !!s.onTop, title: 'Post-it', icon: ICON, webPreferences: web(),
  });
  noteWins.set(id, w);
  lock(w);
  w.loadFile(path.join(__dirname, 'ui/note.html'), { query: { id } });
  w.once('ready-to-show', () => (focus ? w.show() : w.showInactive()));
  w.on('moved', () => remember(id));
  w.on('move', () => remember(id));
  // Un post-it reste affiché jusqu'à ce qu'on le retire ou le supprime dans l'appli : Alt+F4 n'y fait rien,
  // et la fermeture de Windows n'est pas un retrait.
  w.on('close', e => { if (!quitting) e.preventDefault(); });
  w.webContents.on('render-process-gone', () => { if (!quitting && !w.isDestroyed()) w.reload(); });
  w.on('closed', () => {
    noteWins.delete(id);
    if (styleId === id) styleWin?.close();
  });
  saveSoon();
}
function remember(id) {
  const w = noteWins.get(id);
  if (!w || w.isDestroyed()) return;
  const { x, y } = w.getBounds();
  Object.assign(winState(id), { x, y });
  saveSoon();
}
function reclamp() {
  for (const [id, w] of noteWins) {
    const b = w.getBounds(), c = clampToDisplays(b, areas());
    if (c.x !== b.x || c.y !== b.y) { w.setBounds(c); remember(id); }
  }
}
function unpin(id) {
  winState(id).pinned = false;
  noteWins.get(id)?.destroy();
  saveSoon(); broadcast();
}

function openStyle(id) {
  if (!find(id)) return;
  if (styleWin) styleWin.close();
  const from = (noteWins.get(id) || listWin)?.getBounds() || firstPlace();
  const width = 340, height = 715;
  const area = screen.getDisplayMatching(from).workArea;
  const left = from.x - width - 8;
  const x = left >= area.x ? left : Math.min(from.x + from.width + 8, area.x + area.width - width);
  const y = Math.max(area.y, Math.min(from.y, area.y + area.height - height));
  const w = new BrowserWindow({ x, y, width, height: Math.min(height, area.height), resizable: false, maximizable: false, minimizable: false,
    skipTaskbar: true, alwaysOnTop: true, title: 'Style du post-it', icon: ICON, backgroundColor: '#ECEEF2', webPreferences: web() });
  styleWin = w; styleId = id;
  lock(w);
  w.loadFile(path.join(__dirname, 'ui/style.html'), { query: { id } });
  w.on('closed', () => { if (styleWin === w) { styleWin = null; styleId = null; } });
}

// ---------- Notes ----------
function state() {
  return {
    notes: active().sort((a, b) => b.updatedAt - a.updatedAt)
      .map(n => ({ ...n, pinned: noteWins.has(n.id), onTop: !!store.data.windows[n.id]?.onTop })),
    lastSync: store.data.lastSync, serverOk: !!server,
  };
}
function broadcast(exceptId) {
  const s = state();
  for (const w of BrowserWindow.getAllWindows()) {
    if (!w.isDestroyed() && w.webContents.id !== exceptId) w.webContents.send('state', s);
  }
}
function put(note) {
  const i = store.data.notes.findIndex(n => n.id === note.id);
  if (i < 0) store.data.notes.push(note); else store.data.notes[i] = note;
  saveSoon();
}
function newNote(from) {
  const like = from && find(from);
  const n = notes.create(like ? { paper: like.paper, shape: like.shape, font: like.font, size: like.size, ink: like.ink } : {});
  put(n);
  openNote(n.id, true);
  broadcast();
}
function onSync(incoming) {
  const known = new Set(store.data.notes.map(n => n.id));
  store.data.notes = notes.mergeAll(store.data.notes, incoming);
  store.data.lastSync = Date.now();
  for (const n of store.data.notes) {
    if (n.deleted) forgetWindow(n.id);
    else if (!known.has(n.id)) openNote(n.id); // un nouveau post-it du téléphone s'affiche sur le bureau
  }
  saveSoon();
  setImmediate(broadcast);
  return store.data.notes;
}
function forgetWindow(id) {
  const w = noteWins.get(id);
  delete store.data.windows[id];
  w?.destroy();
  if (styleId === id) styleWin?.close();
}

// ---------- Échanges avec les pages ----------
ipcMain.handle('init', () => ({ style: { ...style, dir: undefined }, fontsUrl: pathToFileURL(path.join(style.dir, 'polices')).href + '/', state: state() }));
ipcMain.on('edit', (e, id, patch) => {
  const n = find(id);
  if (!n) return;
  const next = notes.clean({ ...notes.edit(n, patch), deleted: false });
  if (next) { put(next); broadcast(e.sender.id); }
});
ipcMain.on('new', (_e, from) => newNote(from));
ipcMain.on('pin', (_e, id) => { if (find(id)) { openNote(id, true); broadcast(); } });
ipcMain.on('unpin', (_e, id) => unpin(id));
ipcMain.on('style', (_e, id) => openStyle(id));
ipcMain.on('onTop', (_e, id) => {
  const s = winState(id);
  s.onTop = !s.onTop;
  noteWins.get(id)?.setAlwaysOnTop(s.onTop);
  saveSoon(); broadcast();
});
ipcMain.handle('delete', async (e, id) => {
  const n = find(id);
  if (!n) return;
  if (n.text.trim()) {
    const { response } = await dialog.showMessageBox(BrowserWindow.fromWebContents(e.sender), {
      type: 'question', buttons: ['Supprimer', 'Annuler'], defaultId: 1, cancelId: 1, title: 'Supprimer le post-it',
      message: 'Supprimer ce post-it ?', detail: 'Il disparaîtra aussi du téléphone.' });
    if (response !== 0) return;
  }
  const current = find(id);
  if (!current) return;
  put(notes.remove(current));
  forgetWindow(id);
  broadcast();
});
// Redimensionnement maison : les fenêtres transparentes ne se redimensionnent pas de façon fiable sous Windows.
let grip = null;
ipcMain.on('gripStart', (_e, id) => {
  const w = noteWins.get(id);
  if (w) grip = { id, from: screen.getCursorScreenPoint(), bounds: w.getBounds() };
});
ipcMain.on('gripMove', () => {
  const w = grip && noteWins.get(grip.id);
  if (!w) return;
  const p = screen.getCursorScreenPoint();
  const b = { ...grip.bounds,
    width: Math.max(MIN, grip.bounds.width + p.x - grip.from.x),
    height: Math.max(MIN + BAR, grip.bounds.height + p.y - grip.from.y) };
  w.setBounds(b);
  Object.assign(winState(grip.id), b);
});
ipcMain.on('gripEnd', () => { grip = null; saveSoon(); });

function hosts() {
  const virtual = /vethernet|virtualbox|vmware|wsl|docker|vpn/i;
  const rank = h => (virtual.test(h.name) ? 10 : 0) + (h.address.startsWith('192.168.') ? 0 : 1);
  return Object.entries(os.networkInterfaces())
    .flatMap(([name, l]) => l.filter(a => a.family === 'IPv4' && !a.internal && !a.address.startsWith('169.254.')).map(a => ({ name, address: a.address })))
    .sort((a, b) => rank(a) - rank(b)).map(h => h.address).slice(0, 6);
}
ipcMain.handle('qr', async () => {
  if (!server) return null;
  const { id, key } = store.data;
  const text = JSON.stringify({ p: 'postit', v: 1, id, key, port: server.port, hosts: hosts(), name: os.hostname() });
  return QRCode.toDataURL(text, { margin: 2, width: 560, errorCorrectionLevel: 'L' });
});
ipcMain.handle('newKey', async e => {
  const { response } = await dialog.showMessageBox(BrowserWindow.fromWebContents(e.sender), {
    type: 'question', buttons: ['Dissocier', 'Annuler'], defaultId: 1, cancelId: 1, title: 'Dissocier le téléphone',
    message: 'Dissocier le téléphone ?', detail: 'Il faudra scanner un nouveau QR code pour le relier. Aucun post-it n’est supprimé.' });
  if (response === 0) { store.newKey(); broadcast(); }
});
