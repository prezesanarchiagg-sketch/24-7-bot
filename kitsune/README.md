# 🦊 Kitsune

Kitsune is a Minecraft: Java Edition launcher with a metallic chroma-blue look. It can:

- **Play every version:** alpha and beta, every release, and every snapshot.
- **Log in two ways:** premium (Microsoft) or non-premium (offline).
- **Pick a play mode:** start at the title screen, jump straight into a world, or join a server.
- **Keep a friends list:** see whether each friend's server is up and whether they're on it.
- **Install mods, resource packs and shaders** from [Modrinth](https://modrinth.com), or add your own files.
- **Add Kitsune Visuals:** a bundled Fabric mod with a China hat, jump circles, custom fog, death animations, hit/kill sounds, heat effects, item animations and emotes.

The launcher needs no npm packages. It runs on Node.js 18 or newer.

![Kitsune play screen](docs/launcher-play.png)

## Start

```bash
cd kitsune
npm start          # opens Kitsune at http://localhost:25580
```

1. **Accounts:** add a premium (Microsoft) or non-premium (offline) account.
2. **Play:** pick a version and a play mode, then press **PLAY**.

Command line still works too: `node cli.js play 1.8.9 --user Steve`, `node cli.js list --type all`.

## Tabs

| Tab | What you can do |
|---|---|
| **Play** | Pick any version, choose a **play mode** (Title screen / Singleplayer world / Multiplayer server, with a live server ping) and press Play. Memory and window size live here too. |
| **Mods** | Search Modrinth for mods, resource packs and shaders and install them in one click. Kitsune adds Fabric, the libraries each mod needs, and Iris for shaders. You can upload your own `.jar`/`.zip` files, and disable or remove anything. |
| **Visuals** | Settings for the Kitsune Visuals mod (see below), plus one-click installs of popular visual mods. |
| **Friends** | Add friends by username, with the server you play on. Kitsune pings that server (like the in-game server list) to show 🟢 *playing now*, 🟡 *server up*, or 🔴 *server offline*. **Join** connects you to their server. |
| **Accounts** | Premium (Microsoft) and non-premium (offline) accounts. Switch between them with one click. |

## Kitsune Visuals (in-game effects)

![Kitsune Visuals settings](docs/launcher-visuals.png)

Kitsune Visuals is a small client-side Fabric mod made for Kitsune. Its source is in [`mod/`](mod/) and the
built jar is in [`bundled/`](bundled/). Click **Install for 1.21.1** or **Play with Visuals** and Kitsune
sets up Fabric, Fabric API and the mod. Every setting changes live while you play: the mod re-reads
`config/kitsune-visuals.json` every second.

| Effect | What it does |
|---|---|
| **China hat** | A translucent cone above your head (third person), in chroma or a colour you pick. Optional on other players. |
| **Jump circles** | A ring ripples out under you (and optionally others) when you jump. |
| **Custom fog** | Your own fog colour and start/end distance. |
| **Death animations** | Souls, explosion, hearts, totem or lightning when mobs or players die near you. |
| **Hit & kill sounds** | Pling, bell, chime, orb, arrow or level-up when you hit something, and another when you kill it. |
| **Heat effects** | Glowing edges and rising heat haze when you're on fire or in lava, and a light glow in the Nether. |
| **Animations** | Arm swing speed, and the held item's position and size. |
| **Emotes** | Press **B** for the emote wheel: wave, dab, dance, clap, salute, zombie, facepalm, cheer. The camera swings to the front, and moving ends the emote. |
| **Chroma** | Every chroma colour cycles through *Blue chrome* (cyan → blue → violet) or *Rainbow*. |

Press **K** in game to turn all visuals on or off.

| | |
|---|---|
| ![China hat](docs/ingame-china-hat.png) | ![Jump circle](docs/ingame-jump-circle.png) |
| ![Emote](docs/ingame-emote-dab.png) | ![Custom fog with rainbow chroma](docs/ingame-custom-fog.png) |
| ![Death animation](docs/ingame-death-souls.png) | ![Heat effect in the Nether](docs/ingame-heat.png) |

*Screenshots from the real game (1.21.1 + Fabric) launched by Kitsune, rendered in software, so the window is small.*

Things to know:
- The mod is built for **Minecraft 1.21.1**. Other versions still get every other Kitsune feature.
- Effects are **client-side**: only you see your hat, circles and emotes. For emotes other players can see,
  install **Emotecraft** from the Visuals tab (they need it too).
- Many servers ban client mods, so check the rules before using these effects on a server.

Rebuild the mod after changing it:

```bash
cd kitsune/mod && gradle build && cp build/libs/kitsune-visuals-*.jar ../bundled/
```

## Accounts

**Non-premium (offline):** type any username. This works in singleplayer, on LAN and on servers with
`online-mode=false`.

**Premium (Microsoft):** this uses Microsoft's official device-code sign-in (Microsoft → Xbox Live → XSTS →
Minecraft services), so Kitsune never sees your password. You open `microsoft.com/link`, type the code Kitsune
shows, and you're in. Tokens are stored in `accounts.json` (readable only by you) and refreshed automatically.

Microsoft requires every launcher to have its own **Azure app client ID**. Mojang must also approve that ID
for the Minecraft API. To get one:
1. Register an app at <https://portal.azure.com> → *App registrations*. Use *Personal Microsoft accounts*,
   and turn on *Allow public client flows*.
2. Ask Mojang for Minecraft API access for that app ID
   ([form](https://aka.ms/mce-reviewappid)).
3. Paste the client ID into **Accounts → Premium login**.

Until the ID is approved, Minecraft refuses the sign-in, and Kitsune tells you so.

## Mods, resource packs and shaders

| Type | What Kitsune does | Where it goes |
|---|---|---|
| **Mods** | Installs Fabric, the mod and every *required* dependency, then selects the Fabric version | `instances/<version>/mods` |
| **Resource packs** | Downloads the pack. No mod loader is needed | `instances/<version>/resourcepacks` |
| **Shaders** | Installs Fabric + Iris (+ Sodium), then the shader pack | `instances/<version>/shaderpacks` |

Vanilla and Fabric profiles of the same version share one game folder. Modrinth mods need Minecraft 1.14+.

## Under the hood

| Concern | How |
|---|---|
| Versions | Mojang's live `version_manifest_v2.json`, cached for offline use |
| Java | Mojang's own runtime for each version (Java 8 / 17 / 21+), downloaded automatically |
| Libraries & natives | OS rules, SHA-1 verified, LWJGL 2 and 3 natives |
| Assets | Hash objects, plus the `virtual`/`resources` layouts that old versions need |
| Launch arguments | Old `minecraftArguments` and the 1.13+ `arguments` format, Quick Play (1.20+) or `--server` (older) |
| Server ping | The real Server List Ping protocol (with SRV records) |
| Safety | The web UI only listens on 127.0.0.1 and rejects requests from other sites |

Files live in `~/.kitsune` (change with `--dir` or `KITSUNE_DIR`). Kitsune never touches your
official `.minecraft` folder.

## Tests

```bash
npm test
```

18 tests run against fake Mojang, Fabric, Modrinth and Microsoft backends and a fake Minecraft server. One
test checks that the launcher's visual settings match the mod's Java config fields.
