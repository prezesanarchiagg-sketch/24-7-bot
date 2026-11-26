"use strict";
// High-level API: list versions, install, and play.
const os = require("os");
const path = require("path");
const { getManifest, listLocalVersions, resolveAlias } = require("./versions");
const { install } = require("./install");
const { ensureJava } = require("./java");
const { buildArgs, launch, validUsername } = require("./launch");

const DEFAULT_ROOT = process.env.MCLAUNCHER_DIR || path.join(os.homedir(), ".every-version-launcher");

/** Every official version (release, snapshot, old_beta, old_alpha) plus locally installed modded profiles. */
async function listVersions(root = DEFAULT_ROOT) {
  const manifest = await getManifest(root);
  const official = manifest.versions.map((v) => ({ id: v.id, type: v.type, releaseTime: v.releaseTime }));
  const ids = new Set(official.map((v) => v.id));
  const local = (await listLocalVersions(root)).filter((v) => !ids.has(v.id));
  return { latest: manifest.latest, versions: [...local, ...official] };
}

/**
 * Installs (if needed) and starts a version.
 * opts: { root, username, memory, width, height, java, jvmArgs, instanceDir, onProgress, onLog }
 */
async function play(versionId, opts = {}) {
  const root = opts.root || DEFAULT_ROOT;
  const onProgress = opts.onProgress || (() => {});
  const onLog = opts.onLog || ((l) => console.log(l));
  const username = opts.username || "Player";
  if (!validUsername(username)) throw new Error("Username must be 3-16 characters: letters, numbers or _");

  const manifest = await getManifest(root).catch(() => null);
  const id = manifest ? resolveAlias(manifest, versionId) : versionId;
  const installed = await install(root, id, { instanceDir: opts.instanceDir, onProgress });

  let java = opts.java;
  if (!java) {
    const component = installed.version.javaVersion?.component || "jre-legacy";
    java = await ensureJava(root, component, { onProgress }).catch((e) => {
      onLog(`[launcher] Could not install Mojang Java runtime (${e.message})`);
      return null;
    });
    if (!java) {
      const need = installed.version.javaVersion?.majorVersion || 8;
      onLog(`[launcher] No Mojang Java build for this platform; using "java" from PATH (needs Java ${need}).`);
      java = "java";
    }
  }

  const args = buildArgs(installed, { ...opts, username });
  onLog(`[launcher] Starting Minecraft ${id} as ${username}`);
  const child = launch(java, args, installed.paths.gameDir, onLog);
  return { id, child, installed, java, args };
}

module.exports = { DEFAULT_ROOT, listVersions, play, install };
