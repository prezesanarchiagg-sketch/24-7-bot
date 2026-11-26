"use strict";
// Version manifest, version JSON loading (incl. inheritsFrom for modded profiles) and library resolution.
const fs = require("fs");
const fsp = fs.promises;
const path = require("path");
const { getJson, download } = require("./net");
const { rulesAllow, currentPlatform } = require("./platform");

const MANIFEST_URL = "https://piston-meta.mojang.com/mc/game/version_manifest_v2.json";
const LIBRARIES_URL = "https://libraries.minecraft.net/";

let manifestCache = null;

async function getManifest(root, { refresh = false } = {}) {
  if (manifestCache && !refresh) return manifestCache;
  const cacheFile = path.join(root, "version_manifest_v2.json");
  try {
    manifestCache = await getJson(MANIFEST_URL, 2);
    await fsp.mkdir(root, { recursive: true });
    await fsp.writeFile(cacheFile, JSON.stringify(manifestCache));
  } catch (e) {
    // Offline: fall back to the last manifest we saw.
    try {
      manifestCache = JSON.parse(await fsp.readFile(cacheFile, "utf8"));
    } catch {
      throw new Error(`Could not fetch the version manifest (${e.message})`);
    }
  }
  return manifestCache;
}

/** Local profiles (e.g. made by the Fabric/Forge/Quilt installers) living in versions/<id>/<id>.json */
async function listLocalVersions(root) {
  const dir = path.join(root, "versions");
  let names = [];
  try {
    names = await fsp.readdir(dir);
  } catch {
    return [];
  }
  const out = [];
  for (const id of names) {
    const file = path.join(dir, id, `${id}.json`);
    try {
      const json = JSON.parse(await fsp.readFile(file, "utf8"));
      out.push({ id, type: json.type || "custom", releaseTime: json.releaseTime, inheritsFrom: json.inheritsFrom });
    } catch {
      /* not a version folder */
    }
  }
  return out;
}

function resolveAlias(manifest, id) {
  if (id === "latest" || id === "latest-release") return manifest.latest.release;
  if (id === "latest-snapshot") return manifest.latest.snapshot;
  return id;
}

/** Folder-safe version id check (ids become directory names). */
function safeId(id) {
  return typeof id === "string" && /^[A-Za-z0-9._+\- ]{1,100}$/.test(id) && !id.includes("..");
}

/** Follows inheritsFrom of local profiles back to the vanilla version id (e.g. fabric-loader-x-1.21 -> 1.21). */
function baseVersion(root, id) {
  for (let i = 0; i < 6; i++) {
    let json;
    try {
      json = JSON.parse(fs.readFileSync(path.join(root, "versions", id, `${id}.json`), "utf8"));
    } catch {
      return id;
    }
    if (!json.inheritsFrom) return json.jar || id;
    id = json.inheritsFrom;
  }
  return id;
}

function mergeVersion(child, parent) {
  const merged = { ...parent, ...child };
  merged.libraries = [...(child.libraries || []), ...(parent.libraries || [])];
  if (parent.arguments || child.arguments) {
    merged.arguments = {
      game: [...(parent.arguments?.game || []), ...(child.arguments?.game || [])],
      jvm: [...(parent.arguments?.jvm || []), ...(child.arguments?.jvm || [])],
    };
  }
  merged.minecraftArguments = child.minecraftArguments || parent.minecraftArguments;
  merged.jar = child.jar || parent.jar || parent.id;
  delete merged.inheritsFrom;
  return merged;
}

/** Loads a version JSON (downloading it if it's an official version) and resolves inheritance. */
async function loadVersion(root, id, depth = 0) {
  if (depth > 5) throw new Error("inheritsFrom chain too deep");
  const file = path.join(root, "versions", id, `${id}.json`);
  const manifest = await getManifest(root).catch(() => null);
  const entry = manifest?.versions.find((v) => v.id === id);
  if (entry) {
    await download(entry.url, file, { sha1: entry.sha1 });
  } else if (!fs.existsSync(file)) {
    throw new Error(`Unknown version "${id}". Run "list" to see every available version.`);
  }
  const json = JSON.parse(await fsp.readFile(file, "utf8"));
  if (!json.inheritsFrom) return { ...json, jar: json.jar || json.id };
  const parent = await loadVersion(root, json.inheritsFrom, depth + 1);
  return mergeVersion(json, parent);
}

/** "group:artifact:version[:classifier][@ext]" -> "group/path/artifact/version/artifact-version[-classifier].ext" */
function mavenPath(name) {
  let ext = "jar";
  const at = name.indexOf("@");
  if (at >= 0) {
    ext = name.slice(at + 1);
    name = name.slice(0, at);
  }
  const [group, artifact, version, classifier] = name.split(":");
  const file = `${artifact}-${version}${classifier ? `-${classifier}` : ""}.${ext}`;
  return [...group.split("."), artifact, version, file].join("/");
}

function joinUrl(base, p) {
  return base.replace(/\/?$/, "/") + p;
}

/**
 * Resolves the libraries that apply on this platform.
 * Returns [{key, path, url, sha1, size, classpath, native, extract}] with duplicates removed (first wins,
 * so a modded profile's newer library overrides the vanilla one it inherits).
 */
function resolveLibraries(version, plat = currentPlatform()) {
  const out = [];
  const seen = new Set();
  const push = (item) => {
    if (seen.has(item.key)) return;
    seen.add(item.key);
    out.push(item);
  };

  for (const lib of version.libraries || []) {
    if (!rulesAllow(lib.rules, {}, plat)) continue;
    const [group, artifact, , classifier] = lib.name.split("@")[0].split(":");
    const base = `${group}:${artifact}`;
    // Since 1.19 natives are ordinary libraries named "...:natives-<os>"; LWJGL loads them from the
    // classpath, but we also extract them so java.library.path works.
    const modernNative = Boolean(classifier && classifier.startsWith("natives-"));

    const art = lib.downloads?.artifact;
    if (art) {
      push({
        key: `${base}:${classifier || ""}`,
        path: art.path || mavenPath(lib.name),
        url: art.url,
        sha1: art.sha1,
        size: art.size,
        classpath: true,
        native: modernNative,
      });
    } else if (!lib.downloads && !lib.natives) {
      const p = mavenPath(lib.name);
      push({ key: `${base}:${classifier || ""}`, path: p, url: joinUrl(lib.url || LIBRARIES_URL, p), classpath: true, native: modernNative });
    }

    // Pre-1.19 style natives: a classifier jar per OS that must be extracted.
    if (lib.natives && lib.natives[plat.os]) {
      const cls = lib.natives[plat.os].replace("${arch}", plat.arch === "ia32" ? "32" : "64");
      const d = lib.downloads?.classifiers?.[cls];
      const p = d?.path || mavenPath(`${lib.name}:${cls}`);
      push({
        key: `${base}:${cls}`,
        path: p,
        url: d ? d.url : joinUrl(lib.url || LIBRARIES_URL, p),
        sha1: d?.sha1,
        size: d?.size,
        classpath: false,
        native: true,
        extract: lib.extract,
      });
    }
  }
  return out;
}

module.exports = {
  MANIFEST_URL,
  getManifest,
  listLocalVersions,
  resolveAlias,
  safeId,
  baseVersion,
  loadVersion,
  mergeVersion,
  mavenPath,
  resolveLibraries,
};
