package pl.napojhelper.test;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import org.lwjgl.glfw.GLFW;
import pl.napojhelper.Config;
import pl.napojhelper.NapojHelper;
import pl.napojhelper.ScoreboardReader;
import pl.napojhelper.SettingsScreen;

import java.util.Locale;

/**
 * Nagrywa klatki demo (tylko z -Dnapoj.demo=true). Nazwa klatki = id sceny,
 * napisy dokleja tools/make_demo.py.
 */
public class DemoTest implements FabricClientGameTest {
    private int frame = 0;

    private void shot(ClientGameTestContext ctx, String scene, int count, int ticksBetween) {
        for (int i = 0; i < count; i++) {
            ctx.waitTicks(ticksBetween);
            ctx.takeScreenshot(scene + "_" + (frame++));
        }
    }

    private static void cmd(ClientGameTestContext ctx, String c) {
        ctx.runOnClient(mc -> mc.player.networkHandler.sendChatCommand(c));
    }

    private static void clearChat(ClientGameTestContext ctx) {
        ctx.runOnClient(mc -> mc.inGameHud.getChatHud().clear(false));
    }

    private static void look(ClientGameTestContext ctx, float yaw, float pitch) {
        ctx.runOnClient(mc -> { mc.player.setYaw(yaw); mc.player.setPitch(pitch); mc.player.lastYaw = yaw; mc.player.lastPitch = pitch; });
    }

    private static void summonPallet(TestServerContext srv, int x, int y, int z, int n) {
        String tag = "pal" + n;
        run(srv, String.format(Locale.ROOT,
            "summon block_display %d %d %d {Tags:[\"%s\"],block_state:{Name:\"minecraft:barrel\"},transformation:{left_rotation:[0f,0f,0f,1f],right_rotation:[0f,0f,0f,1f],translation:[0f,0f,0f],scale:[1.6f,0.8f,1.2f]}}",
            x, y, z, tag));
        run(srv, String.format(Locale.ROOT,
            "summon text_display %d.8 %d.6 %d.6 {Tags:[\"%s\"],billboard:\"center\",text:{\"text\":\"Paleta z puszkami\",\"color\":\"gold\",\"bold\":true}}",
            x, y + 1, z, tag));
    }

    private static void run(TestServerContext srv, String c) {
        srv.runCommand(c);
    }

    @Override
    public void runTest(ClientGameTestContext ctx) {
        if (!Boolean.getBoolean("napoj.demo")) return;
        try (TestSingleplayerContext sp = ctx.worldBuilder().create()) {
            sp.getClientWorld().waitForChunksRender();
            var s = sp.getServer();
            s.runCommand("time set 6000");
            s.runCommand("gamerule doDaylightCycle false");
            s.runCommand("gamerule doMobSpawning false");

            int[] p = ctx.computeOnClient(mc -> new int[]{mc.player.getBlockX(), mc.player.getBlockY(), mc.player.getBlockZ()});
            int bx = p[0], by = p[1], bz = p[2];

            ctx.runOnClient(mc -> {
                Config c = NapojHelper.cfg;
                c.pallets.clear(); c.targets.clear(); c.bossSet = false; c.sessionStart = 0;
                c.drinks = 0; c.caughtThisEvent = 0; c.drinkChatRegex = ""; c.palletSignatures.clear();
                c.learnedRespawnSec = 0; c.palletRespawnSec = 0; c.alertSeconds = 60; c.hudVisible = true;
                c.hudScale = 1.0; c.hudCompact = false; c.hudX = 4; c.hudY = 4; c.hudBgAlpha = 0x90; c.showUnknownEvents = false; c.expandOnlyNext = true;
                ScoreboardReader.llamaFound = false; ScoreboardReader.llamaLine = null;
                c.targets.add(new Config.Target("Klucz eventowy", 100));
            });

            int[][] pallets = {{9, 6}, {-12, 14}, {20, -10}, {-6, -18}};
            s.runCommand("tp @p " + bx + ".5 " + by + " " + bz + ".5 30 15");
            ctx.waitTicks(10);

            // 1. start — nic jeszcze nie wiadomo
            shot(ctx, "s01", 3, 10);

            // 2. sesja start (I)
            ctx.getInput().pressKey(GLFW.GLFW_KEY_I);
            shot(ctx, "s02", 2, 10);
            clearChat(ctx);

            // 3. palety pojawiają się jako entity — mod sam je wykrywa
            for (int i = 0; i < pallets.length; i++) {
                summonPallet(s, bx + pallets[i][0], by, bz + pallets[i][1], i);
                shot(ctx, "s03", 1, 12);
            }
            s.runCommand(String.format(Locale.ROOT, "tp @p %d.5 %d %d.5 facing %d %d %d", bx, by, bz, bx + 9, by, bz + 6));
            shot(ctx, "s03", 2, 10);

            // 4. obracanie — strzałka pokazuje kierunek
            for (int yaw = 0; yaw < 360; yaw += 30) {
                look(ctx, yaw, 12);
                shot(ctx, "s04", 1, 3);
            }

            // 5. idziesz do najbliższej
            int tx = bx + 9, tz = bz + 6;
            for (int st = 1; st <= 5; st++) {
                double fx = bx + (tx - bx) * st / 6.0, fz = bz + (tz - bz) * st / 6.0;
                s.runCommand(String.format(Locale.ROOT, "tp @p %.2f %d %.2f facing %d %d %d", fx, by, fz, tx, by, tz));
                shot(ctx, "s05", 1, 4);
            }

            // 6. ktoś zebrał paletę — entity znika, start odliczania
            s.runCommand("kill @e[tag=pal0]");
            shot(ctx, "s06", 4, 10);

            // 7. paleta wraca — mod mierzy czas odnowienia
            ctx.waitTicks(120);
            summonPallet(s, tx, by, tz, 0);
            shot(ctx, "s07", 3, 10);

            // 8. scoreboard
            String[] sbc = {
                "scoreboard objectives add sb dummy {\"text\":\"STREFA NAPOJOWA\",\"color\":\"gold\",\"bold\":true}",
                "scoreboard objectives setdisplay sidebar sb",
                "team add l1", "team modify l1 prefix {\"text\":\"Napoje: \",\"color\":\"aqua\"}",
                "team join l1 §1", "scoreboard players set §1 sb 6",
                "team add l2", "team modify l2 prefix {\"text\":\"Lama:\",\"color\":\"light_purple\"}",
                "team join l2 §2", "scoreboard players set §2 sb 5",
                "team add l3", "team join l3 §3", "scoreboard players set §3 sb 4",
                "scoreboard players set ev sb 3",
                "scoreboard players display name ev sb {\"text\":\"Event: Puszki TRWA\",\"color\":\"yellow\"}",
                "scoreboard players set gr sb 2",
                "scoreboard players display name gr sb {\"text\":\"Gracze: 37\"}",
                "scoreboard players set ip sb 1",
                "scoreboard players display name ip sb {\"text\":\"anarchia.gg\",\"color\":\"gray\"}"
            };
            for (String c : sbc) run(s, c);
            for (int i = 0; i < 5; i++) {
                run(s, "team modify l1 suffix {\"text\":\"" + (60 + i * 4) + "\",\"color\":\"white\"}");
                run(s, "team modify l3 prefix {\"text\":\" X: " + (bx + 60 - i * 4) + " Z: " + (bz - 45 + i * 3) + "\"}");
                shot(ctx, "s08", 1, 8);
            }

            // 9. alert przed eventem
            ctx.runOnClient(mc -> NapojHelper.cfg.alertSeconds = 3600);
            shot(ctx, "s09", 3, 10);
            ctx.runOnClient(mc -> NapojHelper.cfg.alertSeconds = 60);
            clearChat(ctx);

            // 10. okno ustawień (H)
            ctx.setScreen(() -> new SettingsScreen(null));
            shot(ctx, "s10", 3, 10);
            ctx.runOnClient(mc -> { NapojHelper.cfg.hudX = 20; NapojHelper.cfg.hudY = 40; });
            shot(ctx, "s11", 2, 6);
            ctx.runOnClient(mc -> NapojHelper.cfg.hudScale = 0.75);
            shot(ctx, "s12", 2, 6);
            ctx.runOnClient(mc -> NapojHelper.cfg.hudCompact = true);
            shot(ctx, "s13", 3, 6);
            ctx.setScreen(() -> null);
            shot(ctx, "s14", 3, 10);
            ctx.runOnClient(mc -> { Config c = NapojHelper.cfg; c.hudCompact = false; c.hudScale = 1.0; c.hudX = 4; c.hudY = 4; });

            // 11. komendy
            ctx.runOnClient(mc -> NapojHelper.cfg.hudVisible = false);
            String[][] cmds = {{"s15", "napoj skanuj"}, {"s16", "napoj event"}, {"s17", "napoj plan"}, {"s18", "napoj budzet 20"}};
            for (String[] c : cmds) {
                cmd(ctx, c[1]);
                shot(ctx, c[0], 3, 10);
                clearChat(ctx);
            }
            ctx.runOnClient(mc -> NapojHelper.cfg.hudVisible = true);
            shot(ctx, "s19", 2, 10);
        }
    }
}
