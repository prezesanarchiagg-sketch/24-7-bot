const fs = require('fs');
const path = require('path');
const { app } = require('electron');

const DEFAULTS = {
  clipLength: 30,            // seconds saved when the clip hotkey is pressed
  fps: 60,
  resolution: 'native',      // 'native' | '1440' | '1080' | '720'
  quality: 'high',           // 'low' | 'medium' | 'high' | 'ultra'
  encoder: 'auto',           // 'auto' | 'nvenc' | 'amf' | 'qsv' | 'x264'
  captureMethod: 'ddagrab',  // 'ddagrab' (fast, GPU) | 'gdigrab' (compatibility)
  displayId: null,           // null = primary display
  systemAudio: true,
  micDevice: '',             // dshow device name, '' = off
  hotkeyClip: 'F8',
  hotkeyScreenshot: 'F10',
  hotkeyToggle: 'Shift+F8',
  outputDir: '',             // '' = Videos/YO Clip
  bufferOnStartup: true,
  launchAtStartup: false,
  startMinimized: false,
  clipSound: true,
  clipToast: true,
  showCursor: true,
  detectedEncoder: null,
};

let current = null;
const file = () => path.join(app.getPath('userData'), 'settings.json');

function load() {
  try { current = { ...DEFAULTS, ...JSON.parse(fs.readFileSync(file(), 'utf8')) }; }
  catch { current = { ...DEFAULTS }; }
  if (!current.outputDir) current.outputDir = path.join(app.getPath('videos'), 'YO Clip');
  fs.mkdirSync(current.outputDir, { recursive: true });
  return current;
}
function get() { return current || load(); }
function set(patch) {
  current = { ...get(), ...patch };
  fs.mkdirSync(path.dirname(file()), { recursive: true });
  fs.writeFileSync(file(), JSON.stringify(current, null, 2));
  return current;
}
module.exports = { load, get, set, DEFAULTS };
