#!/usr/bin/env node
"use strict";
// Deal Finder GUI: starts a local web app on http://localhost:3777 and opens it in your browser.
// Only listens on 127.0.0.1, so nothing is exposed to your network.
const http = require("http");
const fs = require("fs");
const path = require("path");
const { exec } = require("child_process");
const { loadEnv, saveEnv, keyStatus } = require("./src/env");
const { findDeals } = require("./src/finder");

loadEnv();

const PORT = Number(process.env.PORT) || 3777;
const HOST = "127.0.0.1";
const PUBLIC = path.join(__dirname, "public");
const ALLOWED_HOSTS = new Set([`localhost:${PORT}`, `127.0.0.1:${PORT}`]);

function send(res, status, body, type = "application/json") {
  res.writeHead(status, { "content-type": type, "cache-control": "no-store", "x-content-type-options": "nosniff" });
  res.end(type === "application/json" ? JSON.stringify(body) : body);
}

function readBody(req) {
  return new Promise((resolve, reject) => {
    let data = "";
    req.on("data", (c) => { data += c; if (data.length > 1e5) req.destroy(); });
    req.on("end", () => { try { resolve(JSON.parse(data || "{}")); } catch (e) { reject(e); } });
    req.on("error", reject);
  });
}

async function handleSearch(req, res, url) {
  const p = url.searchParams;
  const query = (p.get("q") || "").trim().slice(0, 200);
  if (!query) return send(res, 400, { error: "Type a product to search for." });

  res.writeHead(200, { "content-type": "text/event-stream", "cache-control": "no-store", connection: "keep-alive" });
  const event = (name, data) => res.write(`event: ${name}\ndata: ${JSON.stringify(data)}\n\n`);
  let closed = false;
  req.on("close", () => { closed = true; });

  try {
    const result = await findDeals(query, {
      demo: p.get("demo") === "1",
      offline: p.get("offline") === "1",
      newOnly: p.get("new") === "1",
      coupons: p.get("coupons") !== "0",
      maxPrice: parseFloat(p.get("max")) || undefined,
      minTrust: p.has("minTrust") ? Number(p.get("minTrust")) : undefined,
      top: Math.min(20, Number(p.get("top")) || 8),
      country: p.get("country") || undefined,
      onProgress: (m) => !closed && event("progress", m),
    });
    if (!closed) event("result", result);
  } catch (e) {
    if (!closed) event("failure", e.message);
  }
  res.end();
}

const server = http.createServer(async (req, res) => {
  // Block DNS-rebinding / other websites talking to this local app.
  if (!ALLOWED_HOSTS.has(req.headers.host)) return send(res, 403, { error: "forbidden" });
  const origin = req.headers.origin;
  if (origin && !ALLOWED_HOSTS.has(origin.replace(/^https?:\/\//, ""))) return send(res, 403, { error: "forbidden" });

  const url = new URL(req.url, `http://${req.headers.host}`);
  try {
    if (req.method === "GET" && url.pathname === "/api/search") return handleSearch(req, res, url);
    if (req.method === "GET" && url.pathname === "/api/settings") return send(res, 200, keyStatus());
    if (req.method === "POST" && url.pathname === "/api/settings") {
      saveEnv(await readBody(req));
      return send(res, 200, keyStatus());
    }
    if (req.method === "GET" && (url.pathname === "/" || url.pathname === "/index.html")) {
      return send(res, 200, fs.readFileSync(path.join(PUBLIC, "index.html")), "text/html; charset=utf-8");
    }
    send(res, 404, { error: "not found" });
  } catch (e) {
    send(res, 500, { error: e.message });
  }
});

function openBrowser(link) {
  const cmd = process.platform === "win32" ? `start "" "${link}"` : process.platform === "darwin" ? `open "${link}"` : `xdg-open "${link}"`;
  exec(cmd, () => {});
}

server.on("error", (e) => {
  if (e.code === "EADDRINUSE") {
    console.log(`Deal Finder is already running – opening http://localhost:${PORT}`);
    openBrowser(`http://localhost:${PORT}`);
    setTimeout(() => process.exit(0), 500);
  } else {
    console.error(e.message);
    process.exit(1);
  }
});

server.listen(PORT, HOST, () => {
  const link = `http://localhost:${PORT}`;
  console.log(`\n  🔎 Deal Finder is running at ${link}\n  Keep this window open while you use it. Press Ctrl+C to quit.\n`);
  if (!process.argv.includes("--no-open")) openBrowser(link);
});
