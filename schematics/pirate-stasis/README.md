# Pirate pearl stasis hall (Minecraft Java 1.21.11)

`pirate_pearl_stasis.litematic` is a Litematica schematic (format v7, data version 4671).

- **Size:** 51 wide × 29 tall × 47 long. The floor is 10 blocks above the schematic's bottom: the stasis shafts and the redstone go underground.
- **100 pearl stasis chambers** along three brick walls (40 north, 30 east, 30 west), in groups of 10, plus the captain's own on the stage.
- **Goat horn pull-all:** blow any goat horn **inside the black captain's booth** on the stage and every trapdoor closes at once.
- **High stage** (3 blocks) with a lever that lifts 3 chest minecarts out of the floor, armor-stand crew, a line of 8 trident guards in enchanted diamond in front of the stage, cannons, and a **big skull and crossbones** with glowing magma eyes above it.
- **Elder guardian alarm:** a stone pressure plate in the east doorway and a dark button at the east end of the stage each set off a note block hidden in the wall. A head on each note block makes it play the elder guardian's curse.
- **Pirate dressing:** barrel cargo piles with lanterns and candles, barrel tables, and a crest over every inner pillar and either side of the skull: a Jolly Roger shield between two iron swords named Cutlass.
- **Hidden maces:** one under the dark oak trapdoor at the front of the stage, and one in an invisible item frame on the stage wall behind the 6th trident guard (2nd guard right of the stairs).

## Using it

1. **Park a pearl:** crouch at the edge of a notch in the wall, look straight down and throw. It drops into a 9-deep bubble column and floats there.
2. **Name it:** right-click the hanging sign above the notch (each is numbered #1 to #100).
3. **Pull yourself:** right-click your trapdoor: it closes on your pearl and you teleport to it. Open it again before throwing your next pearl.
4. **Pull everyone:** stand in the captain's booth and blow a goat horn. Re-open trapdoors afterwards (right-click each).

## Don't break these

- The **barrel under the booth** (inside the stage) must keep its **4 stacks of 64**. It tunes the calibrated sculk sensor to goat horns, so pearl throws, footsteps and trapdoors don't set it off.
- The **black wool** around and under the sensor stops horns blown anywhere else from reaching it.
- The **shroomlights in the floor, stage and ceiling** keep mobs from spawning. A mob walking into a notch would pop a pearl.

## Rebuilding

`build.py` holds the design; `python3 export.py OUTDIR --state-fixes state_fixes.json` writes the `.litematic` and a vanilla structure `.nbt` (load with `/place template`). `state_fixes.json` holds the redstone-wire shapes as the game computes them.
