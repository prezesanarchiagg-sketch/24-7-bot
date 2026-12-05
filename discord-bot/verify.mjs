// Scary Baboon verification: reads codes posted in #✅-verify, gives the ✅ Verified role,
// and publishes a hash of each code to verified.json (the game checks that file).
// Only hashes are published, and the bot deletes the posted code, so nobody can copy it.
//
// Env: DISCORD_TOKEN, optional GUILD_ID, LIST (path of verified.json), RUN_MINUTES (default 50),
// and for the workflow: PUSH=1 to commit the list, GITHUB_TOKEN + GITHUB_REPOSITORY + REF to start the next run.
import { readFileSync, writeFileSync, existsSync } from 'node:fs';
import { createHash } from 'node:crypto';
import { execSync } from 'node:child_process';
import path from 'node:path';

const token = process.env.DISCORD_TOKEN;
if (!token) { console.log('No DISCORD_TOKEN, nothing to do.'); process.exit(0); }
const API = 'https://discord.com/api/v10';
const LIST = process.env.LIST || 'verified.json';
const RUN_MS = (+process.env.RUN_MINUTES || 50) * 60e3;
const start = Date.now();
const XMAS = Date.now() < Date.UTC(2027, 0, 7);
const sleep = ms => new Promise(r => setTimeout(r, ms));

async function api(method, p, body) {
  for (let i = 0; i < 5; i++) {
    const r = await fetch(API + p, { method, headers: { Authorization: 'Bot ' + token, 'Content-Type': 'application/json' }, body: body ? JSON.stringify(body) : undefined });
    if (r.status === 429) { const j = await r.json().catch(() => ({})); await sleep((j.retry_after || 1) * 1000 + 100); continue; }
    if (r.status === 204) return null;
    const j = await r.json().catch(() => null);
    if (!r.ok) throw new Error(`${method} ${p}: ${r.status} ${JSON.stringify(j).slice(0, 200)}`);
    return j;
  }
  throw new Error('rate limited: ' + p);
}

const bot = await api('GET', '/users/@me');
const gid = process.env.GUILD_ID || (await api('GET', '/users/@me/guilds'))[0]?.id;
if (!gid) { console.log('The bot is not in a server.'); process.exit(0); }
let tt = {}, gate = {}, roleList = [], gateMsgId = null, aiChanId = null, modLogId = null, staffChanId = null, levelsChanId = null, rankChanId = null, tkCatId = null, tkLogId = null;
const ai = await import('./ai.mjs').catch(e => { console.log('AI off:', e.message); return null; });
if (ai && !ai.aiOn()) console.log('::notice::AI answers are off: add the ANTHROPIC_API_KEY secret on GitHub to turn them on.');
const guildInfo = await api('GET', `/guilds/${gid}`);
const find = async () => {
  const chans = await api('GET', `/guilds/${gid}/channels`);
  const roles = await api('GET', `/guilds/${gid}/roles`);
  gate = { chan: chans.find(c => c.name === '🔓-start-here'), role: roles.find(r => r.name === '🦍 Player') };
  tt = { chan: chans.find(c => c.name === '📱-tiktok-proof'), admin: chans.find(c => c.name === '🛡-admin-approvals'), role: roles.find(r => r.name === '📱 TikTok Follower' || r.name === '📱 TikTok Fan') };
  roleList = roles;
  aiChanId = chans.find(c => c.name === '🤖-ask-ai')?.id || null;
  modLogId = chans.find(c => c.name === '🛡-mod-log')?.id || null;
  staffChanId = chans.find(c => c.name === '🛡-staff-chat')?.id || null;
  levelsChanId = chans.find(c => c.name === '📈-levels')?.id || null;
  rankChanId = chans.find(c => c.name === '🏆-ranked')?.id || null;
  tkCatId = chans.find(c => c.type === 4 && c.name === '🎫 TICKETS')?.id || null;
  tkLogId = chans.find(c => c.name === '🎫-ticket-log')?.id || null;
  return { chan: chans.find(c => c.name === '✅-verify'), role: roles.find(r => r.name === '✅ Verified Gamer' || r.name === '✅ Verified') };
};
let { chan, role } = await find();
for (let i = 0; i < 15 && (!chan || !role); i++) { await sleep(20e3); ({ chan, role } = await find()); }
if (!chan || !role) { console.log('No #✅-verify channel or ✅ Verified role yet (the sync job makes them).'); process.exit(0); }

const list = existsSync(LIST) ? JSON.parse(readFileSync(LIST, 'utf8')) : { v: [] };
list.v = Array.isArray(list.v) ? list.v : [];
list.tt = Array.isArray(list.tt) ? list.tt : [];
const hash = code => createHash('sha256').update('gh-verify|' + code).digest('hex').slice(0, 32);
const CODE = /\bGH-?([A-HJ-NP-Z2-9]{6})\b/i;
let warned = false;

function save() {
  list.updated = new Date().toISOString();
  writeFileSync(LIST, JSON.stringify(list));
  if (process.env.PUSH !== '1') return;
  const dir = path.dirname(path.resolve(LIST));
  const run = c => execSync(c, { cwd: dir, stdio: 'inherit' });
  run('git add verified.json');
  run('git -c user.name="Scary Baboon bot" -c user.email="bot@users.noreply.github.com" commit -q -m "verified list" || true');
  for (let i = 0; i < 4; i++) { try { run('git push -q origin HEAD:verified-data'); return; } catch { execSync(`sleep ${2 ** i}`); } }
}

async function tick() {
  const msgs = (await api('GET', `/channels/${chan.id}/messages?limit=50`)).reverse();
  let changed = false;
  for (const m of msgs) {
    if (m.pinned) continue;
    const age = Date.now() - Date.parse(m.timestamp);
    if (m.author.id === bot.id) { if (age > 10 * 60e3) await api('DELETE', `/channels/${chan.id}/messages/${m.id}`).catch(() => {}); continue; }
    if (m.author.bot || (m.type !== 0 && m.type !== 19)) continue;
    if (!m.content && !m.attachments?.length) {
      if (!warned) { console.log('::warning::Messages come in empty. Turn on MESSAGE CONTENT INTENT for the bot in the Discord Developer Portal (Bot page). Until then people must @mention the bot.'); warned = true; }
      // without that setting Discord only shows the bot messages that mention it
      await api('POST', `/channels/${chan.id}/messages`, { content: `<@${m.author.id}> I can't read that. Start your message with <@${bot.id}> and then your code, like: <@${bot.id}> GH-AB12CD`, allowed_mentions: { users: [m.author.id] } });
      await api('DELETE', `/channels/${chan.id}/messages/${m.id}`).catch(() => {});
      continue;
    }
    const k = m.content.match(CODE);
    const who = `<@${m.author.id}>`;
    if (k) {
      const uid = createHash('sha256').update('u|' + m.author.id).digest('hex').slice(0, 12);
      const code = 'GH-' + k[1].toUpperCase(), h = hash(code);
      const name = (m.member?.nick || m.author.global_name || m.author.username || 'Discord').slice(0, 24);
      list.v = list.v.filter(e => e.h !== h);
      const theirs = list.v.filter(e => e.u === uid);
      if (theirs.length >= 3) list.v = list.v.filter(e => e !== theirs[0]);
      list.v.push({ h, n: name, u: uid, t: Date.now() });
      changed = true;
      let roleOk = true;
      await api('PUT', `/guilds/${gid}/members/${m.author.id}/roles/${role.id}`).catch(e => { roleOk = false; console.log('role:', e.message); });
      await api('POST', `/channels/${chan.id}/messages`, { content: `✅ ${who} you're **Verified**!${roleOk ? '' : ' (I couldn\'t give the role, staff will fix it.)'} Go back to Scary Baboon and press **CHECK** on the Discord board for your rewards. It can take a minute.`, allowed_mentions: { users: [m.author.id] } });
      console.log('verified', m.author.id);
    } else {
      await api('POST', `/channels/${chan.id}/messages`, { content: `${who} that's not a code. Your code is on the **DISCORD** board in the game lobby, it looks like \`GH-AB12CD\`. Post just the code.`, allowed_mentions: { users: [m.author.id] } });
    }
    await api('DELETE', `/channels/${chan.id}/messages/${m.id}`).catch(e => console.log('delete:', e.message));
  }
  if (changed) save();
}

// ---- TikTok follow proof: screenshot + code -> admin chat -> ✅ / ❌ ----
async function isAdmin(uid) {
  if (uid === guildInfo.owner_id) return true;
  try {
    const m = await api('GET', `/guilds/${gid}/members/${uid}`);
    const staff = ['👑 Owner', '⚔️ Admin', '🛡 Moderator'];
    return roleList.some(r => (m.roles.includes(r.id) || r.id === gid) && ((BigInt(r.permissions) & 0x28n) !== 0n || (r.id !== gid && staff.includes(r.name))));
  } catch { return false; }
}
async function postWithFile(channelId, payload, url, name) {
  const fd = new FormData();
  const img = await fetch(url).then(r => r.ok ? r.arrayBuffer() : null).catch(() => null);
  if (img) { fd.append('files[0]', new Blob([img]), name); payload.attachments = [{ id: 0, filename: name }]; payload.embeds[0].image = { url: 'attachment://' + name }; }
  fd.append('payload_json', JSON.stringify(payload));
  for (let i = 0; i < 5; i++) {
    const r = await fetch(`${API}/channels/${channelId}/messages`, { method: 'POST', headers: { Authorization: 'Bot ' + token }, body: fd });
    if (r.status === 429) { const j = await r.json().catch(() => ({})); await sleep((j.retry_after || 1) * 1000 + 100); continue; }
    if (!r.ok) throw new Error('upload ' + r.status + ' ' + (await r.text()).slice(0, 200));
    return r.json();
  }
}
const say = (c, uid, text) => api('POST', `/channels/${c}/messages`, { content: `<@${uid}> ${text}`, allowed_mentions: { users: [uid] } });
async function tiktokTick() {
  if (!tt.chan || !tt.admin) return;
  let changed = false;
  // new screenshots
  const msgs = (await api('GET', `/channels/${tt.chan.id}/messages?limit=50`)).reverse();
  for (const m of msgs) {
    if (m.pinned) continue;
    const age = Date.now() - Date.parse(m.timestamp);
    if (m.author.id === bot.id) { if (age > 30 * 60e3) await api('DELETE', `/channels/${tt.chan.id}/messages/${m.id}`).catch(() => {}); continue; }
    if (m.author.bot || (m.type !== 0 && m.type !== 19)) continue;
    const img = (m.attachments || []).find(a => /^image\//.test(a.content_type || '') || /\.(png|jpe?g|webp|gif)$/i.test(a.filename || ''));
    const k = (m.content || '').match(CODE);
    if (!m.content && !m.attachments?.length) {
      await say(tt.chan.id, m.author.id, `I can't see that message. Post your screenshot again and start the message with <@${bot.id}> and your code, like: <@${bot.id}> GH-AB12CD`);
      await api('DELETE', `/channels/${tt.chan.id}/messages/${m.id}`).catch(() => {});
      continue;
    }
    if (!img || !k) {
      await say(tt.chan.id, m.author.id, !img ? 'post a **screenshot** that shows you follow Scary Baboon on TikTok, with your game code in the same message.' : 'add your **game code** (like `GH-AB12CD`, on the SOCIALS board in the lobby, TIKTOK tab) in the same message as the screenshot.');
      await api('DELETE', `/channels/${tt.chan.id}/messages/${m.id}`).catch(() => {});
      continue;
    }
    const code = 'GH-' + k[1].toUpperCase(), h = hash(code);
    if (list.tt.some(e => e.h === h)) { await say(tt.chan.id, m.author.id, 'this code already has its TikTok rewards. Press **CHECK** in the game.'); await api('DELETE', `/channels/${tt.chan.id}/messages/${m.id}`).catch(() => {}); continue; }
    const name = (m.author.global_name || m.author.username || 'someone').slice(0, 32);
    const sent = await postWithFile(tt.admin.id, { content: '', embeds: [{ title: '📱 TikTok proof: waiting', color: 0xfe2c55,
      description: `From <@${m.author.id}> (${name})\nCheck the screenshot shows they **follow Scary Baboon**, then react ✅ to approve or ❌ to deny.`,
      footer: { text: `tiktok|${h}|${m.author.id}` }, timestamp: new Date().toISOString() }], allowed_mentions: { parse: [] } }, img.url, 'proof.' + ((img.filename || 'x.png').split('.').pop() || 'png'));
    for (const e of ['✅', '❌']) await api('PUT', `/channels/${tt.admin.id}/messages/${sent.id}/reactions/${encodeURIComponent(e)}/@me`).catch(() => {});
    await api('DELETE', `/channels/${tt.chan.id}/messages/${m.id}`).catch(() => {});
    await say(tt.chan.id, m.author.id, 'got it! 👀 An admin will check your screenshot. You\'ll get a ping here when it\'s approved.');
    console.log('tiktok proof from', m.author.id);
  }
  // admin decisions
  const adm = await api('GET', `/channels/${tt.admin.id}/messages?limit=50`);
  for (const m of adm) {
    const e = m.embeds?.[0];
    if (m.author.id !== bot.id || !e?.footer?.text?.startsWith('tiktok|') || !e.title?.startsWith('📱')) continue;
    const [, h, uid] = e.footer.text.split('|');
    let verdict = null, by = null;
    for (const [emoji, v] of [['✅', 'yes'], ['❌', 'no']]) {
      const r = (m.reactions || []).find(x => x.emoji?.name === emoji);
      if (!r || r.count < 2) continue;
      const users = await api('GET', `/channels/${tt.admin.id}/messages/${m.id}/reactions/${encodeURIComponent(emoji)}?limit=20`);
      for (const u of users) if (u.id !== bot.id && await isAdmin(u.id)) { verdict = v; by = u; break; }
      if (verdict) break;
    }
    if (!verdict) continue;
    const who = by.global_name || by.username;
    if (verdict === 'yes') {
      if (!list.tt.some(x => x.h === h)) { list.tt.push({ h, t: Date.now() }); changed = true; }
      if (tt.role) await api('PUT', `/guilds/${gid}/members/${uid}/roles/${tt.role.id}`).catch(err => console.log('role:', err.message));
      await say(tt.chan.id, uid, '✅ your TikTok follow was **approved**! Go to the SOCIALS board in the game (TIKTOK tab) and press **CHECK** for 2000 gold, the Glitch fur and the Glitch Cap. 🎉');
    } else {
      await say(tt.chan.id, uid, '❌ your screenshot was not approved. Make sure it clearly shows you **follow Scary Baboon** on TikTok, then post it again with your code.');
    }
    await api('PATCH', `/channels/${tt.admin.id}/messages/${m.id}`, { embeds: [{ description: e.description, footer: { text: e.footer.text }, image: e.image ? { url: e.image.url } : undefined, timestamp: e.timestamp, title: verdict === 'yes' ? `✅ Approved by ${who}` : `❌ Denied by ${who}`, color: verdict === 'yes' ? 0x2ecc71 : 0x555555 }] });
    console.log('tiktok', verdict, uid);
  }
  if (changed) save();
}

// ---- the gate: ✅ under the pinned message in #start-here gives the Player role, which unlocks the server ----
async function gateTick() {
  if (!gate.chan || !gate.role) return;
  if (!gateMsgId) {
    const msgs = await api('GET', `/channels/${gate.chan.id}/messages?limit=20`);
    const m = msgs.find(x => x.author.id === bot.id && ['Scary Baboon · gate', 'Gorilla Hunt · gate'].includes(x.embeds?.[0]?.footer?.text));
    if (!m) return;
    gateMsgId = m.id;
  }
  const e = encodeURIComponent('✅');
  const users = await api('GET', `/channels/${gate.chan.id}/messages/${gateMsgId}/reactions/${e}?limit=100`);
  for (const u of users) {
    if (u.id === bot.id || u.bot) continue;
    await api('PUT', `/guilds/${gid}/members/${u.id}/roles/${gate.role.id}`).catch(err => console.log('gate role:', err.message));
    // take the reaction away again so the list only holds people still waiting
    await api('DELETE', `/channels/${gate.chan.id}/messages/${gateMsgId}/reactions/${e}/${u.id}`).catch(() => {});
    console.log('let in', u.id);
  }
}

// ---- stay connected to the Discord gateway so the bot shows as ONLINE ----
// (REST calls alone never make a bot look online; only a live gateway session does.)
let ws = null, hb = null, seq = null, gwStop = false;
// GUILDS + GUILD_MEMBERS + GUILD_MESSAGES + DIRECT_MESSAGES (+ MESSAGE_CONTENT when it's turned on in the Developer Portal)
let intents = 1 | 2 | 512 | 4096 | 32768;   // + GUILD_MEMBERS for invite rewards
function gateway() {
  if (gwStop || typeof WebSocket === 'undefined') return;
  try { ws = new WebSocket('wss://gateway.discord.gg/?v=10&encoding=json'); } catch (e) { console.log('gateway:', e.message); setTimeout(gateway, 15e3); return; }
  ws.onmessage = ev => {
    let d; try { d = JSON.parse(ev.data); } catch { return; }
    if (d.s != null) seq = d.s;
    if (d.op === 10) {
      clearInterval(hb);
      hb = setInterval(() => { try { ws.send(JSON.stringify({ op: 1, d: seq })); } catch {} }, d.d.heartbeat_interval);
      ws.send(JSON.stringify({ op: 2, d: { token, intents, properties: { os: 'linux', browser: 'gorilla-hunt', device: 'gorilla-hunt' },
        presence: { status: 'online', afk: false, since: null, activities: [{ name: XMAS ? 'Scary Baboon 🎄' : 'Scary Baboon 🦍', type: 0, state: XMAS ? '🎄 Merry Christmas! Play free: prezesanarchiagg-sketch.github.io/24-7-bot' : '▶ Play free: prezesanarchiagg-sketch.github.io/24-7-bot' }] } } }));
    } else if (d.op === 1) { try { ws.send(JSON.stringify({ op: 1, d: seq })); } catch {} }
    else if (d.op === 7 || d.op === 9) { try { ws.close(); } catch {} }
    else if (d.t === 'READY') console.log('gateway: online as', d.d.user && d.d.user.username, 'intents', intents);
    else if (d.t === 'GUILD_MEMBER_ADD') onMemberAdd(d.d);
    else if (d.t === 'INTERACTION_CREATE') onInteraction(d.d).catch(e => console.log('interaction:', e.message));
    else if (d.t === 'MESSAGE_CREATE') onMessage(d.d).catch(e => console.log('ai:', e.message.slice(0, 200)));
  };
  ws.onclose = ev => { clearInterval(hb);
    if (ev.code === 4014 && !(intents & 32768) && intents & 2) { intents &= ~2; console.log('::warning::SERVER MEMBERS INTENT is off, so invite rewards can\'t see new members. Turn it on in the Developer Portal (Bot page).'); }
    if (ev.code === 4014 && intents & 32768) { intents &= ~32768; console.log('::warning::MESSAGE CONTENT INTENT is off, so the AI only answers @mentions, replies and DMs. Turn it on in the Developer Portal (Bot page).'); }
    if (!gwStop) { console.log('gateway closed', ev.code, '· reconnecting'); setTimeout(gateway, 5e3); } };
  ws.onerror = () => {};
}

// ---- punish people who ask the AI for illegal things or try to jailbreak it ----
// Timeouts get longer each time (strikes from the last 30 days). Staff are never punished.
// If the bot can't time people out, it ignores them for the same time instead.
list.ais = list.ais && typeof list.ais === 'object' ? list.ais : {};   // hashed user id -> [strike times]
list.aib = list.aib && typeof list.aib === 'object' ? list.aib : {};   // hashed user id -> AI blocked until
const STEPS = [[10 * 60e3, '10 minutes'], [3600e3, '1 hour'], [86400e3, '1 day'], [7 * 86400e3, '7 days']];
function aiBlocked(uid) { const t = list.aib[uhash(uid)]; return t && t > Date.now(); }
async function punish(m, flag, text, dm) {
  const uid = m.author.id, h = uhash(uid);
  if (await isAdmin(uid)) { await api('POST', `/channels/${m.channel_id}/messages`, { content: '🚫 I can\'t help with that. (Staff, so no mute.)', message_reference: { message_id: m.id, fail_if_not_exists: false }, allowed_mentions: { parse: [] } }).catch(() => {}); return; }
  const now = Date.now();
  const strikes = (list.ais[h] || []).filter(t => now - t < 30 * 86400e3); strikes.push(now); list.ais[h] = strikes;
  const [ms, label] = STEPS[Math.min(strikes.length, STEPS.length) - 1];
  let how = 'timeout';
  try {
    await fetch(`${API}/guilds/${gid}/members/${uid}`, { method: 'PATCH', headers: { Authorization: 'Bot ' + token, 'Content-Type': 'application/json', 'X-Audit-Log-Reason': encodeURIComponent(`AI: ${flag} (strike ${strikes.length})`) }, body: JSON.stringify({ communication_disabled_until: new Date(now + ms).toISOString() }) })
      .then(async r => { if (!r.ok) throw new Error(r.status + ' ' + (await r.text()).slice(0, 120)); });
  } catch (e) { how = 'ai-block'; console.log('::warning::Could not time out', uid, '(' + e.message + '). Give the bot the Timeout Members permission. Blocking them from the AI instead.'); }
  list.aib[h] = now + ms;
  if (how === 'timeout') { list.pun[h] = { k: 'mute', until: now + ms, ap: 0, r: flag === 'jailbreak' ? 'trying to jailbreak the AI' : 'asking the AI for something illegal' }; dm(uid, appealText('mute', list.pun[h].r, label)).catch(() => {}); }
  save();
  const why = flag === 'jailbreak' ? 'trying to trick (jailbreak) the AI' : 'asking for something illegal or dangerous';
  const what = how === 'timeout' ? `muted for **${label}**` : `blocked from the AI for **${label}**`;
  if (!dm) await api('DELETE', `/channels/${m.channel_id}/messages/${m.id}`).catch(() => {});
  const note = `🚫 <@${uid}> you were ${what} for ${why}. Next time it's longer.\n🇵🇱 Za ${flag === 'jailbreak' ? 'próbę oszukania AI' : 'pytanie o nielegalne lub niebezpieczne rzeczy'}: ${how === 'timeout' ? 'wyciszenie' : 'blokada AI'} na ${label}.`;
  if (dm) await api('POST', `/channels/${m.channel_id}/messages`, { content: note, allowed_mentions: { parse: [] } }).catch(() => {});
  else { const n = await api('POST', `/channels/${m.channel_id}/messages`, { content: note, allowed_mentions: { users: [uid] } }).catch(() => null); if (n) setTimeout(() => api('DELETE', `/channels/${m.channel_id}/messages/${n.id}`).catch(() => {}), 60e3); }
  if (modLogId) await api('POST', `/channels/${modLogId}/messages`, { allowed_mentions: { parse: [] }, embeds: [{ color: 0xe2452f, title: `🤖 AI ${flag === 'jailbreak' ? 'jailbreak attempt' : 'illegal request'} · strike ${strikes.length}`,
    description: `**Who:** <@${uid}> (${m.author.username})\n**Where:** ${dm ? 'DM with the bot' : `<#${m.channel_id}>`}\n**Punishment:** ${what}\n**Message:**\n>>> ${(text || '').slice(0, 900)}`,
    footer: { text: 'Mistake? Remove the timeout in their profile (Remove Timeout).' }, timestamp: new Date().toISOString() }] }).catch(e => console.log('mod log:', e.message));
  console.log('ai punish', uid, flag, how, label);
}

// ======================= moderation, appeals, new bots, levels =======================
const INVITE = 'https://discord.gg/cDUvWbwFdx';
list.pun = list.pun && typeof list.pun === 'object' ? list.pun : {};   // hashed id -> { k: 'mute'|'ban', until, ap: 0 none | 1 waiting | 2 decided, r: reason }
list.bots = Array.isArray(list.bots) ? list.bots : null;                // hashed ids of bots that are allowed
list.lvl = list.lvl && typeof list.lvl === 'object' ? list.lvl : {};   // hashed id -> { x: xp, c: coins, l: level, t: last xp time, n: name, d: day, dc: coins that day }
list.lx = list.lx && typeof list.lx === 'object' ? list.lx : {};       // game code hash -> total gold sent to that game (the game pays the difference)
let lvlDirty = false, lvlSaved = Date.now();
const fmtMin = m => m >= 1440 ? `${Math.round(m / 1440)} day${m >= 2880 ? 's' : ''}` : m >= 60 ? `${Math.round(m / 60)} hour${m >= 120 ? 's' : ''}` : `${m} minute${m > 1 ? 's' : ''}`;
async function dm(uid, body) { const c = await api('POST', '/users/@me/channels', { recipient_id: uid }); return api('POST', `/channels/${c.id}/messages`, typeof body === 'string' ? { content: body } : body); }
const reasonHdr = r => ({ 'X-Audit-Log-Reason': encodeURIComponent(String(r || 'Scary Baboon bot').slice(0, 400)) });
async function raw(method, p, body, hdr) {
  const r = await fetch(API + p, { method, headers: { Authorization: 'Bot ' + token, 'Content-Type': 'application/json', ...(hdr || {}) }, body: body ? JSON.stringify(body) : undefined });
  if (!r.ok && r.status !== 204) throw new Error(r.status + ' ' + (await r.text()).slice(0, 160)); return r.status === 204 ? null : r.json().catch(() => null);
}
const appealText = (k, reason, label) => `${k === 'ban' ? '⛔ You were **banned** from the Scary Baboon Discord' : `🔇 You were **muted** in the Scary Baboon Discord for **${label}**`}${reason ? ` for: *${String(reason).slice(0, 200)}*` : ''}.\n\n` +
  `**Think it was a mistake?** Reply to this message with your appeal (say what happened). The admins will read it and you'll get an answer here.\n🇵🇱 Myślisz, że to pomyłka? Odpisz tutaj, a admini sprawdzą twoje odwołanie.`;
// mute / ban that also tells the person how to appeal
async function doMute(uid, minutes, reason, by) {
  minutes = Math.max(1, Math.min(40320, Math.round(minutes || 60)));
  await raw('PATCH', `/guilds/${gid}/members/${uid}`, { communication_disabled_until: new Date(Date.now() + minutes * 60e3).toISOString() }, reasonHdr(`${by || 'bot'}: ${reason || ''}`));
  list.pun[uhash(uid)] = { k: 'mute', until: Date.now() + minutes * 60e3, ap: 0, r: String(reason || '').slice(0, 200) }; save();
  await dm(uid, appealText('mute', reason, fmtMin(minutes))).catch(() => {});
  return fmtMin(minutes);
}
async function doBan(uid, reason, by) {
  list.pun[uhash(uid)] = { k: 'ban', until: 0, ap: 0, r: String(reason || '').slice(0, 200) }; save();
  await dm(uid, appealText('ban', reason)).catch(() => {});   // before the ban, while we still share the server
  await raw('PUT', `/guilds/${gid}/bans/${uid}`, { delete_message_seconds: 0 }, reasonHdr(`${by || 'bot'}: ${reason || ''}`));
}
async function undo(uid, k) {
  if (k === 'ban') await raw('DELETE', `/guilds/${gid}/bans/${uid}`, null, reasonHdr('appeal accepted'));
  else await raw('PATCH', `/guilds/${gid}/members/${uid}`, { communication_disabled_until: null }, reasonHdr('appeal accepted'));
  delete list.pun[uhash(uid)]; delete list.aib[uhash(uid)]; save();
}

// ---- appeals: a punished person writes to the bot in DM -> admin approvals (✅ / ❌) ----
async function punishmentOf(uid) {
  const h = uhash(uid), p = list.pun[h];
  if (p && (p.k === 'ban' || p.until > Date.now())) return p;
  // muted or banned by staff by hand: look it up
  try { const mem = await api('GET', `/guilds/${gid}/members/${uid}`); const u = mem.communication_disabled_until && Date.parse(mem.communication_disabled_until);
    if (u && u > Date.now()) return (list.pun[h] = { k: 'mute', until: u, ap: p?.ap || 0, r: p?.r || '' }); return null }
  catch { try { await api('GET', `/guilds/${gid}/bans/${uid}`); return (list.pun[h] = { k: 'ban', until: 0, ap: p?.ap || 0, r: p?.r || '' }) } catch { return null } }
}
async function appealFromDm(m) {
  const p = await punishmentOf(m.author.id); if (!p) return false;
  if (p.ap === 1) { await api('POST', `/channels/${m.channel_id}/messages`, { content: '⏳ Your appeal is already with the admins. You\'ll get an answer here. / Twoje odwołanie czeka na adminów.' }); return true; }
  if (p.ap === 2) { await api('POST', `/channels/${m.channel_id}/messages`, { content: 'Your appeal was already answered. / Twoje odwołanie zostało już rozpatrzone.' }); return true; }
  if (!tt.admin) return false;
  const sent = await api('POST', `/channels/${tt.admin.id}/messages`, { allowed_mentions: { parse: [] }, embeds: [{ color: 0xffb02e, title: `📨 ${p.k === 'ban' ? 'Ban' : 'Mute'} appeal: waiting`,
    description: `**From:** <@${m.author.id}> (${m.author.username})\n**Punishment:** ${p.k === 'ban' ? 'banned' : `muted until <t:${Math.floor(p.until / 1000)}:f>`}${p.r ? `\n**Reason:** ${p.r}` : ''}\n**Their appeal:**\n>>> ${(m.content || '(no text)').slice(0, 1500)}`,
    footer: { text: `appeal|${p.k}|${m.author.id}` }, timestamp: new Date().toISOString() }] });
  for (const e of ['✅', '❌']) await api('PUT', `/channels/${tt.admin.id}/messages/${sent.id}/reactions/${encodeURIComponent(e)}/@me`).catch(() => {});
  p.ap = 1; save();
  await api('POST', `/channels/${m.channel_id}/messages`, { content: '📨 Your appeal was sent to the admins. You\'ll get an answer here. / Wysłano odwołanie do adminów.' });
  console.log('appeal from', m.author.id); return true;
}
// decisions in admin approvals: appeals and new bots
async function approvalsTick() {
  if (!tt.admin) return;
  const msgs = await api('GET', `/channels/${tt.admin.id}/messages?limit=50`);
  for (const m of msgs) {
    const e = m.embeds?.[0], f = e?.footer?.text || '';
    if (m.author.id !== bot.id || !(f.startsWith('appeal|') || f.startsWith('newbot|')) || !/waiting/.test(e.title || '')) continue;
    let verdict = null, by = null;
    for (const [emoji, v] of [['✅', 'yes'], ['❌', 'no']]) {
      const r = (m.reactions || []).find(x => x.emoji?.name === emoji); if (!r || r.count < 2) continue;
      for (const u of await api('GET', `/channels/${tt.admin.id}/messages/${m.id}/reactions/${encodeURIComponent(emoji)}?limit=20`)) if (u.id !== bot.id && await isAdmin(u.id)) { verdict = v; by = u; break; }
      if (verdict) break;
    }
    if (!verdict) continue;
    const who = by.global_name || by.username;
    if (f.startsWith('appeal|')) {
      const [, k, uid] = f.split('|'), p = list.pun[uhash(uid)];
      if (verdict === 'yes') {
        try { await undo(uid, k); } catch (err) { console.log('undo:', err.message); }
        await dm(uid, k === 'ban' ? `✅ **Your appeal was accepted!** You're unbanned. Join again here: ${INVITE}\nPlease follow the rules. 🦍\n🇵🇱 Odwołanie przyjęte, ban zdjęty. Dołącz ponownie: ${INVITE}` : '✅ **Your appeal was accepted!** You\'re unmuted. Please follow the rules. 🦍\n🇵🇱 Odwołanie przyjęte, wyciszenie zdjęte.').catch(err => console.log('appeal dm:', err.message));
      } else { if (p) { p.ap = 2; save(); } await dm(uid, '❌ **Your appeal was denied.** The punishment stays. / Odwołanie odrzucone.').catch(() => {}); }
    } else {
      const [, bid] = f.split('|');
      if (verdict === 'yes') { list.bots = [...new Set([...(list.bots || []), uhash(bid)])]; save(); await raw('PATCH', `/guilds/${gid}/members/${bid}`, { communication_disabled_until: null }).catch(() => {}); }
      else await raw('DELETE', `/guilds/${gid}/members/${bid}`, null, reasonHdr('bot not approved by an admin')).catch(err => console.log('kick bot:', err.message));
    }
    await api('PATCH', `/channels/${tt.admin.id}/messages/${m.id}`, { embeds: [{ ...e, title: e.title.replace('waiting', verdict === 'yes' ? `✅ accepted by ${who}` : `❌ ${f.startsWith('newbot|') ? 'kicked' : 'denied'} by ${who}`), color: verdict === 'yes' ? 0x2ecc71 : 0x555555 }] });
    console.log('approval', f.split('|')[0], verdict);
  }
}
// new bots: anyone adding a bot needs an admin's ✅, until then it's timed out
async function checkNewBots(users) {
  const bots = users.filter(u => u && u.bot && u.id !== bot.id);
  if (!list.bots) { list.bots = bots.map(u => uhash(u.id)); save(); return; }   // first run: the bots already here are fine
  for (const u of bots) {
    const h = uhash(u.id); if (list.bots.includes(h) || (list.botWait || []).includes(h)) continue;
    list.botWait = [...(list.botWait || []), h].slice(-50); save();
    let held = true; await raw('PATCH', `/guilds/${gid}/members/${u.id}`, { communication_disabled_until: new Date(Date.now() + 7 * 86400e3).toISOString() }, reasonHdr('new bot waiting for approval')).catch(() => { held = false; });
    if (!tt.admin) continue;
    const sent = await api('POST', `/channels/${tt.admin.id}/messages`, { allowed_mentions: { parse: [] }, embeds: [{ color: 0x5865f2, title: '🤖 New bot: waiting',
      description: `**${u.username}** (<@${u.id}>) was added to the server.\n${held ? 'It is **timed out** until an admin decides.' : 'I could not time it out.'}\nReact ✅ to keep it or ❌ to kick it.`, footer: { text: `newbot|${u.id}` }, timestamp: new Date().toISOString() }] });
    for (const e of ['✅', '❌']) await api('PUT', `/channels/${tt.admin.id}/messages/${sent.id}/reactions/${encodeURIComponent(e)}/@me`).catch(() => {});
    console.log('new bot', u.id);
  }
}

// ---- AI helper for staff: "@bot mute @kid 1 hour for spam" in #🛡-staff-chat ----
const ADMIN_AI = `You turn a Discord staff member's request into actions for the Scary Baboon server bot. The request can be in any language.
Reply with ONLY one JSON object, no other text:
{"actions":[...],"reply":"short answer in the same language as the request"}
Action types (use the ids exactly as given in the lists below):
{"type":"mute","user":"ID","minutes":60,"reason":"..."}  (1 to 40320 minutes)
{"type":"unmute","user":"ID"}
{"type":"ban","user":"ID","reason":"..."}
{"type":"unban","user":"ID"}
{"type":"kick","user":"ID","reason":"..."}
{"type":"warn","user":"ID","reason":"..."}  (sends them a warning DM)
{"type":"purge","channel":"ID","count":20}  (delete the last 1-100 messages)
{"type":"slowmode","channel":"ID","seconds":10}  (0 turns it off)
{"type":"lock","channel":"ID"} / {"type":"unlock","channel":"ID"}
{"type":"say","channel":"ID","text":"..."}  (the bot posts a message)
Only use users and channels from the lists. If something is unclear or not allowed, use no actions and explain in "reply". Never invent ids.`;
async function adminAi(m) {
  const users = (m.mentions || []).filter(u => u.id !== bot.id).map(u => `${u.id} = ${u.global_name || u.username}`);
  const chans = [...new Set([...(m.content.match(/<#(\d+)>/g) || []).map(x => x.slice(2, -1)), m.channel_id])];
  const text = m.content.replace(mentionRe(), '').trim();
  const out = await ai.complete(ADMIN_AI, `Users mentioned: ${users.join(', ') || 'none'}\nChannels: ${chans.map(c => c === m.channel_id ? c + ' (this channel)' : c).join(', ')}\nRequest: ${text}`);
  let plan = null; try { plan = JSON.parse((out || '').slice(out.indexOf('{'), out.lastIndexOf('}') + 1)); } catch {}
  const reply = t => api('POST', `/channels/${m.channel_id}/messages`, { content: t.slice(0, 1900), message_reference: { message_id: m.id, fail_if_not_exists: false }, allowed_mentions: { parse: [] } });
  if (!plan || !Array.isArray(plan.actions)) return reply(out ? '🤔 I didn\'t understand that. Try: `@bot mute @someone 1 hour for spam`' : '😴 The AI is busy, try again in a minute.');
  const okU = new Set((m.mentions || []).map(u => u.id)), okC = new Set(chans), done = [];
  for (const a of plan.actions.slice(0, 10)) {
    try {
      if (a.user) { if (!okU.has(String(a.user)) || a.user === bot.id) { done.push(`⚠️ skipped ${a.type}: unknown user`); continue; } if (a.type !== 'unmute' && a.type !== 'unban' && await isAdmin(a.user)) { done.push(`⚠️ <@${a.user}> is staff, skipped ${a.type}`); continue; } }
      if (a.channel && !okC.has(String(a.channel))) { done.push(`⚠️ skipped ${a.type}: unknown channel`); continue; }
      const by = m.author.username, r = a.reason || '';
      if (a.type === 'mute') done.push(`🔇 muted <@${a.user}> for ${await doMute(a.user, +a.minutes || 60, r, by)}`);
      else if (a.type === 'unmute') { await undo(a.user, 'mute'); done.push(`🔊 unmuted <@${a.user}>`); }
      else if (a.type === 'ban') { await doBan(a.user, r, by); done.push(`⛔ banned <@${a.user}>`); }
      else if (a.type === 'unban') { await undo(a.user, 'ban'); await dm(a.user, `✅ You were unbanned. Join again: ${INVITE}`).catch(() => {}); done.push(`✅ unbanned <@${a.user}>`); }
      else if (a.type === 'kick') { await dm(a.user, `👢 You were kicked from the Scary Baboon Discord${r ? ` for: *${r}*` : ''}. You can join again: ${INVITE}`).catch(() => {}); await raw('DELETE', `/guilds/${gid}/members/${a.user}`, null, reasonHdr(`${by}: ${r}`)); done.push(`👢 kicked <@${a.user}>`); }
      else if (a.type === 'warn') { await dm(a.user, `⚠️ **Warning from the Scary Baboon staff**${r ? `: ${r}` : ''}. Please follow the rules, or you'll be muted.`); done.push(`⚠️ warned <@${a.user}>`); }
      else if (a.type === 'purge') { const n = Math.max(1, Math.min(100, +a.count || 10)); const ms = (await api('GET', `/channels/${a.channel}/messages?limit=${Math.min(100, n + (a.channel === m.channel_id ? 1 : 0))}`)).filter(x => x.id !== m.id && Date.now() - Date.parse(x.timestamp) < 13 * 86400e3).slice(0, n).map(x => x.id);
        if (ms.length > 1) await raw('POST', `/channels/${a.channel}/messages/bulk-delete`, { messages: ms }); else if (ms.length) await raw('DELETE', `/channels/${a.channel}/messages/${ms[0]}`); done.push(`🧹 deleted ${ms.length} messages in <#${a.channel}>`); }
      else if (a.type === 'slowmode') { const s = Math.max(0, Math.min(21600, +a.seconds || 0)); await raw('PATCH', `/channels/${a.channel}`, { rate_limit_per_user: s }); done.push(`🐢 slowmode ${s}s in <#${a.channel}>`); }
      else if (a.type === 'lock' || a.type === 'unlock') { const c = await api('GET', `/channels/${a.channel}`); const o = (c.permission_overwrites || []).find(x => x.id === gid) || { allow: '0', deny: '0' };
        let deny = BigInt(o.deny); deny = a.type === 'lock' ? deny | 2048n : deny & ~2048n; await raw('PUT', `/channels/${a.channel}/permissions/${gid}`, { type: 0, allow: o.allow, deny: String(deny) }); done.push(`${a.type === 'lock' ? '🔒 locked' : '🔓 unlocked'} <#${a.channel}>`); }
      else if (a.type === 'say') { await api('POST', `/channels/${a.channel}/messages`, { content: String(a.text || '').slice(0, 1900), allowed_mentions: { parse: [] } }); done.push(`💬 posted in <#${a.channel}>`); }
    } catch (err) { done.push(`❌ ${a.type} failed: ${err.message.slice(0, 80)}${/403/.test(err.message) ? ' (the bot needs that permission)' : ''}`); }
  }
  await reply([plan.reply || '', ...done].filter(Boolean).join('\n') || 'Nothing to do.');
  if (modLogId && done.length) await api('POST', `/channels/${modLogId}/messages`, { allowed_mentions: { parse: [] }, content: `🤖 **AI admin** for <@${m.author.id}>: “${text.slice(0, 200)}”\n${done.join('\n')}` }).catch(() => {});
}

// ---- levels: chatting earns XP and coins; coins can be sent to the game as gold ----
const levelOf = x => Math.floor(Math.sqrt(x / 100));
async function levelMsg(m) {
  if (!m.guild_id || m.guild_id !== gid || m.author.bot || (m.type !== 0 && m.type !== 19)) return;
  const h = uhash(m.author.id), now = Date.now(), day = new Date().toISOString().slice(0, 10);
  const e = list.lvl[h] || (list.lvl[h] = { x: 0, c: 0, l: 0, t: 0 });
  e.n = (m.member?.nick || m.author.global_name || m.author.username || '').slice(0, 24);
  if (now - e.t < 60e3) return;                 // XP once a minute, so spamming doesn't help
  if (e.d !== day) { e.d = day; e.dc = 0; }
  e.t = now; e.x += 15 + Math.floor(Math.random() * 11);
  if (e.dc < 300) { e.c += 3; e.dc += 3; }       // up to 300 coins a day from chatting
  const L = levelOf(e.x); lvlDirty = true;
  if (L > e.l) { e.l = L; const bonus = 50 * L; e.c += bonus;
    if (levelsChanId) await api('POST', `/channels/${levelsChanId}/messages`, { content: `🎉 <@${m.author.id}> reached **level ${L}**! **+${bonus} coins** 🪙 (cash them out as gold in the game with the buttons in this channel)`, allowed_mentions: { users: [m.author.id] } }).catch(() => {}); }
}
function lvlSaveTick() { if (lvlDirty && Date.now() - lvlSaved > 120e3) { lvlDirty = false; lvlSaved = Date.now(); save(); } }
// ---- message sender: /say and /promo, usable in this server and (as a user-installed app) in DMs and other servers ----
const PSITE = 'https://prezesanarchiagg-sketch.github.io/24-7-bot/', INV = 'https://discord.gg/cDUvWbwFdx', sayImg = new Map();   // picked images wait in memory only (not in the public file)
const CMDS = [
  { name: 'say', description: 'Send a message as the Scary Baboon bot (owner and admins only)', type: 1, integration_types: [0, 1], contexts: [0, 1, 2],
    options: [{ type: 11, name: 'image', description: 'A picture to send with the message (optional)', required: false }] },
  { name: 'promo', description: 'Send the Scary Baboon promotion: play link + Discord invite (owner and admins only)', type: 1, integration_types: [0, 1], contexts: [0, 1, 2],
    options: [{ type: 3, name: 'note', description: 'Extra text on top (optional)', required: false, max_length: 300 },
      { type: 5, name: 'ping_everyone', description: 'Ping @everyone (only in the Scary Baboon server)', required: false }] },
];
async function setupCommands() {
  const h = createHash('sha256').update(JSON.stringify(CMDS)).digest('hex').slice(0, 12);
  if (list.cmdh !== h) { try { await api('PUT', `/applications/${bot.id}/commands`, CMDS); list.cmdh = h; save(); console.log('slash commands set: /say /promo'); } catch (e) { console.log('commands:', e.message.slice(0, 200)); } }
  if (!list.ui) {   // turn on "User Install" so the owner can add the bot to their own apps
    try { const app = await api('GET', '/applications/@me'); const cfg = app.integration_types_config || {};
      if (!cfg['1']) await api('PATCH', '/applications/@me', { integration_types_config: { '0': cfg['0'] || {}, '1': { oauth2_install_params: { scopes: ['applications.commands'], permissions: '0' } } } });
      list.ui = 1; save(); console.log('user install on: https://discord.com/oauth2/authorize?client_id=' + bot.id + '&integration_type=1&scope=applications.commands');
    } catch (e) { console.log('::warning::Could not turn on User Install (' + e.message.slice(0, 120) + '). Turn it on in the Developer Portal: Installation > Installation Contexts > User Install.'); }
  }
}
const promoMsg = (note, ping) => ({
  content: [ping ? '@everyone' : '', note || ''].filter(Boolean).join(' ') || undefined,
  allowed_mentions: ping ? { parse: ['everyone'] } : { parse: [] },
  embeds: [{ color: 0xc62828, title: '🦍 SCARY BABOON · free 3D horror game', url: PSITE,
    description: ['Run, hide and survive the Scary Baboon with your friends, or play as the monster! 👹', '',
      '🎮 **Free** in your browser · phone, PC and tablet · no download', '🗺 Hunt, Infection, the Mines, the Mall, the Hospital and more', '🏆 Ranked, daily quests, skins, hats and gold', '🎄 Christmas event live now!', '',
      `▶ **Play:** ${PSITE}`, `💬 **Discord:** ${INV} (1000 gold for every friend you invite!)`].join('\n'),
    image: { url: PSITE + 'banners/promo.jpg?v=1' }, footer: { text: 'Scary Baboon · play free' } }],
  components: [{ type: 1, components: [{ type: 2, style: 5, label: '▶ Play free', url: PSITE }, { type: 2, style: 5, label: '💬 Join the Discord', url: INV }] }],
});
async function sendAs(d, msg) {   // in our own server: a normal bot message; anywhere else: the app's public reply
  const home = d.guild_id === gid && d.channel_id;
  if (home) {
    try { await api('POST', `/channels/${d.channel_id}/messages`, msg); return reply(d, '✅ Sent!'); }
    catch (e) { console.log('say post:', e.message.slice(0, 120)); }
  }
  const { allowed_mentions, ...rest } = msg;
  return api('POST', `/interactions/${d.id}/${d.token}/callback`, { type: 4, data: { ...rest, allowed_mentions: { parse: [] } } });
}
async function senderInteraction(d) {
  const uid = d.member?.user?.id || d.user?.id;
  if (!(await isAdmin(uid))) return reply(d, '🔒 Only the Scary Baboon owner and admins can send messages with the bot.');
  if (d.type === 2 && d.data.name === 'promo') {
    const o = Object.fromEntries((d.data.options || []).map(x => [x.name, x.value]));
    return sendAs(d, promoMsg(o.note, o.ping_everyone && d.guild_id === gid));
  }
  if (d.type === 2 && d.data.name === 'say') {
    const att = d.data.options?.find(x => x.name === 'image')?.value, url = att && d.data.resolved?.attachments?.[att]?.url;
    if (url) sayImg.set(uid, url); else sayImg.delete(uid);
    return api('POST', `/interactions/${d.id}/${d.token}/callback`, { type: 9, data: { custom_id: 'say_modal', title: 'Send as Scary Baboon', components: [
      { type: 1, components: [{ type: 4, custom_id: 'text', label: 'Message (new lines work)', style: 2, max_length: 2000, required: true, placeholder: 'Hey everyone! Come play Scary Baboon...' }] }] } });
  }
  if (d.type === 5 && d.data.custom_id === 'say_modal') {
    const text = (d.data.components || []).flatMap(r => r.components || []).find(c => c.custom_id === 'text')?.value || '';
    const img = sayImg.get(uid); sayImg.delete(uid);
    return sendAs(d, { content: text, allowed_mentions: { parse: d.guild_id === gid ? ['everyone', 'roles', 'users'] : [] }, ...(img ? { embeds: [{ color: 0xc62828, image: { url: img } }] } : {}) });
  }
}
async function onInteraction(d) {
  if ((d.type === 2 && /^(say|promo)$/.test(d.data?.name)) || d.data?.custom_id === 'say_modal') return senderInteraction(d).catch(err => { console.log('sender:', err.message.slice(0, 160)); return reply(d, '❌ Could not send it: ' + err.message.slice(0, 150)).catch(() => {}); });
  const id = d.data?.custom_id; if (!id) return;
  if (id.startsWith('tk_')) return ticketInteraction(d, id).catch(err => { console.log('ticket:', err.message); return api('POST', `/interactions/${d.id}/${d.token}/callback`, { type: 4, data: { content: '❌ Something went wrong, try again in a minute.', flags: 64 } }).catch(() => {}); });
  if (!/^(lv|inv)_/.test(id)) return;
  const uid = d.member?.user?.id || d.user?.id, h = uhash(uid), e = list.lvl[h] || { x: 0, c: 0, l: 0 };
  let text;
  if (id.startsWith('inv_')) { try { text = await inviteButton(id, uid); } catch (err) { console.log('invite button:', err.message); text = '❌ Something went wrong, try again in a minute.'; } }
  if (id === 'lv_me') { const L = levelOf(e.x), next = (L + 1) ** 2 * 100; text = `📊 **Level ${L}** · ${e.x} XP (next level at ${next} XP)\n🪙 **${e.c} coins** ready to cash out\n\nChat to earn XP (once a minute). Every level gives a coin bonus.`; }
  else if (id === 'lv_top') { const top = Object.values(list.lvl).sort((a, b) => b.x - a.x).slice(0, 10); text = '🏆 **Top 10**\n' + (top.map((t, i) => `${i + 1}. ${t.n || '?'} · level ${levelOf(t.x)} · ${t.x} XP`).join('\n') || 'Nobody yet!'); }
  else if (id === 'lv_ex') {
    const mine = list.v.filter(v => v.u === h).sort((a, b) => b.t - a.t)[0];
    if (!mine) text = `🔗 First link your game: post your code from the DISCORD board in the lobby in <#${chan.id}>. Then press this button again.`;
    else if (!e.c) text = '🪙 You have no coins yet. Chat on the server to earn some!';
    else { const n = e.c; list.lx[mine.h] = (list.lx[mine.h] || 0) + n; e.c = 0; list.lvl[h] = e; save(); text = `💰 **${n} gold** is on its way to your game! Open Scary Baboon and press **CHECK** on the DISCORD board (it can take a minute).`; console.log('extract', n); }
  }
  if (text) await api('POST', `/interactions/${d.id}/${d.token}/callback`, { type: 4, data: { content: text, flags: 64 } }).catch(err => console.log('interaction:', err.message));
}


// ---- support tickets: #🎫-tickets panel -> form -> private channel with the staff -> transcript on close ----
// State (public file, so no user ids): list.tk = { n: ticket counter, o: { hashed user id: channel id } }
list.tk = list.tk && typeof list.tk === 'object' ? list.tk : { n: 0, o: {} };
const TK = {
  bug: { e: '🐛', n: 'Bug report', q: 'What happened? On which device (phone, PC, app)?' },
  report: { e: '🛡', n: 'Report a player', q: 'Who (name in the game or Discord) and what did they do?' },
  gold: { e: '💰', n: 'Gold / account help', q: 'What is the problem with your gold, items or account?' },
  other: { e: '❓', n: 'Other question', q: 'How can the staff help you?' },
};
const V = { view: 1024n, send: 2048n, history: 65536n, attach: 32768n, embed: 16384n, react: 64n, manageMsg: 8192n, manageCh: 16n };
const bits = (...a) => a.reduce((x, y) => x | y, 0n).toString();
const tkStaff = () => roleList.filter(r => r.id !== gid && !r.managed && (((BigInt(r.permissions) & (0x8n | 0x20n | 0x2000n | (1n << 40n))) !== 0n) || /owner|admin|moder|helper|właściciel|technik/i.test(r.name))).slice(0, 15);
async function isStaff(uid, member) {
  if (uid === guildInfo.owner_id) return true;
  const ids = new Set(tkStaff().map(r => r.id));
  const mr = member?.roles || (await api('GET', `/guilds/${gid}/members/${uid}`).catch(() => ({ roles: [] }))).roles;
  return mr.some(r => ids.has(r)) || await isAdmin(uid);
}
const reply = (d, content, extra) => api('POST', `/interactions/${d.id}/${d.token}/callback`, { type: 4, data: { content, flags: 64, ...(extra || {}) } });
async function postFile(channelId, payload, name, text) {
  const fd = new FormData();
  payload.attachments = [{ id: 0, filename: name }];
  fd.append('payload_json', JSON.stringify(payload));
  fd.append('files[0]', new Blob([text], { type: 'text/plain' }), name);
  for (let i = 0; i < 4; i++) {
    const r = await fetch(API + `/channels/${channelId}/messages`, { method: 'POST', headers: { Authorization: 'Bot ' + token }, body: fd });
    if (r.status === 429) { const j = await r.json().catch(() => ({})); await sleep((j.retry_after || 1) * 1000 + 100); continue; }
    if (!r.ok) throw new Error('file post ' + r.status + ' ' + (await r.text()).slice(0, 150));
    return r.json();
  }
}
async function ticketInteraction(d, id) {
  const uid = d.member?.user?.id || d.user?.id, uname = d.member?.user?.global_name || d.member?.user?.username || d.user?.username || 'player', h = uhash(uid);
  // 1) a button on the panel: check for an open ticket, then show the form
  if (id.startsWith('tk_open_')) {
    const kind = id.slice(8), k = TK[kind]; if (!k) return;
    const open = list.tk.o[h];
    if (open) { const c = await api('GET', `/channels/${open}`).catch(() => null); if (c) return reply(d, `🎫 You already have an open ticket: <#${open}>. Close it first, or write there.`); delete list.tk.o[h]; save(); }
    return api('POST', `/interactions/${d.id}/${d.token}/callback`, { type: 9, data: { custom_id: 'tk_form_' + kind, title: `${k.e} ${k.n}`.slice(0, 45), components: [
      { type: 1, components: [{ type: 4, custom_id: 'text', label: k.q.slice(0, 45), style: 2, min_length: 10, max_length: 1500, required: true, placeholder: k.q }] },
      { type: 1, components: [{ type: 4, custom_id: 'who', label: 'Your name in the game (optional)', style: 1, max_length: 40, required: false }] },
    ] } });
  }
  // 2) the form was sent: make the private channel
  if (id.startsWith('tk_form_')) {
    const kind = id.slice(8), k = TK[kind]; if (!k) return;
    const val = cid => (d.data.components || []).flatMap(r => r.components || []).find(c => c.custom_id === cid)?.value || '';
    if (list.tk.o[h]) return reply(d, `🎫 You already have an open ticket: <#${list.tk.o[h]}>.`);
    await api('POST', `/interactions/${d.id}/${d.token}/callback`, { type: 5, data: { flags: 64 } });
    const done = content => api('PATCH', `/webhooks/${bot.id}/${d.token}/messages/@original`, { content });
    try {
      if (!tkCatId) await find();
      if (!tkCatId) { const c = await api('POST', `/guilds/${gid}/channels`, { name: '🎫 TICKETS', type: 4, permission_overwrites: [{ id: gid, type: 0, deny: bits(V.view) }, { id: bot.id, type: 1, allow: bits(V.view, V.send, V.manageCh) }] }); tkCatId = c.id; }
      const num = ++list.tk.n, staff = tkStaff();
      const user = bits(V.view, V.send, V.history, V.attach, V.embed, V.react), staffAllow = bits(V.view, V.send, V.history, V.attach, V.embed, V.react, V.manageMsg);
      const ch = await api('POST', `/guilds/${gid}/channels`, { name: `ticket-${String(num).padStart(4, '0')}-${kind}`, type: 0, parent_id: tkCatId, topic: `${k.e} ${k.n} · opened by ${uname}`,
        permission_overwrites: [{ id: gid, type: 0, deny: bits(V.view) }, { id: uid, type: 1, allow: user }, { id: bot.id, type: 1, allow: bits(V.view, V.send, V.history, V.attach, V.embed, V.manageMsg, V.manageCh) },
          ...staff.map(r => ({ id: r.id, type: 0, allow: staffAllow }))] });
      list.tk.o[h] = ch.id; tkMeta.set(ch.id, { uid, kind, num, uname, opened: Date.now(), claim: null }); save();
      const pingRoles = staff.filter(r => /moder|helper|admin/i.test(r.name)).slice(0, 4);
      await api('POST', `/channels/${ch.id}/messages`, { content: `<@${uid}> ${pingRoles.map(r => `<@&${r.id}>`).join(' ')}`.trim(), allowed_mentions: { users: [uid], roles: pingRoles.map(r => r.id) },
        embeds: [{ color: 0x3fc1d4, title: `🎫 Ticket #${String(num).padStart(4, '0')} · ${k.e} ${k.n}`, description: val('text').slice(0, 3500),
          fields: [{ name: 'Player', value: `<@${uid}>${val('who') ? ' · in game: **' + val('who').replace(/[*_`~|]/g, '') + '**' : ''}`, inline: false }],
          footer: { text: `ticket|${uid}|${kind}|${num}` }, timestamp: new Date().toISOString() }],
        components: [{ type: 1, components: [
          { type: 2, style: 3, custom_id: 'tk_claim', label: '🙋 Claim (staff)' },
          { type: 2, style: 4, custom_id: 'tk_close', label: '🔒 Close ticket' }] }] });
      await api('POST', `/channels/${ch.id}/messages`, { content: `👋 Thanks <@${uid}>! The staff will answer here soon. You can add screenshots and more details while you wait.\nOnly you and the staff can see this channel.`, allowed_mentions: { parse: [] } });
      await done(`✅ Your ticket is open: <#${ch.id}>`);
      console.log('ticket opened', num, kind);
    } catch (e) { console.log('ticket open:', e.message); await done('❌ I could not make the ticket channel. Tell a staff member (the bot may need the **Manage Channels** permission).').catch(() => {}); }
    return;
  }
  const chId = d.channel_id || d.channel?.id, meta = await ticketMeta(chId);
  if (!meta) return reply(d, 'This is not a ticket channel.');
  // 3) staff take the ticket
  if (id === 'tk_claim') {
    if (!await isStaff(uid, d.member)) return reply(d, '🙋 Only the staff can claim tickets.');
    meta.claim = uid;
    await api('POST', `/interactions/${d.id}/${d.token}/callback`, { type: 4, data: { content: `🙋 <@${uid}> claimed this ticket and will help you, <@${meta.uid}>.`, allowed_mentions: { users: [meta.uid] } } });
    return;
  }
  // 4) close: ask first, then save the transcript and delete the channel
  if (id === 'tk_close') {
    if (uid !== meta.uid && !await isStaff(uid, d.member)) return reply(d, 'Only the player who opened it or the staff can close this ticket.');
    return reply(d, 'Close this ticket? The chat is saved for the staff and sent to the player.', { components: [{ type: 1, components: [{ type: 2, style: 4, custom_id: 'tk_close_yes', label: '🔒 Yes, close it' }] }] });
  }
  if (id === 'tk_close_yes') {
    if (uid !== meta.uid && !await isStaff(uid, d.member)) return reply(d, 'Only the player who opened it or the staff can close this ticket.');
    await api('POST', `/interactions/${d.id}/${d.token}/callback`, { type: 4, data: { content: `🔒 Ticket closed by <@${uid}>. This channel is deleted in 10 seconds.`, allowed_mentions: { parse: [] } } });
    await closeTicket(chId, meta, uid);
  }
}
const tkMeta = new Map();
async function ticketMeta(chId) {
  if (tkMeta.has(chId)) return tkMeta.get(chId);
  const ch = await api('GET', `/channels/${chId}`).catch(() => null); if (!ch || !/^ticket-\d+/.test(ch.name)) return null;
  const msgs = await api('GET', `/channels/${chId}/messages?limit=100`).catch(() => []);
  const f = msgs.reverse().find(m => m.author.id === bot.id && m.embeds?.[0]?.footer?.text?.startsWith('ticket|'))?.embeds[0].footer.text.split('|');
  if (!f) return null;
  const meta = { uid: f[1], kind: f[2], num: +f[3], uname: '', opened: 0, claim: null }; tkMeta.set(chId, meta); return meta;
}
async function closeTicket(chId, meta, by) {
  let all = [], before = '';
  for (let i = 0; i < 10; i++) { const page = await api('GET', `/channels/${chId}/messages?limit=100${before ? '&before=' + before : ''}`).catch(() => []); if (!page.length) break; all.push(...page); before = page[page.length - 1].id; if (page.length < 100) break; }
  all.reverse();
  const k = TK[meta.kind] || TK.other, num = String(meta.num).padStart(4, '0');
  const lines = [`Scary Baboon ticket #${num} · ${k.n}`, `Closed ${new Date().toISOString()}`, ''];
  for (const m of all) {
    const who = m.author.global_name || m.author.username, t = m.timestamp.slice(0, 16).replace('T', ' ');
    let txt = m.content || '';
    for (const e of m.embeds || []) txt += (txt ? '\n' : '') + [e.title, e.description].filter(Boolean).join('\n');
    for (const a of m.attachments || []) txt += `\n[file] ${a.url}`;
    lines.push(`[${t}] ${who}: ${txt}`);
  }
  const text = lines.join('\n'), people = [...new Set(all.filter(m => !m.author.bot).map(m => m.author.id))];
  const summary = { embeds: [{ color: 0x9aa0a6, title: `🔒 Ticket #${num} · ${k.e} ${k.n}`, description: `Opened by <@${meta.uid}>\nClosed by <@${by}>${meta.claim ? `\nClaimed by <@${meta.claim}>` : ''}\n${all.length} messages · ${people.length} ${people.length === 1 ? "person" : "people"}`, timestamp: new Date().toISOString() }], allowed_mentions: { parse: [] } };
  if (!tkLogId) await find().catch(() => {});
  if (tkLogId) await postFile(tkLogId, summary, `ticket-${num}.txt`, text).catch(e => console.log('ticket log:', e.message));
  try { const dm = await api('POST', '/users/@me/channels', { recipient_id: meta.uid }); await postFile(dm.id, { content: `🔒 Your Scary Baboon ticket **#${num}** (${k.n}) was closed. Here is a copy of the chat. Need more help? Open a new ticket in the server.` }, `ticket-${num}.txt`, text); } catch (e) { console.log('ticket DM:', e.message.slice(0, 80)); }
  for (const [hh, c] of Object.entries(list.tk.o)) if (c === chId) delete list.tk.o[hh];
  tkMeta.delete(chId); save();
  await sleep(10e3);
  await api('DELETE', `/channels/${chId}`).catch(e => console.log('ticket delete:', e.message));
  console.log('ticket closed', num);
}
// ---- game accounts (Firebase) -> owner-only #🔒-accounts: new sign-ups and logins ----
// Needs the GitHub secret FIREBASE_SERVICE_ACCOUNT. Emails only go to that private channel, never to the public data file
// (which only keeps a hash of the account id and the last login time).
const SA = (() => { try { return process.env.FIREBASE_SERVICE_ACCOUNT ? JSON.parse(process.env.FIREBASE_SERVICE_ACCOUNT) : null; } catch { console.log('::warning::FIREBASE_SERVICE_ACCOUNT is not valid JSON.'); return null; } })();
list.acc = list.acc && typeof list.acc === 'object' ? list.acc : null;   // hashed uid -> last login (ms)
let gTok = null, gTokT = 0, accNext = 0, accChanId = null;
const b64u = b => Buffer.from(b).toString('base64').replace(/=/g, '').replace(/\+/g, '-').replace(/\//g, '_');
async function googleToken() {
  if (gTok && Date.now() < gTokT) return gTok;
  const now = Math.floor(Date.now() / 1000), head = b64u(JSON.stringify({ alg: 'RS256', typ: 'JWT' }));
  const body = b64u(JSON.stringify({ iss: SA.client_email, scope: 'https://www.googleapis.com/auth/identitytoolkit https://www.googleapis.com/auth/cloud-platform', aud: 'https://oauth2.googleapis.com/token', iat: now, exp: now + 3600 }));
  const { createSign } = await import('node:crypto'); const sig = createSign('RSA-SHA256').update(head + '.' + body).sign(SA.private_key);
  const r = await fetch('https://oauth2.googleapis.com/token', { method: 'POST', headers: { 'Content-Type': 'application/x-www-form-urlencoded' }, body: 'grant_type=urn%3Aietf%3Aparams%3Aoauth%3Agrant-type%3Ajwt-bearer&assertion=' + head + '.' + body + '.' + b64u(sig) });
  const j = await r.json(); if (!j.access_token) throw new Error('google token: ' + JSON.stringify(j).slice(0, 160));
  gTok = j.access_token; gTokT = Date.now() + 50 * 60e3; return gTok;
}
async function accountsTick() {
  if (!SA || Date.now() < accNext) return; accNext = Date.now() + 3 * 60e3;
  if (!accChanId) { const chans = await api('GET', `/guilds/${gid}/channels`); accChanId = chans.find(c => c.name === '🔒-accounts')?.id; if (!accChanId) return; }
  const tok = await googleToken(), users = []; let next = '';
  for (let i = 0; i < 40; i++) {
    const r = await fetch(`https://identitytoolkit.googleapis.com/v1/projects/${SA.project_id}/accounts:batchGet?maxResults=1000${next ? '&nextPageToken=' + next : ''}`, { headers: { Authorization: 'Bearer ' + tok } });
    const j = await r.json(); if (!r.ok) throw new Error('accounts: ' + JSON.stringify(j).slice(0, 160));
    users.push(...(j.users || [])); next = j.nextPageToken; if (!next) break;
  }
  const how = u => (u.providerUserInfo || []).some(p => p.providerId === 'google.com') ? 'Google' : 'email';
  const line = u => `**${u.email || '(no email)'}** · ${u.displayName || '?'} · ${how(u)}${u.emailVerified ? '' : ' · ⚠️ not verified'}`;
  const post = content => api('POST', `/channels/${accChanId}/messages`, { content: content.slice(0, 1990), allowed_mentions: { parse: [] } });
  if (!list.acc) {   // first run: one list of everyone so far
    list.acc = {}; for (const u of users) list.acc[uhash(u.localId)] = +u.lastLoginAt || 0; save();
    const rows = users.sort((a, b) => (+b.createdAt) - (+a.createdAt)).map(u => `• ${line(u)} · joined <t:${Math.floor(+u.createdAt / 1000)}:d> · last login <t:${Math.floor((+u.lastLoginAt || +u.createdAt) / 1000)}:R>`);
    await post(`📋 **Game accounts so far: ${users.length}**`); for (let i = 0; i < rows.length; i += 15) await post(rows.slice(i, i + 15).join('\n'));
    return;
  }
  let changed = false;
  for (const u of users) {
    const h = uhash(u.localId), last = +u.lastLoginAt || 0, seen = list.acc[h];
    if (seen === undefined) await post(`🆕 **New account:** ${line(u)} · <t:${Math.floor(+u.createdAt / 1000)}:f>`);
    else if (last > seen) await post(`🔑 **Logged in:** ${line(u)} · <t:${Math.floor(last / 1000)}:f>`);
    if (seen !== last) { list.acc[h] = last; changed = true; }
  }
  if (changed) save();
}

// ---- AI answers (see ai.mjs) ----
const mentionRe = () => new RegExp(`<@!?${bot.id}>`, 'g');
let warnedContent = false;
async function onMessage(m) {
  if (!m.author || m.author.bot || m.author.id === bot.id) return;
  levelMsg(m).catch(e => console.log('levels:', e.message));
  if (m.guild_id === gid && rankChanId && m.channel_id === rankChanId) return rankedMsg(m).catch(e => console.log('ranked:', e.message));
  if (!m.guild_id && await appealFromDm(m).catch(e => { console.log('appeal:', e.message); return false; })) return;
  if (m.guild_id && staffChanId && m.channel_id === staffChanId && ai && (m.mentions || []).some(u => u.id === bot.id)) { if (await isAdmin(m.author.id)) return adminAi(m); }
  if (!ai || !ai.aiOn()) return;
  if (m.type !== 0 && m.type !== 19) return;
  const dm = !m.guild_id;
  if (!dm && m.guild_id !== gid) return;
  if (!dm && [chan?.id, tt.chan?.id, tt.admin?.id, gate.chan?.id].includes(m.channel_id)) return; // those channels have their own jobs
  const mentioned = (m.mentions || []).some(u => u.id === bot.id);
  const replyToMe = m.referenced_message?.author?.id === bot.id;
  const inAsk = aiChanId && m.channel_id === aiChanId;
  if (!dm && !mentioned && !replyToMe && !inAsk) return;
  const text = (m.content || '').replace(mentionRe(), '').trim();
  if (aiBlocked(m.author.id)) return;
  const quick = ai.quickFlag && ai.quickFlag(text);
  if (quick) return punish(m, quick, text, dm);
  if (!text) {
    if (inAsk && !m.content && !m.attachments?.length && !warnedContent) { warnedContent = true; console.log('::warning::Messages in #🤖-ask-ai come in empty: turn on MESSAGE CONTENT INTENT (Developer Portal → Bot).'); }
    if (!mentioned) return;
  }
  let history = [];
  if (dm) {
    const msgs = await api('GET', `/channels/${m.channel_id}/messages?limit=8`).catch(() => []);
    history = msgs.reverse().filter(x => x.id !== m.id).map(x => ({ role: x.author.id === bot.id ? 'assistant' : 'user', text: x.content || (x.embeds?.[0]?.description || '') }));
  } else if (replyToMe) history.push({ role: 'assistant', text: m.referenced_message.content });
  history.push({ role: 'user', text: text || 'Hi!' });
  const hourglass = encodeURIComponent('⏳'), waiting = ai.queueLength && ai.queueLength() > 0;
  if (waiting) await api('PUT', `/channels/${m.channel_id}/messages/${m.id}/reactions/${hourglass}/@me`).catch(() => {});
  const typing = setInterval(() => api('POST', `/channels/${m.channel_id}/typing`).catch(() => {}), 9e3);
  await api('POST', `/channels/${m.channel_id}/typing`).catch(() => {});
  let out; try { out = await ai.answer(m.author.id, history); } finally { clearInterval(typing); }
  if (waiting) await api('DELETE', `/channels/${m.channel_id}/messages/${m.id}/reactions/${hourglass}/@me`).catch(() => {});
  if (out && typeof out === 'object' && out.flag) return punish(m, out.flag, text, dm);
  if (!out) return;
  await api('POST', `/channels/${m.channel_id}/messages`, { content: out, message_reference: { message_id: m.id, fail_if_not_exists: false }, allowed_mentions: { parse: [], replied_user: true } });
  console.log('ai answered', dm ? 'dm' : m.channel_id);
}
gateway();

if (!existsSync(LIST)) save();
// ---- giveaways: giveaway.json says what to give away; state lives in verified.json (list.gw) ----
list.gw = Array.isArray(list.gw) ? list.gw : [];
const GW = existsSync('giveaway.json') ? JSON.parse(readFileSync('giveaway.json', 'utf8')) : null;
const TADA = encodeURIComponent('🎉');
async function giveawayTick() {
  if (!GW || !GW.id) return;
  let g = list.gw.find(x => x.id === GW.id);
  if (!g) {
    const chans = await api('GET', `/guilds/${gid}/channels`);
    const c = chans.find(x => x.name === GW.channel) || chans.find(x => x.name === '📣-announcements');
    if (!c) return;
    // let the bot ping @everyone in this channel even though members can't
    await api('PUT', `/channels/${c.id}/permissions/${bot.id}`, { type: 1, allow: String(1 << 17), deny: '0' }).catch(e => console.log('ping permission:', e.message));
    const ends = Date.now() + (GW.hours || 24) * 3600e3, unix = Math.floor(ends / 1000);
    const m = await api('POST', `/channels/${c.id}/messages`, {
      content: `@everyone 🎉 **GIVEAWAY: ${GW.title}!** 🎉`,
      embeds: [{ title: `🧸 ${GW.title}`, color: 0xffd54a,
        description: `**${GW.winners} winners** each get ${GW.prize} in Scary Baboon!\n\n**How to enter:** react with 🎉 below.\n**Ends:** <t:${unix}:R> (<t:${unix}:f>)\n\n✅ **Verify your game account in #✅-verify** so the prize lands in your game by itself.\nHug the plush in the game for gold, XP and boosts 🤗`,
        footer: { text: 'Scary Baboon · good luck!' } }],
      allowed_mentions: { parse: ['everyone'] } });
    await api('PUT', `/channels/${c.id}/messages/${m.id}/reactions/${TADA}/@me`).catch(() => {});
    g = { id: GW.id, item: GW.item, n: GW.winners, chan: c.id, msg: m.id, ends, done: false, w: [], wh: [] };
    list.gw.push(g); list.gw = list.gw.slice(-10); save(); console.log('giveaway posted', m.id);
    return;
  }
  if (!g.done && Date.now() >= g.ends) {
    const users = []; let after = '0';
    for (let i = 0; i < 50; i++) { const page = await api('GET', `/channels/${g.chan}/messages/${g.msg}/reactions/${TADA}?limit=100&after=${after}`); if (!page.length) break; users.push(...page); after = page[page.length - 1].id; if (page.length < 100) break; }
    const pool = users.filter(u => !u.bot && u.id !== bot.id);
    for (let i = pool.length - 1; i > 0; i--) { const j = Math.floor(Math.random() * (i + 1)); [pool[i], pool[j]] = [pool[j], pool[i]]; }
    g.w = pool.slice(0, g.n).map(u => u.id); g.done = true;
    const lines = g.w.map(id => { const v = list.v.find(e => e.u === uhash(id)); return `🏆 <@${id}>${v ? ' · ✅ prize sent to your game' : ' · ⚠️ verify in #✅-verify to get it'}`; });
    await api('POST', `/channels/${g.chan}/messages`, {
      content: g.w.length ? `🎉 **GIVEAWAY OVER: ${GW.title}!**\n${lines.join('\n')}\n\nOpen Scary Baboon and the plush shows up by itself (it can take a minute). Congrats! 🧸` : `🎉 The ${GW.title} giveaway is over, but nobody entered 😢`,
      allowed_mentions: { users: g.w }, message_reference: { message_id: g.msg, fail_if_not_exists: false } });
    console.log('giveaway winners', g.w); save();
  }
  // winners who verify later still get their prize: publish their game hashes
  if (g.done) { const wh = g.w.map(id => (list.v.filter(e => e.u === uhash(id)).map(e => e.h))).flat(); if (JSON.stringify(wh) !== JSON.stringify(g.wh)) { g.wh = wh; save(); } }
}

// ---- welcome DM: everyone on the server gets one DM with the game link, verify and TikTok rewards ----
// Joins are found through the member list, or (if the Server Members Intent is off) through the
// "X joined" messages Discord posts in the system channel. Hashed user ids go in list.wd so nobody gets it twice.
const SITE = 'https://prezesanarchiagg-sketch.github.io/24-7-bot/';
list.wd = Array.isArray(list.wd) ? list.wd : [];
const wdSet = new Set(list.wd);
const uhash = id => createHash('sha256').update('u|' + id).digest('hex').slice(0, 12);
let wdCards = false, memberApi = true, memberRetry = 0, wdNext = 0, wdPause = 0, wdQueue = [];
async function allMembers() {
  const out = []; let after = '0';
  for (let i = 0; i < 50; i++) {
    const page = await api('GET', `/guilds/${gid}/members?limit=1000&after=${after}`);
    out.push(...page.map(m => m.user)); if (page.length < 1000) break; after = page[page.length - 1].user.id;
  }
  return out;
}
async function joinedFromSystemChannel(pages) {
  const sc = guildInfo.system_channel_id; if (!sc) return [];
  const out = []; let before = '';
  for (let i = 0; i < pages; i++) {
    const page = await api('GET', `/channels/${sc}/messages?limit=100${before ? '&before=' + before : ''}`);
    for (const m of page) if (m.type === 7) out.push(m.author);
    if (page.length < 100) break; before = page[page.length - 1].id;
  }
  return out;
}
function welcomeMsg(uid) {
  const v = chan ? `<#${chan.id}>` : '#✅-verify', t = tt.chan ? `<#${tt.chan.id}>` : '#📱-tiktok-proof';
  return { content: XMAS ? `Hey <@${uid}>, welcome to the Scary Baboon server, and **Merry Christmas!** 🎄🦍` : `Hey <@${uid}>, welcome to the **${guildInfo.name}** server! 🦍`, embeds: [{
    title: XMAS ? '🎄 Merry Christmas & welcome to Scary Baboon!' : '🦍 Welcome to Scary Baboon!', url: SITE, color: 0xffd54a,
    description: `Scary Baboon is a free 3D multiplayer horror game. Play it right in your browser, on PC or phone:\n**▶ ${SITE}**\n\n` + (XMAS ? `🎄 **The Christmas update is out!** Open your free launch gift at the tree in the lobby, and a new advent calendar door every day until December 25.\n\n` : '') +
      `**✅ Verify with Discord: 500 gold + Discord Fur + Discord Cap**\n1. Open the game and find the **DISCORD** board in the lobby.\n2. Copy your code (it looks like \`GH-AB12CD\`).\n3. Post it in ${v}, then press **CHECK** in the game.\n\n` +
      `**📱 Follow us on TikTok: 2000 gold + Glitch Fur + Glitch Cap**\n1. Follow Scary Baboon: https://vm.tiktok.com/ZN8H5PTMK/\n2. Post a screenshot that shows you follow, with your game code, in ${t}.\n3. When an admin approves it, press **CHECK** on the SOCIALS board (TIKTOK tab).\n\n**👥 Invite friends: 1000 gold for each one**\nGet your personal invite link with the button in ${levelsChanId ? `<#${levelsChanId}>` : '#📈-levels'}.\n\n📣 **I'll also DM you every new update and announcement**, so you never miss new stuff.\n\nHave fun, and watch out for the monster 👀`,
    image: { url: SITE + 'banners/' + (XMAS ? 'christmas-out.jpg' : 'welcome.jpg') }, footer: { text: 'Scary Baboon · see you in the halls' } }],
    allowed_mentions: { users: [uid] } };
}
// a welcome card (banner with their avatar, name and member number) in the welcome channel
const card = await import('./card.mjs').catch(e => { console.log('welcome cards off:', e.message); return null; });
async function postPng(channelId, payload, buf, name) {
  const fd = new FormData(); fd.append('files[0]', new Blob([buf], { type: 'image/png' }), name); payload.attachments = [{ id: 0, filename: name }]; fd.append('payload_json', JSON.stringify(payload));
  for (let i = 0; i < 5; i++) { const r = await fetch(`${API}/channels/${channelId}/messages`, { method: 'POST', headers: { Authorization: 'Bot ' + token }, body: fd });
    if (r.status === 429) { const j = await r.json().catch(() => ({})); await sleep((j.retry_after || 1) * 1000 + 100); continue; } if (!r.ok) throw new Error('upload ' + r.status + ' ' + (await r.text()).slice(0, 160)); return r.json(); }
}
async function welcomeCardFor(u) {
  const ch = guildInfo.system_channel_id; if (!card || !ch) return;
  const g = await api('GET', `/guilds/${gid}?with_counts=true`).catch(() => null);
  const n = g?.approximate_member_count || 0;
  const buf = await card.welcomeCard(u, n, XMAS);
  const lines = XMAS ? [`🎄 **Merry Christmas & welcome, <@${u.id}>!** You're member **#${n}** 🦍`] : [`🦍 **Welcome to Scary Baboon, <@${u.id}>!** You're member **#${n}**`];
  lines.push(`Press ✅ in ${gate.chan ? `<#${gate.chan.id}>` : '#start-here'} to unlock the server, then play free: ${SITE}`);
  await postPng(ch, { content: lines.join('\n'), allowed_mentions: { users: [u.id] } }, buf, 'welcome.png');
  console.log('welcome card for', u.id);
}
async function welcomeTick() {
  if (Date.now() < wdPause) return;
  if (!wdQueue.length && Date.now() >= wdNext) {
    wdNext = Date.now() + 60e3;
    let users = [];
    if (!memberApi && Date.now() >= memberRetry) memberApi = true;
    if (memberApi) { try { users = await allMembers(); checkNewBots(users).catch(e => console.log('new bots:', e.message)); } catch (e) { memberApi = false; memberRetry = Date.now() + 10 * 60e3; console.log('::warning::Can\'t read the member list (' + e.message.slice(0, 80) + '). Turn on SERVER MEMBERS INTENT on the bot page in the Discord Developer Portal so every member gets the welcome DM. Until then only people with a "joined" message in the system channel get it.'); } }
    if (!memberApi) users = await joinedFromSystemChannel(list.wdInit ? 1 : 30);
    const seen = new Set();
    wdQueue = users.filter(u => u && !u.bot && u.id !== bot.id && !wdSet.has(uhash(u.id)) && !seen.has(u.id) && seen.add(u.id));
    wdCards = !!list.wdInit && wdQueue.length < 15;   // no cards for the people already here on the very first run
    if (!list.wdInit) { list.wdInit = Date.now(); if (!wdQueue.length) save(); }
    if (wdQueue.length) console.log('welcome DMs to send:', wdQueue.length);
  }
  // a few per tick and slowly, so Discord doesn't think the bot is spamming
  let changed = false;
  for (let n = 0; n < 5 && wdQueue.length; n++) {
    const u = wdQueue.shift(), h = uhash(u.id);
    try {
      const dm = await api('POST', '/users/@me/channels', { recipient_id: u.id });
      await api('POST', `/channels/${dm.id}/messages`, welcomeMsg(u.id));
      console.log('welcomed', u.id);
    } catch (e) {
      if (/40003|429|rate limited/.test(e.message)) { wdQueue.unshift(u); wdPause = Date.now() + 10 * 60e3; console.log('welcome DMs paused for 10 minutes:', e.message.slice(0, 120)); break; }
      console.log('welcome DM failed (DMs closed?)', u.id, e.message.slice(0, 120));
    }
    if (wdCards) await welcomeCardFor(u).catch(e => console.log('welcome card:', e.message));
    wdSet.add(h); list.wd.push(h); changed = true;
    await sleep(2500);
  }
  if (changed) { list.wd = list.wd.slice(-20000); save(); }
}

// ---- invite rewards: every friend you invite = 1000 gold in the game ----
// Works out who invited a new member by comparing invite use counts before and after they join
// (needs the Manage Server permission to read invites). Personal links made with the button are
// remembered encrypted (only this bot can read who owns them); normal Discord invites carry their maker.
// Anti-cheat: the new account must be 7+ days old, never on the server before, and still here 1 hour later.
// At most 10 rewarded invites per person per day.
const INV_GOLD = 1000, INV_DAY_MAX = 10, INV_WAIT = +process.env.INV_WAIT_MS || 60 * 60e3, INV_MIN_AGE = 7 * 86400e3;
list.inv = list.inv && typeof list.inv === 'object' ? list.inv : {};   // hashed inviter -> { n: invites counted, g: gold not sent yet, s: gold sent, nm: name, d: day, dn: counted that day }
list.ic = list.ic && typeof list.ic === 'object' ? list.ic : {};       // personal invite code -> encrypted owner id
list.ip = Array.isArray(list.ip) ? list.ip : [];                       // waiting: { i: encrypted inviter, j: encrypted new member, t: join time }
list.ij = Array.isArray(list.ij) ? list.ij : [];                       // hashed ids of members whose join was already handled
const ijSet = new Set(list.ij);
const { createCipheriv, createDecipheriv, randomBytes } = await import('node:crypto');
const encKey = createHash('sha256').update('gh-invites|' + token).digest();
const enc = s => { const iv = randomBytes(12), c = createCipheriv('aes-256-gcm', encKey, iv), b = Buffer.concat([c.update(String(s), 'utf8'), c.final()]); return Buffer.concat([iv, c.getAuthTag(), b]).toString('base64url'); };
const dec = s => { try { const b = Buffer.from(s, 'base64url'), d = createDecipheriv('aes-256-gcm', encKey, b.subarray(0, 12)); d.setAuthTag(b.subarray(12, 28)); return Buffer.concat([d.update(b.subarray(28)), d.final()]).toString('utf8'); } catch { return null; } };
const accountAge = id => Date.now() - Number((BigInt(id) >> 22n) + 1420070400000n);
let invCache = null, invOff = 0, invChain = Promise.resolve();
async function readInvites() {
  const all = await raw('GET', `/guilds/${gid}/invites`);
  return new Map(all.map(i => [i.code, { uses: i.uses || 0, by: i.inviter?.id || null }]));
}
async function invitesTick() {
  if (Date.now() < invOff) return;
  if (!invCache) { try { invCache = await readInvites(); console.log('invites tracked:', invCache.size); } catch (e) { invOff = Date.now() + 15 * 60e3; console.log('::warning::Can\'t read the server invites (' + e.message.slice(0, 60) + '). Give the bot the MANAGE SERVER permission so invite rewards work.'); return; } }
  // members waiting for their 1 hour: still here? then the inviter gets the gold
  const now = Date.now(); let changed = false;
  for (const p of list.ip.filter(p => now - p.t >= INV_WAIT)) {
    list.ip = list.ip.filter(x => x !== p); changed = true;
    const inviter = dec(p.i), joined = dec(p.j); if (!inviter || !joined) continue;
    const still = await raw('GET', `/guilds/${gid}/members/${joined}`).then(() => true).catch(e => /404/.test(e.message) ? false : null);
    if (still === null) { list.ip.push(p); continue; }   // Discord hiccup: try again next time
    if (!still) { console.log('invite not counted (left within an hour)'); continue; }
    await creditInvite(inviter, joined);
  }
  // gold for people who linked their game after earning it
  for (const [h, e] of Object.entries(list.inv)) if (e.g > 0 && deliverInvite(h)) changed = true;
  if (changed) save();
}
function deliverInvite(h) {
  const e = list.inv[h], mine = list.v.filter(v => v.u === h).sort((a, b) => b.t - a.t)[0];
  if (!e || !e.g || !mine) return false;
  list.lx[mine.h] = (list.lx[mine.h] || 0) + e.g; e.s = (e.s || 0) + e.g; e.g = 0; console.log('invite gold sent to a game'); return true;
}
async function creditInvite(inviter, joined) {
  const h = uhash(inviter), day = new Date().toISOString().slice(0, 10);
  const e = list.inv[h] || (list.inv[h] = { n: 0, g: 0, s: 0 });
  if (e.d !== day) { e.d = day; e.dn = 0; }
  if (e.dn >= INV_DAY_MAX) { console.log('invite over the daily limit'); return; }
  e.n++; e.dn++; e.g += INV_GOLD;
  const m = await raw('GET', `/guilds/${gid}/members/${inviter}`).catch(() => null);
  if (m) e.nm = (m.nick || m.user?.global_name || m.user?.username || '').slice(0, 24);
  const sent = deliverInvite(h); save();
  const msg = `🎉 **Someone you invited joined the Scary Baboon server!** (<@${joined}>)\n` + (sent
    ? `💰 **+${INV_GOLD} gold** is on its way to your game. Open Scary Baboon and press **CHECK** on the DISCORD board.`
    : `💰 You earned **${INV_GOLD} gold**! Link your game first: post your code from the DISCORD board in the lobby in ${chan ? `<#${chan.id}>` : '#✅-verify'}. The gold goes to your game right after.`) +
    `\n👥 Friends invited so far: **${e.n}**. Keep going, every friend = ${INV_GOLD} gold!`;
  await dm(inviter, { content: msg, allowed_mentions: { parse: [] } }).catch(() => {});
  console.log('invite counted');
}
function onMemberAdd(d) {
  if (d.guild_id !== gid || !d.user) return;
  invChain = invChain.then(() => handleJoin(d.user)).catch(e => console.log('invite join:', e.message));
}
async function handleJoin(u) {
  if (!invCache || Date.now() < invOff) return;
  const before = invCache; let after;
  try { after = await readInvites(); } catch (e) { console.log('invites:', e.message); return; }
  invCache = after;
  const h = uhash(u.id), rejoin = ijSet.has(h) || wdSet.has(h);
  if (!ijSet.has(h)) { ijSet.add(h); list.ij.push(h); list.ij = list.ij.slice(-50000); }
  const used = [...after].filter(([c, i]) => i.uses > (before.get(c)?.uses ?? 0));
  if (used.length !== 1) { save(); console.log('join: inviter unknown (' + used.length + ' invites changed)'); return; }
  const [code, info] = used[0];
  const inviter = list.ic[code] ? dec(list.ic[code]) : info.by;
  let why = null;
  if (!inviter || inviter === bot.id) why = 'no inviter';
  else if (u.bot) why = 'bot';
  else if (inviter === u.id) why = 'self';
  else if (rejoin) why = 'was here before';
  else if (accountAge(u.id) < INV_MIN_AGE) why = 'account younger than 7 days';
  if (why) { save(); console.log('invite not counted:', why);
    if (inviter && inviter !== bot.id && why !== 'self' && why !== 'bot') dm(inviter, { content: `👋 Someone joined with your invite, but it doesn't count for gold (${why === 'was here before' ? 'they were on the server before' : 'their Discord account is newer than 7 days'}). Only new friends with real accounts count.`, allowed_mentions: { parse: [] } }).catch(() => {});
    return; }
  list.ip.push({ i: enc(inviter), j: enc(u.id), t: Date.now() }); save();
  console.log('invite waiting 1 hour');
  dm(inviter, { content: `👀 **<@${u.id}> joined with your invite!** If they stay on the server for 1 hour you get **${INV_GOLD} gold** in Scary Baboon.`, allowed_mentions: { parse: [] } }).catch(() => {});
}
async function inviteButton(id, uid) {
  const h = uhash(uid), e = list.inv[h] || { n: 0, g: 0, s: 0 };
  if (id === 'inv_link') {
    let code = Object.keys(list.ic).find(c => dec(list.ic[c]) === uid);
    if (code && invCache && !invCache.has(code)) { delete list.ic[code]; code = null; }   // the link was deleted
    if (!code) {
      const where = gate.chan?.id || chan?.id; if (!where) return '❌ No channel to make the link in. Ask staff.';
      const inv = await raw('POST', `/channels/${where}/invites`, { max_age: 0, max_uses: 0, unique: true }, reasonHdr('personal invite link'));
      code = inv.code; list.ic[code] = enc(uid); if (invCache) invCache.set(code, { uses: 0, by: bot.id }); save();
    }
    return `🔗 **Your personal invite link:** https://discord.gg/${code}\n\nSend it to your friends. Every new friend who joins with it and stays 1 hour = **${INV_GOLD} gold** in Scary Baboon 💰\n_Their Discord account must be at least 7 days old and new to this server. Up to ${INV_DAY_MAX} rewards a day._` +
      (list.v.some(v => v.u === h) ? '' : `\n\n⚠️ Link your game first so the gold can reach it: post your code from the DISCORD board in ${chan ? `<#${chan.id}>` : '#✅-verify'}.`);
  }
  if (id === 'inv_me') return `👥 **Friends invited:** ${e.n}\n💰 **Gold earned:** ${(e.s || 0) + (e.g || 0)}${e.g ? ` (${e.g} waiting: link your game in ${chan ? `<#${chan.id}>` : '#✅-verify'})` : ''}\n⏳ Waiting for their 1 hour: ${list.ip.filter(p => dec(p.i) === uid).length}`;
  if (id === 'inv_top') { const top = Object.values(list.inv).filter(x => x.n).sort((a, b) => b.n - a.n).slice(0, 10); return '🏆 **Top inviters**\n' + (top.map((t, i) => `${i + 1}. ${t.nm || '?'} · ${t.n} friend${t.n === 1 ? '' : 's'}`).join('\n') || 'Nobody yet. Be the first!'); }
}

// ---- ranked: players post the rank code from the game's RANKED tab in #🏆-ranked; the bot keeps a season leaderboard ----
// The code is tied to the game they linked in #✅-verify, so nobody can post a code for someone else's game.
const R_TIERS = [[0, 'Bronze', '🥉'], [300, 'Silver', '🥈'], [700, 'Gold', '🥇'], [1200, 'Platinum', '💠'], [1800, 'Diamond', '💎'], [2600, 'Gorilla King', '🦍']];
const R_SEASONS = [['S1', 'Season 1', Date.UTC(2027, 2, 1)], ['S2', 'Season 2', Date.UTC(2027, 5, 1)], ['S3', 'Season 3', Date.UTC(2027, 8, 1)]];
const rSeason = () => R_SEASONS.find(x => Date.now() < x[2]) || R_SEASONS[R_SEASONS.length - 1];
const rTier = rp => R_TIERS.reduce((t, x, i) => rp >= x[0] ? i : t, 0);
list.rk = list.rk && typeof list.rk === 'object' ? list.rk : {};   // hashed discord id -> { s: season, rp, nm: name, t }
let rankBoardId = null;
function rankChk(base) { let h = 7; for (const c of base + '|ghrank') h = (h * 33 + c.charCodeAt(0)) >>> 0; return (h % 46656).toString(36).toUpperCase().padStart(3, '0'); }
async function rankBoard() {
  if (!rankChanId) return;
  const [sid, sname, end] = rSeason();
  const top = Object.values(list.rk).filter(e => e.s === sid).sort((a, b) => b.rp - a.rp).slice(0, 20);
  const medal = i => ['🥇', '🥈', '🥉'][i] || `**${i + 1}.**`;
  const embed = { color: 0xffd54a, title: `🏆 ${sname} leaderboard`, footer: { text: 'Scary Baboon · leaderboard' }, timestamp: new Date().toISOString(),
    description: (top.length ? top.map((e, i) => `${medal(i)} ${R_TIERS[rTier(e.rp)][2]} **${e.nm || '?'}** · ${e.rp} RP · ${R_TIERS[rTier(e.rp)][1]}`).join('\n') : '_Nobody yet. Be the first!_') +
      `\n\nSeason ends <t:${Math.floor(end / 1000)}:R>. Post your rank code from the game (🏆 RANKED button) in this channel to join.` };
  if (!rankBoardId) { const msgs = await api('GET', `/channels/${rankChanId}/messages?limit=50`).catch(() => []); rankBoardId = msgs.find(x => x.author.id === bot.id && ['Scary Baboon · leaderboard', 'Gorilla Hunt · leaderboard'].includes(x.embeds?.[0]?.footer?.text))?.id || null; }
  if (rankBoardId) { const ok = await api('PATCH', `/channels/${rankChanId}/messages/${rankBoardId}`, { embeds: [embed] }).then(() => true).catch(() => false); if (ok) return; }
  const sent = await api('POST', `/channels/${rankChanId}/messages`, { embeds: [embed] }); rankBoardId = sent.id; api('PUT', `/channels/${rankChanId}/pins/${sent.id}`).catch(() => {});
}
async function rankedMsg(m) {
  const reply = async text => { const r = await api('POST', `/channels/${m.channel_id}/messages`, { content: text, message_reference: { message_id: m.id, fail_if_not_exists: false }, allowed_mentions: { parse: [] } }).catch(() => null);
    setTimeout(() => { if (r) api('DELETE', `/channels/${m.channel_id}/messages/${r.id}`).catch(() => {}); api('DELETE', `/channels/${m.channel_id}/messages/${m.id}`).catch(() => {}); }, 20e3); };
  const mm = (m.content || '').toUpperCase().match(/RANK-(S\d+)-(\d{1,6})-([A-Z2-9]{6})-([0-9A-Z]{3})/);
  if (!mm) return reply('🏆 Post the rank code from the game here (press **🏆 RANKED** in the game, then **COPY RANK CODE**).');
  const [, sid, rpS, six, chk] = mm, rp = +rpS;
  if (rankChk(`${sid}-${rp}-${six}`) !== chk) return reply('❌ That rank code is not valid. Copy it again from the game.');
  if (sid !== rSeason()[0]) return reply(`❌ That code is from ${sid}. Play a round in the new season and copy a new code.`);
  const h = uhash(m.author.id);
  if (!list.v.some(e => e.u === h && e.h === hash('GH-' + six))) return reply(`🔗 Link this game to your Discord first: post your code from the DISCORD board in ${chan ? `<#${chan.id}>` : '#✅-verify'}, then post the rank code again.`);
  const nm = (m.member?.nick || m.author.global_name || m.author.username || '').slice(0, 24);
  const before = list.rk[h]; list.rk[h] = { s: sid, rp, nm, t: Date.now() }; save();
  await rankBoard().catch(e => console.log('rank board:', e.message));
  const place = Object.values(list.rk).filter(e => e.s === sid).sort((a, b) => b.rp - a.rp).findIndex(e => e === list.rk[h]) + 1;
  await api('PUT', `/channels/${m.channel_id}/messages/${m.id}/reactions/${encodeURIComponent('✅')}/@me`).catch(() => {});
  reply(`${R_TIERS[rTier(rp)][2]} **${nm}** is on the leaderboard with **${rp} RP** (${R_TIERS[rTier(rp)][1]}) · place **#${place}**${before && before.s === sid ? ` (was ${before.rp} RP)` : ''}!`);
  console.log('ranked', rp);
}

// ---- announcement DMs: every new post in #📣-announcements is sent to every member by DM ----
// State: list.an = last announcement id handled, list.aq = { m: message id, done: [hashed user ids] } while sending.
let anChan = null, anNext = 0, anMsg = null, anQueue = [];
const cleanEmbed = e => ({ title: e.title, description: e.description, url: e.url, color: e.color, fields: e.fields,
  image: e.image ? { url: e.image.url } : undefined, thumbnail: e.thumbnail ? { url: e.thumbnail.url } : undefined,
  footer: e.footer ? { text: e.footer.text } : undefined, timestamp: e.timestamp });
function anDm(m) {
  const link = `https://discord.com/channels/${gid}/${anChan.id}/${m.id}`;
  const embeds = (m.embeds || []).filter(e => e.type === 'rich' || e.title || e.description).slice(0, 9).map(cleanEmbed);
  const img = (m.attachments || []).find(a => /^image\//.test(a.content_type || ''));
  if (img && embeds.length < 10) embeds.push({ image: { url: img.url }, color: 0xffd54a });
  const rows = (m.components || []).map(r => ({ type: 1, components: (r.components || []).filter(c => c.type === 2 && c.style === 5 && c.url).map(c => ({ type: 2, style: 5, label: c.label, url: c.url, emoji: c.emoji })) })).filter(r => r.components.length);
  const text = (m.content || '').replace(/@everyone|@here/g, '').trim();
  return { content: `📣 **New from Scary Baboon!**${text ? '\n' + text.slice(0, 1700) : ''}\n${link}`, embeds, components: rows.slice(0, 5), allowed_mentions: { parse: [] } };
}
async function announceTick() {
  if (Date.now() < wdPause) return;
  if (!anQueue.length && Date.now() >= anNext) {
    anNext = Date.now() + 60e3;
    if (!anChan) { const chans = await api('GET', `/guilds/${gid}/channels`); anChan = chans.find(c => c.name === '📣-announcements'); if (!anChan) return; }
    if (list.aq && !anMsg) { anMsg = await api('GET', `/channels/${anChan.id}/messages/${list.aq.m}`).catch(() => null); if (!anMsg) { list.aq = null; save(); } }
    if (!anMsg) {
      if (!list.an) { const last = await api('GET', `/channels/${anChan.id}/messages?limit=1`); list.an = last[0]?.id || '0'; save(); return; } // start from now, don't resend old posts
      const msgs = (await api('GET', `/channels/${anChan.id}/messages?after=${list.an}&limit=20`)).filter(m => m.type === 0 || m.type === 19).sort((a, b) => (BigInt(a.id) < BigInt(b.id) ? -1 : 1));
      if (!msgs.length) return;
      anMsg = msgs[0]; list.aq = { m: anMsg.id, done: [] }; save();
    }
    if (!memberApi) return; // needs the member list
    let users; try { users = await allMembers(); } catch { return; }
    const done = new Set(list.aq.done);
    anQueue = users.filter(u => u && !u.bot && u.id !== bot.id && !done.has(uhash(u.id)));
    console.log('announcement', anMsg.id, 'DMs to send:', anQueue.length);
    if (!anQueue.length) { list.an = anMsg.id; list.aq = null; anMsg = null; anNext = 0; save(); return; }
  }
  if (!anMsg) return;
  let changed = false;
  for (let n = 0; n < 5 && anQueue.length; n++) {
    const u = anQueue.shift();
    try {
      const dm = await api('POST', '/users/@me/channels', { recipient_id: u.id });
      await api('POST', `/channels/${dm.id}/messages`, anDm(anMsg));
    } catch (e) {
      if (/40003|429|rate limited/.test(e.message)) { anQueue.unshift(u); wdPause = Date.now() + 10 * 60e3; console.log('DMs paused for 10 minutes:', e.message.slice(0, 120)); break; }
      console.log('announcement DM failed', u.id, e.message.slice(0, 100));
    }
    list.aq.done.push(uhash(u.id)); changed = true;
    await sleep(2500);
  }
  if (changed && !anQueue.length) { list.an = anMsg.id; list.aq = null; anMsg = null; anNext = 0; }
  if (changed) save();
}

// ---- the bot's profile: banner (profile-banner.jpg) and bio, set again only when they change ----
async function profile() {
  if (bot.username !== 'Scary Baboon' && list.un !== 'Scary Baboon') {
    try { await api('PATCH', '/users/@me', { username: 'Scary Baboon' }); bot.username = 'Scary Baboon'; console.log('username set'); }
    catch (e) { console.log('username:', e.message.slice(0, 160)); if (/USERNAME_ALREADY_TAKEN|taken|invalid/i.test(e.message)) { list.un = 'Scary Baboon'; save(); } }
  }
  if (!existsSync('profile-banner.jpg')) return;
  const img = readFileSync('profile-banner.jpg'), h = createHash('sha256').update(img).digest('hex').slice(0, 16);
  if (list.pb !== h || !bot.banner) {
    try { await api('PATCH', '/users/@me', { banner: 'data:image/jpeg;base64,' + img.toString('base64') }); list.pb = h; save(); console.log('profile banner set'); }
    catch (e) { console.log('profile banner:', e.message.slice(0, 160)); }
  }
  if (existsSync('profile-avatar.png')) {
    const av = readFileSync('profile-avatar.png'), ah = createHash('sha256').update(av).digest('hex').slice(0, 16);
    if (list.pa !== ah) { try { await api('PATCH', '/users/@me', { avatar: 'data:image/png;base64,' + av.toString('base64') }); list.pa = ah; save(); console.log('avatar set'); } catch (e) { console.log('avatar:', e.message.slice(0, 160)); } }
  }
  const bio = (XMAS ? '🎄 Merry Christmas from Scary Baboon!\n' : '') + '🦍 The Scary Baboon bot.\nFree 3D multiplayer horror game, play in your browser:\nhttps://prezesanarchiagg-sketch.github.io/24-7-bot/\n\n✅ Verify in #✅-verify for free rewards\n📣 I DM you every new update';
  if (list.bio !== bio) {
    try { await api('PATCH', '/applications/@me', { description: bio }); list.bio = bio; save(); console.log('bio set'); }
    catch (e) { console.log('bio:', e.message.slice(0, 160)); }
  }
}
await profile().catch(e => console.log('profile:', e.message));
await setupCommands().catch(e => console.log('commands:', e.message));

while (Date.now() - start < RUN_MS) {
  try { await tick(); } catch (e) { console.log('tick:', e.message); try { ({ chan, role } = await find()); } catch {} }
  try { await gateTick(); } catch (e) { console.log('gate:', e.message); gateMsgId = null; }
  try { await giveawayTick(); } catch (e) { console.log('giveaway:', e.message); }
  try { await welcomeTick(); } catch (e) { console.log('welcome:', e.message); }
  try { await accountsTick(); } catch (e) { console.log('accounts:', e.message); accNext = Date.now() + 10 * 60e3; }
  try { await approvalsTick(); } catch (e) { console.log('approvals:', e.message); }
  lvlSaveTick();
  try { await invitesTick(); } catch (e) { console.log('invites:', e.message); }
  if (rankChanId && !rankBoardId) await rankBoard().catch(e => console.log('rank board:', e.message));
  try { await announceTick(); } catch (e) { console.log('announce:', e.message); anNext = Date.now() + 60e3; }
  try { await tiktokTick(); } catch (e) { console.log('tiktok:', e.message); try { ({ chan, role } = await find()); } catch {} }
  await sleep(gate.chan ? 8e3 : 20e3);
}
if (lvlDirty) save();
gwStop = true; clearInterval(hb); try { ws && ws.close(); } catch {}
// hand over to the next run so verification keeps working
const gh = process.env.GITHUB_TOKEN, repo = process.env.GITHUB_REPOSITORY, ref = process.env.REF;
if (gh && repo && ref && process.env.CHAIN === '1') {
  const r = await fetch(`https://api.github.com/repos/${repo}/actions/workflows/verify.yml/dispatches`, { method: 'POST', headers: { Authorization: 'Bearer ' + gh, Accept: 'application/vnd.github+json' }, body: JSON.stringify({ ref }) });
  console.log('next run:', r.status);
}
console.log('Done.');
process.exit(0);
