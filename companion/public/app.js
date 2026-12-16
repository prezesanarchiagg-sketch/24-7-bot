// Rook front end: voice in (SpeechRecognition), voice out (speechSynthesis), chat via /api/chat.
const $ = (id) => document.getElementById(id);
const buddy = $("buddy"), bubble = $("bubble");
const SR = window.SpeechRecognition || window.webkitSpeechRecognition;

const state = {
  history: [],      // [{role, content}]
  inCall: false,
  micOn: false,
  muted: false,
  busy: false,
  speaking: false,
  callStart: 0,
};

/* ---------- character mood ---------- */
function mood(m) {
  buddy.classList.remove("idle", "talking", "listening", "thinking");
  buddy.classList.add(m);
  if (m !== "idle") wake();
  $("tileRook").classList.toggle("active", m === "talking");
  $("rookStatus").textContent =
    { idle: state.inCall ? "listening in" : "chilling", talking: "speaking", listening: "listening", thinking: "thinking…" }[m];
}

/* ---------- speech bubble with typewriter ---------- */
let typeTimer, hideTimer;
function showBubble(you, rook) {
  bubble.classList.remove("hidden");
  clearTimeout(hideTimer);
  if (rook !== "…") hideTimer = setTimeout(function hide() {
    if (state.speaking || state.busy) hideTimer = setTimeout(hide, 2000);
    else bubble.classList.add("hidden");
  }, rook.length * 22 + 8000);
  $("bubbleYou").textContent = you || "";
  const out = $("bubbleRook");
  clearInterval(typeTimer);
  out.textContent = "";
  let i = 0;
  typeTimer = setInterval(() => {
    out.textContent = rook.slice(0, ++i);
    $("bubbleInner").scrollTop = 1e9;
    if (i >= rook.length) clearInterval(typeTimer);
  }, 22);
}
function caption(who, text) {
  const p = document.createElement("p");
  p.className = who === "rook" ? "r" : "";
  p.textContent = (who === "rook" ? "ROOK: " : "YOU: ") + text;
  $("captions").append(p);
  $("captions").scrollTop = 1e9;
}

/* ---------- text to speech ---------- */
let voices = [];
function loadVoices() {
  voices = speechSynthesis.getVoices();
  const sel = $("voice"), saved = localStorage.getItem("rook.voice");
  sel.innerHTML = "";
  voices.forEach((v, i) => sel.add(new Option(`${v.name} (${v.lang})`, i)));
  const idx = voices.findIndex((v) => v.name === saved);
  const en = voices.findIndex((v) => /^en/i.test(v.lang));
  sel.value = idx >= 0 ? idx : en >= 0 ? en : 0;
}
if ("speechSynthesis" in window) {
  loadVoices();
  speechSynthesis.onvoiceschanged = loadVoices;
}
for (const k of ["pitch", "rate"]) {
  const saved = localStorage.getItem("rook." + k);
  if (saved) $(k).value = saved;
  $(k).oninput = () => localStorage.setItem("rook." + k, $(k).value);
}
$("voice").onchange = () => localStorage.setItem("rook.voice", voices[$("voice").value]?.name || "");

function speak(text) {
  return new Promise((resolve) => {
    if (state.muted || !("speechSynthesis" in window)) {
      mood("talking");
      setTimeout(() => { mood("idle"); resolve(); }, Math.min(6000, 60 * text.length));
      return;
    }
    speechSynthesis.cancel();
    const u = new SpeechSynthesisUtterance(text);
    const v = voices[$("voice").value];
    if (v) u.voice = v;
    u.pitch = +$("pitch").value;
    u.rate = +$("rate").value;
    state.speaking = true;
    stopListening(); // don't hear ourselves
    u.onstart = () => mood("talking");
    u.onend = u.onerror = () => {
      state.speaking = false;
      mood("idle");
      if (state.micOn) startListening();
      resolve();
    };
    speechSynthesis.speak(u);
  });
}

/* ---------- talk to the AI ---------- */
async function send(text) {
  text = text.trim();
  if (!text || state.busy) return;
  state.busy = true;
  state.history.push({ role: "user", content: text });
  caption("you", text);
  showBubble(text, "…");
  mood("thinking");
  let reply;
  try {
    const r = await fetch("/api/chat", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ messages: state.history }),
    });
    const data = await r.json();
    reply = data.reply || `(${data.error || "something went wrong"})`;
    if (data.reply) state.history.push({ role: "assistant", content: data.reply });
    else state.history.pop();
  } catch {
    reply = "(I can't reach my brain — is the server running?)";
    state.history.pop();
  }
  state.busy = false;
  caption("rook", reply);
  showBubble(text, reply);
  await speak(reply);
}

/* ---------- speech recognition ---------- */
let rec, recActive = false;
if (SR) {
  rec = new SR();
  rec.lang = navigator.language || "en-US";
  rec.continuous = true;
  rec.interimResults = true;
  rec.onresult = (e) => {
    let finalText = "", interim = "";
    for (let i = e.resultIndex; i < e.results.length; i++) {
      const t = e.results[i][0].transcript;
      if (e.results[i].isFinal) finalText += t; else interim += t;
    }
    $("youStatus").textContent = interim ? "speaking" : "mic on";
    $("tileYou").classList.toggle("active", !!interim);
    if (finalText.trim()) { $("tileYou").classList.remove("active"); send(finalText); }
  };
  rec.onend = () => {
    recActive = false;
    if (state.micOn && !state.speaking) startListening(); // keep it alive
  };
  rec.onerror = (e) => {
    if (e.error === "not-allowed" || e.error === "service-not-allowed") {
      state.micOn = false;
      $("mic").classList.remove("on");
      $("youStatus").textContent = "mic blocked";
    }
  };
}
function startListening() {
  if (!rec || recActive || state.speaking) return;
  try { rec.start(); recActive = true; mood("listening"); } catch {}
}
function stopListening() {
  if (rec && recActive) { try { rec.stop(); } catch {} recActive = false; }
}

/* ---------- call controls ---------- */
let timerId;
function setCall(on) {
  state.inCall = on;
  $("hang").classList.toggle("live", on);
  $("state").classList.toggle("on", on);
  $("state").lastChild.textContent = on ? " ON CALL" : " OFF CALL";
  clearInterval(timerId);
  if (on) {
    state.callStart = Date.now();
    timerId = setInterval(() => {
      const s = Math.floor((Date.now() - state.callStart) / 1000);
      $("timer").textContent = `${String(Math.floor(s / 60)).padStart(2, "0")}:${String(s % 60).padStart(2, "0")}`;
    }, 500);
    setMic(true);
    send("(The user just started a voice call with you. Greet them briefly.)");
  } else {
    setMic(false);
    speechSynthesis?.cancel();
    $("timer").textContent = "00:00";
    mood("idle");
  }
}
function setMic(on) {
  if (on && !SR) {
    $("youStatus").textContent = "no voice input in this browser (use Chrome/Edge)";
    return;
  }
  state.micOn = on;
  $("mic").classList.toggle("on", on);
  $("youStatus").textContent = on ? "mic on" : "mic off";
  if (on) startListening(); else { stopListening(); mood("idle"); }
}

$("hang").onclick = () => setCall(!state.inCall);
$("mic").onclick = () => setMic(!state.micOn);
$("mute").onclick = () => {
  state.muted = !state.muted;
  $("mute").textContent = state.muted ? "🔇" : "🔊";
  if (state.muted) speechSynthesis?.cancel();
};
$("settingsBtn").onclick = () => $("settings").classList.toggle("hidden");
$("testVoice").onclick = () => speak("Hey, it's Rook. This is how I sound.");
$("form").onsubmit = (e) => {
  e.preventDefault();
  const t = $("text").value;
  $("text").value = "";
  send(t);
};
window.addEventListener("keydown", (e) => {
  if (e.key === "Escape") { speechSynthesis?.cancel(); state.speaking = false; mood("idle"); }
});

/* ---------- the cat walks around the screen ---------- */
const W = 220, H = 180, SPEED = 90; // px per second
const pos = { x: innerWidth - W - 40, y: innerHeight - H - 30 };
let target = null, lastMove = performance.now(), lastPoke = performance.now(), nextWander = performance.now() + 3000;
let dragging = false;

function place() {
  pos.x = Math.max(0, Math.min(innerWidth - W, pos.x));
  pos.y = Math.max(190, Math.min(innerHeight - H, pos.y)); // keep room for the bubble above
  buddy.style.transform = `translate(${pos.x}px, ${pos.y}px)`;
  buddy.classList.toggle("left", buddy.dataset.face === "left");
  // flip the bubble so it stays on screen
  const bubbleLeft = pos.x + W - 300 < 0;
  buddy.classList.toggle("bubble-left", bubbleLeft);
}
function wake() {
  lastPoke = performance.now();
  buddy.classList.remove("sleeping");
}
function busy() {
  return dragging || state.busy || state.speaking ||
    buddy.classList.contains("talking") || buddy.classList.contains("thinking") || buddy.classList.contains("listening");
}
function walkTo(x, y) {
  target = { x, y };
  buddy.dataset.face = x < pos.x ? "left" : "right";
}
// pick a random spot that doesn't cover the call panel
function freeSpot() {
  const panel = $("call").getBoundingClientRect();
  for (let i = 0; i < 20; i++) {
    const x = Math.random() * Math.max(1, innerWidth - W);
    const y = 190 + Math.random() * Math.max(1, innerHeight - H - 190);
    const overlaps = x < panel.right && x + W > panel.left && y < panel.bottom && y + H > panel.top;
    if (!overlaps) return { x, y };
  }
  return null;
}
function tick(now) {
  const dt = Math.min(0.05, (now - lastMove) / 1000);
  lastMove = now;
  if (target && !busy()) {
    const dx = target.x - pos.x, dy = target.y - pos.y, d = Math.hypot(dx, dy);
    if (d < 2) {
      target = null;
      nextWander = now + 4000 + Math.random() * 8000;
    } else {
      const step = Math.min(d, SPEED * dt);
      pos.x += (dx / d) * step;
      pos.y += (dy / d) * step;
      place();
    }
  }
  buddy.classList.toggle("walking", !!target && !busy());
  // wander now and then; nap after 45s of no attention (not during a call)
  if (!target && !busy() && !buddy.classList.contains("sleeping")) {
    if (!state.inCall && now - lastPoke > 45000) buddy.classList.add("sleeping");
    else if (now > nextWander) {
      const spot = freeSpot();
      if (spot) walkTo(spot.x, spot.y); else nextWander = now + 5000;
    }
  }
  requestAnimationFrame(tick);
}
place();
requestAnimationFrame(tick);
addEventListener("resize", place);

// drag the cat anywhere; double-click to poke it awake
(() => {
  let sx, sy, ox, oy, moved;
  buddy.addEventListener("pointerdown", (e) => {
    if (bubble.contains(e.target)) return;
    sx = e.clientX; sy = e.clientY; ox = pos.x; oy = pos.y; moved = false;
    dragging = true; target = null; wake();
    buddy.setPointerCapture(e.pointerId);
    buddy.classList.add("dragging");
  });
  buddy.addEventListener("pointermove", (e) => {
    if (!dragging) return;
    const dx = e.clientX - sx;
    if (Math.abs(dx) > 2) buddy.dataset.face = dx < 0 ? "left" : "right";
    pos.x = ox + dx; pos.y = oy + e.clientY - sy; moved = true;
    place();
  });
  buddy.addEventListener("pointerup", () => {
    dragging = false;
    buddy.classList.remove("dragging");
    nextWander = performance.now() + 6000;
  });
  buddy.addEventListener("dblclick", () => { wake(); send("(The user poked you. React in one short playful cat-like line.)"); });
})();

mood("idle");
showBubble("", "Hey! I'm Rook. Press the green call button and talk to me, or type below.");
