# Pocket Phone (Fabric 1.21.11 / 1.21.1)

A phone on your Minecraft screen. It's client-side and works on any server through `/msg` whispers.

- Side phone you can drag, resize and auto-hide, with open, walk-bob and incoming-call animations
- Messages and friends
- Vlog-style video calls (friend's skin holding the phone, with the 3D skin layer) showing the land behind them
- Built-in voice in calls, peer to peer and encrypted, no other mod needed (uses Simple Voice Chat instead when the server has it)
- Cosmetics app: animated 3D hats, wings, jetpack, auras, kill effects and phone designs that other Pocket Phone players see
- Friend suggestions (mutual friends, players with the mod, players near you)
- Group calls (up to 4 people) and screen sharing in calls (with the built-in voice)
- Browser: paste a link or search. With the free [Rinku](https://modrinth.com/mod/rinku) mod installed, real websites and films play inside the phone or full screen; without it, films open in your computer's browser and simple pages are read on the phone. Bookmarks and history
- 30 join intros (meteor fall, wake up, glitch boot, falling anvil/bed, lightning, orbit, warp and more) with camera moves and their own sounds; pick one or Random in Settings, skip by jumping or moving
- Swarm app (1.21.11): control the SwarmBots mod's bots from the phone when it's installed (launch/stop, status, orders, presets, waypoints)
- Smooth UI: gliding scroll, sliding app and home-page transitions, hover and press highlights
- Nether travel calculator: type Overworld coords, get the exact Nether spot (and back)
- Weather, Notes (checklists), Music (discs and soundtrack), Homes and portals, Deaths (last 10, friends get told), Stats and badges
- Games: Slither Byte, Buzz Dash and Ore Merge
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

Keys: **P** opens the phone, **O** toggles the side phone, **F8** saves a clip, **K** sends an alert, **B** opens the emote wheel.

## Layout
- `shared/main`, `shared/client`: code shared by both versions
- `fabric-1.21.11`, `fabric-1.21.1`: per-version build plus `compat/` adapters
- `downloads/`: built jars
- `website/`: download page (hacker/terminal style)

Build: `cd fabric-1.21.11 && ./gradlew build` (Java 21).
