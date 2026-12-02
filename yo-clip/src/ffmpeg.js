const fs = require('fs');
const path = require('path');
const { spawn } = require('child_process');
const { app } = require('electron');

const isWin = process.platform === 'win32';
const exe = (n) => (isWin ? n + '.exe' : n);

function bin(name) {
  const candidates = [];
  if (app.isPackaged) candidates.push(path.join(process.resourcesPath, 'ffmpeg', exe(name)));
  candidates.push(path.join(__dirname, '..', 'vendor', 'ffmpeg', isWin ? 'win' : process.platform, exe(name)));
  for (const c of candidates) if (fs.existsSync(c)) return c;
  return name; // fall back to PATH
}
const ffmpegPath = () => bin('ffmpeg');

/** Run ffmpeg to completion. Resolves {code, stderr}. */
function run(args, { timeout = 0 } = {}) {
  return new Promise((resolve) => {
    const p = spawn(ffmpegPath(), args, { windowsHide: true });
    let stderr = '';
    p.stderr.on('data', (d) => { stderr += d; if (stderr.length > 200000) stderr = stderr.slice(-100000); });
    let timer = timeout ? setTimeout(() => p.kill('SIGKILL'), timeout) : null;
    p.on('error', (e) => { clearTimeout(timer); resolve({ code: -1, stderr: String(e) }); });
    p.on('close', (code) => { clearTimeout(timer); resolve({ code, stderr }); });
  });
}

/** Lightweight media info from `ffmpeg -i` (avoids shipping ffprobe). */
async function probe(file) {
  const { stderr } = await run(['-hide_banner', '-i', file], { timeout: 15000 });
  const d = stderr.match(/Duration: (\d+):(\d+):(\d+(?:\.\d+)?)/);
  if (!d) return null;
  const v = stderr.match(/Stream #.*Video: .*?, (\d{2,5})x(\d{2,5})/);
  return { duration: +d[1] * 3600 + +d[2] * 60 + +d[3], width: v ? +v[1] : undefined, height: v ? +v[2] : undefined, hasAudio: /Stream #.*Audio:/.test(stderr) };
}

/** Lists DirectShow audio capture devices (microphones, Stereo Mix, etc). Windows only. */
async function listAudioDevices() {
  if (!isWin) return [];
  const { stderr } = await run(['-hide_banner', '-list_devices', 'true', '-f', 'dshow', '-i', 'dummy'], { timeout: 8000 });
  const devices = [];
  for (const line of stderr.split(/\r?\n/)) {
    const m = line.match(/"([^"]+)"\s*\(audio\)/);
    if (m) devices.push(m[1]);
  }
  return [...new Set(devices)];
}

/** Find the best working H.264 encoder by actually test-encoding a few frames. */
async function detectEncoder() {
  const tests = [
    ['nvenc', 'h264_nvenc'],
    ['amf', 'h264_amf'],
    ['qsv', 'h264_qsv'],
  ];
  for (const [id, codec] of tests) {
    const { code } = await run(['-hide_banner', '-loglevel', 'error', '-f', 'lavfi', '-i', 'color=black:s=1280x720:r=30',
      '-frames:v', '10', '-c:v', codec, '-f', 'null', '-'], { timeout: 15000 });
    if (code === 0) return id;
  }
  return 'x264';
}

module.exports = { ffmpegPath, run, probe, listAudioDevices, detectEncoder, isWin };
