const path = require('path');
const fs = require('fs');
const { app, BrowserWindow, Tray, Menu, globalShortcut, ipcMain, shell, dialog, screen, desktopCapturer,
  session, nativeImage, clipboard } = require('electron');
const settings = require('./settings');
const library = require('./library');
const ff = require('./ffmpeg');
const { ReplayBuffer } = require('./recorder');
const { foregroundApp } = require('./foreground');

app.setAppUserModelId('com.yoclip.app');
if (!app.requestSingleInstanceLock()) { app.quit(); process.exit(0); }

const ASSETS = path.join(__dirname, '..', 'assets');
const RENDERER = path.join(__dirname, '..', 'renderer');
let win = null, tray = null, toastWin = null, audioWin = null, buffer = null;
let quitting = false;
let lastAudioAt = 0, silenceTimer = null;

// ---------------- displays ----------------
function selectedDisplay() {
  const s = settings.get();
  const all = screen.getAllDisplays();
  const primary = screen.getPrimaryDisplay();
  const d = all.find((x) => String(x.id) === String(s.displayId)) || primary;
  let rect = { x: d.bounds.x, y: d.bounds.y, width: Math.round(d.bounds.width * d.scaleFactor), height: Math.round(d.bounds.height * d.scaleFactor) };
  if (process.platform === 'win32') { try { rect = screen.dipToScreenRect(null, d.bounds); } catch {} }
  // ddagrab output index: primary is normally output 0; other monitors follow in enumeration order.
  const ordered = [primary, ...all.filter((x) => x.id !== primary.id)];
  return { display: d, index: Math.max(0, ordered.findIndex((x) => x.id === d.id)), rect };
}

// ---------------- windows ----------------
function createWindow(show) {
  win = new BrowserWindow({
    width: 1280, height: 800, minWidth: 900, minHeight: 600, show: false, backgroundColor: '#0c0d12',
    title: 'YO Clip', icon: path.join(ASSETS, 'icon.png'), autoHideMenuBar: true, frame: false,
    webPreferences: { preload: path.join(__dirname, 'preload.js'), contextIsolation: true, sandbox: false },
  });
  win.loadFile(path.join(RENDERER, 'index.html'));
  win.once('ready-to-show', () => { if (show) win.show(); });
  win.on('close', (e) => { if (!quitting) { e.preventDefault(); win.hide(); } });
  win.on('maximize', () => send('window:state', { maximized: true }));
  win.on('unmaximize', () => send('window:state', { maximized: false }));
}
function showWindow(view) {
  if (!win) createWindow(true);
  if (win.isMinimized()) win.restore();
  win.show(); win.focus();
  if (view) send('navigate', view);
}
function send(ch, data) { if (win && !win.isDestroyed()) win.webContents.send(ch, data); }

function createToast() {
  toastWin = new BrowserWindow({
    width: 360, height: 96, frame: false, transparent: true, resizable: false, movable: false, focusable: false,
    skipTaskbar: true, show: false, alwaysOnTop: true, hasShadow: false,
    webPreferences: { preload: path.join(__dirname, 'preload.js'), contextIsolation: true, sandbox: false },
  });
  toastWin.setAlwaysOnTop(true, 'screen-saver');
  toastWin.setIgnoreMouseEvents(true);
  toastWin.setVisibleOnAllWorkspaces(true, { visibleOnFullScreen: true });
  toastWin.loadFile(path.join(RENDERER, 'toast.html'));
}
let toastHide = null;
function toast(kind, title, sub, sound = true) {
  const s = settings.get();
  if (s.clipSound && sound && toastWin) toastWin.webContents.send('toast:sound', kind);
  if (!s.clipToast || !toastWin) return;
  const { display } = selectedDisplay();
  const wa = display.workArea;
  toastWin.setBounds({ x: wa.x + wa.width - 380, y: wa.y + 20, width: 360, height: 96 });
  toastWin.webContents.send('toast:show', { kind, title, sub });
  toastWin.showInactive();
  clearTimeout(toastHide);
  toastHide = setTimeout(() => toastWin && toastWin.hide(), kind === 'saving' ? 8000 : 2800);
}

// System audio: a hidden window grabs WASAPI loopback via getDisplayMedia and streams PCM to ffmpeg.
function createAudioCapture() {
  if (process.platform !== 'win32') return Promise.resolve(false);
  return new Promise((resolve) => {
    let done = false;
    const finish = (ok) => { if (!done) { done = true; buffer.systemAudioAvailable = ok; resolve(ok); } };
    session.defaultSession.setDisplayMediaRequestHandler(async (_req, cb) => {
      try {
        const sources = await desktopCapturer.getSources({ types: ['screen'] });
        cb({ video: sources[0], audio: 'loopback' });
      } catch { cb({}); }
    });
    audioWin = new BrowserWindow({ show: false, webPreferences: { preload: path.join(__dirname, 'preload.js'), contextIsolation: true, sandbox: false, backgroundThrottling: false } });
    audioWin.loadFile(path.join(RENDERER, 'audio.html'));
    ipcMain.once('audio:ready', (_e, ok) => finish(!!ok));
    setTimeout(() => finish(false), 6000);
  });
}
ipcMain.on('audio:pcm', (_e, data) => {
  lastAudioAt = Date.now();
  const buf = ArrayBuffer.isView(data) ? Buffer.from(data.buffer, data.byteOffset, data.byteLength) : Buffer.from(data);
  buffer && buffer.feedAudio(buf);
});
// If the audio capture ever stalls, keep ffmpeg fed with silence so video never blocks.
function startSilenceWatchdog() {
  const chunk = Buffer.alloc(48000 * 2 * 4 / 10); // 100 ms of stereo f32 silence
  silenceTimer = setInterval(() => { if (Date.now() - lastAudioAt > 400) buffer && buffer.feedAudio(chunk); }, 100);
}

// ---------------- actions ----------------
let clipBusy = false;
async function saveClip(seconds) {
  if (clipBusy) return;
  const s = settings.get();
  if (!buffer.running) { toast('error', 'Replay buffer is off', `Press ${s.hotkeyToggle} or open YO Clip to start it`); return; }
  clipBusy = true;
  const len = seconds || s.clipLength;
  toast('saving', 'Clipping…', `Saving the last ${len}s`, false);
  try {
    const gameP = foregroundApp();
    const tmpOut = path.join(buffer.dir, `out_${Date.now()}.mp4`);
    await buffer.saveClip(len, tmpOut);
    const game = await gameP;
    const out = library.newClipPath(game);
    fs.copyFileSync(tmpOut, out); fs.rmSync(tmpOut, { force: true });
    library.setMeta(out, { game });
    toast('saved', 'Clip saved!', `${game ? game + ' · ' : ''}${len}s · ${path.basename(out)}`);
    send('library:changed', { added: out });
  } catch (e) {
    toast('error', 'Clip failed', String(e.message || e).slice(0, 120));
  } finally { clipBusy = false; }
}

async function takeScreenshot() {
  try {
    const { display } = selectedDisplay();
    const size = { width: Math.round(display.size.width * display.scaleFactor), height: Math.round(display.size.height * display.scaleFactor) };
    const [sources, game] = await Promise.all([desktopCapturer.getSources({ types: ['screen'], thumbnailSize: size }), foregroundApp()]);
    const src = sources.find((x) => String(x.display_id) === String(display.id)) || sources[0];
    const out = library.newShotPath(game);
    fs.writeFileSync(out, src.thumbnail.toPNG());
    library.setMeta(out, { game });
    clipboard.writeImage(src.thumbnail);
    toast('shot', 'Screenshot saved', 'Also copied to your clipboard');
    send('library:changed', { added: out });
  } catch (e) { toast('error', 'Screenshot failed', String(e.message || e)); }
}

function toggleBuffer() {
  if (buffer.wantRunning) { buffer.stop(); toast('off', 'Replay buffer stopped', 'Clipping is paused', false); }
  else { buffer.start(); toast('on', 'Replay buffer started', `${settings.get().clipLength}s instant replay is on`, false); }
}

// ---------------- hotkeys / tray ----------------
function registerHotkeys() {
  globalShortcut.unregisterAll();
  const s = settings.get();
  const failed = [];
  const reg = (acc, fn) => { if (!acc) return; try { if (!globalShortcut.register(acc, fn)) failed.push(acc); } catch { failed.push(acc); } };
  reg(s.hotkeyClip, () => saveClip());
  reg(s.hotkeyScreenshot, () => takeScreenshot());
  reg(s.hotkeyToggle, () => toggleBuffer());
  return failed;
}

function buildTray() {
  const icon = nativeImage.createFromPath(path.join(ASSETS, 'tray.png'));
  if (!tray) { tray = new Tray(icon); tray.on('click', () => showWindow()); }
  const s = settings.get(); const st = buffer.status();
  tray.setToolTip(`YO Clip — ${st.running ? `replay buffer on (${s.clipLength}s)` : 'replay buffer off'}`);
  tray.setContextMenu(Menu.buildFromTemplate([
    { label: 'Open YO Clip', click: () => showWindow() },
    { type: 'separator' },
    { label: `Save clip (${s.hotkeyClip})`, enabled: st.running, click: () => saveClip() },
    { label: `Screenshot (${s.hotkeyScreenshot})`, click: () => takeScreenshot() },
    { label: buffer.wantRunning ? 'Stop replay buffer' : 'Start replay buffer', click: () => toggleBuffer() },
    { type: 'separator' },
    { label: 'Open clips folder', click: () => shell.openPath(library.clipsDir()) },
    { label: 'Quit YO Clip', click: () => { quitting = true; app.quit(); } },
  ]));
}

// ---------------- IPC ----------------
ipcMain.handle('settings:get', () => settings.get());
ipcMain.handle('settings:set', async (_e, patch) => {
  const prev = settings.get();
  const s = settings.set(patch);
  const restartKeys = ['fps', 'resolution', 'quality', 'encoder', 'captureMethod', 'displayId', 'systemAudio', 'micDevice', 'showCursor'];
  if (restartKeys.some((k) => k in patch && patch[k] !== prev[k]) && buffer.wantRunning) buffer.restart();
  if ('launchAtStartup' in patch) app.setLoginItemSettings({ openAtLogin: !!s.launchAtStartup, args: ['--hidden'] });
  if ('outputDir' in patch) { fs.mkdirSync(s.outputDir, { recursive: true }); send('library:changed', {}); }
  const failedHotkeys = registerHotkeys();
  buildTray();
  send('buffer:status', buffer.status());
  return { settings: s, failedHotkeys };
});
ipcMain.handle('settings:pickFolder', async () => {
  const r = await dialog.showOpenDialog(win, { properties: ['openDirectory', 'createDirectory'], defaultPath: settings.get().outputDir });
  return r.canceled ? null : r.filePaths[0];
});
ipcMain.handle('system:info', async () => ({
  displays: screen.getAllDisplays().map((d, i) => ({ id: d.id, label: `Display ${i + 1}${d.id === screen.getPrimaryDisplay().id ? ' (primary)' : ''} — ${Math.round(d.size.width * d.scaleFactor)}×${Math.round(d.size.height * d.scaleFactor)}` })),
  audioDevices: await ff.listAudioDevices(),
  systemAudio: !!buffer.systemAudioAvailable,
  platform: process.platform,
  version: app.getVersion(),
}));
ipcMain.handle('encoder:detect', async () => { const enc = await ff.detectEncoder(); settings.set({ detectedEncoder: enc }); return enc; });

ipcMain.handle('buffer:status', () => buffer.status());
ipcMain.handle('buffer:toggle', () => { toggleBuffer(); return buffer.status(); });
ipcMain.handle('clip:save', (_e, seconds) => saveClip(seconds));
ipcMain.handle('screenshot:take', () => takeScreenshot());

ipcMain.handle('library:list', () => library.list());
ipcMain.handle('library:thumb', (_e, file) => library.thumbnail(file));
ipcMain.handle('library:rename', (_e, file, name) => library.rename(file, name));
ipcMain.handle('library:delete', (_e, file) => library.remove(file));
ipcMain.handle('library:favorite', (_e, file) => library.toggleFavorite(file));
ipcMain.handle('library:trim', (_e, file, start, end, opts) => library.trim(file, start, end, opts));
ipcMain.handle('library:reveal', (_e, file) => shell.showItemInFolder(file));
ipcMain.handle('library:openFolder', () => shell.openPath(library.clipsDir()));
ipcMain.handle('library:copyPath', (_e, file) => clipboard.writeText(file));
ipcMain.handle('library:copyImage', (_e, file) => clipboard.writeImage(nativeImage.createFromPath(file)));
ipcMain.handle('library:export', async (_e, file) => {
  const r = await dialog.showSaveDialog(win, { defaultPath: path.basename(file) });
  if (r.canceled || !r.filePath) return null;
  fs.copyFileSync(file, r.filePath); return r.filePath;
});

ipcMain.on('window:min', () => win && win.minimize());
ipcMain.on('window:max', () => win && (win.isMaximized() ? win.unmaximize() : win.maximize()));
ipcMain.on('window:close', () => win && win.hide());

// ---------------- startup ----------------
app.on('second-instance', () => showWindow());
app.on('before-quit', () => { quitting = true; });
app.on('will-quit', () => { globalShortcut.unregisterAll(); clearInterval(silenceTimer); buffer && buffer.stop(); });
app.on('window-all-closed', (e) => e.preventDefault());

app.whenReady().then(async () => {
  const s = settings.load();
  buffer = new ReplayBuffer({ getSettings: settings.get, getDisplay: selectedDisplay });
  buffer.on('status', (st) => { send('buffer:status', st); if (tray) buildTray(); });
  const hidden = process.argv.includes('--hidden') || s.startMinimized;
  createWindow(!hidden);
  createToast();
  buildTray();
  const failed = registerHotkeys();
  if (failed.length) setTimeout(() => send('toast:inline', `Hotkey(s) already in use: ${failed.join(', ')}`), 2500);
  if (s.encoder === 'auto' && !s.detectedEncoder) settings.set({ detectedEncoder: await ff.detectEncoder() });
  await createAudioCapture();
  startSilenceWatchdog();
  if (s.bufferOnStartup) buffer.start();
  if (hidden) toast('on', 'YO Clip is running', `Press ${s.hotkeyClip} to clip the last ${s.clipLength}s`, false);
});
