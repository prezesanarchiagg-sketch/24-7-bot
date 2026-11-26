"use strict";
// Installs the Fabric mod loader as a profile that inherits from a vanilla version.
const fs = require("fs");
const fsp = fs.promises;
const path = require("path");
const { getJson } = require("./net");
const { listLocalVersions } = require("./versions");

const FABRIC_META = "https://meta.fabricmc.net/v2";

/** Returns the id of a Fabric profile for `gameVersion`, creating it if needed. */
async function ensureFabric(root, gameVersion) {
  const existing = (await listLocalVersions(root)).find(
    (v) => v.inheritsFrom === gameVersion && v.id.startsWith("fabric-loader-"),
  );
  if (existing) return existing.id;

  const gv = encodeURIComponent(gameVersion);
  const loaders = await getJson(`${FABRIC_META}/versions/loader/${gv}`);
  if (!Array.isArray(loaders) || loaders.length === 0) {
    throw new Error(`Fabric doesn't support Minecraft ${gameVersion} (mods need 1.14 or newer)`);
  }
  const loader = (loaders.find((l) => l.loader.stable) || loaders[0]).loader.version;
  const profile = await getJson(`${FABRIC_META}/versions/loader/${gv}/${encodeURIComponent(loader)}/profile/json`);

  const dir = path.join(root, "versions", profile.id);
  await fsp.mkdir(dir, { recursive: true });
  await fsp.writeFile(path.join(dir, `${profile.id}.json`), JSON.stringify(profile, null, 2));
  return profile.id;
}

module.exports = { ensureFabric, FABRIC_META };
