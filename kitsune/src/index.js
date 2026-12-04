"use strict";
// High-level API: list versions, install, and play.
const os = require("os");
const path = require("path");
const { getManifest, listLocalVersions, resolveAlias, baseVersion, safeId } = require("./versions");
const { ensureFabric } = require("./fabric");
const modrinth = require("./modrinth");
const visuals = require("./visuals");
const { install } = require("./install");
const { ensureJava } = require("./java");
const { buildArgs, launch, validUsername } = require("./launch");

const DEFAULT_ROOT = process.env.KITSUNE_DIR || process.env.MCLAUNCHER_DIR || path.join(os.homedir(), ".kitsune");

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
  const username = opts.auth?.name || opts.username || "Player";
  if (!opts.auth && !validUsername(username)) throw new Error("Username must be 3-16 characters: letters, numbers or _");

  const manifest = await getManifest(root).catch(() => null);
  const id = manifest ? resolveAlias(manifest, versionId) : versionId;
  const installed = await install(root, id, { instanceDir: opts.instanceDir, onProgress });

  let java = opts.java;
  if (!java) {
    const component = installed.version.javaVersion?.component || "jre-legacy";
    java = await ensureJava(root, component, { onProgress }).catch((e) => {
      onLog(`[kitsune] Could not install Mojang Java runtime (${e.message})`);
      return null;
    });
    if (!java) {
      const need = installed.version.javaVersion?.majorVersion || 8;
      onLog(`[kitsune] No Mojang Java build for this platform; using "java" from PATH (needs Java ${need}).`);
      java = "java";
    }
  }

  // Keep Kitsune Visuals' settings in sync if the mod is in this instance.
  if (visuals.installedIn(installed.paths.gameDir)) {
    await visuals.writeToInstance(installed.paths.gameDir, await visuals.load(root));
  }

  const args = buildArgs(installed, { ...opts, username });
  const where = opts.quickPlay?.value ? ` → ${opts.quickPlay.type === "multiplayer" ? "server" : "world"} ${opts.quickPlay.value}` : "";
  onLog(`[kitsune] Starting Minecraft ${id} as ${username}${opts.auth?.type === "msa" ? " (premium)" : " (offline)"}${where}`);
  const child = launch(java, args, installed.paths.gameDir, onLog);
  return { id, child, installed, java, args };
}

/** The game folder used by a version (modded profiles share their vanilla version's folder). */
function instanceDir(root, versionId) {
  if (!safeId(versionId)) throw new Error(`Bad version id "${versionId}"`);
  return path.join(root, "instances", baseVersion(root, versionId));
}

/**
 * Installs a Modrinth project for the selected version.
 * Mods and shaders need Fabric, so it is installed too (shaders also get the Iris mod).
 * Returns { installed: [...], profileId } where profileId is the version to play (Fabric for mods).
 */
async function installContent(root, versionId, projectId, type) {
  const gameVersion = baseVersion(root, versionId);
  const dir = instanceDir(root, versionId);
  let profileId = versionId;
  const installed = [];
  if (type === "mod" || type === "shader") {
    profileId = await ensureFabric(root, gameVersion);
    if (type === "shader") installed.push(...(await modrinth.installProject("iris", { type: "mod", gameVersion, instanceDir: dir })));
  }
  installed.push(...(await modrinth.installProject(projectId, { type, gameVersion, instanceDir: dir })));
  return { installed, profileId, gameVersion };
}

module.exports = { DEFAULT_ROOT, listVersions, play, install, instanceDir, installContent, modrinth, visuals, baseVersion };
