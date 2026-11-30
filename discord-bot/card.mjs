// Welcome card: a 1200x400 banner with the new member's avatar, name and member number.
import { createCanvas, loadImage } from '@napi-rs/canvas';
import { existsSync } from 'node:fs';

const avatarUrl = u => u.avatar ? `https://cdn.discordapp.com/avatars/${u.id}/${u.avatar}.png?size=256`
  : `https://cdn.discordapp.com/embed/avatars/${Number((BigInt(u.id) >> 22n) % 6n)}.png`;

function fit(g, text, max, size, weight) {   // shrink the font until the text fits
  for (; size > 20; size -= 4) { g.font = `${weight} ${size}px sans-serif`; if (g.measureText(text).width <= max) break; }
  return size;
}

export async function welcomeCard(user, number, xmas) {
  const W = 1200, H = 400, c = createCanvas(W, H), g = c.getContext('2d');
  const bgFile = xmas && existsSync('welcome-bg-xmas.jpg') ? 'welcome-bg-xmas.jpg' : 'welcome-bg.jpg';
  try { g.drawImage(await loadImage(bgFile), 0, 0, W, H); } catch { g.fillStyle = '#1a1710'; g.fillRect(0, 0, W, H); }
  const grad = g.createLinearGradient(0, 0, W, 0); grad.addColorStop(0, 'rgba(0,0,0,.88)'); grad.addColorStop(.6, 'rgba(0,0,0,.6)'); grad.addColorStop(1, 'rgba(0,0,0,.15)');
  g.fillStyle = grad; g.fillRect(0, 0, W, H);
  // top stripe
  if (xmas) for (let x = 0, i = 0; x < W; x += 40, i++) { g.fillStyle = ['#e2263a', '#ffffff', '#1f8a3a'][i % 3]; g.fillRect(x, 0, 40, 10); }
  else { g.fillStyle = '#ffd54a'; g.fillRect(0, 0, W, 10); }
  // avatar in a ring
  const ax = 200, ay = 205, r = 120;
  g.fillStyle = xmas ? '#e2263a' : '#ffd54a'; g.beginPath(); g.arc(ax, ay, r + 12, 0, Math.PI * 2); g.fill();
  g.fillStyle = '#000'; g.beginPath(); g.arc(ax, ay, r + 4, 0, Math.PI * 2); g.fill();
  try { const av = await loadImage(Buffer.from(await (await fetch(avatarUrl(user))).arrayBuffer()));
    g.save(); g.beginPath(); g.arc(ax, ay, r, 0, Math.PI * 2); g.clip(); g.drawImage(av, ax - r, ay - r, r * 2, r * 2); g.restore(); }
  catch { try { const av = await loadImage(existsSync('profile-avatar.png') ? 'profile-avatar.png' : 'xmas-icon.png'); g.save(); g.beginPath(); g.arc(ax, ay, r, 0, Math.PI * 2); g.clip(); g.drawImage(av, ax - r, ay - r, r * 2, r * 2); g.restore(); } catch {} }
  // text
  const x = 370, max = W - x - 40, name = (user.global_name || user.username || 'gorilla').replace(/[^\p{L}\p{N} _.\-!?']/gu, '').trim() || 'gorilla';
  g.textBaseline = 'alphabetic'; g.lineJoin = 'round';
  const stroke = (t, y, fill) => { g.strokeStyle = '#000'; g.lineWidth = 10; g.strokeText(t, x, y); g.fillStyle = fill; g.fillText(t, x, y); };
  g.font = '900 42px sans-serif'; stroke(xmas ? 'MERRY CHRISTMAS & WELCOME' : 'WELCOME TO GORILLA HUNT', 120, '#ffd54a');
  fit(g, name.toUpperCase(), max, 96, 900); stroke(name.toUpperCase(), 225, '#ffffff');
  g.font = '800 34px sans-serif'; stroke(`MEMBER #${number}`, 285, xmas ? '#ff6a6a' : '#7dff8a');
  g.font = '700 28px sans-serif'; stroke('Press the check in #start-here to join in!', 340, '#e7e0b8');
  return c.toBuffer('image/png');
}

// `node card.mjs` writes a test card
if (process.argv[2] === '--test') { const { writeFileSync } = await import('node:fs'); writeFileSync(process.argv[3] || 'card-test.png', await welcomeCard({ id: '1166451235570851931', username: process.argv[4] || 'Kuba_2012' }, 11, process.argv[5] !== 'plain')); console.log('ok'); }
