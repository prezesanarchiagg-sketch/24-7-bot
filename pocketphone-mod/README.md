# Pocket Phone (Minecraft mod)

A smartphone you hold at the side of your screen: text friends, video-call them,
take photos with a camera and post them to a shared feed. The game keeps running
and you can keep walking while the phone is out.

| Folder | Minecraft | Loader |
|---|---|---|
| `fabric-1.21.11/` | 1.21.11 | Fabric (+ Fabric API) |
| `fabric-1.21.1/`  | 1.21.1  | Fabric (+ Fabric API) |

Install the mod on the **server and every player**: messages, calls and photos go through the server.

## Build

```
cd fabric-1.21.11   # or fabric-1.21.1
./gradlew build     # jar ends up in build/libs/
```

Needs Java 21.

## In game

* Craft a Phone (iron ingots around a glass pane, redstone and copper ingot) and right-click it, or press **P**.
* Apps: Messages, Phone (calls), Friends, Camera, Photos (feed).
* Enter/T to type, Esc to stop typing / put the phone away, WASD still moves you.

## Limits

* Calls have no voice audio; the "video" shows your friend's live player model when they are loaded nearby.
* Only Fabric builds exist so far.

**Ready-made downloads:** see [DOWNLOAD.md](DOWNLOAD.md).
