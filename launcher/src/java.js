"use strict";
// Downloads the exact Java runtime Mojang ships for each version (Java 8 for old versions, 17/21+ for new).
const fs = require("fs");
const fsp = fs.promises;
const path = require("path");
const { getJson, download, pool } = require("./net");
const { runtimeKey, currentPlatform } = require("./platform");

const RUNTIME_INDEX =
  "https://launchermeta.mojang.com/v1/products/java-runtime/2ec0cc96c44e5a76b9c8b7c39df7210883d12871/all.json";

function javaBinary(dir, plat) {
  if (plat.os === "windows") return path.join(dir, "bin", "javaw.exe");
  if (plat.os === "osx") return path.join(dir, "jre.bundle", "Contents", "Home", "bin", "java");
  return path.join(dir, "bin", "java");
}

/**
 * Ensures the Mojang runtime `component` (e.g. "jre-legacy", "java-runtime-delta") is installed.
 * Returns the path of the java executable, or null when Mojang has no build for this platform.
 */
async function ensureJava(root, component, { plat = currentPlatform(), onProgress = () => {} } = {}) {
  const key = runtimeKey(plat);
  const index = await getJson(RUNTIME_INDEX);
  const entry = index[key]?.[component]?.[0];
  if (!entry) return null;

  const dir = path.join(root, "runtime", component, key);
  const marker = path.join(dir, ".installed");
  const bin = javaBinary(dir, plat);
  if (fs.existsSync(marker) && (await fsp.readFile(marker, "utf8")) === entry.manifest.sha1 && fs.existsSync(bin)) {
    return bin;
  }

  const manifest = await getJson(entry.manifest.url);
  const files = Object.entries(manifest.files);
  const regular = files.filter(([, f]) => f.type === "file");
  let done = 0;

  for (const [p, f] of files) if (f.type === "directory") await fsp.mkdir(path.join(dir, p), { recursive: true });

  await pool(regular, 16, async ([p, f]) => {
    const dest = path.join(dir, p);
    await download(f.downloads.raw.url, dest, { sha1: f.downloads.raw.sha1, size: f.downloads.raw.size });
    if (f.executable && plat.os !== "windows") await fsp.chmod(dest, 0o755);
    onProgress({ stage: `Java (${component})`, done: ++done, total: regular.length });
  });

  if (plat.os !== "windows") {
    for (const [p, f] of files) {
      if (f.type !== "link") continue;
      const dest = path.join(dir, p);
      await fsp.rm(dest, { force: true });
      await fsp.mkdir(path.dirname(dest), { recursive: true });
      await fsp.symlink(f.target, dest);
    }
  }

  await fsp.writeFile(marker, entry.manifest.sha1);
  return bin;
}

module.exports = { ensureJava, javaBinary, RUNTIME_INDEX };
