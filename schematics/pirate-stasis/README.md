# Pirate ship pearl stasis (Minecraft Java 1.21.11)

`pirate_pearl_stasis.litematic` is a Litematica schematic (format v7, data version 4671). `pirate_stasis_3d.html` is a 3D viewer that works offline: open it in any browser and click the buttons in the model to run the redstone.

- **Size:** 62 wide × 66 tall × 76 long, 78,214 blocks. The keel sits at the bottom of the schematic. The hold floor is 18 blocks up: the stasis shafts and all the wiring are under it.
- **The ship:** a curved dark oak hull with wales, portholes and a pointed bow with a skull figurehead and bowsprit. On top are a main deck with rails and lanterns, 3 masts with Jolly Roger sails, a crow's nest, rigging and an anchor on a chain.

## The hold

- **100 pearl stasis chambers** along three walls (40 north, 30 west, 30 east), in groups of 10, plus the captain's own on the stage. Each one has a numbered hanging sign (#1 to #100) with blank lines for a name.
- **Personal pull board:** 101 numbered buttons on the front of the stage, on two panels either side of the big skull. Each button has its own wire to its own trapdoor and pulls only that pearl. The left panel holds #1 to #64 and the right panel #65 to #100. The crimson button is the captain's.
- **Goat horn pull-all:** blow any goat horn **inside the black captain's booth** on the stage and every trapdoor closes at once.
- **Stage:** a lever lifts 3 chest minecarts out of the floor. There is armor-stand crew, a line of trident guards in enchanted diamond, and a big skull and crossbones with glowing eyes.
- **Hidden maces:** one under the dark oak trapdoor at the front of the stage, and one in an invisible item frame behind the 2nd trident guard right of the stairs.
- **Elder guardian alarm:** a pressure plate in the east doorway and a dark button at the east end of the stage. Each sets off a note block with a head tuned to the elder guardian's curse and lights a redstone lamp.
- **Lockdown:** the lever beside the east iron door holds it open. Flip it off and the door shuts.
- **Rum bar** with a counter, brewing stands holding Rum, barrels, shelves and a bartender. Barrel cargo piles, chains and lanterns hang from the beams. Cutlass and shield crests are on the walls.

## Up on deck

- **Captain's cabin** (stern), with a bed, map tables, the Captain's Log on a lectern, a jukebox with a disc, and Polly the parrot. Its roof is the quarterdeck with the ship's wheel.
- **Treasure vault** in the cabin corner. Turn the **Treasure Compass** in the item frame on the vault wall **3 clicks** and the iron door opens. Any other position keeps it shut. The button inside lets you out.
- **The brig** in the forecastle: iron bars, a chained skeleton prisoner and skulls.
- **Walk the plank:** it sticks out of the starboard rail and ends over a water pool beside the ship.
- **Secret entrance:** low in the starboard hull, next to the crates outside, is a hidden button. It pulls two hull planks in, and a ladder leads up into the hold. There is a button on the inside too.

## Using it

1. **Park a pearl:** crouch at the edge of a notch in the wall, look straight down and throw. It floats in a 9-deep bubble column.
2. **Name it:** write on the hanging sign above the notch.
3. **Pull yourself:** press your numbered button on the board. It takes about 4 seconds for the signal to travel. Clicking your trapdoor works too. Open the trapdoor again before your next throw.
4. **Pull everyone:** blow a goat horn in the captain's booth.

After pasting, some trapdoors may have closed while the redstone settled. Open them before throwing pearls.

## Don't break these

- The **barrel under the booth** (inside the stage) must keep its **4 stacks of 64**. It tunes the calibrated sculk sensor to goat horns.
- The **black wool** around and under the sensor stops horns blown anywhere else from reaching it.
- The **stone under the hold floor** is full of wiring (2,939 observers, 4,271 dust, 220 repeaters). Don't dig there.
- **Shroomlights and lanterns** keep every floor lit, so no mob can spawn and pop a pearl.

## Tested

The ship was loaded on a 1.21.11 server. These all worked:

- Each of the 101 board buttons closed only its own trapdoor.
- The horn signal pulled all 101 parked pearls.
- The alarm plate and button, the lockdown lever and both secret door buttons worked.
- The vault opened only at 3 clicks, and its exit button worked.
- No floor in the ship is dark enough for mobs to spawn.

## Rebuilding

`build.py` holds the design. `python3 export.py OUTDIR --state-fixes state_fixes.json` writes the `.litematic` and a vanilla structure `.nbt`, which you can load with `/place template`. `state_fixes.json` holds the block shapes the game computes, such as redstone wire and fence links.
