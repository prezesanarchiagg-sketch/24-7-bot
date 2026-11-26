package pl.napojhelper.test;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import pl.napojhelper.Config;
import pl.napojhelper.NapojHelper;

public class HudTest implements FabricClientGameTest {
    @Override
    public void runTest(ClientGameTestContext ctx) {
        try (TestSingleplayerContext sp = ctx.worldBuilder().create()) {
            sp.getClientWorld().waitForChunksRender();
            ctx.runOnClient(mc -> {
                Config c = NapojHelper.cfg;
                c.pallets.clear();
                String dim = mc.world.getRegistryKey().getValue().toString();
                int px = mc.player.getBlockX(), py = mc.player.getBlockY(), pz = mc.player.getBlockZ();
                c.pallets.add(new Config.Pallet("Paleta A", dim, px + 10, py, pz + 3));
                c.pallets.add(new Config.Pallet("Paleta B", dim, px - 20, py, pz + 15));
                c.pallets.add(new Config.Pallet("Paleta C", dim, px + 30, py + 5, pz - 8));
                Config.Pallet d = new Config.Pallet("Paleta D", dim, px + 5, py, pz - 25);
                d.collectedAt = System.currentTimeMillis();
                c.pallets.add(d);
                c.bossSet = true; c.bossDim = dim; c.bossX = px - 40; c.bossY = py; c.bossZ = pz - 40;
                c.sessionStart = System.currentTimeMillis() - 7 * 60_000L;
                c.drinks = 57;
                c.targets.clear();
                c.targets.add(new Config.Target("Klucz", 40));
                c.targets.add(new Config.Target("Miecz eventowy", 200));
            });
            ctx.waitTicks(40);
            ctx.takeScreenshot("napoj-hud");
        }
    }
}
