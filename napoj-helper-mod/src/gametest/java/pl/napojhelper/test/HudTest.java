package pl.napojhelper.test;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import pl.napojhelper.Config;
import pl.napojhelper.NapojHelper;

public class HudTest implements FabricClientGameTest {
    @Override
    public void runTest(ClientGameTestContext ctx) {
        if (Boolean.getBoolean("napoj.demo")) return;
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
            // scoreboard jak na serwerach: tekst w prefiksach drużyn + display name
            String[] cmds = {
                "scoreboard objectives add sb dummy {\"text\":\"ANARCHIA.GG\",\"color\":\"gold\",\"bold\":true}",
                "scoreboard objectives setdisplay sidebar sb",
                "team add l1", "team modify l1 prefix {\"text\":\"Napoje: \",\"color\":\"aqua\"}",
                "team modify l1 suffix {\"text\":\"1 234\",\"color\":\"white\"}",
                "team join l1 §1", "scoreboard players set §1 sb 5",
                "team add l2", "team modify l2 prefix {\"text\":\"Lama (event):\",\"color\":\"light_purple\"}",
                "team join l2 §2", "scoreboard players set §2 sb 4",
                "team add l3", "team modify l3 prefix {\"text\":\" X: 120 Y: 70 Z: -340\"}",
                "team join l3 §3", "scoreboard players set §3 sb 3",
                "scoreboard players set boss sb 2",
                "scoreboard players display name boss sb {\"text\":\"Boss event: 12:30\",\"color\":\"red\"}",
                "scoreboard players set gracz sb 1",
                "scoreboard players display name gracz sb {\"text\":\"Gracze: 37\"}"
            };
            for (String c : cmds) sp.getServer().runCommand(c);
            ctx.waitTicks(40);
            ctx.runOnClient(mc -> {
                System.out.println("NAPOJ-TEST " + pl.napojhelper.ScoreboardReader.dump().replace('\n', '|'));
                if (!Integer.valueOf(1234).equals(pl.napojhelper.ScoreboardReader.drinks))
                    throw new AssertionError("napoje: " + pl.napojhelper.ScoreboardReader.drinks);
                if (!pl.napojhelper.ScoreboardReader.llamaFound || pl.napojhelper.ScoreboardReader.llamaX != 120
                        || pl.napojhelper.ScoreboardReader.llamaY != 70 || pl.napojhelper.ScoreboardReader.llamaZ != -340)
                    throw new AssertionError("lama zle");
            });
            ctx.takeScreenshot("napoj-hud");
        }
    }
}
