# Pocket Phone (Fabric 1.21.11 / 1.21.1)

A phone on your Minecraft screen. It's client-side and works on any server through `/msg` whispers.

- Side phone you can drag, resize and auto-hide, with open, walk-bob and incoming-call animations
- Messages and friends
- Vlog-style video calls (friend's skin holding the phone, with the 3D skin layer) showing the land behind them
- Built-in voice in calls, peer to peer and encrypted, no other mod needed (uses Simple Voice Chat instead when the server has it)
- Cosmetics app (60+ items, each with a spinning 3D preview): animated 3D hats, wings, jetpack, auras, kill effects and phone designs that other Pocket Phone players see, with glowing and moving parts, particles, and shaded colours for depth (gradient wings, cloth folds)
- Friend suggestions (mutual friends, players with the mod, players near you)
- Group calls (up to 4 people) and screen sharing in calls (with the built-in voice)
- Browser: paste a link or search. With the free [Rinku](https://modrinth.com/mod/rinku) mod installed, real websites and films play inside the phone or full screen; without it, films open in your computer's browser and simple pages are read on the phone. Bookmarks and history
- Intros app: 30 join intros as flying 3D camera shots with real blocks and particles (a bed you wake up in, a lightning rod in a storm, a portal behind you…). Preview, star favourites, choose when they play. On servers they play before you join, so nobody can hit you, and they stop if you get hurt
- Join intro while connecting: on servers the intro plays while the game connects, in a random 3D scene, and the mod holds the last join step until it ends, so nobody can see or hit you. Space skips it
- New apps: Calculator, Clock (day clock, stopwatch, timer), Compass (coords, chunk, biome, light), Dice, XP, To-do, Server (ping, TPS, players) and Stacks
- Pets follow you: they walk after you (flying pets hover behind), trot to keep up and look at you when you stop. Trails leave a glowing ribbon behind you. Both can be turned off in Settings
- Toy items: in the Toys app tap "Get item" to put a toy in your hotbar (singleplayer or creative), then hold it and right-click to shoot. No real block is placed and nothing is thrown
- Toys app: 32 client-side toys you fire with G (Sheep Launcher, TNT Launcher, Chicken Cannon, Pig Rocket, Cow Catapult, Creeper Bomb, Anvil Drop, Lightning Wand, Snowball Minigun, Meteor Staff, Rainbow Laser, Diamond Rain, Black Hole, Bee Swarm, Parrot Party, Golem Drop and more). Only you see them; they break nothing
- Tablet and laptop modes (Settings → Device)
- Visuals app: 30 client-side visuals with styles (coords, compass, FPS graph, clock, speed, keystrokes, armor, target info, tints, cinema bars, hit markers, fireflies, footprints, mob spawn spots, chunk borders, shooting stars and more)
- Builder app: load .schem / .litematic / .nbt schematics, see a ghost outline, move and turn it, check materials, then build by auto-placing from your hotbar, instantly with commands (singleplayer/op) or with SwarmBots
- Add friends who are offline: requests and messages are sent when they join
- Swarm app (1.21.11): control SwarmBots bots from the phone (launch/stop, status, orders, presets, waypoints). SwarmBots by albuz (MIT licence) is included in the 1.21.11 jar
- Glossy app icons with a Minecraft item on each
- Smooth UI: gliding scroll, sliding app and home-page transitions, hover and press highlights
- Nether travel calculator: type Overworld coords, get the exact Nether spot (and back)
- Weather, Notes (checklists), Music (discs and soundtrack), Homes and portals, Deaths (last 10, friends get told), Stats and badges
- Games: Slither Byte, Buzz Dash, Ore Merge, TNT Sweeper, Ore Breaker and Creeper Whack
- Ringtone maker, theme editor, group chats and clans (with clan waypoints), 24 h stories, trade offers
- Emotes (B), pets, trails, capes, more hats and wings, phone stickers; some unlock with badges
- Tikitakis: comments, reposts, Following feed, game sounds in clips
- Map: friends shown live, drawing, land claims
- Other modded players see the phone in your hand; your off-hand item moves to your belt (or arm with a chestplate)
- Alert key (K): sends your coords to all online friends, with an alarm and a red marker
- Profiles showing server, playtime, coords and dimension, each one optional
- Friend location waypoints
- 3D explored map: records terrain as you walk, grey where you haven't been, shared through the server or as .ppmap files
- Camera and photos
- **Tikitakis**: press F8 to save the last N seconds as a clip, add a title and text, and post it (works on any server: uploads to litterbox.catbox.moe for 3 days and sends friends the link; goes through the server instead if it has the mod)
- Settings for size, position, wallpaper, dark mode, sounds, ringtone, do not disturb, per-channel pop-ups and sounds, privacy, and clip length, fps and quality

Keys: **P** opens the phone, **O** toggles the side phone, **F8** saves a clip, **K** sends an alert, **B** opens the emote wheel, **G** uses your toy (or hold a toy item and right-click).

## Layout
- `shared/main`, `shared/client`: code shared by both versions
- `fabric-1.21.11`, `fabric-1.21.1`: per-version build plus `compat/` adapters
- `downloads/`: built jars
- `website/`: download page (hacker/terminal style)

Build: `cd fabric-1.21.11 && ./gradlew build` (Java 21).
