"use strict";

// ============================================================
// DISCORD VIEWER
// A password-protected web page (at /discord) that shows the
// channels and messages your Discord bot can see.
//
// Privacy: your browser only ever talks to THIS server. The server
// talks to Discord, and even images/avatars are proxied through it,
// so Discord never sees your own IP address.
//
// Env vars:
//   DISCORD_BOT_TOKEN        - bot token from the Discord Developer Portal
//   DISCORD_VIEWER_PASSWORD  - password for the /discord page
// ============================================================

const crypto = require("crypto");
const https = require("https");
const express = require("express");
const { Client, GatewayIntentBits, ChannelType, PermissionFlagsBits } = require("discord.js");

const MEDIA_HOSTS = new Set(["cdn.discordapp.com", "media.discordapp.net"]);
const TEXT_TYPES = new Set([ChannelType.GuildText, ChannelType.GuildAnnouncement]);

function proxied(url) {
  return url ? `/discord/media?u=${encodeURIComponent(url)}` : null;
}

function safeEqual(a, b) {
  const ha = crypto.createHash("sha256").update(String(a)).digest();
  const hb = crypto.createHash("sha256").update(String(b)).digest();
  return crypto.timingSafeEqual(ha, hb);
}

function setupDiscordViewer(app, log = console.log) {
  const token = process.env.DISCORD_BOT_TOKEN;
  const password = process.env.DISCORD_VIEWER_PASSWORD;

  if (!token || !password) {
    app.get("/discord*", (req, res) =>
      res.status(503).send("Podgląd Discorda jest wyłączony. Ustaw zmienne DISCORD_BOT_TOKEN i DISCORD_VIEWER_PASSWORD i zrestartuj.")
    );
    log("[Discord] Viewer disabled (DISCORD_BOT_TOKEN / DISCORD_VIEWER_PASSWORD not set)");
    return;
  }

  const client = new Client({
    intents: [
      GatewayIntentBits.Guilds,
      GatewayIntentBits.GuildMessages,
      GatewayIntentBits.MessageContent,
    ],
  });
  let ready = false;
  client.once("clientReady", () => {
    ready = true;
    log(`[Discord] Viewer logged in as ${client.user.tag}`);
  });
  client.on("error", (e) => log(`[Discord] Error: ${e.message}`));
  client.login(token).catch((e) => log(`[Discord] Login failed: ${e.message}`));

  const router = express.Router();

  // --- Basic auth on everything under /discord ---
  router.use((req, res, next) => {
    const header = req.headers.authorization || "";
    const [scheme, encoded] = header.split(" ");
    if (scheme === "Basic" && encoded) {
      const decoded = Buffer.from(encoded, "base64").toString();
      const pass = decoded.slice(decoded.indexOf(":") + 1);
      if (safeEqual(pass, password)) return next();
    }
    res.set("WWW-Authenticate", 'Basic realm="Discord Viewer"');
    res.status(401).send("Wymagane hasło");
  });

  router.use((req, res, next) => {
    res.set("Referrer-Policy", "no-referrer");
    res.set("X-Content-Type-Options", "nosniff");
    if (req.path.startsWith("/api")) {
      if (!ready) return res.status(503).json({ error: "Bot jeszcze łączy się z Discordem…" });
    }
    next();
  });

  const canRead = (ch) => {
    const perms = ch.permissionsFor(client.user);
    return perms && perms.has(PermissionFlagsBits.ViewChannel) && perms.has(PermissionFlagsBits.ReadMessageHistory);
  };

  function getTextChannel(id) {
    const ch = client.channels.cache.get(id);
    if (!ch || !TEXT_TYPES.has(ch.type) || !canRead(ch)) return null;
    return ch;
  }

  router.get("/api/guilds", (req, res) => {
    const guilds = client.guilds.cache.map((g) => {
      const channels = g.channels.cache
        .filter((c) => TEXT_TYPES.has(c.type) && canRead(c))
        .sort((a, b) => (a.parent?.rawPosition ?? -1) - (b.parent?.rawPosition ?? -1) || a.rawPosition - b.rawPosition)
        .map((c) => ({ id: c.id, name: c.name, category: c.parent?.name || null }));
      return { id: g.id, name: g.name, icon: proxied(g.iconURL({ size: 64 })), channels };
    });
    const invite = `https://discord.com/oauth2/authorize?client_id=${client.user.id}&scope=bot&permissions=${PermissionFlagsBits.ViewChannel | PermissionFlagsBits.ReadMessageHistory | PermissionFlagsBits.SendMessages}`;
    res.json({ me: client.user.tag, invite, guilds });
  });

  function serialize(m) {
    return {
      id: m.id,
      author: m.member?.displayName || m.author.globalName || m.author.username,
      username: m.author.username,
      bot: m.author.bot,
      avatar: proxied(m.author.displayAvatarURL({ size: 64 })),
      content: m.cleanContent,
      time: m.createdTimestamp,
      edited: !!m.editedTimestamp,
      attachments: m.attachments.map((a) => ({
        name: a.name,
        url: proxied(a.url),
        image: (a.contentType || "").startsWith("image/"),
      })),
      embeds: m.embeds.map((e) => ({ title: e.title, description: e.description, image: proxied(e.image?.proxyURL || e.thumbnail?.proxyURL) })),
    };
  }

  router.get("/api/channels/:id/messages", async (req, res) => {
    const ch = getTextChannel(req.params.id);
    if (!ch) return res.status(404).json({ error: "Nie znaleziono kanału albo brak dostępu" });
    try {
      const opts = { limit: 50 };
      if (/^\d+$/.test(req.query.before || "")) opts.before = req.query.before;
      if (/^\d+$/.test(req.query.after || "")) opts.after = req.query.after;
      const msgs = await ch.messages.fetch(opts);
      res.json({ channel: ch.name, guild: ch.guild.name, messages: [...msgs.values()].sort((a, b) => a.createdTimestamp - b.createdTimestamp).map(serialize) });
    } catch (e) {
      res.status(500).json({ error: e.message });
    }
  });

  router.post("/api/channels/:id/messages", express.json(), async (req, res) => {
    const ch = getTextChannel(req.params.id);
    if (!ch) return res.status(404).json({ error: "Nie znaleziono kanału albo brak dostępu" });
    const content = String(req.body?.content || "").trim().slice(0, 2000);
    if (!content) return res.status(400).json({ error: "Pusta wiadomość" });
    try {
      const m = await ch.send({ content, allowedMentions: { parse: [] } });
      res.json(serialize(m));
    } catch (e) {
      res.status(500).json({ error: e.message });
    }
  });

  // --- Image proxy: only Discord CDN hosts, so it can't be abused as an open proxy ---
  router.get("/media", (req, res) => {
    let url;
    try { url = new URL(String(req.query.u)); } catch { return res.status(400).end(); }
    if (url.protocol !== "https:" || !MEDIA_HOSTS.has(url.hostname)) return res.status(400).end();
    const upstream = https.get(url, { headers: { "User-Agent": "DiscordViewer" } }, (r) => {
      if (r.statusCode !== 200) { r.resume(); return res.status(r.statusCode || 502).end(); }
      res.set("Content-Type", r.headers["content-type"] || "application/octet-stream");
      if (r.headers["content-length"]) res.set("Content-Length", r.headers["content-length"]);
      res.set("Cache-Control", "private, max-age=3600");
      res.set("Content-Disposition", "inline");
      r.pipe(res);
    });
    upstream.on("error", () => res.status(502).end());
    upstream.setTimeout(15000, () => upstream.destroy());
  });

  router.get("/", (req, res) => {
    res.set("Content-Security-Policy", "default-src 'self'; img-src 'self'; style-src 'unsafe-inline'; script-src 'unsafe-inline'; connect-src 'self'");
    res.type("html").send(PAGE);
  });

  app.use("/discord", router);
  log("[Discord] Viewer enabled at /discord");
}

const PAGE = `<!doctype html>
<html lang="pl"><head>
<meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
<meta name="referrer" content="no-referrer">
<title>Podgląd Discorda</title>
<style>
:root{--bg:#1e1f22;--side:#2b2d31;--main:#313338;--text:#dbdee1;--muted:#949ba4;--accent:#5865f2;--hover:#3a3c42}
*{box-sizing:border-box}body{margin:0;font:15px/1.4 system-ui,sans-serif;background:var(--bg);color:var(--text);height:100vh;display:flex;overflow:hidden}
#side{width:260px;background:var(--side);overflow-y:auto;flex-shrink:0}
.add{display:block;margin:10px;padding:8px;text-align:center;background:var(--accent);color:#fff;border-radius:6px;text-decoration:none;font-weight:600}
.guild{padding:10px 12px;font-weight:600;display:flex;align-items:center;gap:8px;cursor:pointer;border-bottom:1px solid #1f2023}
.guild img{width:28px;height:28px;border-radius:50%}
.cat{font-size:11px;text-transform:uppercase;color:var(--muted);padding:10px 14px 2px;font-weight:700}
.ch{padding:5px 14px 5px 22px;color:var(--muted);cursor:pointer;border-radius:4px;margin:1px 6px;white-space:nowrap;overflow:hidden;text-overflow:ellipsis}
.ch:hover{background:var(--hover);color:var(--text)}.ch.active{background:#404249;color:#fff}
#main{flex:1;display:flex;flex-direction:column;background:var(--main);min-width:0}
#head{padding:12px 16px;border-bottom:1px solid #26272b;font-weight:600;display:flex;gap:10px;align-items:center}
#menu{display:none;background:none;border:0;color:var(--text);font-size:20px;cursor:pointer}
#msgs{flex:1;overflow-y:auto;padding:8px 0}
.msg{display:flex;gap:12px;padding:4px 16px}.msg:hover{background:#2e3035}
.msg img.av{width:40px;height:40px;border-radius:50%;flex-shrink:0}
.who{font-weight:600;color:#f2f3f5}.bot{background:var(--accent);color:#fff;font-size:10px;padding:1px 4px;border-radius:3px;margin-left:4px}
.time{color:var(--muted);font-size:12px;margin-left:6px}.body{white-space:pre-wrap;word-wrap:break-word}
.att img{max-width:min(400px,100%);max-height:300px;border-radius:6px;margin-top:4px;display:block}
.att a{color:#00a8fc}.embed{border-left:4px solid var(--accent);background:#2b2d31;padding:6px 10px;margin-top:4px;border-radius:4px;max-width:520px}
#more{display:block;margin:8px auto;background:var(--side);color:var(--text);border:0;padding:6px 14px;border-radius:4px;cursor:pointer}
#form{display:flex;gap:8px;padding:12px 16px}
#input{flex:1;background:#383a40;border:0;color:var(--text);padding:12px;border-radius:8px;font:inherit}
#form button{background:var(--accent);color:#fff;border:0;border-radius:8px;padding:0 16px;cursor:pointer}
.empty{color:var(--muted);text-align:center;margin-top:40px;padding:0 16px}
@media (max-width:700px){#side{position:fixed;inset:0 auto 0 0;z-index:5;transform:translateX(-100%);transition:transform .2s}#side.open{transform:none}#menu{display:block}}
</style></head><body>
<nav id="side"><div class="empty">Ładowanie…</div></nav>
<section id="main">
  <div id="head"><button id="menu" aria-label="Kanały">☰</button><span id="title">Wybierz kanał</span></div>
  <div id="msgs"><div class="empty">Wybierz kanał po lewej.</div></div>
  <form id="form" hidden><input id="input" maxlength="2000" placeholder="Napisz wiadomość jako bot…" autocomplete="off"><button>Wyślij</button></form>
</section>
<script>
const $ = (s) => document.querySelector(s);
const el = (tag, props = {}, ...kids) => { const e = Object.assign(document.createElement(tag), props); e.append(...kids.filter(Boolean)); return e; };
let current = null, lastId = null, firstId = null, timer = null;

async function api(path, opts) {
  const r = await fetch("/discord/api" + path, opts);
  const j = await r.json().catch(() => ({}));
  if (!r.ok) throw new Error(j.error || r.statusText);
  return j;
}

async function loadGuilds() {
  const side = $("#side");
  try {
    const { guilds, invite } = await api("/guilds");
    side.innerHTML = "";
    side.append(el("a", { className: "add", href: invite, target: "_blank", rel: "noreferrer", textContent: "➕ Dodaj bota do serwera" }));
    if (!guilds.length) side.append(el("div", { className: "empty", textContent: "Bot nie jest jeszcze na żadnym serwerze. Kliknij „Dodaj bota do serwera”." }));
    for (const g of guilds) {
      side.append(el("div", { className: "guild" }, g.icon && el("img", { src: g.icon, alt: "" }), el("span", { textContent: g.name })));
      let cat;
      for (const c of g.channels) {
        if (c.category !== cat) { cat = c.category; if (cat) side.append(el("div", { className: "cat", textContent: cat })); }
        const d = el("div", { className: "ch", textContent: "# " + c.name });
        d.dataset.id = c.id;
        d.onclick = () => openChannel(c.id, g.name + " › #" + c.name);
        side.append(d);
      }
    }
  } catch (e) { side.innerHTML = ""; side.append(el("div", { className: "empty", textContent: e.message })); setTimeout(loadGuilds, 3000); }
}

function render(m) {
  const t = new Date(m.time);
  const body = el("div", {},
    el("span", { className: "who", textContent: m.author, title: m.username }),
    m.bot && el("span", { className: "bot", textContent: "BOT" }),
    el("span", { className: "time", textContent: t.toLocaleString("pl-PL") + (m.edited ? " (edytowano)" : "") }),
    m.content && el("div", { className: "body", textContent: m.content }));
  for (const a of m.attachments) body.append(el("div", { className: "att" }, a.image ? el("img", { src: a.url, alt: a.name, loading: "lazy" }) : el("a", { href: a.url, textContent: "📎 " + a.name, target: "_blank", rel: "noreferrer" })));
  for (const e of m.embeds) body.append(el("div", { className: "embed" }, e.title && el("b", { textContent: e.title }), e.description && el("div", { className: "body", textContent: e.description }), e.image && el("img", { src: e.image, loading: "lazy", style: "max-width:100%;margin-top:4px" })));
  const row = el("div", { className: "msg" }, el("img", { className: "av", src: m.avatar, alt: "", loading: "lazy" }), body);
  return row;
}

function nearBottom() { const b = $("#msgs"); return b.scrollHeight - b.scrollTop - b.clientHeight < 80; }

async function openChannel(id, title) {
  current = id; clearInterval(timer);
  document.querySelectorAll(".ch").forEach((c) => c.classList.toggle("active", c.dataset.id === id));
  $("#side").classList.remove("open");
  $("#title").textContent = title; $("#form").hidden = false;
  const box = $("#msgs"); box.innerHTML = ""; box.append(el("div", { className: "empty", textContent: "Ładowanie…" }));
  try {
    const { messages } = await api("/channels/" + id + "/messages");
    if (current !== id) return;
    box.innerHTML = "";
    if (messages.length === 50) box.append(el("button", { id: "more", textContent: "Wczytaj starsze wiadomości", onclick: loadOlder }));
    if (!messages.length) box.append(el("div", { className: "empty", textContent: "Brak wiadomości." }));
    messages.forEach((m) => box.append(render(m)));
    firstId = messages[0]?.id || null; lastId = messages.at(-1)?.id || null;
    box.scrollTop = box.scrollHeight;
    timer = setInterval(poll, 5000);
  } catch (e) { box.innerHTML = ""; box.append(el("div", { className: "empty", textContent: e.message })); }
}

async function loadOlder() {
  const box = $("#msgs"), btn = $("#more"), id = current;
  btn.disabled = true;
  const { messages } = await api("/channels/" + id + "/messages?before=" + firstId);
  if (current !== id) return;
  const h = box.scrollHeight;
  btn.after(...messages.map(render));
  if (messages.length) firstId = messages[0].id;
  if (messages.length < 50) btn.remove(); else btn.disabled = false;
  box.scrollTop += box.scrollHeight - h;
}

async function poll() {
  if (!current || document.hidden) return;
  const id = current;
  try {
    const { messages } = await api("/channels/" + id + "/messages" + (lastId ? "?after=" + lastId : ""));
    if (current !== id || !messages.length) return;
    const stick = nearBottom(), box = $("#msgs");
    box.querySelector(".empty")?.remove();
    messages.forEach((m) => box.append(render(m)));
    lastId = messages.at(-1).id;
    if (stick) box.scrollTop = box.scrollHeight;
  } catch {}
}

$("#form").onsubmit = async (ev) => {
  ev.preventDefault();
  const input = $("#input"), content = input.value.trim();
  if (!content || !current) return;
  input.value = "";
  try { await api("/channels/" + current + "/messages", { method: "POST", headers: { "Content-Type": "application/json" }, body: JSON.stringify({ content }) }); await poll(); $("#msgs").scrollTop = 1e9; }
  catch (e) { alert("Nie udało się wysłać: " + e.message); input.value = content; }
};
$("#menu").onclick = () => $("#side").classList.toggle("open");
loadGuilds();
</script></body></html>`;

module.exports = { setupDiscordViewer };
