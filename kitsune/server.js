"use strict";
// Kitsune's local web UI + JSON API. Binds to 127.0.0.1 only.
const http = require("http");
const fs = require("fs");
const path = require("path");
const { DEFAULT_ROOT, listVersions, play, instanceDir, installContent, modrinth, visuals } = require("./src");
const { AccountStore, startDeviceCode, pollDeviceCode } = require("./src/accounts");
const { Friends } = require("./src/friends");
const { ping } = require("./src/ping");
const settings = require("./src/settings");

const MAX_UPLOAD = 256 * 1024 * 1024;

function start({ root = DEFAULT_ROOT, port = 25580, deps = {} } = {}) {
  const accounts = deps.accounts || new AccountStore(root);
  const friends = deps.friends || new Friends(root);
  const pingFn = deps.ping || ping;
  const playFn = deps.play || play;
  const clients = new Set();
  const games = new Map(); // pid -> { id, name }
  let busy = false;
  let login = null; // { controller, user_code, verification_uri, expires_at }

  const broadcast = (event, data) => {
    const msg = `event: ${event}\ndata: ${JSON.stringify(data)}\n\n`;
    for (const res of clients) res.write(msg);
  };
  const log = (line) => broadcast("log", line);
  const status = () => ({ busy, games: [...games.entries()].map(([pid, g]) => ({ pid, ...g })) });

  const send = (res, code, body, type = "application/json") => {
    res.writeHead(code, { "Content-Type": type, "Cache-Control": "no-store" });
    res.end(type === "application/json" ? JSON.stringify(body) : body);
  };

  const readBody = (req) =>
    new Promise((resolve, reject) => {
      let data = "";
      req.on("data", (c) => {
        data += c;
        if (data.length > 1e5) req.destroy();
      });
      req.on("end", () => {
        try {
          resolve(data ? JSON.parse(data) : {});
        } catch (e) {
          reject(e);
        }
      });
    });

  const readRaw = (req) =>
    new Promise((resolve, reject) => {
      const chunks = [];
      let size = 0;
      req.on("data", (c) => {
        size += c.length;
        if (size > MAX_UPLOAD) {
          reject(new Error("File is too big (max 256 MB)"));
          req.destroy();
        } else chunks.push(c);
      });
      req.on("end", () => resolve(Buffer.concat(chunks)));
      req.on("error", reject);
    });

  const routes = {
    // ---- Static ----
    "GET /": (req, res) => send(res, 200, fs.readFileSync(path.join(__dirname, "public", "index.html")), "text/html; charset=utf-8"),

    // ---- Versions & playing ----
    "GET /api/versions": async (req, res) => send(res, 200, await listVersions(root)),
    "GET /api/status": (req, res) => send(res, 200, status()),
    "GET /api/settings": (req, res) => send(res, 200, settings.load(root)),
    "POST /api/settings": async (req, res) => send(res, 200, await settings.save(root, await readBody(req))),

    "POST /api/play": async (req, res) => {
      if (busy) return send(res, 409, { error: "Already installing a version, please wait." });
      const body = await readBody(req);
      const auth = await accounts.credentials(body.accountId);
      if (!auth) return send(res, 400, { error: "Add an account first (Accounts tab): premium or offline." });
      const mode = body.mode === "singleplayer" || body.mode === "multiplayer" ? body.mode : null;
      const target = String(body.target || "").trim();
      if (mode && !target) return send(res, 400, { error: mode === "multiplayer" ? "Enter a server address" : "Enter a world name" });
      const s = settings.load(root);
      if (mode === "multiplayer") await settings.save(root, { lastServer: target });
      if (mode === "singleplayer") await settings.save(root, { lastWorld: target });

      busy = true;
      broadcast("status", status());
      send(res, 202, { ok: true });
      try {
        const { id, child } = await playFn(String(body.version || "latest"), {
          root,
          auth,
          quickPlay: mode ? { type: mode, value: target } : null,
          memory: s.memory,
          width: s.width || undefined,
          height: s.height || undefined,
          java: s.javaPath || undefined,
          onProgress: (p) => broadcast("progress", p),
          onLog: log,
        });
        games.set(child.pid, { id, name: auth.name });
        child.on("error", (e) => log(`[kitsune] Failed to start Java: ${e.message}`));
        child.on("exit", (code) => {
          games.delete(child.pid);
          log(`[kitsune] Minecraft ${id} exited with code ${code}`);
          broadcast("status", status());
        });
      } catch (e) {
        broadcast("error", e.message);
      } finally {
        busy = false;
        broadcast("status", status());
      }
    },

    // ---- Accounts ----
    "GET /api/accounts": (req, res) => send(res, 200, { ...accounts.list(), login: login && publicLogin() }),
    "POST /api/accounts/offline": async (req, res) => {
      const { name } = await readBody(req);
      await accounts.addOffline(name);
      broadcast("accounts", accounts.list());
      send(res, 200, accounts.list());
    },
    "POST /api/accounts/select": async (req, res) => {
      await accounts.select(String((await readBody(req)).id));
      broadcast("accounts", accounts.list());
      send(res, 200, accounts.list());
    },
    "POST /api/accounts/remove": async (req, res) => {
      await accounts.remove(String((await readBody(req)).id));
      broadcast("accounts", accounts.list());
      send(res, 200, accounts.list());
    },
    "POST /api/accounts/microsoft/start": async (req, res) => {
      const clientId = settings.load(root).msClientId;
      if (login) login.controller.abort();
      const device = await startDeviceCode(clientId);
      const controller = new AbortController();
      login = { controller, user_code: device.user_code, verification_uri: device.verification_uri, expires_at: Date.now() + device.expires_in * 1000 };
      send(res, 200, publicLogin());
      (async () => {
        try {
          const tokens = await pollDeviceCode(clientId, device, { signal: controller.signal });
          const acc = await accounts.addMicrosoft(clientId, tokens);
          log(`[kitsune] Signed in as ${acc.name} (premium)`);
          broadcast("accounts", accounts.list());
          broadcast("login", { done: true, name: acc.name });
        } catch (e) {
          if (!controller.signal.aborted) broadcast("login", { error: e.message });
        } finally {
          if (login?.controller === controller) login = null;
        }
      })();
    },
    "POST /api/accounts/microsoft/cancel": (req, res) => {
      if (login) login.controller.abort();
      login = null;
      send(res, 200, { ok: true });
    },

    // ---- Friends ----
    "GET /api/friends": async (req, res) => send(res, 200, friends.list),
    "GET /api/friends/presence": async (req, res) => send(res, 200, await friends.presence()),
    "POST /api/friends/add": async (req, res) => send(res, 200, await friends.add(await readBody(req))),
    "POST /api/friends/update": async (req, res) => {
      const b = await readBody(req);
      send(res, 200, await friends.update(b.name, b));
    },
    "POST /api/friends/remove": async (req, res) => {
      await friends.remove((await readBody(req)).name);
      send(res, 200, { ok: true });
    },
    "GET /api/ping": async (req, res, q) => {
      try {
        send(res, 200, await pingFn(String(q.server || "")));
      } catch (e) {
        send(res, 200, { online: false, error: e.message });
      }
    },

    // ---- Visuals ----
    "GET /api/visuals": async (req, res) => {
      const dir = instanceDir(root, visuals.MOD_GAME_VERSION);
      send(res, 200, {
        settings: await visuals.load(root),
        defaults: visuals.DEFAULTS,
        gameVersion: visuals.MOD_GAME_VERSION,
        installed: visuals.installedIn(dir),
        bundled: Boolean(visuals.bundledJar()),
        recommended: visuals.RECOMMENDED,
      });
    },
    "POST /api/visuals": async (req, res) => {
      const saved = await visuals.save(root, await readBody(req), [instanceDir(root, visuals.MOD_GAME_VERSION)]);
      send(res, 200, saved);
    },
    "POST /api/visuals/install": async (req, res) => {
      const profileId = await visuals.install(root, instanceDir(root, visuals.MOD_GAME_VERSION));
      log(`[kitsune] Kitsune Visuals installed for ${visuals.MOD_GAME_VERSION} (play ${profileId})`);
      send(res, 200, { profileId });
    },

    // ---- Mods, resource packs and shaders ----
    "GET /api/modrinth/search": async (req, res, q) =>
      send(res, 200, await modrinth.search({ query: q.q || "", type: q.type || "mod", gameVersion: q.gameVersion, offset: q.offset })),
    "GET /api/content": async (req, res, q) =>
      send(res, 200, { dir: instanceDir(root, q.version), items: await modrinth.listContent(instanceDir(root, q.version)) }),
    "POST /api/content/install": async (req, res) => {
      const body = await readBody(req);
      const result = await installContent(root, String(body.version), String(body.projectId), String(body.type || "mod"));
      log(`[kitsune] Installed ${result.installed.map((i) => i.title).join(", ")} for ${result.gameVersion}`);
      send(res, 200, result);
    },
    "POST /api/content/remove": async (req, res) => {
      const body = await readBody(req);
      await modrinth.removeContent(instanceDir(root, String(body.version)), String(body.type), String(body.file));
      send(res, 200, { ok: true });
    },
    "POST /api/content/toggle": async (req, res) => {
      const body = await readBody(req);
      const file = await modrinth.toggleContent(instanceDir(root, String(body.version)), String(body.type), String(body.file));
      send(res, 200, { ok: true, file });
    },
    "POST /api/content/upload": async (req, res, q) => {
      const data = await readRaw(req);
      const name = await modrinth.addLocalFile(instanceDir(root, q.version), q.type, q.name, data);
      log(`[kitsune] Added ${name}`);
      send(res, 200, { ok: true, file: name });
    },
  };

  function publicLogin() {
    return { user_code: login.user_code, verification_uri: login.verification_uri, expires_at: login.expires_at };
  }

  const server = http.createServer(async (req, res) => {
    const url = new URL(req.url, "http://localhost");
    const q = Object.fromEntries(url.searchParams);
    // Only accept requests aimed at this local server (blocks DNS-rebinding pages from driving the API).
    const host = String(req.headers.host || "").replace(/:\d+$/, "");
    if (!["localhost", "127.0.0.1", "[::1]"].includes(host)) return send(res, 403, { error: "Forbidden" });
    if (req.method === "POST" && req.headers.origin && !/^http:\/\/(localhost|127\.0\.0\.1)(:\d+)?$/.test(req.headers.origin)) {
      return send(res, 403, { error: "Forbidden" });
    }

    if (req.method === "GET" && url.pathname === "/api/events") {
      res.writeHead(200, { "Content-Type": "text/event-stream", "Cache-Control": "no-cache", Connection: "keep-alive" });
      res.write(`event: status\ndata: ${JSON.stringify(status())}\n\n`);
      clients.add(res);
      req.on("close", () => clients.delete(res));
      return;
    }
    const handler = routes[`${req.method} ${url.pathname}`];
    if (!handler) return send(res, 404, { error: "Not found" });
    try {
      await handler(req, res, q);
    } catch (e) {
      if (!res.headersSent) send(res, 400, { error: e.message });
    }
  });

  server.listen(port, "127.0.0.1", () => {
    console.log(`Kitsune is running at http://localhost:${port}`);
  });
  return server;
}

module.exports = { start };

if (require.main === module) start({ port: Number(process.env.PORT) || 25580 });
