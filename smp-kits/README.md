# SMP Kits

A Fabric mod that adds `/kit` with character and army kits: armour with trims and enchantments, weapons, and shields with banner patterns. It runs on the server (or in singleplayer); players don't need it installed.

Downloads: `downloads/smpkits-1.0.0+fabric-1.21.11.jar` and `downloads/smpkits-1.0.0+fabric-1.21.1.jar` (needs Fabric API).

## Commands

| Command | Who | What |
|---|---|---|
| `/kit` or `/kit list` | everyone | lists the kits, grouped by army |
| `/kit <kit>` | everyone (see settings) | gives you the kit; armour goes on if the slot is empty |
| `/kit <kit> <players>` | operators | gives the kit to other players |
| `/kit reload` | operators | reads the kits file again |

## Kits file

`config/smpkits/kits.json` is written the first time the mod runs. Each item can have:

```json
{ "item": "netherite_chestplate", "slot": "chest",
  "trim": "silence/quartz",
  "enchants": { "protection": 4, "unbreaking": 3 },
  "name": "Council Chestplate" }
{ "item": "shield", "slot": "offhand",
  "shield": { "base": "white", "patterns": [["skull", "black"], ["border", "black"]] } }
```

- `trim`: `pattern/material`, e.g. `flow/netherite`, `sentry/gold`, `rib/redstone`
- `shield.patterns`: banner layers from bottom to top, as `[pattern, colour]` with vanilla names (`skull`, `cross`, `border`, `stripe_top`, `gradient`, `flower`, ...)
- also `count`, `dye` (`"#RRGGBB"` for leather), `unbreakable`
- settings: `everyoneCanUse`, `cooldownSeconds`, `clearInventory`

Items that don't exist in your Minecraft version (like the 1.21.11 netherite spear on 1.21.1) are skipped and logged.

## Built-in kits

The built-in kits are only the ones whose gear could be confirmed from wiki snippets. Each kit's `note` says what is from a source and what is assumed:

- **NULL**: `null` (flow / netherite), `rednull` (flow / redstone, material assumed), `nullcommander` (flow / quartz, elytra, mace, spear)
- **Warriors Council**: `council` (silence trims, white shield with a black skull; trim material assumed)
- **ParrotX2**: `parrotx2` (full netherite, sentry / gold)

Enchantments in the built-in kits are standard PvP maxes, not taken from a source.
