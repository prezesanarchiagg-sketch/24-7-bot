package pl.obsifarm.test;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.block.entity.ChestBlockEntity;
import net.minecraft.item.Items;
import net.minecraft.util.math.BlockPos;
import pl.obsifarm.ObsiConfig;
import pl.obsifarm.ObsiFarm;

import java.util.Locale;

/** Pełny cykl farmy w singleplayerze: /tp zamiast /home, prawdziwy portal i Nether. */
public class FarmTest implements FabricClientGameTest {
    @Override
    public void runTest(ClientGameTestContext ctx) {
        boolean demo = Boolean.getBoolean("obsi.demo");
        try (TestSingleplayerContext sp = ctx.worldBuilder().adjustSettings(c -> c.setCheatsEnabled(true)).create()) {
            sp.getClientWorld().waitForChunksRender();
            var s = sp.getServer();
            int[] p = ctx.computeOnClient(mc -> new int[]{mc.player.getBlockX(), mc.player.getBlockY(), mc.player.getBlockZ()});
            int bx = p[0], by = p[1], bz = p[2];
            for (String c : new String[]{
                "time set 6000", "gamerule doDaylightCycle false", "gamerule doMobSpawning false",
                "gamemode survival @p", "clear @p",
                "give @p diamond_pickaxe[enchantments={efficiency:5}]",
                "effect give @p haste infinite 4 true", "effect give @p resistance infinite 4 true",
                "effect give @p fire_resistance infinite 0 true", "effect give @p saturation infinite 0 true",
                // portal w overworldzie (oś X), rama 4x5
                String.format(Locale.ROOT, "fill %d %d %d %d %d %d obsidian", bx + 3, by - 1, bz + 4, bx + 6, by + 3, bz + 4),
                String.format(Locale.ROOT, "fill %d %d %d %d %d %d nether_portal[axis=x]", bx + 4, by, bz + 4, bx + 5, by + 2, bz + 4),
                // skrzynki
                String.format(Locale.ROOT, "setblock %d %d %d chest", bx - 8, by, bz - 8),
                String.format(Locale.ROOT, "setblock %d %d %d chest", bx - 10, by, bz - 8),
            }) s.runCommand(c);
            ctx.waitTicks(40);

            ctx.runOnClient(mc -> {
                ObsiConfig c = ObsiFarm.cfg;
                c.homeCommand = "{name}";
                c.farmHome = String.format(Locale.ROOT, "execute in minecraft:overworld run tp @s %d.5 %d %d.5 0 0", bx + 5, by, bz + 2);
                c.chestHome = String.format(Locale.ROOT, "execute in minecraft:overworld run tp @s %d.5 %d %d.5 180 0", bx - 9, by, bz - 6);
                c.depositWhenFreeSlots = 34; // po pierwszym cyklu (kilof + obsydian) idzie do skrzynek
                c.totalCycles = 0; c.totalObsidian = 0;
                c.minHealth = 4;
                ObsiFarm.bot.start(mc);
            });

            int target = 3;
            int frame = 0;
            for (int t = 0; t < 20 * 240; t += 20) {
                ctx.waitTicks(20);
                if (demo && t % 20 == 0) ctx.takeScreenshot("f_" + (frame++));
                boolean done = ctx.computeOnClient(mc -> ObsiFarm.cfg.totalCycles >= target || !ObsiFarm.bot.running());
                if (done) break;
            }
            ctx.waitTicks(40);
            String summary = ctx.computeOnClient(mc -> "cycles=" + ObsiFarm.cfg.totalCycles + " obsidian=" + ObsiFarm.cfg.totalObsidian
                    + " running=" + ObsiFarm.bot.running() + " state=" + ObsiFarm.bot.state + " msg=" + ObsiFarm.bot.lastMessage);
            int inChests = s.computeOnServer(server -> {
                int n = 0;
                for (BlockPos cp : new BlockPos[]{new BlockPos(bx - 8, by, bz - 8), new BlockPos(bx - 10, by, bz - 8)}) {
                    if (server.getOverworld().getBlockEntity(cp) instanceof ChestBlockEntity ch) {
                        for (int i = 0; i < ch.size(); i++) if (ch.getStack(i).isOf(Items.OBSIDIAN)) n += ch.getStack(i).getCount();
                    }
                }
                return n;
            });
            System.out.println("OBSI-TEST " + summary + " inChests=" + inChests);
            ctx.runOnClient(mc -> ObsiFarm.bot.stop(mc, "koniec testu"));
            if (demo) ctx.takeScreenshot("f_end");
            boolean ok = ctx.computeOnClient(mc -> ObsiFarm.cfg.totalCycles >= target);
            if (!ok) throw new AssertionError("Farma nie zrobiła " + target + " cykli: " + summary);
            if (inChests < 10) throw new AssertionError("W skrzynkach za mało obsydianu: " + inChests);
        }
    }
}
