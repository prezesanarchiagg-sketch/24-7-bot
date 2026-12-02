// Downloads a static Windows ffmpeg build into vendor/ffmpeg/win (bundled into the .exe).
const fs = require('fs');
const path = require('path');
const os = require('os');
const { execFileSync } = require('child_process');

const URL = 'https://github.com/BtbN/FFmpeg-Builds/releases/download/latest/ffmpeg-master-latest-win64-gpl.zip';
const outDir = path.join(__dirname, '..', 'vendor', 'ffmpeg', 'win');

if (fs.existsSync(path.join(outDir, 'ffmpeg.exe'))) {
  console.log('ffmpeg.exe already present, skipping download');
  process.exit(0);
}
fs.mkdirSync(outDir, { recursive: true });
const tmp = fs.mkdtempSync(path.join(os.tmpdir(), 'yoclip-ffmpeg-'));
const zip = path.join(tmp, 'ffmpeg.zip');
console.log('Downloading', URL);
if (process.platform === 'win32') {
  execFileSync('powershell', ['-NoProfile', '-Command',
    `Invoke-WebRequest -Uri '${URL}' -OutFile '${zip}'; Expand-Archive -Path '${zip}' -DestinationPath '${tmp}' -Force`], { stdio: 'inherit' });
} else {
  execFileSync('curl', ['-fL', '--retry', '3', '-o', zip, URL], { stdio: 'inherit' });
  execFileSync('unzip', ['-q', '-o', zip, '-d', tmp], { stdio: 'inherit' });
}
const find = (dir, name) => {
  for (const e of fs.readdirSync(dir, { withFileTypes: true })) {
    const p = path.join(dir, e.name);
    if (e.isDirectory()) { const r = find(p, name); if (r) return r; }
    else if (e.name.toLowerCase() === name) return p;
  }
  return null;
};
for (const exe of ['ffmpeg.exe']) {
  const src = find(tmp, exe);
  if (!src) throw new Error(exe + ' not found in archive');
  fs.copyFileSync(src, path.join(outDir, exe));
  console.log('Installed', exe);
}
fs.rmSync(tmp, { recursive: true, force: true });
