"use strict";
// Local web UI for the launcher. Binds to 127.0.0.1 only.
const http = require("http");
const fs = require("fs");
const path = require("path");
const { DEFAULT_ROOT, listVersions, play, instanceDir, installContent, modrinth } = require("./src");

const MAX_UPLOAD = 256 * 1024 * 1024;

function start({ root = DEFAULT_ROOT, port = 25580 } = {}) {
  const clients = new Set();
  const games = new Map(); // pid -> { id, username }
  let busy = false;

  const broadcast = (event, data) => {
    const msg = `event: ${event}\ndata: ${JSON.stringify(data)}\n\n`;
    for (const res of clients) res.write(msg);
  };
  const log = (line) => broadcast("log", line);
  const status = () => ({ busy, games: [...games.entries()].map(([pid, g]) => ({ pid, ...g })) });

  const send = (res, code, body, type = "application/json") => {
    res.writeHead(code, { "Content-Type": type });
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

  const server = http.createServer(async (req, res) => {
    const url = new URL(req.url, "http://localhost");
    const q = Object.fromEntries(url.searchParams);
    try {
      // ---- Mods, resource packs and shaders ----
      if (req.method === "GET" && url.pathname === "/api/modrinth/search") {
        return send(res, 200, await modrinth.search({ query: q.q || "", type: q.type || "mod", gameVersion: q.gameVersion, offset: q.offset }));
      }
      if (req.method === "GET" && url.pathname === "/api/content") {
        return send(res, 200, { dir: instanceDir(root, q.version), items: await modrinth.listContent(instanceDir(root, q.version)) });
      }
      if (req.method === "POST" && url.pathname === "/api/content/install") {
        const body = await readBody(req);
        const result = await installContent(root, String(body.version), String(body.projectId), String(body.type || "mod"));
        log(`[kitsune] Installed ${result.installed.map((i) => i.title).join(", ")} for ${result.gameVersion}`);
        return send(res, 200, result);
      }
      if (req.method === "POST" && url.pathname === "/api/content/remove") {
        const body = await readBody(req);
        await modrinth.removeContent(instanceDir(root, String(body.version)), String(body.type), String(body.file));
        return send(res, 200, { ok: true });
      }
      if (req.method === "POST" && url.pathname === "/api/content/toggle") {
        const body = await readBody(req);
        const file = await modrinth.toggleContent(instanceDir(root, String(body.version)), String(body.type), String(body.file));
        return send(res, 200, { ok: true, file });
      }
      if (req.method === "POST" && url.pathname === "/api/content/upload") {
        const data = await readRaw(req);
        const name = await modrinth.addLocalFile(instanceDir(root, q.version), q.type, q.name, data);
        log(`[kitsune] Added ${name}`);
        return send(res, 200, { ok: true, file: name });
      }

      if (req.method === "GET" && url.pathname === "/") {
        return send(res, 200, fs.readFileSync(path.join(__dirname, "public", "index.html")), "text/html; charset=utf-8");
      }
      if (req.method === "GET" && url.pathname === "/api/versions") {
        return send(res, 200, await listVersions(root));
      }
      if (req.method === "GET" && url.pathname === "/api/status") return send(res, 200, status());
      if (req.method === "GET" && url.pathname === "/api/events") {
        res.writeHead(200, { "Content-Type": "text/event-stream", "Cache-Control": "no-cache", Connection: "keep-alive" });
        res.write(`event: status\ndata: ${JSON.stringify(status())}\n\n`);
        clients.add(res);
        req.on("close", () => clients.delete(res));
        return;
      }
      if (req.method === "POST" && url.pathname === "/api/play") {
        if (busy) return send(res, 409, { error: "Already installing a version, please wait." });
        const body = await readBody(req);
        busy = true;
        broadcast("status", status());
        send(res, 202, { ok: true });
        try {
          const { id, child } = await play(String(body.version || "latest"), {
            root,
            username: body.username,
            memory: /^\d+[MG]$/i.test(body.memory || "") ? body.memory : "2G",
            width: Number(body.width) || undefined,
            height: Number(body.height) || undefined,
            onProgress: (p) => broadcast("progress", p),
            onLog: log,
          });
          games.set(child.pid, { id, username: body.username || "Player" });
          child.on("error", (e) => log(`[launcher] Failed to start Java: ${e.message}`));
          child.on("exit", (code) => {
            games.delete(child.pid);
            log(`[launcher] Minecraft ${id} exited with code ${code}`);
            broadcast("status", status());
          });
        } catch (e) {
          broadcast("error", e.message);
        } finally {
          busy = false;
          broadcast("status", status());
        }
        return;
      }
      send(res, 404, { error: "Not found" });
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
