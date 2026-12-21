const { contextBridge, ipcRenderer: ipc } = require('electron');
const send = name => (...a) => ipc.send(name, ...a);
const call = name => (...a) => ipc.invoke(name, ...a);
contextBridge.exposeInMainWorld('postit', {
  init: call('init'), qr: call('qr'), newKey: call('newKey'), remove: call('delete'),
  edit: send('edit'), create: send('new'), pin: send('pin'), unpin: send('unpin'), style: send('style'), onTop: send('onTop'),
  gripStart: send('gripStart'), gripMove: send('gripMove'), gripEnd: send('gripEnd'),
  onState: fn => ipc.on('state', (_e, s) => fn(s)),
});
