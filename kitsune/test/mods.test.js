"use strict";
const test = require("node:test");
const assert = require("node:assert");
const fs = require("fs");
const os = require("os");
const path = require("path");
const crypto = require("crypto");

const { MODRINTH_API, search, listContent, removeContent, toggleContent, addLocalFile } = require("../src/modrinth");
const { FABRIC_META } = require("../src/fabric");
const { installContent, instanceDir, baseVersion } = require("../src");

const sha1 = (b) => crypto.createHash("sha1").update(b).digest("hex");

/** Fake Modrinth + Fabric APIs. Routes match on URL path; query strings are recorded for assertions. */
function fakeApis() {
  const calls = [];
  const file = (name, content) => ({ url: `https://cdn.modrinth.com/${name}`, filename: name, primary: true, size: content.length, hashes: { sha1: sha1(content) }, content });
  const files = new Map();
  const ver = (project, id, f, deps = [], extra = {}) => {
    files.set(new URL(f.url).href, f.content);
    return { id, project_id: project, name: project.toUpperCase(), version_number: id, version_type: "release", files: [f], dependencies: deps, ...extra };
  };
  let sodiumVersion = "sodium-1";
  const versions = {
    sodium: () => [
      sodiumVersion === "sodium-1"
        ? ver("sodium", "sodium-1", file("sodium-0.5.jar", "S1"), [{ project_id: "fabric-api", dependency_type: "required" }, { project_id: "modmenu", dependency_type: "optional" }])
        : ver("sodium", "sodium-2", file("sodium-0.6.jar", "S2"), [{ version_id: "fapi-v", dependency_type: "required" }]),
    ],
    "fabric-api": () => [ver("fabric-api", "fapi-v", file("fabric-api-0.100.jar", "FAPI"))],
    iris: () => [ver("iris", "iris-1", file("iris-1.7.jar", "IRIS"), [{ project_id: "sodium", dependency_type: "required" }])],
    faithful: () => [ver("faithful", "f-1", file("Faithful 32x.zip", "PACK"))],
    complementary: () => [ver("complementary", "c-1", file("ComplementaryShaders.zip", "SHADER"))],
    old: () => [],
  };

  const real = global.fetch;
  global.fetch = async (input) => {
    const url = new URL(String(input));
    calls.push(url);
    const json = (d) => new Response(JSON.stringify(d));
    if (files.has(url.href)) return new Response(files.get(url.href));
    if (url.href.startsWith(`${MODRINTH_API}/search`)) {
      return json({ total_hits: 1, hits: [{ project_id: "sodium", slug: "sodium", title: "Sodium", description: "Fast", author: "jelly", icon_url: "", downloads: 5, project_type: "mod" }] });
    }
    let m = url.pathname.match(/^\/v2\/project\/([^/]+)\/version$/);
    if (url.host === "api.modrinth.com" && m && versions[m[1]]) return json(versions[m[1]]());
    m = url.pathname.match(/^\/v2\/version\/([^/]+)$/);
    if (url.host === "api.modrinth.com" && m) return json({ id: m[1], project_id: "fabric-api" });
    if (url.href === `${FABRIC_META}/versions/loader/1.21`) return json([{ loader: { version: "0.17.0-beta", stable: false } }, { loader: { version: "0.16.5", stable: true } }]);
    if (url.href === `${FABRIC_META}/versions/loader/b1.7.3`) return json([]);
    if (url.href === `${FABRIC_META}/versions/loader/1.21/0.16.5/profile/json`) {
      return json({ id: "fabric-loader-0.16.5-1.21", inheritsFrom: "1.21", type: "release", mainClass: "net.fabricmc.loader.impl.launch.knot.KnotClient", libraries: [], arguments: { game: [], jvm: [] } });
    }
    return new Response("not found", { status: 404 });
  };
  return { calls, restore: () => (global.fetch = real), bumpSodium: () => (sodiumVersion = "sodium-2") };
}

test("search sends the right Modrinth facets", async (t) => {
  const api = fakeApis();
  t.after(api.restore);
  const r = await search({ query: "sod", type: "mod", gameVersion: "1.21" });
  assert.equal(r.hits[0].title, "Sodium");
  const facets = JSON.parse(api.calls[0].searchParams.get("facets"));
  assert.deepEqual(facets, [["project_type:mod"], ["versions:1.21"], ["categories:fabric"]]);
  await search({ type: "resourcepack", gameVersion: "1.8.9" });
  assert.deepEqual(JSON.parse(api.calls[1].searchParams.get("facets")), [["project_type:resourcepack"], ["versions:1.8.9"]]);
  await assert.rejects(search({ type: "virus" }), /Unknown content type/);
});

test("mods: installs Fabric + required deps, updates, toggles and removes", async (t) => {
  const api = fakeApis();
  t.after(api.restore);
  const root = fs.mkdtempSync(path.join(os.tmpdir(), "kitsune-"));
  t.after(() => fs.rmSync(root, { recursive: true, force: true }));

  const r = await installContent(root, "1.21", "sodium", "mod");
  assert.equal(r.profileId, "fabric-loader-0.16.5-1.21", "picks the newest *stable* loader");
  assert.deepEqual(r.installed.map((i) => i.file), ["sodium-0.5.jar", "fabric-api-0.100.jar"], "required deps only");
  assert.ok(fs.existsSync(path.join(root, "versions", r.profileId, `${r.profileId}.json`)));
  assert.equal(baseVersion(root, r.profileId), "1.21");
  assert.equal(instanceDir(root, r.profileId), instanceDir(root, "1.21"), "Fabric shares the vanilla folder");
  const mods = path.join(root, "instances", "1.21", "mods");
  assert.deepEqual(fs.readdirSync(mods).sort(), ["fabric-api-0.100.jar", "sodium-0.5.jar"]);
  const q = api.calls.find((u) => u.pathname === "/v2/project/sodium/version").searchParams;
  assert.deepEqual([q.get("game_versions"), q.get("loaders")], ['["1.21"]', '["fabric"]']);

  // Installing again from the Fabric profile reuses it (no new loader download) and replaces the old file.
  api.bumpSodium();
  const before = api.calls.length;
  const r2 = await installContent(root, r.profileId, "sodium", "mod");
  assert.equal(r2.profileId, r.profileId);
  assert.ok(!api.calls.slice(before).some((u) => u.host === "meta.fabricmc.net"));
  assert.deepEqual(r2.installed.map((i) => i.file), ["sodium-0.6.jar"], "fabric-api already installed");
  assert.deepEqual(fs.readdirSync(mods).sort(), ["fabric-api-0.100.jar", "sodium-0.6.jar"]);

  // Your own files show up too.
  await addLocalFile(instanceDir(root, "1.21"), "mod", "my-mod.jar", Buffer.from("x"));
  await assert.rejects(addLocalFile(instanceDir(root, "1.21"), "mod", "../evil.jar", Buffer.from("x")), /Bad file name/);
  await assert.rejects(addLocalFile(instanceDir(root, "1.21"), "mod", "notes.txt", Buffer.from("x")), /\.jar/);

  let items = await listContent(instanceDir(root, "1.21"));
  assert.deepEqual(items.map((i) => [i.file, i.source]), [["fabric-api-0.100.jar", "modrinth"], ["my-mod.jar", "local"], ["sodium-0.6.jar", "modrinth"]]);

  const off = await toggleContent(instanceDir(root, "1.21"), "mod", "sodium-0.6.jar");
  assert.equal(off, "sodium-0.6.jar.disabled");
  items = await listContent(instanceDir(root, "1.21"));
  assert.ok(items.find((i) => i.file === off).disabled);
  assert.equal(items.find((i) => i.file === off).title, "SODIUM");
  await toggleContent(instanceDir(root, "1.21"), "mod", off);

  await removeContent(instanceDir(root, "1.21"), "mod", "sodium-0.6.jar");
  assert.ok(!fs.existsSync(path.join(mods, "sodium-0.6.jar")));
  const manifest = JSON.parse(fs.readFileSync(path.join(root, "instances", "1.21", "kitsune-content.json"), "utf8"));
  assert.ok(!manifest.sodium);
});

test("resource packs and shaders go to the right folders; old versions can't get Fabric", async (t) => {
  const api = fakeApis();
  t.after(api.restore);
  const root = fs.mkdtempSync(path.join(os.tmpdir(), "kitsune-"));
  t.after(() => fs.rmSync(root, { recursive: true, force: true }));

  const rp = await installContent(root, "1.21", "faithful", "resourcepack");
  assert.equal(rp.profileId, "1.21", "packs don't need Fabric");
  assert.ok(fs.existsSync(path.join(root, "instances", "1.21", "resourcepacks", "Faithful 32x.zip")));
  const q = api.calls.find((u) => u.pathname === "/v2/project/faithful/version").searchParams;
  assert.equal(q.get("loaders"), null);

  const sh = await installContent(root, "1.21", "complementary", "shader");
  assert.equal(sh.profileId, "fabric-loader-0.16.5-1.21");
  assert.deepEqual(sh.installed.map((i) => i.file), ["iris-1.7.jar", "sodium-0.5.jar", "fabric-api-0.100.jar", "ComplementaryShaders.zip"]);
  assert.ok(fs.existsSync(path.join(root, "instances", "1.21", "shaderpacks", "ComplementaryShaders.zip")));

  await assert.rejects(installContent(root, "b1.7.3", "sodium", "mod"), /Fabric doesn't support Minecraft b1.7.3/);
  await assert.rejects(installContent(root, "1.21", "old", "resourcepack"), /No resourcepack file/);
  assert.throws(() => instanceDir(root, "../../etc"), /Bad version id/);
});
