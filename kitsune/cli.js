#!/usr/bin/env node
"use strict";
const { DEFAULT_ROOT, listVersions, play, install } = require("./src");
const { getManifest, resolveAlias } = require("./src/versions");

const HELP = `Kitsune - Minecraft launcher for every version

Usage:
  node cli.js list [--type release|snapshot|old_beta|old_alpha|all]
  node cli.js install <version|latest|latest-snapshot>
  node cli.js play <version|latest|latest-snapshot> [--user Name] [--mem 4G]
                   [--width 1280 --height 720] [--java /path/to/java] [--dir folder]
  node cli.js ui [--port 25580]

Files are stored in ${DEFAULT_ROOT} (override with --dir or KITSUNE_DIR).`;

function parse(argv) {
  const pos = [];
  const flags = {};
  for (let i = 0; i < argv.length; i++) {
    if (argv[i].startsWith("--")) {
      const key = argv[i].slice(2);
      const next = argv[i + 1];
      flags[key] = next && !next.startsWith("--") ? argv[++i] : true;
    } else pos.push(argv[i]);
  }
  return { pos, flags };
}

function progressPrinter() {
  let last = "";
  return ({ stage, done, total }) => {
    const line = `${stage}: ${done}/${total}`;
    if (line === last || !process.stdout.isTTY) return;
    last = line;
    process.stdout.write(`\r\x1b[K${line}`);
    if (done === total) process.stdout.write("\n");
  };
}

async function main() {
  const { pos, flags } = parse(process.argv.slice(2));
  const root = flags.dir || DEFAULT_ROOT;
  const cmd = pos[0];

  if (cmd === "list") {
    const type = flags.type || "release";
    const { latest, versions } = await listVersions(root);
    const shown = versions.filter((v) => type === "all" || v.type === type);
    for (const v of shown) console.log(`${v.id.padEnd(28)} ${v.type.padEnd(10)} ${(v.releaseTime || "").slice(0, 10)}`);
    console.log(`\n${shown.length} versions (${versions.length} total). Latest release ${latest.release}, snapshot ${latest.snapshot}.`);
  } else if (cmd === "install" && pos[1]) {
    const id = resolveAlias(await getManifest(root), pos[1]);
    await install(root, id, { onProgress: progressPrinter() });
    console.log(`Installed ${id}`);
  } else if ((cmd === "play" || cmd === "launch") && pos[1]) {
    const { child } = await play(pos[1], {
      root,
      username: flags.user,
      memory: flags.mem,
      width: flags.width && Number(flags.width),
      height: flags.height && Number(flags.height),
      java: flags.java,
      onProgress: progressPrinter(),
    });
    child.on("exit", (code) => process.exit(code ?? 0));
  } else if (cmd === "ui") {
    require("./server").start({ root, port: Number(flags.port) || 25580 });
  } else {
    console.log(HELP);
    process.exit(cmd ? 1 : 0);
  }
}

main().catch((e) => {
  console.error(`\nError: ${e.message}`);
  process.exit(1);
});
