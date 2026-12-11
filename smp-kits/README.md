# SMP Kits

A Fabric mod that adds `/kit` with character and army kits: armour with trims and enchantments, weapons, and shields with banner patterns. It runs on the server (or in singleplayer); players don't need it installed.

Downloads: `downloads/smpkits-1.2.0+fabric-1.21.11.jar` and `downloads/smpkits-1.2.0+fabric-1.21.1.jar` (needs Fabric API).

## Commands

| Command | Who | What |
|---|---|---|
| `/kit` or `/kit list` | everyone | lists the kits, grouped by season and army |
| `/kit list <filter>` | everyone | only kits whose season, army or name matches, e.g. `/kit list Season 2`, `/kit list mafia`, `/kit list nether` |
| `/kit <kit>` | everyone (see settings) | gives you the kit; armour goes on if the slot is empty |
| `/kit <kit> <players>` | operators | gives the kit to other players |
| `/kit reload` | operators | reads the kits file again |

## Orbital strikes

Five strike items. Right-click one while looking at a block (up to 320 blocks away). A beam of light comes down on the spot for 2 seconds, then:

| Strike | Item | What it does |
|---|---|---|
| `stab` | Blaze rod | Drills a TNT shaft straight down to bedrock; water and lava in the shaft are cleared so it keeps going |
| `nuke` | Heart of the sea | Drops rings of TNT (about 230 by default) from 40 blocks up over the area |
| `dog` | Bone | Drops 24 wolves tamed to you; they go for the nearest other player |
| `chunk_eater` | Echo shard | Eats the whole chunk you hit, top to bottom, down to bedrock |
| `wither` | Nether star | Summons 3 withers |

| Command | What |
|---|---|
| `/strike` | lists the strikes |
| `/strike <type>` | strikes where you look, no item needed |
| `/strike <type> at <x y z>` | strikes a position (works from the console) |
| `/strike give <type> [players] [count]` | gives strike items |
| `/kit orbital` | one of each strike item |

All `/strike` commands are for operators. `/kit orbital` is too, unless `everyoneCanGetStrikes` is on. Anyone holding a strike item can fire it, so only give them to people you trust.

Settings in kits.json: `strikesEnabled` (true), `everyoneCanGetStrikes` (false), `strikeCooldownSeconds` (10), `strikeItemsUsedUp` (true: one item per strike, except in creative), `nukeRadius` (24), `dogCount` (24), `witherCount` (3), `chunkEaterLayersPerTick` (4).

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
- `strike`: an orbital strike item instead of `item`: `stab`, `nuke`, `dog`, `chunk_eater` or `wither`
- `potion`: for potion items, e.g. `long_invisibility`, `long_fire_resistance`
- `alt`: an item to give instead when the game version lacks the first one (spears become tridents on 1.21.1)
- `count` above the stack size is split into several stacks
- also `dye` (`"#RRGGBB"` for leather), `unbreakable`
- settings: `everyoneCanUse`, `cooldownSeconds`, `clearInventory`

Items that don't exist in your Minecraft version are skipped and logged; a trim or enchantment the version lacks (resin trim on 1.21.1) is left off and the item is still given.

Updating from 1.0.0 or 1.1.0: the old built-in kits in your kits.json are replaced by the new ones; kits you added yourself and your settings are kept.

## Built-in kits (58)

Kits for the Unstable SMP's characters and armies, grouped by season. Season 1 (April 2024 – January 2025) ends with the fall of the Invisible Mafia; Season 2 starts February 2025 with FlameFrags as the new protagonist. Every kit has armour, weapons and utility: totems, golden apples, ender pearls, wind charges, fireworks for elytra users, cobwebs, TNT minecarts and rails, arrows, potions, food, water buckets and blocks.

Gear comes from the Unstable SMP fan wikis (unstable-universe-mc.fandom.com and unstablesmpffawiki.wiki). Each kit's `note` (also in the table) says what the wiki gives and what is assumed: often which trim is on which piece, and the trim of characters whose armour the wiki doesn't list. Enchantments and utility amounts are normal max-PvP picks, except where a wiki names them (Wemmbu's Gambit).

### Season 1

| Kit | Group | Gear | Sourced / assumed |
|---|---|---|---|
| `/kit wemmbu` · Wemmbu | Protagonists | netherite (raiser/amethyst, sentry/amethyst); Gambit, Crucible, sword, elytra, totem of undying, wind charge, firework rocket, ender pearl, golden apple, golden carrot, water bucket, cobblestone | Wiki: protagonist; two maces Gambit and Crucible, elytra; netherite with raiser and sentry trims in amethyst. Gambit enchants from the wiki (Density V, Fire Aspect II, Mending, Unbreaking III, Wind Burst II). Which piece has which trim is assumed. Enchantments and utility amounts are normal max-PvP picks (not from a source). |
| `/kit parrotx2` · ParrotX2 | Protagonists | netherite (sentry/gold); sword, mace, bow, shield, totem of undying, arrow, ender pearl, golden apple, wind charge, golden carrot, water bucket, cobblestone | Wiki: protagonist; sword, shield, bow and mace; full netherite with sentry trim in gold. Enchantments and utility amounts are normal max-PvP picks (not from a source). |
| `/kit spokeishere` · SpokeIsHere | Protagonists | netherite (flow/netherite, rib/netherite, untrimmed); mace, crossbow, sword, elytra, totem of undying, firework rocket, wind charge, arrow, ender pearl, golden apple, golden carrot, water bucket | Wiki: protagonist; mace, elytra, crossbow; netherite helmet and boots with rib trim (material assumed netherite), chestplate with flow trim in netherite (wiki's 'King in the End' set uses rib and flow). Enchantments and utility amounts are normal max-PvP picks (not from a source). |
| `/kit spoke_godset` · SpokeIsHere · Godset | Protagonists | netherite (coast/redstone, eye/redstone, snout/redstone, vex/redstone); mace, crossbow, sword, elytra, totem of undying, firework rocket, wind charge, arrow, ender pearl, golden apple, golden carrot | Wiki: Spoke's 'Godset' is redstone-trimmed netherite; the page also lists vex, snout, coast and eye trims. Piece-by-piece order is assumed. Enchantments and utility amounts are normal max-PvP picks (not from a source). |
| `/kit spoke_postmafia` · SpokeIsHere · Post-Mafia | Protagonists | netherite (eye/redstone, sentry/amethyst, sentry/netherite); mace, crossbow, sword, elytra, totem of undying, firework rocket, wind charge, arrow, ender pearl, golden apple, golden carrot | Wiki: Spoke's 'Post-Mafia' set uses amethyst, redstone and netherite trim materials. Patterns and pieces are assumed. Enchantments and utility amounts are normal max-PvP picks (not from a source). |
| `/kit manepear` · ManePear | Assassins | netherite (untrimmed); Manespear, mace, elytra, wind charge, firework rocket, ender pearl, golden apple, golden carrot | Wiki: assassin who trained Wemmbu with the mace; Manespear, mace, elytra; empty offhand, no totem and no shield (kept that way). Armour trim not listed: plain netherite assumed. Enchantments and utility amounts are normal max-PvP picks (not from a source). |
| `/kit itzrealme` · ItzRealMe | Assassins | netherite (untrimmed); mace, fishing rod, sword, shield, totem of undying, wind charge, ender pearl, golden apple, golden carrot, water bucket | Wiki: assassin; mace, fishing rod, sword, shield on the hotbar; untrimmed netherite. Enchantments and utility amounts are normal max-PvP picks (not from a source). |
| `/kit flowtives` · Flowtives | Assassins | netherite (untrimmed); sword, axe, shield, totem of undying, ender pearl, golden apple, golden carrot, water bucket, cobblestone | Wiki: assassin; sword, axe, shield; full netherite (trim not given, left untrimmed); totem in offhand. Enchantments and utility amounts are normal max-PvP picks (not from a source). |
| `/kit swight` · Swight | Assassins | netherite (untrimmed); axe, sword, shield, bow, totem of undying, arrow, ender pearl, golden apple, golden carrot, water bucket | Wiki: assassin; axe, sword, shield, bow; untrimmed netherite; totem in offhand. Enchantments and utility amounts are normal max-PvP picks (not from a source). |
| `/kit eggchan` · Eggchan | Deuteragonists | netherite (silence/netherite); How did you die to me, sword, elytra, totem of undying, firework rocket, arrow, ender pearl, golden apple, golden carrot, water bucket | Wiki: deuteragonist; elytra, bow named "How did you die to me", sword; netherite with silence trim in netherite. Wemmbu once lent her Crucible (not included). Enchantments and utility amounts are normal max-PvP picks (not from a source). |
| `/kit lomedy` · Lomedy | Deuteragonists | netherite (untrimmed); mace, sword, totem of undying, wind charge, ender pearl, golden apple, golden carrot, water bucket | Wiki: deuteragonist; two maces and a sword; untrimmed netherite. Enchantments and utility amounts are normal max-PvP picks (not from a source). |
| `/kit mapicc` · Mapicc | Deuteragonists | netherite (untrimmed); spear, sword, elytra, totem of undying, firework rocket, wind charge, ender pearl, golden apple, golden carrot | Wiki: deuteragonist; spear, elytra, sword. No armour listed on the wiki: plain netherite assumed. Enchantments and utility amounts are normal max-PvP picks (not from a source). |
| `/kit jaden_man` · Jaden_MAN | Tritagonists | netherite (untrimmed); sword, axe, shield, bow, arrow, totem of undying, ender pearl, golden apple, golden carrot, water bucket | Wiki lists Jaden_MAN as a tritagonist but gives no gear: standard netherite PvP kit, all assumed. Enchantments and utility amounts are normal max-PvP picks (not from a source). |
| `/kit reinadrop` · ReinaDrop | Tritagonists | netherite (snout/gold, snout/redstone); trident, sword, totem of undying, ender pearl, golden apple, golden carrot, water bucket | Wiki: tritagonist with a trident; fan-wiki snippet mentions snout trims in gold and redstone. Pieces assumed. Enchantments and utility amounts are normal max-PvP picks (not from a source). |
| `/kit minutetech` · MinuteTech | Tritagonists | netherite (untrimmed); sword, pickaxe, shield, totem of undying, redstone, piston, sticky piston, observer, repeater, tnt minecart, rail, ender pearl, golden apple, golden carrot | Wiki lists MinuteTech as a tritagonist but gives no gear: redstone-player kit, all assumed. Enchantments and utility amounts are normal max-PvP picks (not from a source). |
| `/kit wifies` · Wifies | Tritagonists | netherite (untrimmed); sword, axe, shield, crossbow, arrow, totem of undying, ender pearl, golden apple, golden carrot, water bucket | Wiki lists Wifies as a tritagonist but gives no gear: standard netherite PvP kit, all assumed. Enchantments and utility amounts are normal max-PvP picks (not from a source). |
| `/kit mafia_untrimmed` · Mafia · Untrimmed Recruit | The Invisible Mafia | netherite (untrimmed); sword, shield, bow, arrow, totem of undying, ender pearl, golden apple, golden carrot, water bucket | Wiki: every Mafia member wears netherite and rank shows as an eye trim on the chestplate; new recruits wear it untrimmed. Enchantments and utility amounts are normal max-PvP picks (not from a source). |
| `/kit mafia_copper` · Mafia · Copper | The Invisible Mafia | netherite (eye/copper, untrimmed); sword, shield, bow, arrow, totem of undying, ender pearl, golden apple, golden carrot, water bucket | Wiki: every Mafia member wears netherite and rank shows as an eye trim on the chestplate; copper is the first rank. Enchantments and utility amounts are normal max-PvP picks (not from a source). |
| `/kit mafia_iron` · Mafia · Iron | The Invisible Mafia | netherite (eye/iron, untrimmed); sword, axe, shield, bow, arrow, totem of undying, ender pearl, golden apple, golden carrot, water bucket | Wiki: every Mafia member wears netherite and rank shows as an eye trim on the chestplate; iron rank. Enchantments and utility amounts are normal max-PvP picks (not from a source). |
| `/kit mafia_gold` · Mafia · Gold | The Invisible Mafia | netherite (eye/gold, untrimmed); sword, axe, shield, crossbow, arrow, totem of undying, ender pearl, golden apple, golden carrot, water bucket | Wiki: every Mafia member wears netherite and rank shows as an eye trim on the chestplate; gold rank. Enchantments and utility amounts are normal max-PvP picks (not from a source). |
| `/kit mafia_diamond` · Mafia · Diamond | The Invisible Mafia | netherite (eye/diamond, untrimmed); mace, sword, shield, wind charge, totem of undying, ender pearl, golden apple, golden carrot, water bucket | Wiki: every Mafia member wears netherite and rank shows as an eye trim on the chestplate; diamond members carry maces, and the rank is only won by a duel. Enchantments and utility amounts are normal max-PvP picks (not from a source). |
| `/kit clownpierce` · ClownPierce · Mafia Executioner | The Invisible Mafia | netherite (eye/netherite, untrimmed); mace, Executioner, sword, shield, wind charge, totem of undying, ender pearl, golden apple, golden carrot, water bucket | Wiki: every Mafia member wears netherite and rank shows as an eye trim on the chestplate; ClownPierce holds the netherite rank as executioner (later leader of the Nether Kingdom). Enchantments and utility amounts are normal max-PvP picks (not from a source). |
| `/kit ferremc` · FerreMC · Mafia Second-in-Command | The Invisible Mafia | netherite (eye/redstone, untrimmed); mace, sword, crossbow, arrow, wind charge, totem of undying, ender pearl, golden apple, golden carrot, water bucket | Wiki: every Mafia member wears netherite and rank shows as an eye trim on the chestplate; FerreMC holds the redstone rank as second-in-command (later second of the Nether Kingdom). Enchantments and utility amounts are normal max-PvP picks (not from a source). |
| `/kit marlowww` · Marlowww · Tomb Guard | The Invisible Mafia | netherite (eye/quartz, untrimmed); mace, sword, shield, wind charge, obsidian, totem of undying, ender pearl, golden apple, golden carrot, water bucket | Wiki: every Mafia member wears netherite and rank shows as an eye trim on the chestplate; Marlowww holds the quartz rank as guard of the Mafia Tomb. Enchantments and utility amounts are normal max-PvP picks (not from a source). |
| `/kit theobald` · TheobaldTheBird · Mafia Leader | The Invisible Mafia | netherite (sentry/gold); bow, crossbow, sword, tnt minecart, rail, flint and steel, arrow, potion, totem of undying, ender pearl, golden apple, golden carrot | Wiki: Theo leads the Invisible Mafia; bow, crossbow and TNT minecarts; full netherite with sentry trim in gold. Invisibility potions added for the 'Invisible' theme (assumed). Enchantments and utility amounts are normal max-PvP picks (not from a source). |
| `/kit flamefrags_mafia` · FlameFrags · Diamond Mafia | The Invisible Mafia | netherite (eye/diamond, untrimmed); mace, sword, shield, wind charge, totem of undying, ender pearl, golden apple, golden carrot | Wiki: before Season 2 FlameFrags was a diamond-tier Mafia member; his item page shows an eye-trimmed chestplate. Rest of the set assumed to match the Mafia rule (netherite, eye trim in diamond on the chest). Enchantments and utility amounts are normal max-PvP picks (not from a source). |
| `/kit council` · Warriors Council Member | Warriors Council | netherite (silence/netherite); sword, axe, shield, bow, arrow, totem of undying, ender pearl, golden apple, golden carrot, water bucket | Wiki: silence-trimmed netherite and a white shield with a black skull. Group disbanded. Enchantments and utility amounts are normal max-PvP picks (not from a source). |

### Season 2

| Kit | Group | Gear | Sourced / assumed |
|---|---|---|---|
| `/kit flamefrags` · FlameFrags | Protagonists | netherite (rib/gold, rib/redstone, silence/gold, silence/redstone); sword, spear, bow, shield, cobweb, arrow, totem of undying, ender pearl, golden apple, wind charge, golden carrot, water bucket, cobblestone | Wiki: newest protagonist, debuts in Season 2; sword, spear, bow, shield and cobwebs on the hotbar; trims rib, silence, redstone and gold (helmet: redstone trim on netherite per his item page). Pattern/material per piece otherwise assumed. Enchantments and utility amounts are normal max-PvP picks (not from a source). |
| `/kit flamefrags_thumbnail` · FlameFrags · Thumbnail Set | Protagonists | diamond (rib/redstone); Nightrider, spear, bow, shield, cobweb, arrow, totem of undying, ender pearl, golden apple, golden carrot | Wiki: his 'Thumbnail Trims' are rib trims on diamond armour. Material of the trim assumed redstone. Enchantments and utility amounts are normal max-PvP picks (not from a source). |
| `/kit wemmbu_s2` · Wemmbu · Season 2 | Protagonists | netherite (untrimmed); Heavy Core Mace, sword, elytra, totem of undying, wind charge, firework rocket, ender pearl, golden apple, golden carrot, water bucket | Wiki: in Season 2 Wemmbu stopped wearing his trimmed armour so nobody would rob him, and crafted a new mace from a Heavy Core during the Purge. So: untrimmed netherite plus the new mace. Enchantments and utility amounts are normal max-PvP picks (not from a source). |
| `/kit the_wraith` · The Wraith | The Wraiths | netherite (rib/emerald); trident, mace, elytra, tnt minecart, rail, flint and steel, bow, arrow, potion, totem of undying, firework rocket, ender pearl, golden apple, golden carrot, water bucket | Wiki: riptide trident, mace, elytra and TNT minecarts; netherite with rib trim, now emerald (earlier diamond); permanently invisible, so invisibility potions are included. Enchantments and utility amounts are normal max-PvP picks (not from a source). |
| `/kit wraith` · Wraith | The Wraiths | netherite (rib/emerald); mace, sword, elytra, potion, totem of undying, firework rocket, wind charge, ender pearl, golden apple, golden carrot | Wiki: Wraiths (Season 2+) wear emerald-trimmed armour. Pattern rib assumed from The Wraith's set. Enchantments and utility amounts are normal max-PvP picks (not from a source). |
| `/kit wraith_old` · Wraith · Old Diamond Rib | The Wraiths | netherite (rib/diamond); mace, sword, elytra, potion, totem of undying, firework rocket, wind charge, ender pearl, golden apple, golden carrot | Wiki: Wraiths previously wore diamond rib trims. Enchantments and utility amounts are normal max-PvP picks (not from a source). |
| `/kit null` · NULL Hunter | NULL | netherite (flow/netherite); sword, axe, shield, bow, arrow, totem of undying, ender pearl, golden apple, wind charge, golden carrot, water bucket | Wiki: ordinary NULL wear netherite with flow trim in netherite; shields have Unbreaking III and Mending (design unknown, plain shield). Enchantments and utility amounts are normal max-PvP picks (not from a source). |
| `/kit null_general` · NULL General | NULL | netherite (flow/netherite, flow/redstone); sword, axe, shield, crossbow, arrow, totem of undying, ender pearl, golden apple, wind charge, golden carrot, water bucket | Wiki: NULL Generals wear a redstone flow-trimmed chestplate on netherite (other pieces keep netherite flow). Enchantments and utility amounts are normal max-PvP picks (not from a source). |
| `/kit null_commander` · NULL Commander | NULL | netherite (flow/netherite, flow/quartz); mace, spear, sword, elytra, shield, firework rocket, totem of undying, ender pearl, golden apple, wind charge, golden carrot, water bucket | Wiki: NULL Commanders wear a quartz flow-trimmed chestplate; quartz ranks get elytra, maces and netherite spears. Enchantments and utility amounts are normal max-PvP picks (not from a source). |
| `/kit jamatop` · JamatoP | NULL | netherite (flow/emerald); sword, axe, shield, totem of undying, ender pearl, golden apple, wind charge, golden carrot, water bucket | Wiki: NULL General and leader of the PZ empire; sword, axe and shield; emerald-trimmed netherite (pattern flow assumed, as NULL). Enchantments and utility amounts are normal max-PvP picks (not from a source). |
| `/kit nk_entry` · Nether Kingdom · Entry-Level | Nether Kingdom | netherite (rib/redstone); sword, axe, shield, bow, arrow, totem of undying, potion, ender pearl, golden apple, golden carrot, water bucket, cobblestone | Wiki: Entry-Level members wear redstone-trimmed netherite. Pattern assumed rib (Nether theme). Enchantments and utility amounts are normal max-PvP picks (not from a source). |
| `/kit nk_silence` · Nether Kingdom · Silence Upgrade | Nether Kingdom | netherite (silence/redstone); sword, axe, shield, crossbow, arrow, totem of undying, potion, ender pearl, golden apple, golden carrot, water bucket, cobblestone | Wiki: the Entry-Level set upgrades to a silence armour trim (material kept redstone, assumed). Enchantments and utility amounts are normal max-PvP picks (not from a source). |
| `/kit clownpierce_king` · ClownPierce · Nether Kingdom Leader | Nether Kingdom | netherite (eye/netherite, silence/netherite); mace, Executioner, sword, elytra, wind charge, firework rocket, totem of undying, potion, ender pearl, golden apple, golden carrot, water bucket, cobblestone | Wiki: ClownPierce leads the Nether Kingdom (after being the Mafia executioner). His Nether Kingdom trims aren't listed: netherite eye kept from the Mafia rank, silence elsewhere (assumed). Enchantments and utility amounts are normal max-PvP picks (not from a source). |
| `/kit ferremc_nk` · FerreMC · Nether Kingdom Second | Nether Kingdom | netherite (eye/redstone, rib/redstone); mace, sword, crossbow, arrow, wind charge, totem of undying, potion, ender pearl, golden apple, golden carrot, water bucket, cobblestone | Wiki: FerreMC is the Nether Kingdom's second-in-command. Trim kept from his Mafia rank (eye/redstone chestplate), rest redstone rib (assumed). Enchantments and utility amounts are normal max-PvP picks (not from a source). |
| `/kit 4blaze` · 4Blaze · Commander | Nether Kingdom | netherite (rib/gold); sword, axe, bow, arrow, fire charge, totem of undying, potion, ender pearl, golden apple, golden carrot, water bucket, cobblestone | Wiki: Nether Kingdom commander (now dead); gold trim. Pattern assumed rib. Enchantments and utility amounts are normal max-PvP picks (not from a source). |
| `/kit emberrat` · EmberRat · Commander | Nether Kingdom | netherite (rib/resin); sword, crossbow, arrow, redstone, piston, observer, tnt minecart, rail, totem of undying, potion, ender pearl, golden apple, golden carrot, water bucket, cobblestone | Wiki: Nether Kingdom commander who builds redstone machines; resin trim (resin needs 1.21.4+, so on 1.21.1 the trim is left off). Pattern assumed rib. Enchantments and utility amounts are normal max-PvP picks (not from a source). |
| `/kit torrinthetitan` · TorrinTheTitan · Commander | Nether Kingdom | netherite (rib/gold, rib/redstone); axe, mace, shield, wind charge, totem of undying, potion, ender pearl, golden apple, golden carrot, water bucket, cobblestone | Wiki: Nether Kingdom commander whose set mixes redstone and gold trims. Pattern and pieces assumed. Enchantments and utility amounts are normal max-PvP picks (not from a source). |
| `/kit shoebilly` · ShoeBilly | Nether Kingdom | netherite (rib/redstone); mace, spear, elytra, firework rocket, wind charge, totem of undying, potion, ender pearl, golden apple, golden carrot, water bucket, cobblestone | Wiki: antagonist and Nether Kingdom commander; mace, spear and elytra. No armour listed: netherite with redstone rib assumed (Nether Kingdom). Enchantments and utility amounts are normal max-PvP picks (not from a source). |
| `/kit ashswagg` · Ashswagg · Nether Ruler | Nether Kingdom | netherite (untrimmed); sword, fishing rod, elytra, firework rocket, totem of undying, potion, ender pearl, golden apple, golden carrot, water bucket, cobblestone | Wiki: antagonist who ruled the Nether; elytra, fishing rod and sword. No armour listed: plain netherite assumed. Enchantments and utility amounts are normal max-PvP picks (not from a source). |
| `/kit lettucek` · LettuceK | Antagonists | netherite (untrimmed); mace, sword, elytra, totem of undying, firework rocket, wind charge, ender pearl, golden apple, golden carrot | Wiki: antagonist, one of the LAW leaders whose fall ends Season 2; mace, elytra, sword. No armour listed: plain netherite assumed. Enchantments and utility amounts are normal max-PvP picks (not from a source). |
| `/kit princezam` · PrinceZam | Antagonists | netherite (untrimmed); bow, sword, axe, arrow, shield, totem of undying, ender pearl, golden apple, golden carrot, water bucket | Wiki: antagonist; bow, sword, axe. No armour listed: plain netherite assumed. Enchantments and utility amounts are normal max-PvP picks (not from a source). |
| `/kit antaggg` · antaggg | Antagonists | netherite (untrimmed); crossbow, sword, axe, arrow, shield, totem of undying, ender pearl, golden apple, golden carrot, water bucket | Wiki: antagonist; crossbow, sword, axe. No armour listed: plain netherite assumed. Enchantments and utility amounts are normal max-PvP picks (not from a source). |
| `/kit theg0dofwar` · TheG0DofWar | Antagonists | netherite (untrimmed); sword, axe, elytra, firework rocket, totem of undying, ender pearl, golden apple, golden carrot | Wiki: antagonist; elytra, sword, axe. No armour listed: plain netherite assumed. Enchantments and utility amounts are normal max-PvP picks (not from a source). |
| `/kit law` · LAW Enforcer | Antagonists | netherite (ward/iron); sword, crossbow, shield, arrow, cobweb, totem of undying, ender pearl, golden apple, golden carrot | Wiki: LAW is led by Morr0w (later Deputy_Ace and LettuceK). No gear found anywhere: this kit is entirely assumed. Enchantments and utility amounts are normal max-PvP picks (not from a source). |
| `/kit mist` · Mist Civilization | Mist Civilization | netherite (bolt/diamond, bolt/quartz); sword, trident, shield, totem of undying, ender pearl, golden apple, golden carrot, water bucket | Wiki: bolt trim in diamond and quartz on all four pieces (Mist videos 1-2); which material goes where is assumed. Enchantments and utility amounts are normal max-PvP picks (not from a source). |
| `/kit yungyx` · yungyx | Other characters | netherite (flow/redstone, snout/redstone); sword, shield, totem of undying, ender pearl, golden apple, golden carrot, water bucket | Search result snippets: flow and snout trims in redstone, netherite sword and shield. Season and piece order assumed. Enchantments and utility amounts are normal max-PvP picks (not from a source). |
| `/kit naparizel` · Naparizel | Other characters | netherite (coast/netherite, rib/netherite, silence/netherite); sword, axe, shield, totem of undying, ender pearl, golden apple, golden carrot, water bucket | Search result snippets: coast, silence and rib trims. Materials, pieces and weapons assumed. Enchantments and utility amounts are normal max-PvP picks (not from a source). |

### Every season

| Kit | Group | Gear | Sourced / assumed |
|---|---|---|---|
| `/kit crystal_pvp` · Crystal PvP | Playstyles | netherite (untrimmed); sword, pickaxe, end crystal, obsidian, respawn anchor, glowstone, totem of undying, experience bottle, golden apple, ender pearl, golden carrot | Not a character: a standard crystal kit for practice duels. Enchantments and utility amounts are normal max-PvP picks (not from a source). |
| `/kit mace_pvp` · Mace PvP | Playstyles | netherite (untrimmed); mace, sword, elytra, wind charge, firework rocket, totem of undying, ender pearl, golden apple, golden carrot | Not a character: mace practice with wind charges, pearls and elytra. Enchantments and utility amounts are normal max-PvP picks (not from a source). |
| `/kit builder` · Base Builder | Playstyles | netherite (untrimmed); pickaxe, shovel, axe, stone bricks, oak planks, glass, torch, chest, water bucket, lava bucket, golden carrot | Not a character: tools and blocks to set up a base. Enchantments and utility amounts are normal max-PvP picks (not from a source). |
| `/kit orbital` · Orbital Strikes | Orbital strikes | stab, nuke, dog, chunk eater and wither strike items | Not a character. Operators only unless everyoneCanGetStrikes is on. |
