"use strict";
// Installs everything a version needs: client jar, libraries, natives, assets and log config.
const fs = require("fs");
const fsp = fs.promises;
const path = require("path");
const { download, fileOk, pool } = require("./net");
const { loadVersion, resolveLibraries } = require("./versions");
const { currentPlatform } = require("./platform");
const zip = require("./zip");

const RESOURCES_URL = "https://resources.download.minecraft.net/";
const NATIVE_EXT = /\.(so|dll|dylib|jnilib)$/i;

function paths(root, version, instanceDir) {
  // Modded profiles share their vanilla version's folder, so mods, packs and worlds live in one place.
  const gameDir = instanceDir || path.join(root, "instances", version.jar);
  return {
    root,
    gameDir,
    librariesDir: path.join(root, "libraries"),
    assetsDir: path.join(root, "assets"),
    clientJar: path.join(root, "versions", version.jar, `${version.jar}.jar`),
    nativesDir: path.join(root, "versions", version.id, "natives"),
  };
}

async function installLibraries(libs, p, onProgress) {
  let done = 0;
  await pool(libs, 12, async (lib) => {
    await download(lib.url, path.join(p.librariesDir, lib.path), { sha1: lib.sha1, size: lib.size });
    onProgress({ stage: "Libraries", done: ++done, total: libs.length });
  });

  // Extract natives into a per-version folder that becomes java.library.path.
  await fsp.mkdir(p.nativesDir, { recursive: true });
  for (const lib of libs.filter((l) => l.native)) {
    const buf = await fsp.readFile(path.join(p.librariesDir, lib.path));
    const exclude = lib.extract?.exclude || ["META-INF/"];
    const files = zip.extract(buf, (name) => {
      if (exclude.some((ex) => name.startsWith(ex))) return false;
      // Modern natives jars also contain classes and metadata; only take the binaries.
      return lib.classpath ? NATIVE_EXT.test(name) : true;
    });
    for (const f of files) {
      // Modern LWJGL jars nest binaries (linux/x64/org/lwjgl/liblwjgl.so); flatten those.
      const rel = lib.classpath ? path.basename(f.name) : f.name;
      const dest = path.join(p.nativesDir, rel);
      if (!dest.startsWith(p.nativesDir + path.sep)) continue; // zip-slip guard
      await fsp.mkdir(path.dirname(dest), { recursive: true });
      await fsp.writeFile(dest, f.data);
    }
  }
}

/** Downloads the asset index + objects. Returns { indexId, gameAssets } for argument substitution. */
async function installAssets(version, p, onProgress) {
  const idx = version.assetIndex;
  if (!idx) return { indexId: "legacy", gameAssets: p.assetsDir };
  const indexFile = path.join(p.assetsDir, "indexes", `${idx.id}.json`);
  await download(idx.url, indexFile, { sha1: idx.sha1, size: idx.size });
  const index = JSON.parse(await fsp.readFile(indexFile, "utf8"));
  const objects = Object.entries(index.objects);

  let done = 0;
  await pool(objects, 24, async ([, obj]) => {
    const sub = `${obj.hash.slice(0, 2)}/${obj.hash}`;
    await download(RESOURCES_URL + sub, path.join(p.assetsDir, "objects", sub), {
      sha1: obj.hash,
      size: obj.size,
      quick: true,
    });
    onProgress({ stage: "Assets", done: ++done, total: objects.length });
  });

  // Old versions (<=1.7.2) read assets by file name instead of by hash.
  let gameAssets = p.assetsDir;
  if (index.map_to_resources || index.virtual) {
    gameAssets = index.map_to_resources ? path.join(p.gameDir, "resources") : path.join(p.assetsDir, "virtual", idx.id);
    for (const [name, obj] of objects) {
      const dest = path.join(gameAssets, name);
      if (await fileOk(dest, { size: obj.size, quick: true })) continue;
      await fsp.mkdir(path.dirname(dest), { recursive: true });
      await fsp.copyFile(path.join(p.assetsDir, "objects", obj.hash.slice(0, 2), obj.hash), dest);
    }
  }
  return { indexId: idx.id, gameAssets };
}

async function installLogging(version, p) {
  const cfg = version.logging?.client;
  if (!cfg?.file?.url) return null;
  const file = path.join(p.assetsDir, "log_configs", cfg.file.id);
  await download(cfg.file.url, file, { sha1: cfg.file.sha1, size: cfg.file.size });
  return cfg.argument.replace("${path}", file);
}

/**
 * Installs version `id` under `root`. Returns everything the launcher needs to start it.
 */
async function install(root, id, { instanceDir, plat = currentPlatform(), onProgress = () => {} } = {}) {
  onProgress({ stage: "Version info", done: 0, total: 1 });
  const version = await loadVersion(root, id);
  const p = paths(root, version, instanceDir);
  await fsp.mkdir(p.gameDir, { recursive: true });

  const client = version.downloads?.client;
  if (client) {
    onProgress({ stage: "Client jar", done: 0, total: 1 });
    await download(client.url, p.clientJar, { sha1: client.sha1, size: client.size });
  } else if (!fs.existsSync(p.clientJar)) {
    throw new Error(`Version ${id} has no client download and ${p.clientJar} is missing`);
  }

  const libs = resolveLibraries(version, plat);
  await installLibraries(libs, p, onProgress);
  const assets = await installAssets(version, p, onProgress);
  const loggingArg = await installLogging(version, p);
  onProgress({ stage: "Ready", done: 1, total: 1 });

  return { version, paths: p, libraries: libs, assets, loggingArg };
}

module.exports = { install, paths };
