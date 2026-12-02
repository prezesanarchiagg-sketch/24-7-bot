const $ = (id) => document.getElementById(id);
let S = {};               // settings
let items = [];           // library
let view = 'clips';
let current = null;       // item open in editor
const thumbCache = new Map();

// ---------- helpers ----------
const fmtTime = (t) => { t = Math.max(0, t || 0); const m = Math.floor(t / 60), s = Math.floor(t % 60); return `${m}:${String(s).padStart(2, '0')}`; };
const fmtTimeMs = (t) => `${fmtTime(t)}.${String(Math.floor((t % 1) * 10))}`;
const fmtSize = (b) => b > 1e9 ? (b / 1e9).toFixed(2) + ' GB' : (b / 1e6).toFixed(1) + ' MB';
const fmtDate = (ms) => { const d = new Date(ms); const today = new Date(); return d.toDateString() === today.toDateString() ? 'Today ' + d.toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' }) : d.toLocaleDateString([], { month: 'short', day: 'numeric' }) + ' ' + d.toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' }); };
let snackT;
function snack(msg) { const el = $('snack'); el.textContent = msg; el.classList.remove('hidden'); clearTimeout(snackT); snackT = setTimeout(() => el.classList.add('hidden'), 3200); }
const esc = (s) => String(s).replace(/[&<>"']/g, (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));

// ---------- window chrome ----------
$('wmin').onclick = () => yo.send('window:min');
$('wmax').onclick = () => yo.send('window:max');
$('wclose').onclick = () => yo.send('window:close');

// ---------- navigation ----------
document.querySelectorAll('.nav').forEach((b) => (b.onclick = () => navigate(b.dataset.view)));
function navigate(v) {
  if (v !== 'editor') { view = v; document.querySelectorAll('.nav').forEach((b) => b.classList.toggle('active', b.dataset.view === v)); }
  $('view-library').classList.toggle('hidden', !['clips', 'screenshots', 'favorites'].includes(v));
  $('view-editor').classList.toggle('hidden', v !== 'editor');
  $('view-settings').classList.toggle('hidden', v !== 'settings');
  if (v !== 'editor') { $('video').pause(); }
  if (['clips', 'screenshots', 'favorites'].includes(v)) renderGrid();
  if (v === 'settings') loadSystemInfo();
}
yo.on('navigate', navigate);

// ---------- buffer status ----------
function renderStatus(st) {
  const el = $('bufStatus');
  el.className = 'status' + (st.running ? ' on' : st.error && st.starting ? ' err' : '');
  $('bufText').textContent = st.running ? `Replay buffer on · ${st.clipLength}s` : st.starting ? (st.error ? 'Retrying capture…' : 'Starting buffer…') : 'Replay buffer off';
  $('bufMeta').textContent = st.running ? `${st.capture} · ${st.encoder?.toUpperCase()}` : (st.error || '');
  $('bufMeta').title = st.error || '';
  $('btnToggle').textContent = st.running || st.starting ? 'Stop buffer' : 'Start buffer';
  $('btnClip').disabled = !st.running;
}
yo.on('buffer:status', renderStatus);
$('btnToggle').onclick = async () => renderStatus(await yo.invoke('buffer:toggle'));
$('btnClip').onclick = () => yo.invoke('clip:save', Number($('quickLength').value));
$('btnShot').onclick = () => yo.invoke('screenshot:take');
$('quickLength').onchange = () => saveSetting({ clipLength: Number($('quickLength').value) });

// ---------- library ----------
async function refresh() {
  items = await yo.invoke('library:list');
  $('countClips').textContent = items.filter((i) => i.type === 'clip').length || '';
  $('countShots').textContent = items.filter((i) => i.type === 'screenshot').length || '';
  if (['clips', 'screenshots', 'favorites'].includes(view)) renderGrid();
}
yo.on('library:changed', refresh);
$('search').oninput = () => renderGrid();
$('sort').onchange = () => renderGrid();
$('btnFolder').onclick = () => yo.invoke('library:openFolder');

function filtered() {
  const q = $('search').value.trim().toLowerCase();
  let list = items.filter((i) => view === 'favorites' ? i.favorite : i.type === (view === 'screenshots' ? 'screenshot' : 'clip'));
  if (q) list = list.filter((i) => (i.name + ' ' + i.game).toLowerCase().includes(q));
  const by = { new: (a, b) => b.created - a.created, old: (a, b) => a.created - b.created, long: (a, b) => b.duration - a.duration, big: (a, b) => b.size - a.size, name: (a, b) => a.name.localeCompare(b.name) }[$('sort').value];
  return list.sort(by);
}

function renderGrid() {
  $('libTitle').textContent = { clips: 'Clips', screenshots: 'Screenshots', favorites: 'Favorites' }[view];
  const list = filtered();
  const grid = $('grid');
  grid.innerHTML = '';
  $('empty').classList.toggle('hidden', list.length > 0);
  for (const it of list) {
    const card = document.createElement('div');
    card.className = 'cardclip';
    card.innerHTML = `<div class="thumb">${it.type === 'clip' ? `<span class="dur">${fmtTime(it.duration)}</span>` : ''}${it.favorite ? '<span class="favbadge">★</span>' : ''}</div>
      <div class="meta"><div class="n" title="${esc(it.name)}">${esc(it.name)}</div>
      <div class="s">${it.game ? `<span class="tag">${esc(it.game)}</span>` : ''}<span>${fmtDate(it.created)}</span><span>${fmtSize(it.size)}</span></div></div>`;
    const th = card.querySelector('.thumb');
    loadThumb(it.file).then((t) => { if (t) th.style.backgroundImage = `url("${yo.fileUrl(t)}?v=${it.size}")`; });
    if (it.type === 'clip') {
      let pv, hoverT;
      card.onmouseenter = () => { hoverT = setTimeout(() => { pv = document.createElement('video'); pv.src = yo.fileUrl(it.file); pv.muted = true; pv.autoplay = true; pv.loop = true; th.appendChild(pv); }, 350); };
      card.onmouseleave = () => { clearTimeout(hoverT); if (pv) { pv.remove(); pv = null; } };
    }
    card.onclick = () => openEditor(it);
    card.oncontextmenu = (e) => { e.preventDefault(); yo.invoke('library:reveal', it.file); };
    grid.appendChild(card);
  }
}
function loadThumb(file) {
  if (!thumbCache.has(file)) thumbCache.set(file, yo.invoke('library:thumb', file));
  return thumbCache.get(file);
}

// ---------- editor ----------
const video = $('video');
let trim = { start: 0, end: 0 };

function openEditor(it) {
  current = it;
  navigate('editor');
  $('edName').value = it.name;
  $('edFav').textContent = it.favorite ? '★' : '☆';
  const isClip = it.type === 'clip';
  $('videoControls').classList.toggle('hidden', !isClip);
  $('trimBar').classList.toggle('hidden', !isClip);
  video.classList.toggle('hidden', !isClip);
  $('image').classList.toggle('hidden', isClip);
  $('edExport').textContent = isClip ? 'Export…' : 'Copy image';
  if (isClip) {
    video.src = yo.fileUrl(it.file);
    video.playbackRate = Number($('rate').value);
    trim = { start: 0, end: it.duration || 0 };
    video.onloadedmetadata = () => { if (!trim.end || trim.end > video.duration) trim.end = video.duration; drawTimeline(); video.play().catch(() => {}); };
  } else {
    video.removeAttribute('src'); video.load();
    $('image').src = yo.fileUrl(it.file);
  }
  $('edInfo').textContent = [it.game, it.width && `${it.width}×${it.height}`, fmtSize(it.size), new Date(it.created).toLocaleString(), it.file].filter(Boolean).join('  ·  ');
}
$('edBack').onclick = () => navigate(view);
$('edName').onkeydown = (e) => { if (e.key === 'Enter') e.target.blur(); if (e.key === 'Escape') { e.target.value = current.name; e.target.blur(); } };
$('edName').onblur = async () => {
  const name = $('edName').value.trim();
  if (!current || !name || name === current.name) return;
  const wasPlaying = !video.paused, t = video.currentTime;
  try {
    if (current.type === 'clip') { video.pause(); video.removeAttribute('src'); video.load(); }
    const nf = await yo.invoke('library:rename', current.file, name);
    current.file = nf; current.name = name;
    if (current.type === 'clip') { video.src = yo.fileUrl(nf); video.currentTime = t; if (wasPlaying) video.play(); }
    snack('Renamed'); refresh();
  } catch (e) { snack(String(e.message || e).replace(/^.*Error: /, '')); $('edName').value = current.name; if (current.type === 'clip') video.src = yo.fileUrl(current.file); }
};
$('edFav').onclick = async () => { current.favorite = await yo.invoke('library:favorite', current.file); $('edFav').textContent = current.favorite ? '★' : '☆'; refresh(); };
$('edReveal').onclick = () => yo.invoke('library:reveal', current.file);
$('edExport').onclick = async () => {
  if (current.type !== 'clip') { await yo.invoke('library:copyImage', current.file); return snack('Image copied to clipboard'); }
  const p = await yo.invoke('library:export', current.file); if (p) snack('Exported to ' + p);
};
$('edDelete').onclick = async () => {
  if (!confirm(`Delete "${current.name}"? It will be moved to the Recycle Bin.`)) return;
  video.pause(); video.removeAttribute('src'); video.load();
  await yo.invoke('library:delete', current.file);
  thumbCache.delete(current.file);
  snack('Moved to Recycle Bin');
  await refresh(); navigate(view);
};

// playback controls
$('play').onclick = () => (video.paused ? video.play() : video.pause());
video.onplay = () => ($('play').textContent = '❚❚');
video.onpause = () => ($('play').textContent = '▶');
video.onclick = () => $('play').click();
$('rate').onchange = () => (video.playbackRate = Number($('rate').value));
$('vol').oninput = () => (video.volume = Number($('vol').value));
video.ontimeupdate = () => {
  if (!video.paused && trim.end && video.currentTime >= trim.end - 0.03 && trim.end < video.duration - 0.05) { video.currentTime = trim.start; }
  drawTimeline();
};
function drawTimeline() {
  const d = video.duration || current?.duration || 1;
  const pct = (t) => `${(t / d) * 100}%`;
  $('playhead').style.left = pct(video.currentTime || 0);
  $('hStart').style.left = pct(trim.start);
  $('hEnd').style.left = pct(trim.end);
  $('trimFill').style.left = pct(trim.start);
  $('trimFill').style.width = `${((trim.end - trim.start) / d) * 100}%`;
  $('time').textContent = `${fmtTime(video.currentTime)} / ${fmtTime(d)}`;
  $('trimLen').textContent = `${fmtTimeMs(trim.start)} → ${fmtTimeMs(trim.end)}  (${(trim.end - trim.start).toFixed(1)}s)`;
}
const tl = $('timeline');
const timeAt = (e) => { const r = tl.getBoundingClientRect(); return Math.min(1, Math.max(0, (e.clientX - r.left) / r.width)) * (video.duration || 0); };
let drag = null;
tl.onmousedown = (e) => {
  drag = e.target.id === 'hStart' ? 'start' : e.target.id === 'hEnd' ? 'end' : 'seek';
  move(e);
};
window.addEventListener('mousemove', (e) => drag && move(e));
window.addEventListener('mouseup', () => (drag = null));
function move(e) {
  const t = timeAt(e);
  if (drag === 'start') { trim.start = Math.min(t, trim.end - 0.5); video.currentTime = trim.start; }
  else if (drag === 'end') { trim.end = Math.max(t, trim.start + 0.5); video.currentTime = trim.end; }
  else video.currentTime = t;
  drawTimeline();
}
$('setIn').onclick = () => { trim.start = Math.min(video.currentTime, trim.end - 0.5); drawTimeline(); };
$('setOut').onclick = () => { trim.end = Math.max(video.currentTime, trim.start + 0.5); drawTimeline(); };
$('trimReset').onclick = () => { trim = { start: 0, end: video.duration }; drawTimeline(); };
$('trimSave').onclick = async () => {
  const btn = $('trimSave'); btn.disabled = true; btn.textContent = 'Saving…';
  try {
    const out = await yo.invoke('library:trim', current.file, trim.start, trim.end, { precise: $('precise').checked });
    await refresh();
    snack('Trimmed copy saved');
    const it = items.find((i) => i.file === out); if (it) openEditor(it);
  } catch (e) { snack(String(e.message || e).replace(/^.*Error: /, '')); }
  btn.disabled = false; btn.textContent = 'Save trimmed copy';
};
window.addEventListener('keydown', (e) => {
  if ($('view-editor').classList.contains('hidden') || current?.type !== 'clip' || e.target.tagName === 'INPUT') return;
  if (e.code === 'Space') { e.preventDefault(); $('play').click(); }
  if (e.key === 'i' || e.key === 'I') $('setIn').click();
  if (e.key === 'o' || e.key === 'O') $('setOut').click();
  if (e.key === 'ArrowLeft') video.currentTime -= e.shiftKey ? 1 / 60 : 5;
  if (e.key === 'ArrowRight') video.currentTime += e.shiftKey ? 1 / 60 : 5;
  if (e.key === 'Escape') navigate(view);
});

// ---------- settings ----------
async function saveSetting(patch) {
  const r = await yo.invoke('settings:set', patch);
  S = r.settings;
  if (r.failedHotkeys?.length) snack(`Couldn't register hotkey: ${r.failedHotkeys.join(', ')} (in use by another app?)`);
  applySettingsToUI();
}
function applySettingsToUI() {
  document.querySelectorAll('[data-k]').forEach((el) => {
    const v = S[el.dataset.k];
    if (el.type === 'checkbox') el.checked = !!v; else el.value = v == null ? '' : String(v);
  });
  $('quickLength').value = String(S.clipLength);
  $('clipKey').textContent = S.hotkeyClip || '—';
  $('emptyKey').textContent = S.hotkeyClip || '—';
  $('hotkeyHint').innerHTML = `<div><kbd>${esc(S.hotkeyClip)}</kbd> Save clip</div><div><kbd>${esc(S.hotkeyScreenshot)}</kbd> Screenshot</div><div><kbd>${esc(S.hotkeyToggle)}</kbd> Buffer on/off</div>`;
  $('encoderNote').textContent = S.encoder === 'auto' ? `Auto-detected: ${(S.detectedEncoder || 'x264').toUpperCase()}` : '';
}
document.querySelectorAll('[data-k]').forEach((el) => {
  if (el.classList.contains('hotkey') || el.dataset.k === 'outputDir') return;
  el.onchange = () => {
    let v = el.type === 'checkbox' ? el.checked : el.value;
    if ('num' in el.dataset) v = Number(v);
    if (el.dataset.k === 'displayId') v = v || null;
    saveSetting({ [el.dataset.k]: v });
  };
});
$('pickFolder').onclick = async () => { const p = await yo.invoke('settings:pickFolder'); if (p) { await saveSetting({ outputDir: p }); thumbCache.clear(); refresh(); } };

// hotkey capture
const KEYMAP = { ' ': 'Space', ArrowUp: 'Up', ArrowDown: 'Down', ArrowLeft: 'Left', ArrowRight: 'Right', '+': 'Plus' };
document.querySelectorAll('.hotkey').forEach((el) => {
  el.onclick = () => { el.classList.add('listening'); el.value = 'Press keys…'; el.focus(); };
  el.onblur = () => { if (el.classList.contains('listening')) { el.classList.remove('listening'); el.value = S[el.dataset.k]; } };
  el.onkeydown = (e) => {
    if (!el.classList.contains('listening')) return;
    e.preventDefault();
    if (e.key === 'Escape') { el.blur(); return; }
    if (e.key === 'Backspace') { el.classList.remove('listening'); saveSetting({ [el.dataset.k]: '' }); el.blur(); return; }
    if (['Control', 'Shift', 'Alt', 'Meta'].includes(e.key)) return;
    let key = KEYMAP[e.key] || (e.key.length === 1 ? e.key.toUpperCase() : e.key);
    if (/^Numpad/.test(e.code)) key = 'num' + e.code.replace('Numpad', '').toLowerCase().replace('decimal', 'dec').replace('add', 'add').replace('subtract', 'sub').replace('multiply', 'mult').replace('divide', 'div');
    const combo = [e.ctrlKey && 'Ctrl', e.altKey && 'Alt', e.shiftKey && 'Shift', key].filter(Boolean).join('+');
    el.classList.remove('listening');
    saveSetting({ [el.dataset.k]: combo });
    el.blur();
  };
});

let sysInfoLoaded = false;
async function loadSystemInfo() {
  if (sysInfoLoaded) return;
  sysInfoLoaded = true;
  const info = await yo.invoke('system:info');
  $('displaySelect').innerHTML = '<option value="">Primary display</option>' + info.displays.map((d) => `<option value="${d.id}">${esc(d.label)}</option>`).join('');
  $('micSelect').innerHTML = '<option value="">Off</option>' + info.audioDevices.map((d) => `<option value="${esc(d)}">${esc(d)}</option>`).join('');
  $('audioNote').textContent = info.systemAudio ? 'System audio is captured directly from Windows (no extra drivers needed).' : 'System audio capture is unavailable on this system.';
  $('about').textContent = `YO Clip v${info.version}`;
  applySettingsToUI();
}

// ---------- boot ----------
yo.on('toast:inline', snack);
(async () => {
  S = await yo.invoke('settings:get');
  applySettingsToUI();
  renderStatus(await yo.invoke('buffer:status'));
  await refresh();
})();
