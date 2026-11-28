// Gorilla Hunt app: always tries the internet first (so you get updates right away),
// and falls back to the last copy if you're offline.
const CACHE = 'gorilla-hunt-v1';
self.addEventListener('install', e => { e.waitUntil(caches.open(CACHE).then(c => c.addAll(['play.html', 'icon.png', 'app-icon-192.png', 'trystero.js']).catch(() => {}))); self.skipWaiting(); });
self.addEventListener('activate', e => e.waitUntil(self.clients.claim()));
self.addEventListener('fetch', e => {
  const r = e.request;
  if (r.method !== 'GET') return;
  const u = new URL(r.url);
  const mine = u.origin === location.origin, lib = /cdnjs\.cloudflare\.com\/ajax\/libs\/three\.js/.test(r.url);
  if (!mine && !lib) return;
  if (u.pathname.endsWith('version.json') || u.hostname.includes('githubusercontent')) return;
  e.respondWith(fetch(r).then(res => {
    if (res.ok) { const copy = res.clone(); caches.open(CACHE).then(c => c.put(u.pathname.endsWith('play.html') ? 'play.html' : r, copy)); }
    return res;
  }).catch(() => caches.match(u.pathname.endsWith('play.html') ? 'play.html' : r)));
});
