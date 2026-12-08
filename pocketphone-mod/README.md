# Pocket Phone (Fabric 1.21.11 / 1.21.1)

A phone on your Minecraft screen. It's client-side and works on any server through `/msg` whispers.

- Side phone you can drag, resize and auto-hide, with open, walk-bob and incoming-call animations
- Messages and friends
- Vlog-style video calls (friend's skin holding the phone, with the 3D skin layer) showing the land behind them
- Built-in voice in calls, peer to peer and encrypted, no other mod needed (uses Simple Voice Chat instead when the server has it)
- Cosmetics app: animated 3D hats, wings, jetpack, auras, kill effects and phone designs that other Pocket Phone players see
- Friend suggestions (mutual friends, players with the mod, players near you)
- Other modded players see the phone in your hand; your off-hand item moves to your belt (or arm with a chestplate)
- Alert key (K): sends your coords to all online friends, with an alarm and a red marker
- Profiles showing server, playtime, coords and dimension, each one optional
- Friend location waypoints
- 3D explored map: records terrain as you walk, grey where you haven't been, shared through the server or as .ppmap files
- Camera and photos
- **Tikitakis**: press F8 to save the last N seconds as a clip, add a title and text, and post it (works on any server: uploads to litterbox.catbox.moe for 3 days and sends friends the link; goes through the server instead if it has the mod)
- Settings for size, position, wallpaper, dark mode, sounds, ringtone, do not disturb, per-channel pop-ups and sounds, privacy, and clip length, fps and quality

Keys: **P** opens the phone, **O** toggles the side phone, **F8** saves a clip, **K** sends an alert.

## Layout
- `shared/main`, `shared/client`: code shared by both versions
- `fabric-1.21.11`, `fabric-1.21.1`: per-version build plus `compat/` adapters
- `downloads/`: built jars
- `website/`: download page (hacker/terminal style)

Build: `cd fabric-1.21.11 && ./gradlew build` (Java 21).
