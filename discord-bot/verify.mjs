// Gorilla Hunt verification: reads codes posted in #✅-verify, gives the ✅ Verified role,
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
const find = async () => {
  const chans = await api('GET', `/guilds/${gid}/channels`);
  const roles = await api('GET', `/guilds/${gid}/roles`);
  return { chan: chans.find(c => c.name === '✅-verify'), role: roles.find(r => r.name === '✅ Verified') };
};
let { chan, role } = await find();
for (let i = 0; i < 15 && (!chan || !role); i++) { await sleep(20e3); ({ chan, role } = await find()); }
if (!chan || !role) { console.log('No #✅-verify channel or ✅ Verified role yet (the sync job makes them).'); process.exit(0); }

const list = existsSync(LIST) ? JSON.parse(readFileSync(LIST, 'utf8')) : { v: [] };
list.v = Array.isArray(list.v) ? list.v : [];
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
  run('git -c user.name="Gorilla Hunt bot" -c user.email="bot@users.noreply.github.com" commit -q -m "verified list" || true');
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
      if (!warned) { console.log('::warning::Messages come in empty. Turn on MESSAGE CONTENT INTENT for the bot in the Discord Developer Portal (Bot page).'); warned = true; }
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
      await api('POST', `/channels/${chan.id}/messages`, { content: `✅ ${who} you're **Verified**!${roleOk ? '' : ' (I couldn\'t give the role, staff will fix it.)'} Go back to Gorilla Hunt and press **CHECK** on the Discord board for your rewards. It can take a minute.`, allowed_mentions: { users: [m.author.id] } });
      console.log('verified', m.author.id);
    } else {
      await api('POST', `/channels/${chan.id}/messages`, { content: `${who} that's not a code. Your code is on the **DISCORD** board in the game lobby, it looks like \`GH-AB12CD\`. Post just the code.`, allowed_mentions: { users: [m.author.id] } });
    }
    await api('DELETE', `/channels/${chan.id}/messages/${m.id}`).catch(e => console.log('delete:', e.message));
  }
  if (changed) save();
}

if (!existsSync(LIST)) save();
while (Date.now() - start < RUN_MS) {
  try { await tick(); } catch (e) { console.log('tick:', e.message); try { ({ chan, role } = await find()); } catch {} }
  await sleep(20e3);
}
// hand over to the next run so verification keeps working
const gh = process.env.GITHUB_TOKEN, repo = process.env.GITHUB_REPOSITORY, ref = process.env.REF;
if (gh && repo && ref && process.env.CHAIN === '1') {
  const r = await fetch(`https://api.github.com/repos/${repo}/actions/workflows/verify.yml/dispatches`, { method: 'POST', headers: { Authorization: 'Bearer ' + gh, Accept: 'application/vnd.github+json' }, body: JSON.stringify({ ref }) });
  console.log('next run:', r.status);
}
console.log('Done.');
