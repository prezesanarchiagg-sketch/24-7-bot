"use strict";
const test = require("node:test");
const assert = require("node:assert");
const fs = require("fs");
const os = require("os");
const path = require("path");
const zlib = require("zlib");
const crypto = require("crypto");

const { rulesAllow, runtimeKey } = require("../src/platform");
const { mavenPath, resolveLibraries, MANIFEST_URL } = require("../src/versions");
const { offlineUuid, buildArgs } = require("../src/launch");
const zip = require("../src/zip");

const LINUX = { os: "linux", arch: "x64", release: "6.1.0" };
const WIN = { os: "windows", arch: "x64", release: "10.0.19045" };
const sha1 = (b) => crypto.createHash("sha1").update(b).digest("hex");

/** Builds a small deflate zip so we can test native extraction. */
function makeZip(files) {
  const locals = [];
  const central = [];
  let offset = 0;
  for (const [name, content] of Object.entries(files)) {
    const data = Buffer.from(content);
    const comp = zlib.deflateRawSync(data);
    const n = Buffer.from(name);
    const lh = Buffer.alloc(30);
    lh.writeUInt32LE(0x04034b50, 0);
    lh.writeUInt16LE(8, 8);
    lh.writeUInt32LE(comp.length, 18);
    lh.writeUInt32LE(data.length, 22);
    lh.writeUInt16LE(n.length, 26);
    locals.push(lh, n, comp);
    const ch = Buffer.alloc(46);
    ch.writeUInt32LE(0x02014b50, 0);
    ch.writeUInt16LE(8, 10);
    ch.writeUInt32LE(comp.length, 20);
    ch.writeUInt32LE(data.length, 24);
    ch.writeUInt16LE(n.length, 28);
    ch.writeUInt32LE(offset, 42);
    central.push(ch, n);
    offset += 30 + n.length + comp.length;
  }
  const cd = Buffer.concat(central);
  const end = Buffer.alloc(22);
  end.writeUInt32LE(0x06054b50, 0);
  end.writeUInt16LE(Object.keys(files).length, 8);
  end.writeUInt16LE(Object.keys(files).length, 10);
  end.writeUInt32LE(cd.length, 12);
  end.writeUInt32LE(offset, 16);
  return Buffer.concat([...locals, cd, end]);
}

test("rules: os allow/disallow and features", () => {
  const rules = [{ action: "allow" }, { action: "disallow", os: { name: "osx" } }];
  assert.equal(rulesAllow(rules, {}, LINUX), true);
  assert.equal(rulesAllow(rules, {}, { ...LINUX, os: "osx" }), false);
  assert.equal(rulesAllow([{ action: "allow", os: { name: "windows", version: "^10\\." } }], {}, WIN), true);
  assert.equal(rulesAllow([{ action: "allow", os: { arch: "x86" } }], {}, LINUX), false);
  assert.equal(rulesAllow([{ action: "allow", features: { is_demo_user: true } }], {}, LINUX), false);
  assert.equal(rulesAllow([{ action: "allow", features: { has_custom_resolution: true } }], { has_custom_resolution: true }, LINUX), true);
  assert.equal(rulesAllow(undefined), true);
});

test("runtime keys", () => {
  assert.equal(runtimeKey(LINUX), "linux");
  assert.equal(runtimeKey({ os: "osx", arch: "arm64" }), "mac-os-arm64");
  assert.equal(runtimeKey({ os: "windows", arch: "ia32" }), "windows-x86");
});

test("maven paths", () => {
  assert.equal(mavenPath("org.lwjgl:lwjgl:3.3.1"), "org/lwjgl/lwjgl/3.3.1/lwjgl-3.3.1.jar");
  assert.equal(mavenPath("org.lwjgl:lwjgl:3.3.1:natives-linux"), "org/lwjgl/lwjgl/3.3.1/lwjgl-3.3.1-natives-linux.jar");
  assert.equal(mavenPath("a.b:c:1@zip"), "a/b/c/1/c-1.zip");
});

test("offline UUID matches the vanilla server's algorithm", () => {
  // Known value: offline UUID for "Notch".
  assert.equal(offlineUuid("Notch"), "b50ad385-829d-3141-a216-7e7d7539ba7f");
});

test("zip extraction", () => {
  const buf = makeZip({ "a.so": "AAA", "META-INF/MANIFEST.MF": "x", "dir/b.dll": "BBB" });
  const out = zip.extract(buf, (n) => !n.startsWith("META-INF/"));
  assert.deepEqual(out.map((f) => [f.name, f.data.toString()]), [["a.so", "AAA"], ["dir/b.dll", "BBB"]]);
});

test("library resolution: natives, rules and de-duplication", () => {
  const v = {
    libraries: [
      { name: "net.fabricmc:sponge-mixin:0.12.5", url: "https://maven.fabricmc.net/" },
      { name: "org.ow2.asm:asm:9.6", downloads: { artifact: { path: "org/ow2/asm/asm/9.6/asm-9.6.jar", url: "u", sha1: "s", size: 1 } } },
      { name: "org.ow2.asm:asm:9.3", downloads: { artifact: { path: "org/ow2/asm/asm/9.3/asm-9.3.jar", url: "u", sha1: "s", size: 1 } } },
      {
        name: "org.lwjgl.lwjgl:lwjgl-platform:2.9.4",
        natives: { linux: "natives-linux", windows: "natives-windows-${arch}" },
        extract: { exclude: ["META-INF/"] },
        downloads: { classifiers: { "natives-linux": { path: "l.jar", url: "ul", sha1: "x", size: 2 }, "natives-windows-64": { path: "w.jar", url: "uw", sha1: "y", size: 3 } } },
      },
      { name: "ca.weblite:java-objc-bridge:1.0.0", rules: [{ action: "allow", os: { name: "osx" } }], downloads: { artifact: { path: "o.jar", url: "o" } } },
      { name: "org.lwjgl:lwjgl:3.3.1:natives-linux", rules: [{ action: "allow", os: { name: "linux" } }], downloads: { artifact: { path: "n.jar", url: "n" } } },
    ],
  };
  const linux = resolveLibraries(v, LINUX);
  assert.deepEqual(linux.map((l) => l.path), [
    "net/fabricmc/sponge-mixin/0.12.5/sponge-mixin-0.12.5.jar",
    "org/ow2/asm/asm/9.6/asm-9.6.jar",
    "l.jar",
    "n.jar",
  ]);
  assert.equal(linux[0].url, "https://maven.fabricmc.net/net/fabricmc/sponge-mixin/0.12.5/sponge-mixin-0.12.5.jar");
  assert.equal(linux[2].classpath, false);
  assert.equal(linux[3].native && linux[3].classpath, true);
  const win = resolveLibraries(v, WIN);
  assert.ok(win.some((l) => l.path === "w.jar"));
  assert.ok(!win.some((l) => l.path === "n.jar"));
});

// ---- End-to-end install + argument building against a fake Mojang backend ----

function fakeBackend() {
  const files = new Map();
  const host = (url, body) => {
    const buf = Buffer.isBuffer(body) ? body : Buffer.from(typeof body === "string" ? body : JSON.stringify(body));
    files.set(url, buf);
    return { url, sha1: sha1(buf), size: buf.length };
  };

  const clientOld = host("https://x/b1.7.3.jar", "old-client");
  const clientNew = host("https://x/1.21.jar", "new-client");
  const lwjgl2 = host("https://x/lwjgl-platform-natives-linux.jar", makeZip({ "liblwjgl.so": "L2", "META-INF/MANIFEST.MF": "m" }));
  const lwjgl3 = host("https://x/lwjgl-natives-linux.jar", makeZip({ "linux/x64/org/lwjgl/liblwjgl.so": "L3", "META-INF/x.class": "c" }));
  const lwjgl3Main = host("https://x/lwjgl.jar", "lwjgl-classes");
  for (const content of ["snd", "icon"]) {
    const h = sha1(content);
    host(`https://resources.download.minecraft.net/${h.slice(0, 2)}/${h}`, content);
  }
  const legacyIdx = host("https://x/idx/legacy.json", {
    virtual: true,
    objects: { "sound/step/grass1.ogg": { hash: sha1("snd"), size: 3 } },
  });
  const newIdx = host("https://x/idx/17.json", { objects: { "icons/icon_16x16.png": { hash: sha1("icon"), size: 4 } } });
  const logCfg = host("https://x/client-1.21.xml", "<Configuration/>");

  const oldJson = host("https://x/v/b1.7.3.json", {
    id: "b1.7.3",
    type: "old_beta",
    mainClass: "net.minecraft.launchwrapper.Launch",
    minecraftArguments: "${auth_player_name} ${auth_session} --gameDir ${game_directory} --assetsDir ${game_assets} --tweakClass net.minecraft.launchwrapper.AlphaVanillaTweaker",
    assetIndex: { id: "legacy", ...legacyIdx },
    downloads: { client: clientOld },
    libraries: [
      {
        name: "org.lwjgl.lwjgl:lwjgl-platform:2.9.0",
        natives: { linux: "natives-linux", windows: "natives-windows", osx: "natives-osx" },
        extract: { exclude: ["META-INF/"] },
        downloads: { classifiers: { "natives-linux": { path: "org/lwjgl/lwjgl-platform-natives-linux.jar", ...lwjgl2 } } },
      },
    ],
  });
  const newJson = host("https://x/v/1.21.json", {
    id: "1.21",
    type: "release",
    mainClass: "net.minecraft.client.main.Main",
    javaVersion: { component: "java-runtime-delta", majorVersion: 21 },
    arguments: {
      game: [
        "--username", "${auth_player_name}", "--version", "${version_name}", "--gameDir", "${game_directory}",
        "--assetsDir", "${assets_root}", "--assetIndex", "${assets_index_name}", "--uuid", "${auth_uuid}",
        "--accessToken", "${auth_access_token}", "--userType", "${user_type}",
        { rules: [{ action: "allow", features: { is_demo_user: true } }], value: "--demo" },
        { rules: [{ action: "allow", features: { has_custom_resolution: true } }], value: ["--width", "${resolution_width}", "--height", "${resolution_height}"] },
      ],
      jvm: [
        { rules: [{ action: "allow", os: { name: "osx" } }], value: ["-XstartOnFirstThread"] },
        "-Djava.library.path=${natives_directory}",
        "-cp",
        "${classpath}",
      ],
    },
    logging: { client: { argument: "-Dlog4j.configurationFile=${path}", file: { id: "client-1.21.xml", ...logCfg } } },
    assetIndex: { id: "17", ...newIdx },
    downloads: { client: clientNew },
    libraries: [
      { name: "org.lwjgl:lwjgl:3.3.3", downloads: { artifact: { path: "org/lwjgl/lwjgl/3.3.3/lwjgl-3.3.3.jar", ...lwjgl3Main } } },
      {
        name: "org.lwjgl:lwjgl:3.3.3:natives-linux",
        rules: [{ action: "allow", os: { name: "linux" } }],
        downloads: { artifact: { path: "org/lwjgl/lwjgl/3.3.3/lwjgl-3.3.3-natives-linux.jar", ...lwjgl3 } },
      },
    ],
  });

  host(MANIFEST_URL, {
    latest: { release: "1.21", snapshot: "1.21" },
    versions: [
      { id: "1.21", type: "release", releaseTime: "2024-06-13", ...newJson },
      { id: "b1.7.3", type: "old_beta", releaseTime: "2011-07-08", ...oldJson },
    ],
  });

  const realFetch = global.fetch;
  global.fetch = async (url) => {
    const body = files.get(String(url));
    if (!body) return new Response("not found", { status: 404 });
    return new Response(body);
  };
  return () => (global.fetch = realFetch);
}

test("installs and builds launch args for an old beta and a modern release", async (t) => {
  const restore = fakeBackend();
  t.after(restore);
  const root = fs.mkdtempSync(path.join(os.tmpdir(), "evl-"));
  t.after(() => fs.rmSync(root, { recursive: true, force: true }));
  delete require.cache[require.resolve("../src/versions")];
  const { install } = require("../src/install");

  // --- b1.7.3: minecraftArguments, extracted LWJGL2 natives, virtual assets.
  const old = await install(root, "b1.7.3", { plat: LINUX });
  assert.equal(fs.readFileSync(old.paths.clientJar, "utf8"), "old-client");
  assert.equal(fs.readFileSync(path.join(old.paths.nativesDir, "liblwjgl.so"), "utf8"), "L2");
  assert.ok(!fs.existsSync(path.join(old.paths.nativesDir, "META-INF")));
  assert.equal(fs.readFileSync(path.join(root, "assets/virtual/legacy/sound/step/grass1.ogg"), "utf8"), "snd");
  const oldArgs = buildArgs(old, { username: "Steve", plat: LINUX });
  assert.deepEqual(oldArgs.slice(0, 2), ["-Xmx2G", "-Xms512M"]);
  const cp = oldArgs[oldArgs.indexOf("-cp") + 1];
  assert.equal(cp, old.paths.clientJar, "natives jars must not be on the old classpath");
  const mainAt = oldArgs.indexOf("net.minecraft.launchwrapper.Launch");
  assert.deepEqual(oldArgs.slice(mainAt + 1, mainAt + 3), ["Steve", "0"]);
  assert.ok(oldArgs.includes(path.join(root, "assets/virtual/legacy")));

  // --- 1.21: arguments object with rules, modern natives, logging config, custom resolution.
  const neu = await install(root, "1.21", { plat: LINUX });
  assert.equal(fs.readFileSync(path.join(neu.paths.nativesDir, "liblwjgl.so"), "utf8"), "L3");
  const args = buildArgs(neu, { username: "Alex", width: 1280, height: 720, memory: "4G", plat: LINUX });
  assert.ok(args.includes("-Xmx4G"));
  assert.ok(args.some((a) => a.startsWith("-Dlog4j.configurationFile=") && a.endsWith("client-1.21.xml")));
  assert.ok(!args.includes("-XstartOnFirstThread"));
  assert.ok(!args.includes("--demo"));
  assert.deepEqual(args.slice(args.indexOf("--width"), args.indexOf("--width") + 4), ["--width", "1280", "--height", "720"]);
  assert.equal(args[args.indexOf("--assetIndex") + 1], "17");
  assert.equal(args[args.indexOf("--uuid") + 1], offlineUuid("Alex").replace(/-/g, ""));
  const cp2 = args[args.indexOf("-cp") + 1].split(":");
  assert.equal(cp2.length, 3);
  assert.equal(cp2[cp2.length - 1], neu.paths.clientJar);
  assert.ok(!args.some((a) => a.includes("${")), "every placeholder is substituted");

  // --- A Fabric-style profile that inherits from 1.21.
  const fabricDir = path.join(root, "versions", "fabric-1.21");
  fs.mkdirSync(fabricDir, { recursive: true });
  fs.writeFileSync(path.join(fabricDir, "fabric-1.21.json"), JSON.stringify({
    id: "fabric-1.21",
    inheritsFrom: "1.21",
    mainClass: "net.fabricmc.loader.impl.launch.knot.KnotClient",
    arguments: { game: [], jvm: ["-DFabricMcEmu= net.minecraft.client.main.Main "] },
    libraries: [],
  }));
  const fab = await install(root, "fabric-1.21", { plat: LINUX });
  assert.equal(fab.paths.clientJar, neu.paths.clientJar, "modded profile reuses the vanilla jar");
  const fargs = buildArgs(fab, { plat: LINUX });
  assert.ok(fargs.includes("net.fabricmc.loader.impl.launch.knot.KnotClient"));
  assert.ok(fargs.includes("-DFabricMcEmu= net.minecraft.client.main.Main "));
  assert.equal(fargs[fargs.indexOf("--version") + 1], "fabric-1.21");

  // Re-installing is a no-op that still succeeds (files are verified, not re-downloaded).
  await install(root, "1.21", { plat: LINUX });

  // play(): resolves "latest", installs, and spawns java with the built args in the instance folder.
  if (process.platform !== "win32") {
    const fakeJava = path.join(root, "fake-java.sh");
    fs.writeFileSync(fakeJava, '#!/bin/sh\necho "cwd=$(pwd)"\nfor a in "$@"; do echo "arg=$a"; done\n', { mode: 0o755 });
    const { play } = require("../src");
    const lines = [];
    const { id, child } = await play("latest", { root, username: "Tester", java: fakeJava, onLog: (l) => lines.push(l) });
    await new Promise((r) => child.on("close", r));
    assert.equal(id, "1.21");
    assert.ok(lines.includes(`cwd=${fs.realpathSync(path.join(root, "instances", "1.21"))}`));
    assert.ok(lines.includes("arg=net.minecraft.client.main.Main"));
    assert.ok(lines.includes("arg=Tester"));
  }
});
