import * as THREE from "three";
import { OrbitControls } from "three/addons/controls/OrbitControls.js";
import { GLTFExporter } from "three/addons/exporters/GLTFExporter.js";
import { STLExporter } from "three/addons/exporters/STLExporter.js";

const $ = (id) => document.getElementById(id);
const api = window.cat;
const log = $("log");
const input = $("input");
const sendBtn = $("sendBtn");
let settings = await api.getSettings();
let busy = false;
let pending = []; // attachments: {data, mediaType, url}
let current = null; // the assistant message being streamed

// ---------- settings & header ----------
function applySettings() {
  const name = settings.name || "Glim";
  $("catName").textContent = name;
  document.querySelectorAll(".nm").forEach((n) => (n.textContent = name));
  input.placeholder = `Talk to ${name}… (paste or drop screenshots here)`;
  $("ctlToggle").checked = settings.computerControl;
  document.title = `${name} the alien cat`;
}
applySettings();
$("stopKey").textContent = api.platform === "darwin" ? "⌘⇧X" : "Ctrl+Shift+X";

$("ctlToggle").addEventListener("change", async (e) => {
  settings = await api.setSettings({ computerControl: e.target.checked });
  setMood(settings.computerControl ? "paws on the controls" : "here, purring");
});

$("settingsBtn").addEventListener("click", () => {
  $("sName").value = settings.name;
  $("sKey").value = "";
  $("sAuto").checked = settings.autoApprove;
  $("sHide").checked = settings.hideWhileActing;
  $("keyState").textContent = settings.hasKey
    ? "A key is set. Leave this empty to keep it."
    : "No key yet. Get one at console.anthropic.com, or run `ant auth login` before starting the app.";
  $("settings").showModal();
});
$("settingsForm").addEventListener("submit", async (e) => {
  if (e.submitter?.value !== "save") return;
  settings = await api.setSettings({
    name: $("sName").value.trim() || "Glim",
    apiKey: $("sKey").value.trim() || undefined,
    autoApprove: $("sAuto").checked,
    hideWhileActing: $("sHide").checked,
  });
  applySettings();
});

$("newBtn").addEventListener("click", async () => {
  await api.reset();
  [...log.querySelectorAll(".msg")].forEach((m) => m.remove());
  log.querySelector(".hello").hidden = false;
});

function setMood(t) { $("mood").textContent = t; }
function setBusy(b) {
  busy = b;
  document.body.classList.toggle("busy", b);
  sendBtn.textContent = b ? "Stop" : "Send";
  sendBtn.classList.toggle("stop", b);
  setMood(b ? "thinking…" : settings.computerControl ? "paws on the controls" : "here, purring");
}

// ---------- tiny, safe markdown ----------
const esc = (s) => s.replace(/[&<>"']/g, (c) => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" })[c]);
function inline(s) {
  return esc(s)
    .replace(/`([^`]+)`/g, "<code>$1</code>")
    .replace(/\*\*([^*]+)\*\*/g, "<b>$1</b>")
    .replace(/(^|[^*])\*([^*\n]+)\*/g, "$1<i>$2</i>")
    .replace(/\[([^\]]+)\]\((https:\/\/[^\s)]+)\)/g, '<a href="$2" target="_blank">$1</a>');
}
function md(text) {
  const out = [];
  const parts = text.split(/```[^\n]*\n?/);
  parts.forEach((part, i) => {
    if (i % 2 === 1) {
      out.push(`<pre><button class="copy" type="button">Copy</button><code>${esc(part.replace(/\n$/, ""))}</code></pre>`);
      return;
    }
    let list = null;
    for (const line of part.split("\n")) {
      const li = line.match(/^\s*(?:[-*]|\d+\.)\s+(.*)/);
      if (li) {
        if (!list) { list = /^\s*\d/.test(line) ? "ol" : "ul"; out.push(`<${list}>`); }
        out.push(`<li>${inline(li[1])}</li>`);
        continue;
      }
      if (list) { out.push(`</${list}>`); list = null; }
      const h = line.match(/^#{1,4}\s+(.*)/);
      if (h) out.push(`<h4>${inline(h[1])}</h4>`);
      else if (line.trim()) out.push(`<p>${inline(line)}</p>`);
    }
    if (list) out.push(`</${list}>`);
  });
  return out.join("");
}
log.addEventListener("click", (e) => {
  const b = e.target.closest(".copy");
  if (!b) return;
  navigator.clipboard.writeText(b.nextElementSibling.textContent).then(() => {
    b.textContent = "Copied";
    setTimeout(() => (b.textContent = "Copy"), 1200);
  }).catch(() => {});
});

// ---------- messages ----------
const nearBottom = () => log.scrollHeight - log.scrollTop - log.clientHeight < 120;
const scroll = (force) => { if (force || nearBottom()) log.scrollTop = log.scrollHeight; };

function addUser(text, images) {
  log.querySelector(".hello").hidden = true;
  const m = document.createElement("div");
  m.className = "msg user";
  if (images.length) {
    const t = document.createElement("div");
    t.className = "thumbs";
    images.forEach((im) => { const i = document.createElement("img"); i.src = im.url; t.append(i); });
    m.append(t);
  }
  if (text) {
    const b = document.createElement("div");
    b.className = "bubble";
    b.textContent = text;
    m.append(b);
  }
  log.append(m);
  scroll(true);
}

function startAssistant() {
  const m = document.createElement("div");
  m.className = "msg bot";
  m.innerHTML = `<img class="face" src="../../assets/cat.png" alt=""><div class="bubble"><span class="typing"><i></i><i></i><i></i></span></div>`;
  log.append(m);
  current = { el: m.querySelector(".bubble"), seg: null, text: "", note: null };
  scroll(true);
}

function segment(kind) {
  const c = current;
  c.el.querySelector(".typing")?.remove();
  if (kind === "text") {
    if (!c.seg) { c.seg = document.createElement("div"); c.el.append(c.seg); c.text = ""; }
    c.note = null;
    return c.seg;
  }
  if (kind === "note") {
    if (!c.note) { c.note = document.createElement("div"); c.note.className = "note"; c.el.append(c.note); }
    c.seg = null;
    return c.note;
  }
  c.seg = null; c.note = null;
  const el = document.createElement("div");
  el.className = kind;
  c.el.append(el);
  return el;
}

const describe = (name, i = {}) => {
  const at = i.coordinate ? ` (${i.coordinate.join(", ")})` : "";
  if (name === "type") return `typing “${String(i.text).slice(0, 40)}${String(i.text).length > 40 ? "…" : ""}”`;
  if (name === "key") return `pressing ${i.text}`;
  if (name === "open") return `opening ${i.target}`;
  if (name === "scroll") return `scrolling ${i.scroll_direction}${at}`;
  return `${name.replace(/_/g, " ")}${at}`;
};

api.onEvent((ev) => {
  if (ev.type === "assistant-start") { if (!current) startAssistant(); return; }
  if (!current) startAssistant();
  if (ev.type === "text") {
    const seg = segment("text");
    current.text += ev.delta;
    current.spoken = (current.spoken || "") + ev.delta;
    seg.innerHTML = md(current.text);
  } else if (ev.type === "note") {
    segment("note").textContent += ev.delta;
  } else if (ev.type === "action") {
    const a = segment("act");
    a.textContent = describe(ev.name, ev.input);
    setMood(describe(ev.name, ev.input));
  } else if (ev.type === "error") {
    segment("err").textContent = ev.text;
  } else if (ev.type === "done") {
    if (current.spoken) voice.say(current.spoken);
    current.el.querySelector(".typing")?.remove();
    if (!current.el.textContent.trim()) current.el.closest(".msg").remove();
    current = null;
    setBusy(false);
  }
  scroll();
});

// ---------- images ----------
const MAX_EDGE = 2576, MAX_TOK = 4784;
function fit(w, h) {
  const ok = (a, b) => Math.ceil(a / 28) * 28 <= MAX_EDGE && Math.ceil(b / 28) * 28 <= MAX_EDGE && Math.ceil(a / 28) * Math.ceil(b / 28) <= MAX_TOK;
  if (ok(w, h)) return [w, h];
  let s = 1, lo = 0, hi = 1;
  for (let i = 0; i < 30; i++) { s = (lo + hi) / 2; ok(Math.round(w * s), Math.round(h * s)) ? (lo = s) : (hi = s); }
  return [Math.max(1, Math.floor(w * lo)), Math.max(1, Math.floor(h * lo))];
}
async function addImageBlob(blob) {
  const bmp = await createImageBitmap(blob);
  const [w, h] = fit(bmp.width, bmp.height);
  const c = document.createElement("canvas");
  c.width = w; c.height = h;
  c.getContext("2d").drawImage(bmp, 0, 0, w, h);
  const url = c.toDataURL("image/jpeg", 0.9);
  pending.push({ data: url.split(",")[1], mediaType: "image/jpeg", url });
  renderAttachments();
}
function renderAttachments() {
  const box = $("attachments");
  box.replaceChildren(...pending.map((p, i) => {
    const d = document.createElement("div");
    d.className = "att";
    d.innerHTML = `<img alt="attached image"><button type="button" aria-label="Remove">×</button>`;
    d.querySelector("img").src = p.url;
    d.querySelector("button").onclick = () => { pending.splice(i, 1); renderAttachments(); };
    return d;
  }));
}
$("attachBtn").onclick = () => $("file").click();
$("file").onchange = async (e) => { for (const f of e.target.files) await addImageBlob(f); e.target.value = ""; };
$("snapBtn").onclick = snap;
async function snap() {
  try {
    const s = await api.snapScreen();
    pending.push({ data: s.data, mediaType: s.mediaType, url: `data:${s.mediaType};base64,${s.data}` });
    renderAttachments();
  } catch (err) {
    alertInline(`Couldn't capture the screen: ${err.message}`);
  }
}
function alertInline(text) {
  startAssistant();
  segment("err").textContent = text;
  current.el.querySelector(".typing")?.remove();
  current = null;
}
document.addEventListener("paste", async (e) => {
  for (const item of e.clipboardData?.items || []) {
    if (item.type.startsWith("image/")) { e.preventDefault(); await addImageBlob(item.getAsFile()); }
  }
});
const comp = $("composer");
["dragenter", "dragover"].forEach((t) => document.addEventListener(t, (e) => { e.preventDefault(); comp.classList.add("drag"); }));
["dragleave", "drop"].forEach((t) => document.addEventListener(t, (e) => { e.preventDefault(); if (t === "drop" || !e.relatedTarget) comp.classList.remove("drag"); }));
document.addEventListener("drop", async (e) => {
  for (const f of e.dataTransfer?.files || []) if (f.type.startsWith("image/")) await addImageBlob(f);
});

// ---------- sending ----------
input.addEventListener("input", () => { input.style.height = "auto"; input.style.height = Math.min(200, input.scrollHeight) + "px"; });
input.addEventListener("keydown", (e) => {
  if (e.key === "Enter" && !e.shiftKey && !e.isComposing) { e.preventDefault(); comp.requestSubmit(); }
});
comp.addEventListener("submit", async (e) => {
  e.preventDefault();
  voice.hush();
  if (busy) { api.stop(); return; }
  const text = input.value.trim();
  if (!text && !pending.length) return;
  const images = pending;
  pending = [];
  renderAttachments();
  input.value = "";
  input.style.height = "auto";
  addUser(text, images);
  const content = [
    ...images.map((im) => ({ type: "image", source: { type: "base64", media_type: im.mediaType, data: im.data } })),
    { type: "text", text: text || "What do you see in this?" },
  ];
  setBusy(true);
  startAssistant();
  await api.send(content);
});
document.querySelectorAll(".chips button").forEach((b) => b.addEventListener("click", async () => {
  if (b.dataset.ctl && !settings.computerControl) {
    settings = await api.setSettings({ computerControl: true });
    applySettings();
  }
  if (b.dataset.snap) await snap();
  input.value = b.dataset.p;
  comp.requestSubmit();
}));

// ---------- voice: an original high, smug kitten voice ----------
// Uses the computer's own speech voices (works offline), pitched up, with a
// little synthesized "mrrp" chirp before each reply.
const voice = (() => {
  const synth = window.speechSynthesis;
  let ctx = null;
  let chosen = null;
  const pick = () => {
    const vs = synth?.getVoices() || [];
    const en = vs.filter((v) => /^en/i.test(v.lang));
    const like = /(child|kid|junior|zira|samantha|aria|jenny|karen|moira|tessa|female|google uk english female|google us english)/i;
    chosen = en.find((v) => like.test(v.name)) || en[0] || vs[0] || null;
  };
  if (synth) { pick(); synth.addEventListener?.("voiceschanged", pick); }

  function chirp() {
    try {
      ctx ||= new AudioContext();
      const t = ctx.currentTime;
      const o = ctx.createOscillator();
      const g = ctx.createGain();
      const f = ctx.createBiquadFilter();
      o.type = "triangle";
      // "mrrp": a quick upward then downward pitch bend with a purr-like wobble
      o.frequency.setValueAtTime(520, t);
      o.frequency.exponentialRampToValueAtTime(980, t + 0.12);
      o.frequency.exponentialRampToValueAtTime(700, t + 0.28);
      const lfo = ctx.createOscillator();
      const lg = ctx.createGain();
      lfo.frequency.value = 28;
      lg.gain.value = 40;
      lfo.connect(lg).connect(o.frequency);
      f.type = "bandpass"; f.frequency.value = 1400; f.Q.value = 1.2;
      g.gain.setValueAtTime(0.0001, t);
      g.gain.exponentialRampToValueAtTime(0.18, t + 0.03);
      g.gain.exponentialRampToValueAtTime(0.0001, t + 0.32);
      o.connect(f).connect(g).connect(ctx.destination);
      o.start(t); lfo.start(t); o.stop(t + 0.34); lfo.stop(t + 0.34);
    } catch {}
  }

  function clean(text) {
    return text
      .replace(/```[\s\S]*?```/g, " (I put the code on screen) ")
      .replace(/`([^`]+)`/g, "$1")
      .replace(/\[([^\]]+)\]\([^)]+\)/g, "$1")
      .replace(/https?:\/\/\S+/g, "the link")
      .replace(/[*_#>|]/g, "")
      .replace(/\s+/g, " ")
      .trim()
      .slice(0, 900);
  }

  return {
    get on() { return settings.voice !== false && Boolean(synth); },
    say(text) {
      if (!this.on) return;
      const t = clean(text);
      if (!t) return;
      synth.cancel();
      chirp();
      // Speak sentence by sentence so long replies start quickly.
      const parts = t.match(/[^.!?]+[.!?]*/g) || [t];
      parts.forEach((p, i) => {
        const u = new SpeechSynthesisUtterance(p.trim());
        if (chosen) u.voice = chosen;
        u.pitch = 1.9;   // small kitten
        u.rate = 1.08;   // a little quick and cheeky
        u.volume = 0.9;
        if (i === 0) u.onstart = () => document.body.classList.add("talking");
        if (i === parts.length - 1) u.onend = u.onerror = () => document.body.classList.remove("talking");
        setTimeout(() => synth.speak(u), i === 0 ? 300 : 0);
      });
    },
    hush() { synth?.cancel(); document.body.classList.remove("talking"); },
  };
})();

const voiceBtn = $("voiceBtn");
function paintVoice() {
  voiceBtn.classList.toggle("on", voice.on);
  voiceBtn.title = voice.on ? "Voice on (click to mute)" : "Voice off (click to unmute)";
  voiceBtn.setAttribute("aria-pressed", String(voice.on));
}
paintVoice();
voiceBtn.addEventListener("click", async () => {
  settings = await api.setSettings({ voice: !voice.on });
  if (!voice.on) voice.hush(); else voice.say("Mrrp. I can talk now. Try not to be too impressed.");
  paintVoice();
});

// ---------- 3D viewer ----------
const viewer = $("viewer");
const stage = $("stage");
let three = null;
let threeFailed = false;
function openViewer() {
  viewer.hidden = false;
  document.querySelector("main").classList.add("with-viewer");
  if (!three && !threeFailed) {
    try {
      three = initThree();
    } catch {
      threeFailed = true;
      stage.querySelector(".empty").textContent = "3D preview isn't available on this graphics setup, but models are still saved. Use Models folder to open them.";
    }
  }
  if (three) requestAnimationFrame(() => three.resize());
}
$("viewerBtn").onclick = () => (viewer.hidden ? openViewer() : closeViewer());
$("closeViewer").onclick = closeViewer;
function closeViewer() { viewer.hidden = true; document.querySelector("main").classList.remove("with-viewer"); }
$("folderBtn").onclick = () => api.openModelsFolder();

function initThree() {
  const renderer = new THREE.WebGLRenderer({ antialias: true, alpha: true, preserveDrawingBuffer: true });
  renderer.setPixelRatio(window.devicePixelRatio);
  renderer.outputColorSpace = THREE.SRGBColorSpace;
  renderer.toneMapping = THREE.ACESFilmicToneMapping;
  renderer.shadowMap.enabled = true;
  stage.append(renderer.domElement);
  const scene = new THREE.Scene();
  const camera = new THREE.PerspectiveCamera(40, 1, 0.01, 1000);
  camera.position.set(4, 3, 6);
  const controls = new OrbitControls(camera, renderer.domElement);
  controls.enableDamping = true;
  controls.autoRotate = !matchMedia("(prefers-reduced-motion: reduce)").matches;
  controls.autoRotateSpeed = 1.2;
  renderer.domElement.addEventListener("pointerdown", () => (controls.autoRotate = false));
  scene.add(new THREE.HemisphereLight(0xe8ffd8, 0x1a2414, 1.6));
  const sun = new THREE.DirectionalLight(0xffffff, 2.2);
  sun.position.set(5, 10, 6);
  sun.castShadow = true;
  sun.shadow.mapSize.set(2048, 2048);
  scene.add(sun);
  const rim = new THREE.DirectionalLight(0xa6f07a, 1.2);
  rim.position.set(-6, 4, -5);
  scene.add(rim);
  const ground = new THREE.Mesh(new THREE.CircleGeometry(1, 64), new THREE.ShadowMaterial({ opacity: 0.35 }));
  ground.rotation.x = -Math.PI / 2;
  ground.receiveShadow = true;
  scene.add(ground);
  const grid = new THREE.GridHelper(1, 20, 0x3e6232, 0x26361f);
  scene.add(grid);
  let model = null;
  const resize = () => {
    const w = stage.clientWidth, h = stage.clientHeight;
    if (!w || !h) return;
    renderer.setSize(w, h, false);
    camera.aspect = w / h;
    camera.updateProjectionMatrix();
  };
  const ro = new ResizeObserver(resize);
  ro.observe(stage);
  renderer.setAnimationLoop(() => { controls.update(); renderer.render(scene, camera); });
  return {
    resize,
    show(group) {
      if (model) { scene.remove(model); model.traverse((o) => { o.geometry?.dispose(); o.material?.dispose?.(); }); }
      model = group;
      scene.add(group);
      const box = new THREE.Box3().setFromObject(group);
      const size = box.getSize(new THREE.Vector3());
      const center = box.getCenter(new THREE.Vector3());
      const r = Math.max(size.x, size.y, size.z) || 1;
      ground.scale.setScalar(r * 1.4);
      ground.position.y = box.min.y;
      grid.scale.setScalar(r * 3);
      grid.position.y = box.min.y + 0.001;
      sun.shadow.camera.left = sun.shadow.camera.bottom = -r * 2;
      sun.shadow.camera.right = sun.shadow.camera.top = r * 2;
      sun.shadow.camera.updateProjectionMatrix();
      controls.target.copy(center);
      camera.position.copy(center).add(new THREE.Vector3(r * 1.3, r * 0.9, r * 1.9));
      camera.near = r / 100; camera.far = r * 100; camera.updateProjectionMatrix();
      controls.autoRotate = !matchMedia("(prefers-reduced-motion: reduce)").matches;
    },
  };
}

const num = (v, d) => (Number.isFinite(+v) && +v > 0 ? +v : d);
function geometry(p) {
  const s = p.size || [];
  switch (p.shape) {
    case "box": return new THREE.BoxGeometry(num(s[0], 1), num(s[1], s[0] || 1), num(s[2], s[0] || 1));
    case "sphere": return new THREE.SphereGeometry(num(s[0], 0.5), 40, 28);
    case "ellipsoid": {
      const g = new THREE.SphereGeometry(1, 40, 28);
      g.scale(num(s[0], 0.5), num(s[1], s[0] || 0.5), num(s[2], s[0] || 0.5));
      return g;
    }
    case "cylinder": return new THREE.CylinderGeometry(num(s[0], 0.5), num(s[1], s[0] || 0.5), num(s[2], 1), 40);
    case "cone": return new THREE.ConeGeometry(num(s[0], 0.5), num(s[1], 1), 40);
    case "torus": return new THREE.TorusGeometry(num(s[0], 0.5), num(s[1], 0.15), 20, 56);
    case "capsule": return new THREE.CapsuleGeometry(num(s[0], 0.3), num(s[1], 1), 10, 24);
    default: throw new Error(`Unknown shape "${p.shape}"`);
  }
}
function buildGroup(spec) {
  const group = new THREE.Group();
  group.name = spec.name;
  spec.parts.forEach((p, i) => {
    let color;
    try { color = new THREE.Color(p.color || "#a6f07a"); } catch { color = new THREE.Color("#a6f07a"); }
    const mat = new THREE.MeshStandardMaterial({
      color,
      metalness: Math.min(1, Math.max(0, p.metalness ?? 0.1)),
      roughness: Math.min(1, Math.max(0, p.roughness ?? 0.55)),
      emissive: p.emissive ? color : new THREE.Color(0x000000),
      emissiveIntensity: p.emissive ? 0.9 : 0,
    });
    const mesh = new THREE.Mesh(geometry(p), mat);
    mesh.name = `${p.shape}-${i}`;
    const [x = 0, y = 0, z = 0] = p.position || [];
    mesh.position.set(+x || 0, +y || 0, +z || 0);
    const [rx = 0, ry = 0, rz = 0] = p.rotation || [];
    mesh.rotation.set(THREE.MathUtils.degToRad(+rx || 0), THREE.MathUtils.degToRad(+ry || 0), THREE.MathUtils.degToRad(+rz || 0));
    mesh.castShadow = true;
    mesh.receiveShadow = true;
    group.add(mesh);
  });
  group.updateMatrixWorld(true);
  return group;
}

api.onBuildModel(async ({ id, spec }) => {
  try {
    openViewer();
    const group = buildGroup(spec);
    $("modelName").textContent = spec.name;
    if (three) {
      stage.querySelector(".empty")?.remove();
      three.show(group);
    }
    const glb = await new GLTFExporter().parseAsync(group, { binary: true });
    const stlView = new STLExporter().parse(group, { binary: true });
    const stl = stlView.buffer.slice(stlView.byteOffset, stlView.byteOffset + stlView.byteLength);
    const box = new THREE.Box3().setFromObject(group).getSize(new THREE.Vector3());
    api.modelBuilt({ id, glb, stl, stats: `${spec.parts.length} parts, ${box.x.toFixed(2)} × ${box.y.toFixed(2)} × ${box.z.toFixed(2)} units` });
  } catch (err) {
    api.modelBuilt({ id, error: String(err.message || err) });
  }
});
api.onModelSaved(({ glb, stl }) => {
  const files = $("files");
  files.replaceChildren(
    ...[["Show .glb file", glb], ["Show .stl file", stl]].map(([label, p]) => {
      const b = document.createElement("button");
      b.className = "small";
      b.textContent = label;
      b.onclick = () => api.showFile(p);
      return b;
    }),
  );
});

input.focus();
