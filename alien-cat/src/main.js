const { app, BrowserWindow, ipcMain, dialog, shell, screen, globalShortcut, safeStorage, nativeImage } = require("electron");
const path = require("path");
const fs = require("fs");
const { execFile } = require("child_process");
const { Agent } = require("./agent");
const { captureScreen, toDip } = require("./computer");

const ICON = path.join(__dirname, "..", "assets", "cat.png");
let win = null;
let overlay = null;
let hiddenForTurn = false;

// ---------- settings ----------
const settingsFile = () => path.join(app.getPath("userData"), "settings.json");
const DEFAULTS = { name: "Glim", computerControl: true, autoApprove: false, hideWhileActing: true, voice: true, apiKey: "" };
let settings = { ...DEFAULTS };

function loadSettings() {
  try {
    const raw = JSON.parse(fs.readFileSync(settingsFile(), "utf8"));
    settings = { ...DEFAULTS, ...raw, apiKey: "" };
    if (raw.apiKeyEnc && safeStorage.isEncryptionAvailable()) {
      settings.apiKey = safeStorage.decryptString(Buffer.from(raw.apiKeyEnc, "base64"));
    } else if (raw.apiKeyPlain) {
      settings.apiKey = raw.apiKeyPlain;
    }
  } catch {
    settings = { ...DEFAULTS };
  }
}

function saveSettings() {
  const { apiKey, ...rest } = settings;
  const out = { ...rest };
  if (apiKey) {
    if (safeStorage.isEncryptionAvailable()) out.apiKeyEnc = safeStorage.encryptString(apiKey).toString("base64");
    else out.apiKeyPlain = apiKey;
  }
  fs.mkdirSync(path.dirname(settingsFile()), { recursive: true });
  fs.writeFileSync(settingsFile(), JSON.stringify(out, null, 2));
}

const publicSettings = () => ({ ...settings, apiKey: "", hasKey: Boolean(settings.apiKey || process.env.ANTHROPIC_API_KEY) });

// ---------- windows ----------
function createWindow() {
  win = new BrowserWindow({
    width: 1100,
    height: 760,
    minWidth: 420,
    minHeight: 520,
    backgroundColor: "#141614",
    title: "Alien Cat",
    icon: nativeImage.createFromPath(ICON),
    webPreferences: { preload: path.join(__dirname, "preload.js"), contextIsolation: true, sandbox: false },
  });
  win.loadFile(path.join(__dirname, "renderer", "index.html"));
  win.on("closed", () => app.quit()); // the overlay alone shouldn't keep the app alive
  win.webContents.setWindowOpenHandler(({ url }) => {
    if (/^https:\/\//.test(url)) shell.openExternal(url);
    return { action: "deny" };
  });
}

function createOverlay() {
  const d = screen.getPrimaryDisplay();
  overlay = new BrowserWindow({
    ...d.bounds,
    transparent: true,
    frame: false,
    resizable: false,
    movable: false,
    focusable: false,
    skipTaskbar: true,
    hasShadow: false,
    alwaysOnTop: true,
    show: false,
    webPreferences: { preload: path.join(__dirname, "preload.js"), contextIsolation: true, sandbox: false },
  });
  overlay.setAlwaysOnTop(true, "screen-saver");
  overlay.setIgnoreMouseEvents(true);
  overlay.setVisibleOnAllWorkspaces(true, { visibleOnFullScreen: true });
  overlay.loadFile(path.join(__dirname, "overlay", "overlay.html"));
  overlay.once("ready-to-show", () => overlay.showInactive());
}

const toRenderer = (channel, data) => win && !win.isDestroyed() && win.webContents.send(channel, data);
const toOverlay = (channel, data) => overlay && !overlay.isDestroyed() && overlay.webContents.send(channel, data);

// ---------- agent hooks ----------
function describeAction(name, input) {
  const at = input?.coordinate ? ` at (${input.coordinate.join(", ")})` : "";
  switch (name) {
    case "type": return `Type this text:\n\n"${String(input.text).slice(0, 400)}"`;
    case "key": return `Press ${input.text}${input.repeat > 1 ? ` ×${input.repeat}` : ""}`;
    case "hold_key": return `Hold ${input.text} for ${input.duration}s`;
    case "scroll": return `Scroll ${input.scroll_direction} by ${input.scroll_amount}${at}`;
    case "left_click_drag": return `Drag from (${input.start_coordinate}) to (${input.coordinate})`;
    case "open": return `Open ${input.type}: ${input.target}`;
    default: return `${name.replace(/_/g, " ")}${at}${input?.text ? ` holding ${input.text}` : ""}`;
  }
}

async function approve(name, input) {
  const parent = win && win.isVisible() && !win.isMinimized() ? win : undefined;
  const { response } = await dialog.showMessageBox(parent, {
    type: "question",
    title: `${settings.name} wants to use your computer`,
    message: `${settings.name} wants to:`,
    detail: describeAction(name, input),
    buttons: ["Allow", "Allow all for this task", "Deny"],
    defaultId: 0,
    cancelId: 2,
    icon: nativeImage.createFromPath(ICON),
  });
  return ["yes", "all", "no"][response];
}

async function beforeAct(name) {
  toOverlay("status", { text: describeAction(name, {}).split("\n")[0] });
  if (settings.hideWhileActing && win && win.isVisible() && !win.isMinimized() && !hiddenForTurn) {
    hiddenForTurn = true;
    win.minimize();
    await new Promise((r) => setTimeout(r, 450)); // let the minimize animation finish before acting
  }
}

function afterTurn() {
  toOverlay("status", null);
  if (hiddenForTurn && win) {
    hiddenForTurn = false;
    win.restore();
    win.showInactive();
  }
}

async function showOnScreen(input) {
  const seconds = Math.min(120, Math.max(2, input.seconds || 8));
  if (input.kind === "clear") {
    toOverlay("clear");
    return "Cleared.";
  }
  if (input.kind === "highlight") {
    const [x0, y0, x1, y1] = input.region;
    const b = screen.getPrimaryDisplay().bounds;
    const a = toDip([Math.min(x0, x1), Math.min(y0, y1)]);
    const c = toDip([Math.max(x0, x1), Math.max(y0, y1)]);
    toOverlay("highlight", { x: a.x - b.x, y: a.y - b.y, w: c.x - a.x, h: c.y - a.y, label: input.title || "", seconds });
    return "Highlight shown.";
  }
  toOverlay("card", { title: input.title || settings.name, text: input.text || "", seconds });
  return "Card shown.";
}

const pendingModels = new Map();
let modelSeq = 0;

function modelsDir() {
  const dir = path.join(app.getPath("documents"), "Alien Cat Models");
  fs.mkdirSync(dir, { recursive: true });
  return dir;
}

function buildModel(spec) {
  const id = ++modelSeq;
  if (hiddenForTurn && win) win.restore();
  return new Promise((resolve, reject) => {
    pendingModels.set(id, { resolve, reject, spec });
    toRenderer("build-model", { id, spec });
    setTimeout(() => {
      if (pendingModels.has(id)) {
        pendingModels.delete(id);
        reject(new Error("The 3D viewer did not answer in time."));
      }
    }, 60000);
  });
}

ipcMain.on("model-built", (_e, { id, glb, stl, error, stats }) => {
  const job = pendingModels.get(id);
  if (!job) return;
  pendingModels.delete(id);
  if (error) return job.reject(new Error(error));
  const safe = String(job.spec.name || "model").toLowerCase().replace(/[^a-z0-9-_]+/g, "-").replace(/^-+|-+$/g, "").slice(0, 60) || "model";
  const stamp = new Date().toISOString().slice(0, 19).replace(/[:T]/g, "-");
  const base = path.join(modelsDir(), `${safe}-${stamp}`);
  fs.writeFileSync(`${base}.glb`, Buffer.from(glb));
  fs.writeFileSync(`${base}.stl`, Buffer.from(stl));
  toRenderer("model-saved", { id, glb: `${base}.glb`, stl: `${base}.stl` });
  job.resolve(`Model built (${stats}). It is showing in the 3D viewer. Saved:\n${base}.glb\n${base}.stl`);
});

async function openThing({ target, type }) {
  if (type === "url") {
    if (!/^https?:\/\//i.test(target)) throw new Error("Only http and https links can be opened.");
    await shell.openExternal(target);
    return `Opened ${target}`;
  }
  if (type === "path") {
    const p = target.replace(/^~(?=$|[\\/])/, app.getPath("home"));
    const err = await shell.openPath(p);
    if (err) throw new Error(err);
    return `Opened ${p}`;
  }
  if (!/^[\w .+()\-]{1,80}$/.test(target)) throw new Error("That app name has characters I won't pass to the system.");
  await new Promise((resolve, reject) => {
    const done = (e) => (e ? reject(new Error(`Couldn't open ${target}: ${e.message}`)) : resolve());
    if (process.platform === "darwin") execFile("open", ["-a", target], done);
    else if (process.platform === "win32") execFile("cmd.exe", ["/c", "start", '""', `"${target}"`], { windowsVerbatimArguments: true }, done);
    else {
      const child = require("child_process").spawn(target.toLowerCase().replace(/ /g, "-"), [], { detached: true, stdio: "ignore" });
      child.on("error", done);
      child.on("spawn", () => { child.unref(); done(); });
    }
  });
  return `Launched ${target}`;
}

const agent = new Agent({
  emit: (ev) => toRenderer("agent-event", ev),
  approve,
  beforeAct,
  afterTurn,
  showOnScreen,
  buildModel,
  openThing,
  settings: () => settings,
});

// ---------- IPC from the chat window ----------
ipcMain.handle("get-settings", () => publicSettings());
ipcMain.handle("set-settings", (_e, next) => {
  const { apiKey, clearKey, ...rest } = next || {};
  settings = { ...settings, ...rest };
  if (clearKey) settings.apiKey = "";
  if (apiKey) settings.apiKey = String(apiKey).trim();
  saveSettings();
  return publicSettings();
});
ipcMain.handle("send", (_e, content) => {
  agent.send(content); // events stream back over "agent-event"
  return true;
});
ipcMain.handle("stop", () => agent.stop());
ipcMain.handle("reset", () => agent.reset());
ipcMain.handle("snap-screen", async () => {
  const wasVisible = win.isVisible() && !win.isMinimized();
  if (wasVisible) {
    win.minimize();
    await new Promise((r) => setTimeout(r, 500));
  }
  try {
    return await captureScreen();
  } finally {
    if (wasVisible) win.restore();
  }
});
ipcMain.handle("open-models-folder", () => shell.openPath(modelsDir()));
ipcMain.handle("show-file", (_e, p) => {
  if (typeof p === "string" && p.startsWith(modelsDir())) shell.showItemInFolder(p);
});

// ---------- app lifecycle ----------
app.whenReady().then(() => {
  loadSettings();
  if (process.platform === "darwin" && app.dock) app.dock.setIcon(nativeImage.createFromPath(ICON));
  createWindow();
  createOverlay();
  globalShortcut.register("CommandOrControl+Shift+X", () => {
    agent.stop();
    toOverlay("card", { title: "Stopped", text: `${settings.name} let go of the mouse.`, seconds: 3 });
  });
  app.on("activate", () => {
    if (BrowserWindow.getAllWindows().length === 0) createWindow();
  });
});

app.on("will-quit", () => globalShortcut.unregisterAll());
app.on("window-all-closed", () => app.quit());
