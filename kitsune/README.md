# 🦊 Kitsune

Kitsune is a small Minecraft: Java Edition launcher. It can install and play **every official version**:
classic and alpha, beta, every release, and every snapshot. It also installs **mods, resource packs and
shaders from [Modrinth](https://modrinth.com)**, and you can add your own files.

No npm dependencies. Needs Node.js 18 or newer.

## Use it

```bash
cd kitsune
npm start                      # opens Kitsune at http://localhost:25580
```

1. Pick a version on the left.
2. Under **Mods & packs**, choose Mods, Resource packs or Shaders, search, and click **Install**.
3. Press **Play**.

From the command line:

```bash
node cli.js list --type all               # every version
node cli.js play 1.8.9 --user Steve --mem 4G
node cli.js play b1.7.3 --user Steve
node cli.js play latest-snapshot
```

Options: `--user`, `--mem 4G`, `--width 1280 --height 720`, `--java /path/to/java`, `--dir <folder>`.

## Mods, resource packs and shaders

| Type | What Kitsune does | Where it goes |
|---|---|---|
| **Mods** | Installs **Fabric** for that version, the mod, and every *required* dependency (e.g. Fabric API), then selects the Fabric version so you can press Play | `instances/<version>/mods` |
| **Resource packs** | Downloads the pack for that version. No mod loader is needed, and it works on old versions too. Turn it on in-game under Options → Resource Packs | `instances/<version>/resourcepacks` |
| **Shaders** | Installs Fabric + **Iris** (and Sodium, which Iris needs), then the shader pack. Pick it in-game under Video Settings → Shader Packs | `instances/<version>/shaderpacks` |

- **Your own files:** click **Add file…** to upload a `.jar` mod or a `.zip` pack. You can also drop
  files straight into those folders.
- **Disable / Remove:** disabling renames a mod to `*.disabled`, which most launchers understand.
- **Updates:** installing a mod again replaces the old file with the newest compatible version.
- Vanilla and Fabric of the same version **share one game folder**, so worlds, settings and packs are the same.
- Modrinth mods need Minecraft **1.14 or newer** (that's where Fabric starts). Resource packs work on any version that has them.

Installed Forge/Quilt profiles also work: run their installer against the Kitsune folder and they appear
in the **Modded** tab.

## Everything it handles

| Concern | How |
|---|---|
| Version list | `version_manifest_v2.json` from Mojang, cached for offline use |
| Java | Downloads Mojang's own runtime per version (Java 8 for ≤1.16, 17 / 21 / newer after). Falls back to `java` on PATH where Mojang has no build |
| Libraries | OS/arch rules, SHA-1 verified, de-duplicated (Fabric's newer libraries override vanilla's) |
| Natives | Old classifier jars (LWJGL 2) and 1.19+ `natives-*` libraries |
| Assets | Hash-based objects, plus the `virtual` / `resources` layouts that old versions need |
| Arguments | Both the old `minecraftArguments` string and the 1.13+ `arguments` format |
| Logging | Mojang's patched log4j config (Log4Shell fix) |

Files live in `~/.kitsune` (change with `--dir` or `KITSUNE_DIR`). Kitsune never touches your official
`.minecraft` folder.

## Accounts

Only **offline usernames** are supported right now. That works for singleplayer, LAN and servers with
`online-mode=false`. Premium servers need a Microsoft account, and Microsoft sign-in needs an Azure app ID
that Mojang has approved, which Kitsune doesn't have yet. Please own the game.

## Tests

```bash
npm test
```

The tests run against fake Mojang, Fabric and Modrinth backends.
