"use strict";
// Kitsune Visuals: settings for the bundled Fabric mod (China hat, jump circles, fog, death effects,
// hit sounds, heat, item animations, emotes) and installing it into an instance.
const fs = require("fs");
const fsp = fs.promises;
const path = require("path");
const { writeAtomic } = require("./net");
const { ensureFabric } = require("./fabric");
const modrinth = require("./modrinth");

const MOD_GAME_VERSION = "1.21.1";
const BUNDLED_DIR = path.join(__dirname, "..", "bundled");
const CONFIG_NAME = "kitsune-visuals.json";

const DEFAULTS = {
  enabled: true,
  chroma: { palette: "blue", speed: 1.0 },
  chinaHat: { enabled: true, showOthers: false, color: "chroma", radius: 0.65, height: 0.3, opacity: 0.45 },
  jumpCircles: { enabled: true, showOthers: true, color: "chroma", radius: 1.1, durationTicks: 18 },
  fog: { enabled: false, color: "#1b3a6b", start: 0.1, end: 0.85 },
  deathEffects: { enabled: true, style: "souls", playersOnly: false },
  hitSounds: { enabled: true, hit: "pling", kill: "orb", volume: 0.8 },
  heat: { enabled: true, onFire: true, inNether: true, intensity: 0.6 },
  animations: { enabled: true, swingSpeed: 1.0, itemX: 0, itemY: 0, itemZ: 0, itemScale: 1.0 },
  emotes: { enabled: true, thirdPerson: true },
};

// Allowed values / ranges, so the game never gets garbage from the UI.
const SCHEMA = {
  enabled: "bool",
  chroma: { palette: ["blue", "rainbow"], speed: [0.1, 5] },
  chinaHat: { enabled: "bool", showOthers: "bool", color: "color", radius: [0.2, 1.5], height: [0.05, 1], opacity: [0.05, 1] },
  jumpCircles: { enabled: "bool", showOthers: "bool", color: "color", radius: [0.3, 3], durationTicks: [4, 60] },
  fog: { enabled: "bool", color: "color", start: [0, 1], end: [0.02, 1.5] },
  deathEffects: { enabled: "bool", style: ["souls", "explosion", "hearts", "totem", "lightning"], playersOnly: "bool" },
  hitSounds: {
    enabled: "bool",
    hit: ["none", "pling", "bell", "chime", "orb", "arrow", "levelup"],
    kill: ["none", "pling", "bell", "chime", "orb", "arrow", "levelup"],
    volume: [0, 1],
  },
  heat: { enabled: "bool", onFire: "bool", inNether: "bool", intensity: [0, 1] },
  animations: { enabled: "bool", swingSpeed: [0.25, 4], itemX: [-1, 1], itemY: [-1, 1], itemZ: [-1, 1], itemScale: [0.1, 3] },
  emotes: { enabled: "bool", thirdPerson: "bool" },
};

function clean(value, rule, fallback) {
  if (rule === "bool") return typeof value === "boolean" ? value : fallback;
  if (rule === "color") return typeof value === "string" && /^(chroma|#[0-9a-fA-F]{6})$/.test(value) ? value : fallback;
  if (Array.isArray(rule) && typeof rule[0] === "number") {
    const n = Number(value);
    return Number.isFinite(n) ? Math.min(rule[1], Math.max(rule[0], n)) : fallback;
  }
  if (Array.isArray(rule)) return rule.includes(value) ? value : fallback;
  const out = {};
  for (const key of Object.keys(rule)) out[key] = clean(value?.[key], rule[key], fallback[key]);
  return out;
}

/** Merges user input over defaults, clamping every value. */
function sanitize(input) {
  return clean(input || {}, SCHEMA, DEFAULTS);
}

function settingsFile(root) {
  return path.join(root, "visuals.json");
}

async function load(root) {
  try {
    return sanitize(JSON.parse(await fsp.readFile(settingsFile(root), "utf8")));
  } catch {
    return sanitize({});
  }
}

function bundledJar() {
  try {
    const name = fs.readdirSync(BUNDLED_DIR).find((n) => /^kitsune-visuals-.*\.jar$/.test(n));
    return name ? path.join(BUNDLED_DIR, name) : null;
  } catch {
    return null;
  }
}

function installedIn(instanceDir) {
  try {
    return fs.readdirSync(path.join(instanceDir, "mods")).some((n) => /^kitsune-visuals-.*\.jar$/.test(n));
  } catch {
    return false;
  }
}

/** Writes the config the mod reads (it re-reads the file every second while the game runs). */
async function writeToInstance(instanceDir, settings) {
  await writeAtomic(path.join(instanceDir, "config", CONFIG_NAME), JSON.stringify(settings, null, 2));
}

async function save(root, input, instanceDirs = []) {
  const settings = sanitize(input);
  await writeAtomic(settingsFile(root), JSON.stringify(settings, null, 2));
  for (const dir of instanceDirs) if (installedIn(dir)) await writeToInstance(dir, settings);
  return settings;
}

/**
 * Installs Fabric + Fabric API + the Kitsune Visuals mod for Minecraft 1.21.1.
 * Returns the Fabric profile id to launch.
 */
async function install(root, instanceDir) {
  const jar = bundledJar();
  if (!jar) throw new Error("The Kitsune Visuals mod jar is missing. Build it with: cd kitsune/mod && gradle build");
  const profileId = await ensureFabric(root, MOD_GAME_VERSION);
  await modrinth.installProject("fabric-api", { type: "mod", gameVersion: MOD_GAME_VERSION, instanceDir });
  const mods = path.join(instanceDir, "mods");
  await fsp.mkdir(mods, { recursive: true });
  for (const n of await fsp.readdir(mods)) {
    if (/^kitsune-visuals-.*\.jar$/.test(n)) await fsp.rm(path.join(mods, n), { force: true });
  }
  await fsp.copyFile(jar, path.join(mods, path.basename(jar)));
  await writeToInstance(instanceDir, await load(root));
  return profileId;
}

/** Popular Modrinth projects that add more of the same kind of thing, shown as one-click installs. */
const RECOMMENDED = [
  { id: "emotecraft", type: "mod", title: "Emotecraft", why: "Emotes other players can see (they need it too)" },
  { id: "not-enough-animations", type: "mod", title: "Not Enough Animations", why: "Third-person animations for eating, maps, ladders…" },
  { id: "sound-physics-remastered", type: "mod", title: "Sound Physics Remastered", why: "Realistic echo and muffling" },
  { id: "ambientsounds", type: "mod", title: "AmbientSounds", why: "Biome ambience: wind, birds, caves" },
  { id: "visuality", type: "mod", title: "Visuality", why: "Extra particles: sparkles, hit particles, water circles" },
  { id: "particle-rain", type: "mod", title: "Particle Rain", why: "Nicer rain, snow and fog particles" },
  { id: "entity-model-features", type: "mod", title: "Entity Model Features", why: "Needed by Fresh Animations" },
  { id: "entitytexturefeatures", type: "mod", title: "Entity Texture Features", why: "Needed by Fresh Animations" },
  { id: "fresh-animations", type: "resourcepack", title: "Fresh Animations", why: "Smooth new mob animations (needs EMF + ETF)" },
];

module.exports = { DEFAULTS, MOD_GAME_VERSION, RECOMMENDED, sanitize, load, save, install, installedIn, writeToInstance, bundledJar };
