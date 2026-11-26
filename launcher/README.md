# Every Version Launcher

A small Minecraft: Java Edition launcher that can install and play **every official version**: classic
and alpha, beta, every release, and every snapshot. It reads Mojang's live version list, so new versions
appear automatically. It also runs modded profiles (Fabric / Quilt / Forge) that are installed into its
`versions/` folder.

No npm dependencies. Needs Node.js 18 or newer.

## Use it

```bash
cd launcher
npm start                      # opens the web UI at http://localhost:25580
```

Or from the command line:

```bash
node cli.js list                          # releases
node cli.js list --type all               # everything (snapshots, old_beta, old_alpha too)
node cli.js play 1.8.9 --user Steve --mem 4G
node cli.js play b1.7.3 --user Steve
node cli.js play latest-snapshot
node cli.js install 1.20.1                # download only
```

Options: `--user`, `--mem 4G`, `--width 1280 --height 720`, `--java /path/to/java`, `--dir <folder>`.

## What it handles

| Concern | How |
|---|---|
| Version list | `version_manifest_v2.json` from Mojang, cached for offline use |
| Java | Downloads Mojang's own runtime per version (Java 8 for ≤1.16, 17 / 21 / newer after). Falls back to `java` on PATH where Mojang has no build (e.g. Linux ARM) |
| Libraries | OS/arch rules, SHA-1 verified, de-duplicated (modded overrides win) |
| Natives | Old classifier jars (LWJGL 2) and 1.19+ `natives-*` libraries, extracted to `java.library.path` |
| Assets | Hash-based objects, plus the `virtual` / `resources` layouts that pre-1.7.3 versions need |
| Arguments | Both the old `minecraftArguments` string and the 1.13+ `arguments` format with rules |
| Logging | Mojang's patched log4j config (Log4Shell fix) |
| Instances | Each version gets its own game folder under `instances/<version>` so worlds don't clash |

Files live in `~/.every-version-launcher` (change with `--dir` or `MCLAUNCHER_DIR`). The launcher never
touches your official `.minecraft` folder.

### Modded versions

Run the Fabric / Quilt / Forge installer and point it at the launcher folder (`~/.every-version-launcher`).
Or copy its `versions/<id>/<id>.json` there. The profile then appears in the **Modded** tab.

## Accounts

Only **offline usernames** are supported right now. That works for singleplayer, LAN and servers with
`online-mode=false`. Premium servers need a Microsoft account. Microsoft sign-in needs an Azure app ID
that Mojang has approved for the Minecraft API, and this project doesn't have one yet. Please own the game.

## Tests

```bash
npm test
```

The tests run against a fake Mojang backend, using an old beta, a modern release and a Fabric-style
profile.
