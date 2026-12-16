"use strict";
// Tiny .env loader/saver for deal-finder/.env – no dependency needed.
const fs = require("fs");
const path = require("path");

const ENV_FILE = path.join(__dirname, "..", ".env");
const KEYS = ["SERPAPI_KEY", "EBAY_CLIENT_ID", "EBAY_CLIENT_SECRET", "EBAY_MARKETPLACE", "GOOGLE_SAFE_BROWSING_KEY"];

function readEnvFile() {
  const out = {};
  if (!fs.existsSync(ENV_FILE)) return out;
  for (const line of fs.readFileSync(ENV_FILE, "utf8").split(/\r?\n/)) {
    const m = /^\s*([A-Z0-9_]+)\s*=\s*(.*?)\s*$/.exec(line);
    if (m) out[m[1]] = m[2].replace(/^["']|["']$/g, "");
  }
  return out;
}

function loadEnv() {
  for (const [k, v] of Object.entries(readEnvFile())) if (!process.env[k] && v) process.env[k] = v;
}

/** Merge `values` into .env (empty string removes a key) and apply to process.env. */
function saveEnv(values) {
  const current = readEnvFile();
  for (const k of KEYS) {
    if (!(k in values)) continue;
    const v = String(values[k] ?? "").replace(/[\r\n]/g, "").trim();
    if (v) { current[k] = v; process.env[k] = v; } else { delete current[k]; delete process.env[k]; }
  }
  const body = Object.entries(current).map(([k, v]) => `${k}=${v}`).join("\n") + "\n";
  fs.writeFileSync(ENV_FILE, body, { mode: 0o600 });
}

function keyStatus() {
  return Object.fromEntries(KEYS.map((k) => [k, Boolean(process.env[k])]));
}

module.exports = { loadEnv, saveEnv, keyStatus, KEYS };
