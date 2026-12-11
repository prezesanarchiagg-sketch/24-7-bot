/*
 * End-to-end test against a fake Philips Android TV (API v6, HTTPS + digest auth).
 * Run: npm test   (needs `openssl` to make a throwaway certificate)
 */
'use strict';
const assert = require('assert');
const crypto = require('crypto');
const fs = require('fs');
const https = require('https');
const os = require('os');
const path = require('path');
const { execFileSync } = require('child_process');

const tmp = fs.mkdtempSync(path.join(os.tmpdir(), 'tvtest-'));
process.env.TV_HTTPS_PORT = '21926';
process.env.TV_HTTP_PORT = '21925';
process.env.CONFIG_FILE = path.join(tmp, 'config.json');
const { server, pairingSignature, parseDigestChallenge } = require('../server');

// ---- fake TV ----
execFileSync('openssl', ['req', '-x509', '-newkey', 'rsa:2048', '-nodes', '-days', '1', '-subj', '/CN=tv',
  '-keyout', path.join(tmp, 'k.pem'), '-out', path.join(tmp, 'c.pem')], { stdio: 'ignore' });

const md5 = (s) => crypto.createHash('md5').update(s).digest('hex');
const tvState = { pin: '4321', authKey: 'secretkey123', deviceId: null, paired: false, keys: [], volume: { min: 0, max: 60, current: 12, muted: false }, launched: null };
const NONCE = 'abcdef0123';

function checkDigest(req, user, pass) {
  const h = req.headers.authorization;
  if (!h) return false;
  const c = parseDigestChallenge(h);
  if (c.username !== user) return false;
  const ha1 = md5(`${user}:XTV:${pass}`);
  const ha2 = md5(`${req.method}:${c.uri}`);
  return c.response === md5(`${ha1}:${NONCE}:${c.nc}:${c.cnonce}:${c.qop}:${ha2}`);
}

const fakeTv = https.createServer({ key: fs.readFileSync(path.join(tmp, 'k.pem')), cert: fs.readFileSync(path.join(tmp, 'c.pem')) }, (req, res) => {
  let body = '';
  req.on('data', (c) => (body += c));
  req.on('end', () => {
    const json = body ? JSON.parse(body) : null;
    const send = (o, s = 200) => { res.writeHead(s, { 'Content-Type': 'application/json' }); res.end(JSON.stringify(o)); };
    const challenge = () => { res.writeHead(401, { 'WWW-Authenticate': `Digest realm="XTV", qop="auth,auth-int", nonce="${NONCE}", opaque="op"` }); res.end(); };

    if (req.url === '/6/system') return send({ name: 'Living Room TV', api_version: { Major: 6 }, featuring: { systemfeatures: { pairing_type: 'digest_auth_pairing' } } });
    if (req.url === '/6/pair/request') {
      tvState.deviceId = json.device.id;
      return send({ error_id: 'SUCCESS', auth_key: tvState.authKey, timestamp: 1700000000, timeout: 60 });
    }
    if (req.url === '/6/pair/grant') {
      if (!checkDigest(req, tvState.deviceId, tvState.authKey)) return challenge();
      if (json.auth.pin !== tvState.pin) return send({ error_id: 'INVALID_PIN' });
      assert.strictEqual(json.auth.auth_signature, pairingSignature(1700000000, tvState.pin));
      tvState.paired = true;
      return send({ error_id: 'SUCCESS' });
    }
    if (!tvState.paired || !checkDigest(req, tvState.deviceId, tvState.authKey)) return challenge();
    if (req.url === '/6/input/key') { tvState.keys.push(json.key || json.unicode); return send({}); }
    if (req.url === '/6/audio/volume') { if (json) Object.assign(tvState.volume, json); return send(tvState.volume); }
    if (req.url === '/6/applications') return send({ applications: [{ id: 'nflx', label: 'Netflix', intent: { component: { packageName: 'com.netflix' } } }] });
    if (req.url === '/6/activities/launch') { tvState.launched = json.intent; return send({}); }
    if (req.url === '/6/powerstate') return send({ powerstate: 'On' });
    send({ error: 'nope' }, 404);
  });
});

async function call(method, p, body) {
  const res = await fetch(`http://127.0.0.1:${server.address().port}${p}`, { method, headers: { 'Content-Type': 'application/json' }, body: body && JSON.stringify(body) });
  return { status: res.status, data: await res.json() };
}

(async () => {
  await new Promise((r) => fakeTv.listen(21926, '127.0.0.1', r));
  await new Promise((r) => server.listen(0, '127.0.0.1', r));
  try {
    let r = await call('POST', '/api/setup', { ip: '127.0.0.1' });
    assert.deepStrictEqual(r.data, { needsPin: true, name: 'Living Room TV' });

    r = await call('POST', '/api/pair', { pin: '0000' });
    assert.strictEqual(r.status, 400, 'wrong PIN rejected');

    r = await call('POST', '/api/setup', { ip: '127.0.0.1' });
    r = await call('POST', '/api/pair', { pin: '4321' });
    assert.deepStrictEqual(r.data, { ok: true });

    for (const key of ['VolumeUp', 'Confirm', 'Home']) assert.strictEqual((await call('POST', '/api/key', { key })).status, 200);
    await call('POST', '/api/text', { text: 'hi' });
    assert.deepStrictEqual(tvState.keys, ['VolumeUp', 'Confirm', 'Home', 'h', 'i']);

    r = await call('POST', '/api/volume', { current: 30 });
    assert.strictEqual(tvState.volume.current, 30);

    r = await call('GET', '/api/apps');
    assert.deepStrictEqual(r.data.apps, [{ id: 'nflx', label: 'Netflix' }]);
    await call('POST', '/api/launch', { id: 'nflx' });
    assert.strictEqual(tvState.launched.component.packageName, 'com.netflix');

    r = await call('POST', '/api/power');
    assert.strictEqual(tvState.keys.at(-1), 'Standby');

    r = await call('GET', '/api/state');
    assert.strictEqual(r.data.tv.name, 'Living Room TV');
    console.log('✅ All tests passed');
  } finally {
    server.close(); fakeTv.close();
    fs.rmSync(tmp, { recursive: true, force: true });
  }
})().catch((e) => { console.error('❌', e); process.exit(1); });
