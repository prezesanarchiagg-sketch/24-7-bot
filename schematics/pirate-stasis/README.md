# Pirate ship pearl stasis (Minecraft Java 1.21.11)

`pirate_pearl_stasis.litematic` is a Litematica schematic (format v7, data version 4671). `pirate_stasis_3d.html` is a 3D viewer that works offline: open it in any browser and click the buttons in the model to run the redstone.

- **Size:** 59 wide × 58 tall × 67 long, 77,474 blocks (shorter bow, bowsprit and masts than before; every room and gadget is still in it). The keel sits at the bottom of the schematic. The hold floor is 18 blocks up: the stasis shafts and all the wiring are under it.
- **The ship:** a curved dark oak hull with wales, portholes and a pointed bow with a skull figurehead and bowsprit. On top are a main deck with rails and lanterns, 3 masts with Jolly Roger sails, a crow's nest, rigging and an anchor on a chain.

## The hold

- **100 pearl stasis chambers** along three walls (40 north, 30 west, 30 east), in groups of 10, plus the captain's own on the stage. Each one has a numbered hanging sign (#1 to #100) with blank lines for a name.
- **Personal pull board:** 101 numbered buttons on the front of the stage, on two panels either side of the big skull. Each button has its own wire to its own trapdoor and pulls only that pearl. The left panel holds #1 to #64 and the right panel #65 to #100. The crimson button is the captain's.
- **Goat horn pull-all:** stand on the **horn spot** on the stage (the plank tile in the red wool, with a glowing goat horn in a frame on it) and blow any goat horn. Every pearl is pulled at once.
- **Trapdoors that reopen by themselves:** every trapdoor is held open by power from a column of redstone torches hidden in the hull behind it. A pull cuts that power for a moment: the trapdoor shuts, the pearl is pulled, and it springs open again. In front of each shaft the floor has a slab step, so a player who is pulled can swim up and climb out.
- **Stage:** a lever lifts 3 chest minecarts out of the floor. There is armor-stand crew, a line of trident guards in enchanted diamond, and a big skull and crossbones with glowing eyes.
- **Three hidden heavy cores** are sealed inside solid walls somewhere in the ship. Nothing on the outside gives them away, and the 3D viewer doesn't show them.
- **Hidden maces:** one under the dark oak trapdoor at the front of the stage, and one in an invisible item frame behind the 2nd trident guard right of the stairs.
- **Elder guardian alarm:** a pressure plate in the east doorway and a dark button at the east end of the stage. Each sets off a note block with a head tuned to the elder guardian's curse and lights a redstone lamp.
- **Lockdown:** the lever beside the east iron door holds it open. Flip it off and the door shuts.
- **Rum bar** with a counter, brewing stands holding Rum, barrels, shelves and a bartender. Barrel cargo piles, chains and lanterns hang from the beams. Cutlass and shield crests are on the walls.

## Up on deck

- **Armory with auto regear** (deckhouse on the port side). There are 5 booths, one per kit. Step into a booth and press the button at eye level:
  - 4 dispensers put the kit's full armor straight onto you;
  - a 5th dispenser throws you a totem;
  - a dropper above your head drops the kit's shulker box.

  Each booth holds 30 kit boxes: 3 in the dropper and 27 spares in the barrel above it, which a hopper feeds down automatically. An armor stand in front of each booth shows the kit, and there's an anvil, smithing table and grindstone.

| Kit | Armor | Shulker box |
|---|---|---|
| **Cutlass Kit** (black box) | netherite | Cutlass sword, axe, bow, crossbow, shield, arrows, golden apples, 8 enchanted golden apples, pearls, 3 totems, strength, speed and fire resistance splash potions, water bucket, cobwebs, steak, XP bottles |
| **Crystal Kit** (purple) | netherite, blast protection leggings | sword, pickaxe, 256 end crystals, 192 obsidian, 64 respawn anchors, 128 glowstone, 5 totems, apples, pearls, XP, potions |
| **Mace Kit** (gray) | netherite | Skull Crusher (density, wind burst) and Armor Breaker (breach) maces, Cutlass, elytra, 128 rockets, 192 wind charges, pearls, apples, 4 totems, strength and slow falling potions, water bucket |
| **Trident Kit** (cyan) | netherite | Sea Spear (loyalty, channeling) and Storm Rider (riptide) tridents, sword, crossbow, shield, conduit, turtle master and water breathing potions, apples, pearls, 4 totems |
| **Builder Kit** (brown) | diamond, soul speed boots | fortune and silk touch pickaxes, shovel, axe, shears, 300+ ship blocks (planks, logs, glass), scaffolding, ladders, torches, lanterns, chains, water buckets, pearls, totems |

  All gear is max enchanted with Mending. Armor has Protection IV, Respiration, Aqua Affinity, Swift Sneak, Feather Falling and Depth Strider.
- **Automatic deck lights:** every deck lamp post has a redstone lamp under an inverted daylight detector. They switch on at dusk and in storms, and off at dawn.
- **Ship's bell** on the quarterdeck: press the button beside it to ring it.
- **More detail:** 2 lifeboats on deck, a capstan at the bow, a treasure map in the cabin, cobwebs in the hold corners and Jolly Roger banners on the armory.

- **Captain's cabin** (stern), with a bed, map tables, the Captain's Log on a lectern, a jukebox with a disc, and Polly the parrot. Its roof is the quarterdeck with the ship's wheel.
- **Treasure vault** in the cabin corner. Turn the **Treasure Compass** in the item frame on the vault wall **3 clicks** and the iron door opens. Any other position keeps it shut. The button inside lets you out.
- **The brig** in the forecastle: iron bars, a chained skeleton prisoner and skulls.
- **Walk the plank:** it sticks out of the starboard rail and ends over a water pool beside the ship.
- **Secret entrance:** low in the starboard hull, next to the crates outside, is a hidden button. It pulls two hull planks in, and a ladder leads up into the hold. There is a button on the inside too.

## Using it

1. **Park a pearl:** crouch at the edge of a notch in the wall, look straight down and throw. It floats in a 9-deep bubble column.
2. **Name it:** write on the hanging sign above the notch.
3. **Pull yourself:** press your numbered button on the board. It takes 2 to 6 seconds for the signal to travel. The trapdoor opens again by itself.
4. **Pull everyone:** stand on the horn spot on the stage and blow a goat horn.
5. **Regear:** step into a booth in the armory and press the button. Restock from the barrel above each booth, and refill the dispensers with armor and totems.

Don't close a trapdoor by hand: the power keeps it open, so it would only flip back.

## Don't break these

- The **barrel under the horn spot** (inside the stage) must keep its **4 stacks of 64**. It tunes the calibrated sculk sensor to goat horns.
- The **black wool** around and under the sensor stops horns blown anywhere else from reaching it. The black wool canopy under the deck above the horn spot stops horns and pearls thrown on deck from setting it off.
- The **stone under the hold floor** is full of wiring (2,583 observers, 4,548 dust, 541 repeaters). Don't dig there.
- The **hull walls** next to the stasis hide 907 redstone torches that hold the trapdoors open. Don't break the hull planks there.
- **Shroomlights and lanterns** keep every floor lit, so no mob can spawn and pop a pearl.

## Tested

The ship was loaded on a 1.21.11 server. These all worked:

- Each of the 101 board buttons pulled only its own pearl, in 2.4 to 5.8 seconds, and its trapdoor opened again.
- The horn signal pulled all 101 parked pearls and every trapdoor opened again.
- A player pulled by their button swam up and climbed out over the slab step.
- The alarm plate and button, the lockdown lever and both secret door buttons worked.
- The vault opened only at 3 clicks, and its exit button worked.
- In each armory booth, one button press equipped all 4 armor pieces and gave the totem and the right kit box. No other booth fired.
- The deck lamps were off at noon and on at midnight. The bell button rings the bell.
- No floor in the ship is dark enough for mobs to spawn.

## Rebuilding

`build.py` holds the design. `python3 export.py OUTDIR --state-fixes state_fixes.json` writes the `.litematic` and a vanilla structure `.nbt`, which you can load with `/place template`. `state_fixes.json` holds the block shapes the game computes, such as redstone wire and fence links.
