#!/usr/bin/env node
/*
 * Philips TV Remote — bridge server.
 *
 * Runs on any computer (or Raspberry Pi) on the same Wi-Fi as the TV.
 * It serves the remote-control web app to your iPhone and forwards each
 * button press to the TV using Philips' "JointSPACE" API.
 *
 * No npm packages needed: just `node server.js`.
 */
'use strict';

const http = require('http');
const https = require('https');
const crypto = require('crypto');
const dgram = require('dgram');
const fs = require('fs');
const net = require('net');
const os = require('os');
const path = require('path');
const { execFile } = require('child_process');

const PORT = Number(process.env.PORT) || 8080;
const CONFIG_FILE = process.env.CONFIG_FILE || path.join(__dirname, 'config.json');
const PUBLIC_DIR = path.join(__dirname, 'public');
// Overridable only so the mock TV in test/ can run on unprivileged ports.
const TV_HTTP_PORT = Number(process.env.TV_HTTP_PORT) || 1925;
const TV_HTTPS_PORT = Number(process.env.TV_HTTPS_PORT) || 1926;

// Shared secret used by every Philips TV to sign pairing requests.
const AUTH_SHARED_KEY = Buffer.from(
  'ZmVay1EQVFOaZhwQ4Kv81ypLAZNczV9sG4KkseXWn1NEk6cXmPKO/MCa9sryslvLCFMnNe4Z4CPXzToowvhHvA==',
  'base64'
);

const insecureAgent = new https.Agent({ rejectUnauthorized: false, keepAlive: true });

// ---------------------------------------------------------------- config ---

let config = loadConfig();
let pendingPairing = null; // { ip, apiVersion, device, authKey, timestamp }
let digestChallenge = null; // cached WWW-Authenticate challenge
let digestCount = 0;

function loadConfig() {
  try {
    return JSON.parse(fs.readFileSync(CONFIG_FILE, 'utf8'));
  } catch {
    return {};
  }
}

function saveConfig() {
  fs.writeFileSync(CONFIG_FILE, JSON.stringify(config, null, 2));
}

// ------------------------------------------------------- low-level HTTP ---

function rawRequest({ secure, host, port, method, urlPath, body, headers = {}, timeout = 6000 }) {
  return new Promise((resolve, reject) => {
    const payload = body === undefined ? undefined : JSON.stringify(body);
    const lib = secure ? https : http;
    const req = lib.request(
      {
        host,
        port,
        method,
        path: urlPath,
        agent: secure ? insecureAgent : undefined,
        headers: {
          Accept: 'application/json',
          ...(payload !== undefined
            ? { 'Content-Type': 'application/json', 'Content-Length': Buffer.byteLength(payload) }
            : {}),
          ...headers,
        },
        timeout,
      },
      (res) => {
        let data = '';
        res.setEncoding('utf8');
        res.on('data', (c) => (data += c));
        res.on('end', () => resolve({ status: res.statusCode, headers: res.headers, text: data }));
      }
    );
    req.on('timeout', () => req.destroy(new Error('TV did not respond (timeout)')));
    req.on('error', reject);
    if (payload !== undefined) req.write(payload);
    req.end();
  });
}

function parseDigestChallenge(header) {
  const out = {};
  const re = /(\w+)=(?:"([^"]*)"|([^,\s]*))/g;
  let m;
  while ((m = re.exec(header.replace(/^Digest\s+/i, '')))) out[m[1].toLowerCase()] = m[2] ?? m[3];
  return out;
}

function digestHeader(challenge, user, pass, method, uri) {
  const md5 = (s) => crypto.createHash('md5').update(s).digest('hex');
  const ha1 = md5(`${user}:${challenge.realm}:${pass}`);
  const ha2 = md5(`${method}:${uri}`);
  const qop = challenge.qop ? challenge.qop.split(',').map((s) => s.trim()).find((q) => q === 'auth') : null;
  let response;
  const parts = [
    `username="${user}"`,
    `realm="${challenge.realm}"`,
    `nonce="${challenge.nonce}"`,
    `uri="${uri}"`,
    `algorithm=MD5`,
  ];
  if (qop) {
    digestCount += 1;
    const nc = digestCount.toString(16).padStart(8, '0');
    const cnonce = crypto.randomBytes(8).toString('hex');
    response = md5(`${ha1}:${challenge.nonce}:${nc}:${cnonce}:${qop}:${ha2}`);
    parts.push(`qop=${qop}`, `nc=${nc}`, `cnonce="${cnonce}"`);
  } else {
    response = md5(`${ha1}:${challenge.nonce}:${ha2}`);
  }
  parts.push(`response="${response}"`);
  if (challenge.opaque) parts.push(`opaque="${challenge.opaque}"`);
  return 'Digest ' + parts.join(', ');
}

/** Request with HTTP digest auth (used by Android Philips TVs, API v6). */
async function digestRequest(opts, user, pass) {
  const send = () =>
    rawRequest({
      ...opts,
      headers: digestChallenge
        ? { Authorization: digestHeader(digestChallenge, user, pass, opts.method, opts.urlPath) }
        : {},
    });
  let res = await send();
  if (res.status === 401 && res.headers['www-authenticate']) {
    digestChallenge = parseDigestChallenge(res.headers['www-authenticate']);
    digestCount = 0;
    res = await send();
  }
  return res;
}

function parseJson(text) {
  if (!text || !text.trim()) return {};
  try {
    return JSON.parse(text);
  } catch {
    return { raw: text };
  }
}

// ------------------------------------------------------------- TV calls ---

class TvError extends Error {
  constructor(message, status = 502) {
    super(message);
    this.status = status;
  }
}

/** Call the configured TV, e.g. tv('POST', 'input/key', { key: 'Mute' }). */
async function tv(method, apiPath, body) {
  if (!config.ip) throw new TvError('No TV set up yet', 400);
  const opts = {
    secure: config.secure,
    host: config.ip,
    port: config.secure ? TV_HTTPS_PORT : TV_HTTP_PORT,
    method,
    urlPath: `/${config.apiVersion}/${apiPath}`,
    body,
  };
  let res;
  try {
    res = config.user ? await digestRequest(opts, config.user, config.pass) : await rawRequest(opts);
  } catch (e) {
    throw new TvError(`Can't reach the TV at ${config.ip}: ${e.message}`);
  }
  if (res.status === 401) throw new TvError('The TV rejected our login — please pair again', 401);
  if (res.status >= 400) throw new TvError(`TV answered ${res.status} for ${apiPath}`, 502);
  return parseJson(res.text);
}

/** Work out which API version and transport a TV speaks. */
async function detectTv(ip) {
  const attempts = [
    { secure: true, port: TV_HTTPS_PORT, version: 6 },
    { secure: false, port: TV_HTTP_PORT, version: 6 },
    { secure: false, port: TV_HTTP_PORT, version: 5 },
    { secure: false, port: TV_HTTP_PORT, version: 1 },
  ];
  for (const a of attempts) {
    try {
      const res = await rawRequest({
        secure: a.secure,
        host: ip,
        port: a.port,
        method: 'GET',
        urlPath: `/${a.version}/system`,
        timeout: 3000,
      });
      if (res.status !== 200) continue;
      const system = parseJson(res.text);
      const major = Number(system.api_version?.Major) || a.version;
      const features = system.featuring?.systemfeatures || {};
      const needsPairing =
        features.pairing_type === 'digest_auth_pairing' || (a.secure && major >= 6);
      return {
        ip,
        name: system.name || 'Philips TV',
        model: system.model || system.ctn || '',
        apiVersion: major,
        secure: a.secure || needsPairing,
        needsPairing,
        system,
      };
    } catch {
      /* try next */
    }
  }
  throw new TvError(
    `No Philips TV answered at ${ip}. Check the IP address and that the TV is switched on.`,
    404
  );
}

async function startPairing(info) {
  const device = {
    device_name: 'iPhone Remote',
    device_os: 'iOS',
    app_id: 'tv.remote.bridge',
    app_name: 'Philips TV Remote',
    type: 'native',
    id: crypto.randomBytes(8).toString('hex'),
  };
  const body = { scope: ['read', 'write', 'control'], device };
  const features = info.system?.featuring;
  const access = { scope: ['read', 'write', 'control'] };
  if (features) access.featuring = features;
  body.access = access;

  const res = await rawRequest({
    secure: true,
    host: info.ip,
    port: TV_HTTPS_PORT,
    method: 'POST',
    urlPath: `/${info.apiVersion}/pair/request`,
    body,
  });
  const data = parseJson(res.text);
  if (data.error_id !== 'SUCCESS') {
    throw new TvError(`The TV refused to pair (${data.error_id || res.status})`, 502);
  }
  pendingPairing = {
    ip: info.ip,
    name: info.name,
    apiVersion: info.apiVersion,
    device,
    authKey: data.auth_key,
    timestamp: data.timestamp,
  };
}

function pairingSignature(timestamp, pin) {
  return crypto
    .createHmac('sha1', AUTH_SHARED_KEY)
    .update(String(timestamp))
    .update(String(pin))
    .digest('base64');
}

async function finishPairing(pin) {
  const p = pendingPairing;
  if (!p) throw new TvError('Pairing has not been started — tap "Connect" again', 400);
  const body = {
    auth: {
      auth_AppId: '1',
      auth_appId: '1',
      pin: String(pin),
      auth_timestamp: p.timestamp,
      auth_signature: pairingSignature(p.timestamp, pin),
    },
    device: p.device,
  };
  digestChallenge = null;
  const res = await digestRequest(
    {
      secure: true,
      host: p.ip,
      port: TV_HTTPS_PORT,
      method: 'POST',
      urlPath: `/${p.apiVersion}/pair/grant`,
      body,
    },
    p.device.id,
    p.authKey
  );
  const data = parseJson(res.text);
  if (data.error_id !== 'SUCCESS') {
    throw new TvError(
      data.error_id === 'INVALID_PIN' ? 'Wrong PIN — try again' : `Pairing failed (${data.error_id || res.status})`,
      400
    );
  }
  config = {
    ...config,
    ip: p.ip,
    name: p.name,
    apiVersion: p.apiVersion,
    secure: true,
    user: p.device.id,
    pass: p.authKey,
  };
  pendingPairing = null;
  saveConfig();
}

// --------------------------------------------------------- Wake-on-LAN ---

function lookupMac(ip) {
  return new Promise((resolve) => {
    execFile('arp', ['-a', ip], { timeout: 3000 }, (err, stdout) => {
      if (err) return resolve(null);
      const m = stdout.match(/([0-9a-f]{1,2}[:-]){5}[0-9a-f]{1,2}/i);
      resolve(
        m
          ? m[0]
              .split(/[:-]/)
              .map((x) => x.padStart(2, '0'))
              .join(':')
              .toLowerCase()
          : null
      );
    });
  });
}

function wakeOnLan(mac) {
  const hex = mac.replace(/[^0-9a-f]/gi, '');
  if (hex.length !== 12) return Promise.resolve(false);
  const macBuf = Buffer.from(hex, 'hex');
  const packet = Buffer.concat([Buffer.alloc(6, 0xff), ...Array(16).fill(macBuf)]);
  const targets = ['255.255.255.255'];
  if (config.ip) targets.push(config.ip.replace(/\.\d+$/, '.255'));
  return new Promise((resolve) => {
    const sock = dgram.createSocket('udp4');
    sock.once('error', () => {
      sock.close();
      resolve(false);
    });
    sock.bind(() => {
      sock.setBroadcast(true);
      let left = targets.length * 2;
      for (const t of targets) {
        for (const port of [9, 7]) {
          sock.send(packet, port, t, () => {
            if (--left === 0) {
              sock.close();
              resolve(true);
            }
          });
        }
      }
    });
  });
}

// ------------------------------------------------------------ discovery ---

function localSubnets() {
  const nets = [];
  for (const list of Object.values(os.networkInterfaces())) {
    for (const n of list || []) {
      if (n.family === 'IPv4' && !n.internal) nets.push(n.address.replace(/\.\d+$/, ''));
    }
  }
  return [...new Set(nets)];
}

function portOpen(host, port, timeout = 600) {
  return new Promise((resolve) => {
    const s = net.connect({ host, port });
    const done = (ok) => {
      s.destroy();
      resolve(ok);
    };
    s.setTimeout(timeout, () => done(false));
    s.once('connect', () => done(true));
    s.once('error', () => done(false));
  });
}

async function discover() {
  const found = [];
  for (const prefix of localSubnets()) {
    const ips = Array.from({ length: 254 }, (_, i) => `${prefix}.${i + 1}`);
    const open = await Promise.all(ips.map(async (ip) => ((await portOpen(ip, TV_HTTPS_PORT)) || (await portOpen(ip, TV_HTTP_PORT)) ? ip : null)));
    for (const ip of open.filter(Boolean)) {
      try {
        const info = await detectTv(ip);
        found.push({ ip, name: info.name, model: info.model });
      } catch {
        /* not a Philips TV */
      }
    }
  }
  return found;
}

// --------------------------------------------------------------- routes ---

const routes = {
  'GET /api/state': async () => ({
    configured: Boolean(config.ip),
    tv: config.ip
      ? { ip: config.ip, name: config.name, apiVersion: config.apiVersion, mac: config.mac || null }
      : null,
    pairing: Boolean(pendingPairing),
  }),

  'GET /api/discover': async () => ({ tvs: await discover() }),

  'POST /api/setup': async ({ ip }) => {
    ip = String(ip || '').trim();
    if (!/^[\w.-]+$/.test(ip)) throw new TvError('Enter the TV IP address, e.g. 192.168.1.50', 400);
    const info = await detectTv(ip);
    const mac = await lookupMac(ip);
    if (info.needsPairing) {
      await startPairing(info);
      if (mac) config.mac = mac;
      return { needsPin: true, name: info.name };
    }
    config = { ip, name: info.name, apiVersion: info.apiVersion, secure: false, mac: mac || config.mac };
    saveConfig();
    return { needsPin: false, name: info.name };
  },

  'POST /api/pair': async ({ pin }) => {
    await finishPairing(String(pin || '').trim());
    return { ok: true };
  },

  'POST /api/forget': async () => {
    config = {};
    pendingPairing = null;
    digestChallenge = null;
    saveConfig();
    return { ok: true };
  },

  'POST /api/mac': async ({ mac }) => {
    config.mac = String(mac || '').trim() || undefined;
    saveConfig();
    return { ok: true };
  },

  'POST /api/key': async ({ key }) => {
    if (!/^[A-Za-z0-9]+$/.test(String(key))) throw new TvError('Bad key', 400);
    await tv('POST', 'input/key', { key });
    return { ok: true };
  },

  'POST /api/text': async ({ text }) => {
    for (const ch of String(text || '')) await tv('POST', 'input/key', { unicode: ch });
    return { ok: true };
  },

  'GET /api/volume': async () => tv('GET', 'audio/volume'),

  'POST /api/volume': async ({ current, muted }) => {
    const now = await tv('GET', 'audio/volume');
    const body = { muted: muted ?? now.muted ?? false, current: current ?? now.current };
    await tv('POST', 'audio/volume', body);
    return body;
  },

  'POST /api/power': async () => {
    let state = null;
    try {
      state = (await tv('GET', 'powerstate')).powerstate;
    } catch {
      state = 'Off'; // unreachable: probably fully asleep
    }
    if (state === 'On') {
      await tv('POST', 'input/key', { key: 'Standby' });
      return { power: 'Standby' };
    }
    if (config.mac) await wakeOnLan(config.mac);
    try {
      await tv('POST', 'powerstate', { powerstate: 'On' });
    } catch {
      /* TV may still be waking up from the Wake-on-LAN packet */
    }
    return { power: 'On', wol: Boolean(config.mac) };
  },

  'GET /api/apps': async () => {
    const data = await tv('GET', 'applications');
    const apps = (data.applications || [])
      .filter((a) => a.intent)
      .map((a) => ({ id: a.id, label: a.label }))
      .sort((a, b) => a.label.localeCompare(b.label));
    return { apps };
  },

  'POST /api/launch': async ({ id }) => {
    const data = await tv('GET', 'applications');
    const app = (data.applications || []).find((a) => a.id === id);
    if (!app) throw new TvError('App not found on the TV', 404);
    await tv('POST', 'activities/launch', { intent: app.intent });
    return { ok: true };
  },

  'POST /api/ambilight': async ({ power }) => {
    await tv('POST', 'ambilight/power', { power: power === 'On' ? 'On' : 'Off' });
    return { ok: true };
  },
};

const MIME = {
  '.html': 'text/html; charset=utf-8',
  '.js': 'text/javascript; charset=utf-8',
  '.css': 'text/css; charset=utf-8',
  '.json': 'application/json',
  '.webmanifest': 'application/manifest+json',
  '.png': 'image/png',
  '.svg': 'image/svg+xml',
};

function sendJson(res, status, obj) {
  res.writeHead(status, { 'Content-Type': 'application/json', 'Cache-Control': 'no-store' });
  res.end(JSON.stringify(obj));
}

function serveStatic(req, res) {
  let p = decodeURIComponent(new URL(req.url, 'http://x').pathname);
  if (p === '/') p = '/index.html';
  const file = path.normalize(path.join(PUBLIC_DIR, p));
  if (!file.startsWith(PUBLIC_DIR + path.sep)) return sendJson(res, 403, { error: 'Forbidden' });
  fs.readFile(file, (err, data) => {
    if (err) return sendJson(res, 404, { error: 'Not found' });
    res.writeHead(200, { 'Content-Type': MIME[path.extname(file)] || 'application/octet-stream' });
    res.end(data);
  });
}

const server = http.createServer(async (req, res) => {
  const route = routes[`${req.method} ${req.url.split('?')[0]}`];
  if (!route) return req.method === 'GET' ? serveStatic(req, res) : sendJson(res, 404, { error: 'Not found' });

  let body = '';
  req.on('data', (c) => {
    body += c;
    if (body.length > 1e5) req.destroy();
  });
  req.on('end', async () => {
    try {
      const result = await route(body ? JSON.parse(body) : {});
      sendJson(res, 200, result);
    } catch (e) {
      sendJson(res, e.status || 500, { error: e.message });
    }
  });
});

if (require.main === module) {
  server.listen(PORT, '0.0.0.0', () => {
    console.log('\n  📺  Philips TV Remote is running!\n');
    console.log('  On your iPhone (same Wi-Fi), open Safari and go to:');
    for (const prefix of localSubnets()) {
      for (const list of Object.values(os.networkInterfaces())) {
        for (const n of list || []) {
          if (n.family === 'IPv4' && !n.internal && n.address.startsWith(prefix + '.')) {
            console.log(`     http://${n.address}:${PORT}`);
          }
        }
      }
    }
    console.log('\n  Then tap Share → "Add to Home Screen" to install it like an app.\n');
    if (config.ip) console.log(`  Connected TV: ${config.name || 'Philips TV'} (${config.ip})\n`);
  });
}

module.exports = { server, pairingSignature, parseDigestChallenge, digestHeader };
