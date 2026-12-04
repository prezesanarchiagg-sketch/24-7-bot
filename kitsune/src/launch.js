"use strict";
// Builds the java command line for any version (old "minecraftArguments" or 1.13+ "arguments") and runs it.
const crypto = require("crypto");
const path = require("path");
const { spawn } = require("child_process");
const { rulesAllow, currentPlatform } = require("./platform");

const LAUNCHER_NAME = "kitsune";
const LAUNCHER_VERSION = "1.1.0";

/** Same UUID the vanilla server assigns to an offline-mode player: UUIDv3 of "OfflinePlayer:<name>". */
function offlineUuid(name) {
  const h = crypto.createHash("md5").update(`OfflinePlayer:${name}`).digest();
  h[6] = (h[6] & 0x0f) | 0x30;
  h[8] = (h[8] & 0x3f) | 0x80;
  const hex = h.toString("hex");
  return `${hex.slice(0, 8)}-${hex.slice(8, 12)}-${hex.slice(12, 16)}-${hex.slice(16, 20)}-${hex.slice(20)}`;
}

function flattenArgs(list, features, plat) {
  const out = [];
  for (const item of list) {
    if (typeof item === "string") out.push(item);
    else if (rulesAllow(item.rules, features, plat)) out.push(...[].concat(item.value));
  }
  return out;
}

function substitute(args, vars) {
  return args.map((a) => a.replace(/\$\{([^}]+)\}/g, (m, k) => (k in vars ? String(vars[k]) : m)));
}

/** "host:port" -> [host, port]; also handles [ipv6]:port. */
function splitServer(addr) {
  const m = String(addr).trim().match(/^\[?([^\]]+?)\]?(?::(\d+))?$/);
  if (!m) return [String(addr), 25565];
  if (m[1].includes(":") && !String(addr).includes("[")) return [m[1], 25565]; // bare IPv6
  return [m[1], m[2] ? Number(m[2]) : 25565];
}

function validUsername(name) {
  return /^[A-Za-z0-9_]{3,16}$/.test(name);
}

/**
 * @param installed result of install()
 * @param opts { username, auth: {name, uuid, token, type}, quickPlay: {type: "singleplayer"|"multiplayer", value},
 *                memory ("2G"), width, height, jvmArgs[], plat }
 * @returns string[] arguments to pass to java
 */
function buildArgs(installed, opts = {}) {
  const plat = opts.plat || currentPlatform();
  const { version, paths: p, libraries, assets, loggingArg } = installed;
  const auth = opts.auth || null;
  const username = auth?.name || opts.username || "Player";
  const sep = plat.os === "windows" ? ";" : ":";
  const classpath = [
    ...libraries.filter((l) => l.classpath).map((l) => path.join(p.librariesDir, l.path)),
    p.clientJar,
  ].join(sep);
  const uuid = auth?.uuid || offlineUuid(username).replace(/-/g, "");
  const token = auth?.token || "0";
  const qp = opts.quickPlay && opts.quickPlay.value ? opts.quickPlay : null;
  const features = {
    has_custom_resolution: Boolean(opts.width && opts.height),
    has_quick_plays_support: false,
    is_quick_play_singleplayer: qp?.type === "singleplayer",
    is_quick_play_multiplayer: qp?.type === "multiplayer",
    is_quick_play_realms: false,
  };

  const vars = {
    auth_player_name: username,
    auth_uuid: uuid,
    auth_access_token: token,
    auth_session: auth?.type === "msa" ? `token:${token}:${uuid}` : "0",
    auth_xuid: "0",
    clientid: "0",
    user_type: auth?.type === "msa" ? "msa" : "legacy",
    user_properties: "{}",
    version_name: version.id,
    version_type: version.type || "release",
    game_directory: p.gameDir,
    assets_root: p.assetsDir,
    game_assets: assets.gameAssets,
    assets_index_name: assets.indexId,
    natives_directory: p.nativesDir,
    library_directory: p.librariesDir,
    classpath_separator: sep,
    classpath,
    launcher_name: LAUNCHER_NAME,
    launcher_version: LAUNCHER_VERSION,
    resolution_width: opts.width || 854,
    resolution_height: opts.height || 480,
    quickPlaySingleplayer: qp?.type === "singleplayer" ? qp.value : "",
    quickPlayMultiplayer: qp?.type === "multiplayer" ? qp.value : "",
    quickPlayRealms: "",
    quickPlayPath: "",
  };

  let jvm;
  if (version.arguments?.jvm?.length) {
    jvm = flattenArgs(version.arguments.jvm, features, plat);
  } else {
    jvm = [];
    if (plat.os === "osx") jvm.push("-XstartOnFirstThread");
    if (plat.os === "windows") jvm.push("-XX:HeapDumpPath=MojangTricksIntelDriversForPerformance_javaw.exe_minecraft.exe.heapdump");
    jvm.push("-Djava.library.path=${natives_directory}", "-cp", "${classpath}");
  }

  let game;
  if (version.arguments?.game?.length) {
    game = flattenArgs(version.arguments.game, features, plat);
  } else {
    game = (version.minecraftArguments || "").split(" ").filter(Boolean);
    if (features.has_custom_resolution) game.push("--width", "${resolution_width}", "--height", "${resolution_height}");
  }

  // Versions before 1.20 have no quick play arguments; --server/--port joins a server directly (1.6+).
  const hasQuickPlay = JSON.stringify(version.arguments?.game || []).includes("quickPlayMultiplayer");
  if (qp?.type === "multiplayer" && !hasQuickPlay) {
    const [host, port] = splitServer(qp.value);
    game.push("--server", host, "--port", String(port));
  }

  const memory = opts.memory || "2G";
  const pre = [`-Xmx${memory}`, `-Xms${opts.minMemory || "512M"}`];
  if (loggingArg) pre.push(loggingArg);
  pre.push(...(opts.jvmArgs || []));

  return [...pre, ...substitute(jvm, vars), version.mainClass, ...substitute(game, vars)];
}

/** Starts the game. Returns the ChildProcess; output is forwarded to onLog(line). */
function launch(javaPath, args, gameDir, onLog = (l) => process.stdout.write(l + "\n")) {
  const child = spawn(javaPath, args, { cwd: gameDir, stdio: ["ignore", "pipe", "pipe"] });
  const pipe = (stream) => {
    let buf = "";
    stream.on("data", (d) => {
      buf += d.toString();
      const lines = buf.split(/\r?\n/);
      buf = lines.pop();
      lines.forEach(onLog);
    });
    stream.on("end", () => buf && onLog(buf));
  };
  pipe(child.stdout);
  pipe(child.stderr);
  return child;
}

module.exports = { buildArgs, launch, offlineUuid, validUsername, flattenArgs, substitute, splitServer };
