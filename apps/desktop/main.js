// Gorilla Hunt for PC: opens the live online game (always the newest version) in its own window.
const { app, BrowserWindow, shell, session, Menu } = require('electron');
const path = require('path');
const SITE = 'https://prezesanarchiagg-sketch.github.io/24-7-bot/';
const GAME = SITE + 'play.html?app=pc';

function createWindow() {
  const win = new BrowserWindow({
    width: 1280, height: 760, minWidth: 800, minHeight: 480, backgroundColor: '#0f0d08',
    title: 'Gorilla Hunt', icon: path.join(__dirname, 'build', 'icon.png'), autoHideMenuBar: true,
    webPreferences: { contextIsolation: true, sandbox: true, backgroundThrottling: false },
  });
  Menu.setApplicationMenu(null);
  // voice chat needs the microphone; nothing else is allowed
  session.defaultSession.setPermissionRequestHandler((wc, perm, cb) => cb(['media', 'pointerLock', 'fullscreen', 'clipboard-sanitized-write'].includes(perm)));
  // Discord, TikTok and other links open in your normal browser
  win.webContents.setWindowOpenHandler(({ url }) => { shell.openExternal(url); return { action: 'deny' }; });
  win.webContents.on('will-navigate', (e, url) => { if (!url.startsWith(SITE)) { e.preventDefault(); shell.openExternal(url); } });
  win.webContents.on('before-input-event', (e, input) => {
    if (input.type === 'keyDown' && input.key === 'F11') { win.setFullScreen(!win.isFullScreen()); e.preventDefault(); }
    if (input.type === 'keyDown' && input.key === 'F5') { win.webContents.reload(); e.preventDefault(); }
  });
  win.webContents.on('did-fail-load', (e, code, desc, url, isMain) => { if (isMain) win.loadFile(path.join(__dirname, 'offline.html')); });
  win.loadURL(GAME);
}
app.whenReady().then(createWindow);
app.on('window-all-closed', () => app.quit());
