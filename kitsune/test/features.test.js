"use strict";
const test = require("node:test");
const assert = require("node:assert");
const fs = require("fs");
const os = require("os");
const net = require("net");
const path = require("path");

const accountsMod = require("../src/accounts");
const { AccountStore, startDeviceCode, pollDeviceCode, MS_BASE, XBL_AUTH, XSTS_AUTH, MC_LOGIN, MC_PROFILE } = accountsMod;
const { ping, varint, readVarint } = require("../src/ping");
const { Friends } = require("../src/friends");
const visuals = require("../src/visuals");
const settings = require("../src/settings");
const { buildArgs, offlineUuid } = require("../src/launch");

const tmp = () => fs.mkdtempSync(path.join(os.tmpdir(), "kitsune-f-"));
const LINUX = { os: "linux", arch: "x64", release: "6.1" };
const CLIENT_ID = "11111111-2222-3333-4444-555555555555";

function fakeMicrosoft({ xerr, ownsGame = true } = {}) {
  const calls = [];
  let polls = 0;
  const real = global.fetch;
  global.fetch = async (url, opts = {}) => {
    url = String(url);
    const body = opts.body instanceof URLSearchParams ? Object.fromEntries(opts.body) : opts.body ? JSON.parse(opts.body) : null;
    calls.push({ url, body, headers: opts.headers });
    const json = (status, d) => new Response(JSON.stringify(d), { status });
    if (url === `${MS_BASE}/devicecode`) {
      return json(200, { device_code: "DEV", user_code: "ABCD-1234", verification_uri: "https://microsoft.com/link", expires_in: 900, interval: 0 });
    }
    if (url === `${MS_BASE}/token` && body.grant_type.endsWith("device_code")) {
      return ++polls < 3 ? json(400, { error: "authorization_pending" }) : json(200, { access_token: "MS1", refresh_token: "R1" });
    }
    if (url === `${MS_BASE}/token` && body.grant_type === "refresh_token") return json(200, { access_token: "MS2", refresh_token: "R2" });
    if (url === XBL_AUTH) return json(200, { Token: `XBL-${body.Properties.RpsTicket}`, DisplayClaims: { xui: [{ uhs: "UHS" }] } });
    if (url === XSTS_AUTH) return xerr ? json(401, { XErr: xerr }) : json(200, { Token: "XSTS" });
    if (url === MC_LOGIN) return json(200, { access_token: `MC-${body.identityToken}`, expires_in: 86400 });
    if (url === MC_PROFILE) return ownsGame ? json(200, { id: "0123456789abcdef0123456789abcdef", name: "RealSteve" }) : json(404, {});
    return json(404, {});
  };
  return { calls, restore: () => (global.fetch = real) };
}

test("offline accounts", async (t) => {
  const root = tmp();
  t.after(() => fs.rmSync(root, { recursive: true, force: true }));
  const store = new AccountStore(root);
  await assert.rejects(store.addOffline("x"), /3-16/);
  const a = await store.addOffline("Kit_Sune");
  await store.addOffline("kit_sune"); // same name, no duplicate
  assert.equal(store.list().accounts.length, 1);
  const cred = await new AccountStore(root).credentials();
  assert.deepEqual(cred, { name: "Kit_Sune", uuid: offlineUuid("Kit_Sune").replace(/-/g, ""), token: "0", type: "legacy" });
  if (process.platform !== "win32") assert.equal(fs.statSync(path.join(root, "accounts.json")).mode & 0o777, 0o600);
  await store.remove(a.id);
  assert.equal(await store.credentials(), null);
});

test("Microsoft device-code sign-in, Xbox chain and token refresh", async (t) => {
  const ms = fakeMicrosoft();
  t.after(ms.restore);
  const root = tmp();
  t.after(() => fs.rmSync(root, { recursive: true, force: true }));
  await assert.rejects(startDeviceCode(""), /client ID/);

  const device = await startDeviceCode(CLIENT_ID);
  assert.equal(device.user_code, "ABCD-1234");
  const tokens = await pollDeviceCode(CLIENT_ID, device);
  assert.equal(tokens.access_token, "MS1");

  const store = new AccountStore(root);
  await store.addOffline("Backup");
  const acc = await store.addMicrosoft(CLIENT_ID, tokens);
  assert.equal(acc.name, "RealSteve");
  assert.equal(store.list().selected, acc.id, "new account becomes selected");
  assert.ok(!JSON.stringify(store.list()).includes("R1"), "list() never exposes tokens");
  const xblCall = ms.calls.find((c) => c.url === XBL_AUTH);
  assert.equal(xblCall.body.Properties.RpsTicket, "d=MS1");
  assert.equal(ms.calls.find((c) => c.url === MC_LOGIN).body.identityToken, "XBL3.0 x=UHS;XSTS");

  let cred = await store.credentials();
  assert.deepEqual(cred, { name: "RealSteve", uuid: "0123456789abcdef0123456789abcdef", token: "MC-XBL3.0 x=UHS;XSTS", type: "msa" });
  // Expired token -> refresh with the stored refresh token.
  store.get(acc.id).mcTokenExpires = Date.now();
  cred = await store.credentials();
  assert.ok(ms.calls.some((c) => c.body?.refresh_token === "R1"));
  assert.equal(store.get(acc.id).msRefreshToken, "R2");
});

test("Microsoft sign-in explains Xbox and ownership errors", async (t) => {
  let ms = fakeMicrosoft({ xerr: 2148916233 });
  await assert.rejects(accountsMod.minecraftFromMicrosoft("MS"), /no Xbox profile/);
  ms.restore();
  ms = fakeMicrosoft({ ownsGame: false });
  t.after(ms.restore);
  await assert.rejects(accountsMod.minecraftFromMicrosoft("MS"), /doesn't own Minecraft/);
});

test("launch args: premium auth and play modes", () => {
  const base = {
    paths: { gameDir: "/g", assetsDir: "/a", librariesDir: "/l", clientJar: "/c.jar", nativesDir: "/n" },
    libraries: [],
    assets: { gameAssets: "/a", indexId: "17" },
  };
  const modern = {
    ...base,
    version: {
      id: "1.21.1", mainClass: "M",
      arguments: {
        game: ["--username", "${auth_player_name}", "--accessToken", "${auth_access_token}", "--userType", "${user_type}",
          { rules: [{ action: "allow", features: { is_quick_play_multiplayer: true } }], value: ["--quickPlayMultiplayer", "${quickPlayMultiplayer}"] },
          { rules: [{ action: "allow", features: { is_quick_play_singleplayer: true } }], value: ["--quickPlaySingleplayer", "${quickPlaySingleplayer}"] }],
        jvm: ["-cp", "${classpath}"],
      },
    },
  };
  const auth = { name: "RealSteve", uuid: "abc", token: "TOKEN", type: "msa" };
  let a = buildArgs(modern, { auth, quickPlay: { type: "multiplayer", value: "play.example.net:25570" }, plat: LINUX });
  assert.deepEqual(a.slice(a.indexOf("--username"), a.indexOf("--username") + 6), ["--username", "RealSteve", "--accessToken", "TOKEN", "--userType", "msa"]);
  assert.equal(a[a.indexOf("--quickPlayMultiplayer") + 1], "play.example.net:25570");
  assert.ok(!a.includes("--quickPlaySingleplayer") && !a.includes("--server"));
  a = buildArgs(modern, { quickPlay: { type: "singleplayer", value: "My World" }, plat: LINUX });
  assert.equal(a[a.indexOf("--quickPlaySingleplayer") + 1], "My World");

  const old = { ...base, version: { id: "1.8.9", mainClass: "M", minecraftArguments: "--username ${auth_player_name} --session ${auth_session}" } };
  a = buildArgs(old, { auth, quickPlay: { type: "multiplayer", value: "mc.example.org" }, plat: LINUX });
  assert.deepEqual(a.slice(a.indexOf("--server"), a.indexOf("--server") + 4), ["--server", "mc.example.org", "--port", "25565"]);
  assert.equal(a[a.indexOf("--session") + 1], "token:TOKEN:abc");
});

/** Tiny fake Minecraft server that answers the status ping. */
function fakeMcServer(status) {
  return new Promise((resolve) => {
    const srv = net.createServer((sock) => {
      let buf = Buffer.alloc(0);
      sock.on("data", (d) => {
        buf = Buffer.concat([buf, d]);
        // Wait for handshake + status request, then answer.
        const first = readVarint(buf, 0);
        if (!first || buf.length < first.size + first.value + 2) return;
        const json = Buffer.from(JSON.stringify(status));
        const body = Buffer.concat([varint(0), varint(json.length), json]);
        sock.end(Buffer.concat([varint(body.length), body]));
      });
    });
    srv.listen(0, "127.0.0.1", () => resolve(srv));
  });
}

test("server ping and friend presence", async (t) => {
  const srv = await fakeMcServer({
    version: { name: "1.21.1", protocol: 767 },
    players: { online: 2, max: 20, sample: [{ name: "Foxy", id: "x" }, { name: "Other", id: "y" }] },
    description: { text: "Hello ", extra: [{ text: "§bfoxes" }] },
  });
  t.after(() => srv.close());
  const addr = `127.0.0.1:${srv.address().port}`;
  const r = await ping(addr);
  assert.equal(r.motd, "Hello foxes");
  assert.deepEqual(r.players, { online: 2, max: 20, sample: ["Foxy", "Other"] });
  await assert.rejects(ping("127.0.0.1:1", { timeout: 2000 }));

  const root = tmp();
  t.after(() => fs.rmSync(root, { recursive: true, force: true }));
  const f = new Friends(root);
  await f.add({ name: "Foxy", server: addr });
  await f.add({ name: "Sleepy", server: addr });
  await f.add({ name: "Nowhere", server: "127.0.0.1:1" });
  await f.add({ name: "Solo" });
  await assert.rejects(f.add({ name: "foxy" }), /already/);
  await assert.rejects(f.add({ name: "Bad Name!" }), /usernames/);
  const p = Object.fromEntries((await f.presence()).map((x) => [x.name, x.status]));
  assert.deepEqual(p, { Foxy: "online", Sleepy: "server-up", Nowhere: "offline", Solo: "unknown" });
  await f.remove("Solo");
  assert.equal(new Friends(root).list.length, 3);
});

test("visuals settings are clamped and written to the instance", async (t) => {
  const root = tmp();
  t.after(() => fs.rmSync(root, { recursive: true, force: true }));
  const s = visuals.sanitize({
    chinaHat: { radius: 99, color: "javascript:alert(1)", enabled: false },
    deathEffects: { style: "nuke" },
    fog: { color: "#ABCDEF", start: -5 },
    extra: "ignored",
  });
  assert.equal(s.chinaHat.radius, 1.5);
  assert.equal(s.chinaHat.color, "chroma");
  assert.equal(s.chinaHat.enabled, false);
  assert.equal(s.deathEffects.style, "souls");
  assert.equal(s.fog.color, "#ABCDEF");
  assert.equal(s.fog.start, 0);
  assert.ok(!("extra" in s));

  const inst = path.join(root, "instances", "1.21.1");
  fs.mkdirSync(path.join(inst, "mods"), { recursive: true });
  await visuals.save(root, { heat: { intensity: 0.2 } }, [inst]);
  assert.ok(!fs.existsSync(path.join(inst, "config", "kitsune-visuals.json")), "only written where the mod is installed");
  fs.writeFileSync(path.join(inst, "mods", "kitsune-visuals-1.0.0+1.21.1.jar"), "");
  await visuals.save(root, { heat: { intensity: 0.2 } }, [inst]);
  const written = JSON.parse(fs.readFileSync(path.join(inst, "config", "kitsune-visuals.json"), "utf8"));
  assert.equal(written.heat.intensity, 0.2);
  assert.equal((await visuals.load(root)).heat.intensity, 0.2);
  assert.ok(visuals.bundledJar(), "the built mod jar ships with Kitsune");
});

test("settings validation", async (t) => {
  const root = tmp();
  t.after(() => fs.rmSync(root, { recursive: true, force: true }));
  await assert.rejects(settings.save(root, { msClientId: "nope" }), /client ID/);
  const s = await settings.save(root, { msClientId: CLIENT_ID, memory: "4g", width: 99999 });
  assert.equal(s.msClientId, CLIENT_ID);
  assert.equal(s.memory, "4G");
  assert.equal(s.width, 7680);
});

test("visuals defaults match the Java mod's config fields", () => {
  const java = fs.readFileSync(path.join(__dirname, "..", "mod", "src", "main", "java", "dev", "kitsune", "visuals", "VisualsConfig.java"), "utf8");
  // Map each nested class to its field names.
  const classes = {};
  for (const m of java.matchAll(/public static final class (\w+) \{([\s\S]*?)\n    \}/g)) {
    classes[m[1]] = [...m[2].matchAll(/public (?:boolean|float|int|String) (\w+)/g)].map((x) => x[1]).sort();
  }
  const top = [...java.matchAll(/^    public (?:boolean|\w+) (\w+) = /gm)].map((x) => x[1]).sort();
  assert.deepEqual(top, Object.keys(visuals.DEFAULTS).sort());
  for (const [key, value] of Object.entries(visuals.DEFAULTS)) {
    if (typeof value !== "object") continue;
    const cls = key[0].toUpperCase() + key.slice(1);
    assert.deepEqual(classes[cls], Object.keys(value).sort(), `fields of ${cls}`);
  }
});
