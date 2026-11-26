"use strict";
// Modrinth integration: search and install mods, resource packs and shaders (with required dependencies),
// plus managing the files in an instance's mods / resourcepacks / shaderpacks folders.
const fs = require("fs");
const fsp = fs.promises;
const path = require("path");
const { getJson, download, writeAtomic } = require("./net");

const MODRINTH_API = "https://api.modrinth.com/v2";
const FOLDERS = { mod: "mods", resourcepack: "resourcepacks", shader: "shaderpacks" };
const EXTENSIONS = { mod: /\.jar$/i, resourcepack: /\.zip$/i, shader: /\.zip$/i };
const MANIFEST = "kitsune-content.json";

function checkType(type) {
  if (!FOLDERS[type]) throw new Error(`Unknown content type "${type}" (use mod, resourcepack or shader)`);
}

/** Search Modrinth. Mods are limited to Fabric because that's the loader Kitsune installs. */
async function search({ query = "", type = "mod", gameVersion, limit = 20, offset = 0 } = {}) {
  checkType(type);
  const facets = [[`project_type:${type}`]];
  if (gameVersion) facets.push([`versions:${gameVersion}`]);
  if (type === "mod") facets.push(["categories:fabric"]);
  const params = new URLSearchParams({
    query,
    limit: String(Math.min(Number(limit) || 20, 100)),
    offset: String(Number(offset) || 0),
    index: query ? "relevance" : "downloads",
    facets: JSON.stringify(facets),
  });
  const res = await getJson(`${MODRINTH_API}/search?${params}`);
  return {
    total: res.total_hits,
    hits: res.hits.map((h) => ({
      id: h.project_id,
      slug: h.slug,
      title: h.title,
      description: h.description,
      author: h.author,
      icon: h.icon_url || null,
      downloads: h.downloads,
      type: h.project_type,
    })),
  };
}

/** Newest version of a project that fits the game version (and loader, for mods). */
async function bestVersion(projectId, { gameVersion, loader }) {
  const params = new URLSearchParams();
  if (gameVersion) params.set("game_versions", JSON.stringify([gameVersion]));
  if (loader) params.set("loaders", JSON.stringify([loader]));
  const list = await getJson(`${MODRINTH_API}/project/${encodeURIComponent(projectId)}/version?${params}`);
  return list.find((v) => v.version_type === "release") || list[0] || null;
}

async function readManifest(instanceDir) {
  try {
    return JSON.parse(await fsp.readFile(path.join(instanceDir, MANIFEST), "utf8"));
  } catch {
    return {};
  }
}

async function writeManifest(instanceDir, data) {
  await writeAtomic(path.join(instanceDir, MANIFEST), JSON.stringify(data, null, 2));
}

function safeFileName(name) {
  const str = String(name || "");
  if (!str || str.startsWith(".") || /[\\/:*?"<>|\0]/.test(str)) throw new Error(`Bad file name "${name}"`);
  return str;
}

/**
 * Installs a Modrinth project (and, for mods, its required dependencies) into `instanceDir`.
 * Returns [{ projectId, title, file, type }] for everything that was installed.
 */
async function installProject(projectId, { type = "mod", gameVersion, instanceDir }, seen = new Set()) {
  checkType(type);
  if (seen.has(projectId)) return [];
  seen.add(projectId);

  const loader = type === "mod" ? "fabric" : undefined;
  const version = await bestVersion(projectId, { gameVersion, loader });
  if (!version) throw new Error(`No ${type} file of "${projectId}" works with Minecraft ${gameVersion}`);
  const file = version.files.find((f) => f.primary) || version.files[0];
  const fileName = safeFileName(file.filename);
  const folder = path.join(instanceDir, FOLDERS[type]);

  // Replace an older file of the same project.
  const manifest = await readManifest(instanceDir);
  const prev = manifest[version.project_id];
  if (prev && prev.file !== fileName) {
    await fsp.rm(path.join(instanceDir, FOLDERS[prev.type], prev.file), { force: true });
  }

  await download(file.url, path.join(folder, fileName), { sha1: file.hashes?.sha1, size: file.size });
  const title = version.name || projectId;
  manifest[version.project_id] = { type, file: fileName, title, versionId: version.id, versionNumber: version.version_number };
  await writeManifest(instanceDir, manifest);
  const installed = [{ projectId: version.project_id, title, file: fileName, type }];

  if (type === "mod") {
    for (const dep of version.dependencies || []) {
      if (dep.dependency_type !== "required") continue;
      let depProject = dep.project_id;
      if (!depProject && dep.version_id) depProject = (await getJson(`${MODRINTH_API}/version/${dep.version_id}`)).project_id;
      if (!depProject || seen.has(depProject)) continue;
      const current = await readManifest(instanceDir);
      if (current[depProject]) {
        seen.add(depProject);
        continue;
      }
      installed.push(...(await installProject(depProject, { type: "mod", gameVersion, instanceDir }, seen)));
    }
  }
  return installed;
}

/** Lists files in the mods / resourcepacks / shaderpacks folders (including ones you added yourself). */
async function listContent(instanceDir) {
  const manifest = await readManifest(instanceDir);
  const byFile = new Map(Object.entries(manifest).map(([id, m]) => [`${m.type}/${m.file}`, { projectId: id, ...m }]));
  const out = [];
  for (const [type, folder] of Object.entries(FOLDERS)) {
    let names = [];
    try {
      names = await fsp.readdir(path.join(instanceDir, folder));
    } catch {
      continue;
    }
    for (const name of names.sort()) {
      const disabled = name.endsWith(".disabled");
      const real = disabled ? name.slice(0, -".disabled".length) : name;
      if (!EXTENSIONS[type].test(real)) continue;
      const m = byFile.get(`${type}/${real}`);
      out.push({ type, file: name, title: m?.title || real, projectId: m?.projectId || null, version: m?.versionNumber || null, disabled, source: m ? "modrinth" : "local" });
    }
  }
  return out;
}

async function removeContent(instanceDir, type, file) {
  checkType(type);
  const name = safeFileName(file);
  await fsp.rm(path.join(instanceDir, FOLDERS[type], name), { force: true });
  const manifest = await readManifest(instanceDir);
  const plain = name.replace(/\.disabled$/, "");
  for (const [id, m] of Object.entries(manifest)) if (m.type === type && m.file === plain) delete manifest[id];
  await writeManifest(instanceDir, manifest);
}

/** Turns a mod on/off by renaming it to/from "<name>.disabled" (the convention most launchers use). */
async function toggleContent(instanceDir, type, file) {
  checkType(type);
  const name = safeFileName(file);
  const dir = path.join(instanceDir, FOLDERS[type]);
  const target = name.endsWith(".disabled") ? name.slice(0, -".disabled".length) : `${name}.disabled`;
  await fsp.rename(path.join(dir, name), path.join(dir, target));
  return target;
}

/** Saves a file you uploaded yourself (a .jar mod or .zip pack). */
async function addLocalFile(instanceDir, type, fileName, data) {
  checkType(type);
  const name = safeFileName(fileName);
  if (!EXTENSIONS[type].test(name)) {
    throw new Error(type === "mod" ? "Mods must be .jar files" : "Resource packs and shaders must be .zip files");
  }
  await writeAtomic(path.join(instanceDir, FOLDERS[type], name), data);
  return name;
}

module.exports = {
  MODRINTH_API,
  FOLDERS,
  search,
  bestVersion,
  installProject,
  listContent,
  removeContent,
  toggleContent,
  addLocalFile,
};
