const fs = require('fs');
const path = require('path');
const crypto = require('crypto');
const { app, shell } = require('electron');
const ff = require('./ffmpeg');
const settings = require('./settings');

const VIDEO = /\.(mp4|mkv|webm|mov)$/i;
const IMAGE = /\.(png|jpg|jpeg)$/i;

const metaFile = () => path.join(app.getPath('userData'), 'library.json');
const thumbDir = () => path.join(app.getPath('userData'), 'thumbs');
let meta = null;
function loadMeta() { if (!meta) { try { meta = JSON.parse(fs.readFileSync(metaFile(), 'utf8')); } catch { meta = {}; } } return meta; }
function saveMeta() { fs.writeFileSync(metaFile(), JSON.stringify(meta)); }
const key = (file) => path.resolve(file).toLowerCase();

const clipsDir = () => settings.get().outputDir;
const shotsDir = () => path.join(clipsDir(), 'Screenshots');

function stamp(d = new Date()) {
  const p = (n) => String(n).padStart(2, '0');
  return `${d.getFullYear()}-${p(d.getMonth() + 1)}-${p(d.getDate())} ${p(d.getHours())}-${p(d.getMinutes())}-${p(d.getSeconds())}`;
}
const safeName = (s) => String(s || '').replace(/[<>:"/\\|?*\x00-\x1f]/g, '').replace(/\s+/g, ' ').trim().slice(0, 80);

function uniquePath(dir, base, ext) {
  let p = path.join(dir, base + ext), i = 2;
  while (fs.existsSync(p)) p = path.join(dir, `${base} (${i++})${ext}`);
  return p;
}

function newClipPath(game) {
  fs.mkdirSync(clipsDir(), { recursive: true });
  return uniquePath(clipsDir(), `${safeName(game) || 'YO Clip'} ${stamp()}`, '.mp4');
}
function newShotPath(game) {
  fs.mkdirSync(shotsDir(), { recursive: true });
  return uniquePath(shotsDir(), `${safeName(game) || 'Screenshot'} ${stamp()}`, '.png');
}

function setMeta(file, patch) { loadMeta(); meta[key(file)] = { ...(meta[key(file)] || {}), ...patch }; saveMeta(); }

async function describe(file) {
  loadMeta();
  const m = meta[key(file)] || {};
  if (m.duration == null && VIDEO.test(file)) {
    const info = await ff.probe(file);
    m.duration = info ? info.duration : 0;
    m.width = info?.width; m.height = info?.height;
    m.hasAudio = !!info?.hasAudio;
    meta[key(file)] = m; saveMeta();
  }
  return m;
}

async function list() {
  const out = [];
  const scan = async (dir, type, re) => {
    let entries = [];
    try { entries = fs.readdirSync(dir); } catch { return; }
    for (const name of entries) {
      if (!re.test(name)) continue;
      const file = path.join(dir, name);
      let st; try { st = fs.statSync(file); } catch { continue; }
      if (!st.isFile() || st.size === 0) continue;
      const m = type === 'clip' ? await describe(file) : (loadMeta()[key(file)] || {});
      out.push({ type, file, name: name.replace(/\.[^.]+$/, ''), size: st.size, created: st.birthtimeMs || st.mtimeMs,
        duration: m.duration || 0, width: m.width, height: m.height, favorite: !!m.favorite, game: m.game || '' });
    }
  };
  await scan(clipsDir(), 'clip', VIDEO);
  await scan(shotsDir(), 'screenshot', IMAGE);
  out.sort((a, b) => b.created - a.created);
  return out;
}

async function thumbnail(file) {
  if (IMAGE.test(file)) return file;
  fs.mkdirSync(thumbDir(), { recursive: true });
  const st = fs.statSync(file);
  const t = path.join(thumbDir(), crypto.createHash('md5').update(key(file) + st.size + st.mtimeMs).digest('hex') + '.jpg');
  if (fs.existsSync(t)) return t;
  const m = await describe(file);
  const at = Math.min(Math.max((m.duration || 2) / 2, 0), 5);
  let r = await ff.run(['-hide_banner', '-loglevel', 'error', '-y', '-ss', at.toFixed(2), '-i', file, '-frames:v', '1', '-vf', 'scale=480:-2', '-q:v', '4', t]);
  if (r.code !== 0 || !fs.existsSync(t)) r = await ff.run(['-hide_banner', '-loglevel', 'error', '-y', '-i', file, '-frames:v', '1', '-vf', 'scale=480:-2', t]);
  return fs.existsSync(t) ? t : null;
}

function rename(file, newName) {
  const n = safeName(newName);
  if (!n) throw new Error('Invalid name');
  const target = path.join(path.dirname(file), n + path.extname(file));
  if (target.toLowerCase() === file.toLowerCase()) return file;
  if (fs.existsSync(target)) throw new Error('A file with that name already exists');
  fs.renameSync(file, target);
  loadMeta();
  if (meta[key(file)]) { meta[key(target)] = meta[key(file)]; delete meta[key(file)]; saveMeta(); }
  return target;
}

async function remove(file) {
  try { await shell.trashItem(file); } catch { fs.rmSync(file, { force: true }); }
  loadMeta(); delete meta[key(file)]; saveMeta();
}

function toggleFavorite(file) {
  loadMeta();
  const fav = !(meta[key(file)] || {}).favorite;
  setMeta(file, { favorite: fav });
  return fav;
}

/** Trim a clip to [start, end] seconds. precise=true re-encodes for frame-accurate cuts. */
async function trim(file, start, end, { precise = true, replace = false } = {}) {
  const base = path.basename(file, path.extname(file)).replace(/ \(trim(?: \d+)?\)$/, '');
  const out = uniquePath(path.dirname(file), `${base} (trim)`, '.mp4');
  const dur = Math.max(0.1, end - start);
  const args = ['-hide_banner', '-loglevel', 'error', '-y', '-ss', start.toFixed(3), '-i', file, '-t', dur.toFixed(3), '-map', '0:v:0', '-map', '0:a?'];
  if (precise) args.push('-c:v', 'libx264', '-preset', 'veryfast', '-crf', '20', '-pix_fmt', 'yuv420p', '-c:a', 'aac', '-b:a', '192k');
  else args.push('-c', 'copy', '-avoid_negative_ts', 'make_zero');
  args.push('-movflags', '+faststart', out);
  const { code, stderr } = await ff.run(args);
  if (code !== 0) throw new Error('Trim failed: ' + stderr.slice(-300));
  const m = loadMeta()[key(file)] || {};
  setMeta(out, { game: m.game });
  if (replace) { await remove(file); const final = path.join(path.dirname(file), path.basename(file)); fs.renameSync(out, final); return final; }
  return out;
}

module.exports = { list, thumbnail, rename, remove, toggleFavorite, trim, newClipPath, newShotPath, setMeta, describe, clipsDir, shotsDir };
