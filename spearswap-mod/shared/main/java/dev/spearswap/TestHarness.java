package dev.spearswap;

import dev.spearswap.compat.Compat;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.registry.Registries;
import net.minecraft.server.MinecraftServer;

/** Dev-only test, on with -Dspearswap.test: sets up a hotbar in singleplayer and logs every slot change. */
final class TestHarness {
    private TestHarness() {}
    private static int t = 0, last = -1, zhp = -1;

    static void start() {
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            if (mc.player == null || mc.getServer() == null) return;
            t++;
            MinecraftServer s = mc.getServer();
            String name = mc.player.getName().getString();
            if (t == 40) s.execute(() -> {
                Compat.run(s, "gamemode survival " + name);
                Compat.run(s, "effect give " + name + " resistance infinite 255 true");
                Compat.run(s, "effect give " + name + " saturation infinite 255 true");
                Compat.run(s, "execute at " + name + " run fill ~-3 ~-1 ~-3 ~3 ~-1 ~3 obsidian");
                Compat.run(s, "execute at " + name + " run fill ~-3 ~ ~-3 ~3 ~30 ~3 air");
                Compat.run(s, "clear " + name);
                Compat.run(s, "item replace entity " + name + " hotbar.0 with " + (Compat.HAS_SPEARS ? "netherite_spear" : "trident"));
                Compat.run(s, "item replace entity " + name + " hotbar.1 with netherite_sword");
                Compat.run(s, "item replace entity " + name + " hotbar.3 with diamond_axe");
                Compat.run(s, "item replace entity " + name + " inventory.10 with mace");
                Compat.run(s, "time set day");
                Compat.run(s, "execute as " + name + " at @s run tp @s ~ ~ ~ 0 0");
                Compat.run(s, "execute at " + name + " run summon zombie ~ ~ ~2.5 {NoAI:1b,CustomName:\"SSZ\",Health:200f,attributes:[{id:\"minecraft:max_health\",base:200}]}");
            });
            if (t == 60) { Compat.select(mc.player, 0); Config.autoSwap = false; SpearSwapClient.LOG.info("SSREADY keys"); }
            if (t == 400) { s.execute(() -> Compat.run(s, "execute as " + name + " at @s run tp @s ~ ~25 ~")); SpearSwapClient.LOG.info("SSREADY air"); }
            for (net.minecraft.entity.Entity e : mc.world.getEntities()) {
                if (e instanceof net.minecraft.entity.mob.ZombieEntity z && z.hasCustomName() && "SSZ".equals(z.getCustomName().getString()) && (int) z.getHealth() != zhp) {
                    zhp = (int) z.getHealth();
                    SpearSwapClient.LOG.info("SSZOMBIE t={} health={}", t, zhp);
                }
            }
            int sel = Compat.selected(mc.player);
            if (sel != last) {
                last = sel;
                SpearSwapClient.LOG.info("SSTEST t={} selected={} ({}) fall={}", t, sel,
                        Registries.ITEM.getId(mc.player.getInventory().getStack(sel).getItem()).getPath(), (int) mc.player.fallDistance);
            }
        });
    }
}
