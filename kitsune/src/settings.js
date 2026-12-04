"use strict";
// Launcher settings (memory, window size, Microsoft client ID, last server...).
const fs = require("fs");
const path = require("path");
const { writeAtomic } = require("./net");

const DEFAULTS = { msClientId: "", memory: "2G", width: 0, height: 0, lastServer: "", lastWorld: "", javaPath: "" };

function load(root) {
  try {
    return { ...DEFAULTS, ...JSON.parse(fs.readFileSync(path.join(root, "settings.json"), "utf8")) };
  } catch {
    return { ...DEFAULTS };
  }
}

async function save(root, changes) {
  const s = { ...load(root) };
  if (changes.msClientId != null) {
    const id = String(changes.msClientId).trim();
    if (id && !/^[0-9a-fA-F-]{36}$/.test(id)) throw new Error("A Microsoft client ID looks like 00000000-0000-0000-0000-000000000000");
    s.msClientId = id;
  }
  if (changes.memory != null && /^\d{1,2}G$|^\d{3,5}M$/i.test(changes.memory)) s.memory = changes.memory.toUpperCase();
  for (const k of ["width", "height"]) if (changes[k] != null) s[k] = Math.max(0, Math.min(7680, Number(changes[k]) || 0));
  if (changes.lastServer != null) s.lastServer = String(changes.lastServer).slice(0, 255);
  if (changes.lastWorld != null) s.lastWorld = String(changes.lastWorld).slice(0, 100);
  if (changes.javaPath != null) s.javaPath = String(changes.javaPath).slice(0, 500);
  await writeAtomic(path.join(root, "settings.json"), JSON.stringify(s, null, 2));
  return s;
}

module.exports = { load, save, DEFAULTS };
