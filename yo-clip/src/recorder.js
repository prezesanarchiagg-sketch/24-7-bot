// YO Clip replay buffer: ffmpeg continuously records the screen into short MPEG-TS
// segments. Saving a clip concatenates the newest segments into an MP4 (no re-encode).
const fs = require('fs');
const path = require('path');
const os = require('os');
const { spawn } = require('child_process');
const { EventEmitter } = require('events');
const ff = require('./ffmpeg');

const SEG_TIME = 2;            // seconds per segment
const MAX_CLIP = 300;          // longest clip we keep buffer for
const QUALITY = { low: 30, medium: 26, high: 22, ultra: 18 };

class ReplayBuffer extends EventEmitter {
  constructor({ getSettings, getDisplay }) {
    super();
    this.getSettings = getSettings;
    this.getDisplay = getDisplay;   // () => { index, rect:{x,y,width,height} (physical px) }
    this.proc = null;
    this.running = false;
    this.wantRunning = false;
    this.saving = 0;
    this.lastError = '';
    this.dir = path.join(os.tmpdir(), 'yo-clip-buffer');
    this.audioPipe = false;
    this.pruneTimer = null;
    this.restartTimer = null;
    this.attempt = 0;
    this.startedAt = 0;
  }

  status() {
    const s = this.getSettings();
    return { running: this.running, starting: this.wantRunning && !this.running, clipLength: s.clipLength,
      error: this.lastError, encoder: this.activeEncoder || null, capture: this.activeCapture || null };
  }

  // ---------- ffmpeg command construction ----------
  buildAttempts() {
    const s = this.getSettings();
    const enc = s.encoder === 'auto' ? (s.detectedEncoder || 'x264') : s.encoder;
    const attempts = [];
    if (ff.isWin) {
      const native = s.resolution === 'native';
      if (s.captureMethod === 'ddagrab') {
        if (native && (enc === 'nvenc' || enc === 'amf')) attempts.push({ capture: 'ddagrab', gpu: true, enc });
        attempts.push({ capture: 'ddagrab', gpu: false, enc });
      }
      attempts.push({ capture: 'gdigrab', gpu: false, enc });
      if (enc !== 'x264') attempts.push({ capture: 'gdigrab', gpu: false, enc: 'x264' });
    } else {
      attempts.push({ capture: process.env.DISPLAY ? 'x11grab' : 'testsrc', gpu: false, enc: 'x264' });
    }
    return attempts;
  }

  buildArgs(a) {
    const s = this.getSettings();
    const fps = Number(s.fps) || 60;
    const disp = this.getDisplay();
    const args = ['-hide_banner', '-loglevel', 'warning', '-y'];
    const inputs = [];

    // --- video input ---
    if (a.capture === 'ddagrab') {
      args.push('-f', 'lavfi', '-i', `ddagrab=output_idx=${disp.index}:framerate=${fps}:draw_mouse=${s.showCursor ? 1 : 0}`);
    } else if (a.capture === 'gdigrab') {
      const r = disp.rect;
      args.push('-f', 'gdigrab', '-framerate', String(fps), '-draw_mouse', s.showCursor ? '1' : '0',
        '-offset_x', String(r.x), '-offset_y', String(r.y), '-video_size', `${r.width & ~1}x${r.height & ~1}`,
        '-thread_queue_size', '512', '-i', 'desktop');
    } else if (a.capture === 'x11grab') {
      const r = disp.rect;
      args.push('-f', 'x11grab', '-framerate', String(fps), '-draw_mouse', s.showCursor ? '1' : '0',
        '-video_size', `${r.width & ~1}x${r.height & ~1}`, '-i', `${process.env.DISPLAY}+${r.x},${r.y}`);
    } else {
      args.push('-re', '-f', 'lavfi', '-i', `testsrc2=s=1280x720:r=${fps}`);
    }
    inputs.push('v');

    // --- audio inputs ---
    const audio = [];
    this.audioPipe = !!s.systemAudio && this.systemAudioAvailable;
    if (this.audioPipe) {
      args.push('-f', 'f32le', '-ar', '48000', '-ac', '2', '-thread_queue_size', '4096', '-i', 'pipe:0');
      audio.push(`[${inputs.length}:a]`); inputs.push('a');
    }
    if (s.micDevice && ff.isWin) {
      args.push('-f', 'dshow', '-audio_buffer_size', '50', '-thread_queue_size', '4096', '-i', `audio=${s.micDevice}`);
      audio.push(`[${inputs.length}:a]`); inputs.push('a');
    }

    // --- filters ---
    const vf = [];
    if (a.capture === 'ddagrab' && !a.gpu) vf.push('hwdownload', 'format=bgra');
    if (s.resolution !== 'native') vf.push(`scale=-2:${s.resolution}:flags=bicubic`);
    if (!a.gpu) vf.push(a.enc === 'qsv' ? 'format=nv12' : 'format=yuv420p');
    const graph = [];
    graph.push(vf.length ? `[0:v]${vf.join(',')}[vout]` : `[0:v]null[vout]`);
    if (audio.length === 1) graph.push(`${audio[0]}aresample=async=1000[aout]`);
    if (audio.length === 2) graph.push(`${audio.join('')}amix=inputs=2:duration=longest:normalize=0,aresample=async=1000[aout]`);
    if (a.gpu) {
      // GPU frames go straight to the hardware encoder; no filtergraph for video.
      args.push('-map', '0:v');
      if (audio.length) args.push('-filter_complex', graph.slice(1).join(';'), '-map', '[aout]');
    } else {
      args.push('-filter_complex', graph.join(';'), '-map', '[vout]');
      if (audio.length) args.push('-map', '[aout]');
    }

    // --- encoder ---
    const q = QUALITY[s.quality] || 22;
    switch (a.enc) {
      case 'nvenc': args.push('-c:v', 'h264_nvenc', '-preset', 'p4', '-tune', 'll', '-rc', 'vbr', '-cq', String(q), '-b:v', '0', '-maxrate', '80M', '-bufsize', '160M', '-forced-idr', '1'); break;
      case 'amf': args.push('-c:v', 'h264_amf', '-usage', 'lowlatency', '-quality', 'speed', '-rc', 'cqp', '-qp_i', String(q), '-qp_p', String(q)); break;
      case 'qsv': args.push('-c:v', 'h264_qsv', '-preset', 'veryfast', '-global_quality', String(q)); break;
      default: args.push('-c:v', 'libx264', '-preset', 'veryfast', '-crf', String(q + 1), '-sc_threshold', '0');
    }
    args.push('-g', String(fps), '-force_key_frames', `expr:gte(t,n_forced*1)`);
    if (audio.length) args.push('-c:a', 'aac', '-b:a', '192k', '-ar', '48000', '-ac', '2');

    // --- segmented output ---
    const listSize = Math.ceil(MAX_CLIP / SEG_TIME) + 10;
    args.push('-f', 'segment', '-segment_time', String(SEG_TIME), '-segment_format', 'mpegts',
      '-segment_list', path.join(this.dir, 'list.csv'), '-segment_list_type', 'csv',
      '-segment_list_size', String(listSize), '-reset_timestamps', '0',
      path.join(this.dir, 'seg_%07d.ts'));
    return args;
  }

  // ---------- lifecycle ----------
  start() {
    this.wantRunning = true;
    this.attempt = 0;
    this.attempts = this.buildAttempts();
    this.spawnAttempt();
  }

  spawnAttempt() {
    clearTimeout(this.restartTimer);
    if (!this.wantRunning) return;
    const a = this.attempts[this.attempt];
    if (!a) { this.wantRunning = false; this.emit('status', this.status()); return; }
    fs.rmSync(this.dir, { recursive: true, force: true });
    fs.mkdirSync(this.dir, { recursive: true });
    const args = this.buildArgs(a);
    const proc = spawn(ff.ffmpegPath(), args, { windowsHide: true, stdio: ['pipe', 'ignore', 'pipe'] });
    this.proc = proc;
    this.activeEncoder = a.enc;
    this.activeCapture = a.capture + (a.gpu ? ' (gpu)' : '');
    this.startedAt = Date.now();
    let stderr = '';
    proc.stderr.on('data', (d) => { stderr = (stderr + d).slice(-4000); });
    proc.stdin.on('error', () => {});
    proc.on('error', (e) => { stderr += String(e); });
    proc.on('close', (code) => {
      if (this.proc !== proc) return;
      this.proc = null;
      this.running = false;
      if (!this.wantRunning) { this.emit('status', this.status()); return; }
      const quick = Date.now() - this.startedAt < 6000;
      this.lastError = stderr.trim().split(/\r?\n/).slice(-3).join(' | ') || `ffmpeg exited (${code})`;
      console.error('[YO Clip] ffmpeg exited', code, a, stderr);
      if (quick) this.attempt++; // this configuration doesn't work here; try the next one
      this.emit('status', this.status());
      this.restartTimer = setTimeout(() => this.spawnAttempt(), quick ? 300 : 2000);
    });
    // Consider it running once the first segment shows up.
    const check = setInterval(() => {
      if (this.proc !== proc) return clearInterval(check);
      if (fs.existsSync(path.join(this.dir, 'list.csv')) || this.segmentsOnDisk().length > 1) {
        clearInterval(check);
        this.running = true;
        this.lastError = '';
        this.emit('status', this.status());
      }
    }, 300);
    clearInterval(this.pruneTimer);
    this.pruneTimer = setInterval(() => this.prune(), 5000);
    this.emit('status', this.status());
  }

  stop() {
    this.wantRunning = false;
    clearTimeout(this.restartTimer);
    clearInterval(this.pruneTimer);
    const p = this.proc;
    this.proc = null;
    this.running = false;
    if (p) { try { p.stdin.end(); } catch {} try { p.kill(); } catch {} }
    this.emit('status', this.status());
  }

  restart() { this.stop(); setTimeout(() => this.start(), 500); }

  feedAudio(buf) {
    const p = this.proc;
    if (p && this.audioPipe && p.stdin.writable && p.stdin.writableLength < 4 * 1024 * 1024) p.stdin.write(buf);
  }

  // ---------- segments ----------
  segmentsOnDisk() {
    try { return fs.readdirSync(this.dir).filter((f) => f.startsWith('seg_')).sort(); } catch { return []; }
  }

  completedSegments() {
    let txt = '';
    try { txt = fs.readFileSync(path.join(this.dir, 'list.csv'), 'utf8'); } catch { return []; }
    return txt.split(/\r?\n/).filter(Boolean).map((l) => {
      const [file, start, end] = l.split(',');
      return { file: path.join(this.dir, file), start: +start, end: +end };
    }).filter((s) => fs.existsSync(s.file));
  }

  prune() {
    if (this.saving) return;
    const done = this.completedSegments();
    if (!done.length) return;
    const newestEnd = done[done.length - 1].end;
    const keep = new Set(done.filter((s) => s.end >= newestEnd - MAX_CLIP - SEG_TIME * 2).map((s) => path.basename(s.file)));
    const all = this.segmentsOnDisk();
    const inProgress = all[all.length - 1];
    for (const f of all) if (!keep.has(f) && f !== inProgress) fs.rm(path.join(this.dir, f), { force: true }, () => {});
  }

  /** Save the last `seconds` of the buffer to `outFile` (mp4). */
  async saveClip(seconds, outFile) {
    if (!this.running) throw new Error('Replay buffer is not running');
    this.saving++;
    try {
      // Wait for the segment being written right now to be finalized so the clip includes the moment of the press.
      const before = this.completedSegments();
      const lastBefore = before.length ? before[before.length - 1].file : null;
      const deadline = Date.now() + (SEG_TIME + 3) * 1000;
      let segs = before;
      while (Date.now() < deadline) {
        await new Promise((r) => setTimeout(r, 150));
        segs = this.completedSegments();
        if (segs.length && segs[segs.length - 1].file !== lastBefore) break;
      }
      if (!segs.length) throw new Error('Buffer is still warming up, try again in a second');
      const picked = [];
      let total = 0;
      for (let i = segs.length - 1; i >= 0 && total < seconds; i--) { picked.unshift(segs[i]); total += segs[i].end - segs[i].start; }
      const listFile = path.join(this.dir, `concat_${Date.now()}.txt`);
      fs.writeFileSync(listFile, picked.map((s) => `file '${s.file.replace(/\\/g, '/').replace(/'/g, "'\\''")}'`).join('\n'));
      const ss = Math.max(0, total - seconds);
      fs.mkdirSync(path.dirname(outFile), { recursive: true });
      const { code, stderr } = await ff.run(['-hide_banner', '-loglevel', 'error', '-y', '-f', 'concat', '-safe', '0', '-i', listFile,
        '-ss', ss.toFixed(2), '-map', '0', '-c', 'copy', '-avoid_negative_ts', 'make_zero', '-movflags', '+faststart', outFile]);
      fs.rm(listFile, { force: true }, () => {});
      if (code !== 0) throw new Error('ffmpeg failed to write clip: ' + stderr.slice(-300));
      return outFile;
    } finally {
      this.saving--;
    }
  }
}

module.exports = { ReplayBuffer };
