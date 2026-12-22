const { contextBridge, ipcRenderer: ipc } = require('electron');
const send = name => (...a) => ipc.send(name, ...a);
const call = name => (...a) => ipc.invoke(name, ...a);
contextBridge.exposeInMainWorld('postit', {
  init: call('init'), qr: call('qr'), newKey: call('newKey'), remove: call('delete'), purge: call('purge'), image: call('image'), setImage: call('setImage'),
  edit: send('edit'), create: send('new'), pin: send('pin'), unpin: send('unpin'), style: send('style'), onTop: send('onTop'), restore: send('restore'), draw: send('draw'), calm: send('calm'),
  gripStart: send('gripStart'), gripMove: send('gripMove'), gripEnd: send('gripEnd'),
  onRing: fn => ipc.on('ring', () => fn()),
  onState: fn => ipc.on('state', (_e, s) => fn(s)),
});
