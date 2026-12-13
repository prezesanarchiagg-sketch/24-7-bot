package dev.smpkits;

import dev.smpkits.compat.Compat;
import net.minecraft.block.Blocks;
import net.minecraft.entity.EntityType;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;

import java.util.List;

/** Developer test only (-Dsmpkits.striketest): fires every strike near the first player and logs what happened. */
final class StrikeTest {
    private StrikeTest() {}
    private static int ticks;
    private static BlockPos base, stabAt;

    static void register() {
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (server.getPlayerManager().getPlayerList().isEmpty()) return;
            ServerPlayerEntity p = server.getPlayerManager().getPlayerList().get(0);
            ServerWorld w = Compat.world(p);
            ticks++;
            if ("show".equals(System.getProperty("smpkits.striketest"))) {
                // Puts nine rods at a time in the hotbar, for screenshots of the models.
                if (ticks % 100 == 40) {
                    int set = (ticks - 40) / 100;
                    Strikes.Type[] all = Strikes.Type.values();
                    for (int i = 0; i < 9; i++) {
                        int k = set * 9 + i;
                        p.getInventory().setStack(i, k < all.length ? Strikes.stack(all[k], 1) : ItemStack.EMPTY);
                    }
                    p.refreshPositionAndAngles(p.getX(), p.getY(), p.getZ(), p.getYaw(), 10);
                    p.playerScreenHandler.sendContentUpdates();
                    SmpKits.LOG.info("SHOWSET {}", set);
                }
                return;
            }
            if ("all".equals(System.getProperty("smpkits.striketest"))) { all(w, p); return; }
            if ("spear".equals(System.getProperty("smpkits.striketest"))) {
                if (ticks == 50) {
                    p.changeGameMode(net.minecraft.world.GameMode.SURVIVAL);
                    BlockPos c = p.getBlockPos().up(3);
                    for (int dx = -3; dx <= 3; dx++) for (int dz = -3; dz <= 3; dz++) {
                        w.setBlockState(c.add(dx, -1, dz), Blocks.OBSIDIAN.getDefaultState());
                        for (int dy = 0; dy < 20; dy++) w.setBlockState(c.add(dx, dy, dz), Blocks.AIR.getDefaultState());
                    }
                    p.refreshPositionAndAngles(c.getX() + 0.5, c.getY(), c.getZ() + 0.5, 0, 0);
                    p.setHealth(p.getMaxHealth());
                }
                if (ticks == 60 || ticks == 260) {
                    String[] bar = {"netherite_spear", "netherite_sword", "mace", "diamond_axe"};
                    for (int i = 0; i < bar.length; i++) p.getInventory().setStack(i, Compat.stack(bar[i], 1));
                    SpearSwap.set(p, true);
                    Compat.selectSlot(p, 0);
                    p.playerScreenHandler.sendContentUpdates();
                    if (ticks == 260) p.refreshPositionAndAngles(p.getX(), p.getY() + 14, p.getZ(), p.getYaw(), 0);
                    SmpKits.LOG.info("SPEARREADY {}", ticks == 60 ? "ground" : "air");
                }
                if ((ticks > 60 && ticks < 200 || ticks > 260 && ticks < 330) && ticks % 2 == 0) {
                    int sel = Compat.selectedSlot(p);
                    SmpKits.LOG.info("SPEARTEST t={} selected={} ({}) fall={}", ticks, sel, SpearSwap.id(p.getInventory().getStack(sel)), (int) p.fallDistance);
                }
                return;
            }
            if ("shulker".equals(System.getProperty("smpkits.striketest"))) {
                if (ticks == 100) {
                    // No cooldown: two rods fired straight after each other both go off.
                    p.refreshPositionAndAngles(p.getX(), p.getY(), p.getZ(), 0, 80);
                    ItemStack a = Strikes.stack(Strikes.Type.DOG, 1), b = Strikes.stack(Strikes.Type.DOG, 1);
                    boolean fa = Strikes.onUse(p, a), fb = Strikes.onUse(p, b);
                    int wolves = w.getEntitiesByType(EntityType.WOLF, e -> e.isTamed()).size();
                    SmpKits.LOG.info("STRIKESHULKER two rods in a row: used={} {}, tamed wolves now {}", fa, fb, wolves);
                    StrikeCommand.giveShulkers(p.getCommandSource(), List.of(p), "all");
                }
                if (ticks == 140) {
                    int boxes = 0, rods = 0;
                    for (int i = 0; i < p.getInventory().size(); i++) {
                        ItemStack st = p.getInventory().getStack(i);
                        var c = st.get(net.minecraft.component.DataComponentTypes.CONTAINER);
                        if (c == null || !st.getItem().toString().contains("shulker")) continue;
                        boxes++;
                        for (ItemStack in : c.iterateNonEmpty()) if (Strikes.typeOf(in) != null) rods++;
                    }
                    SmpKits.LOG.info("STRIKESHULKER inventory: {} shulker boxes, {} strike rods inside", boxes, rods);
                }
                return;
            }
            if ("wither".equals(System.getProperty("smpkits.striketest"))) {
                if (ticks == 100) {
                    base = p.getBlockPos();
                    int x = base.getX() + 20, z = base.getZ() + 140;
                    beforeY = Compat.surfaceY(w, x, z);
                    target = new BlockPos(x, beforeY - 1, z);
                    stoneBefore = stone(w);
                    Strikes.launch(w, p, Strikes.Type.WITHER, target);
                }
                if (ticks == 400) SmpKits.LOG.info("STRIKEWITHER surface {} -> {}, stone {} -> {}", beforeY, Compat.surfaceY(w, target.getX(), target.getZ()), stoneBefore, stone(w));
                return;
            }
            if (ticks == 100) {
                base = p.getBlockPos();
                // The rod path: look down at the ground and right-click a Stab rod.
                p.refreshPositionAndAngles(p.getX(), p.getY(), p.getZ(), 0, 80);
                ItemStack rod = Strikes.stack(Strikes.Type.STAB, 1);
                SmpKits.LOG.info("STRIKETEST rod item={} name={}", rod.getItem(), rod.getName().getString());
                boolean used = Strikes.onUse(p, rod);
                SmpKits.LOG.info("STRIKETEST rod used={} rodLeft={} creative={}", used, rod.getCount(), p.isCreative());
                stabAt = base.add(12, 0, 12);
                fire(w, p, Strikes.Type.STAB, 12, 12);
                fire(w, p, Strikes.Type.NUKE, 90, 0);
                fire(w, p, Strikes.Type.DOG, 0, 30);
                fire(w, p, Strikes.Type.CHUNK_EATER, -48, 0);
                fire(w, p, Strikes.Type.WITHER, 0, -60);
            }
            if (ticks == 108) {
                int y = Compat.surfaceY(w, stabAt.getX(), stabAt.getZ());
                SmpKits.LOG.info("STRIKETEST stab after 8 ticks: surface now y={} (bottom {}) block below={}", y, w.getBottomY(), w.getBlockState(new BlockPos(stabAt.getX(), y - 1, stabAt.getZ())).getBlock());
            }
            if (ticks > 100 && ticks % 20 == 0 && ticks <= 300) {
                int tnt = w.getEntitiesByType(EntityType.TNT, e -> true).size();
                int skulls = w.getEntitiesByType(EntityType.WITHER_SKULL, e -> true).size();
                int wolves = w.getEntitiesByType(EntityType.WOLF, e -> e.isTamed()).size();
                SmpKits.LOG.info("STRIKETEST t={} jobs={} tnt={} skulls={} tamedWolves={}", ticks, Strikes.running(), tnt, skulls, wolves);
            }
            if (ticks == 400) {
                BlockPos c = base.add(-48, 0, 0);
                int x0 = c.getX() & ~15, z0 = c.getZ() & ~15, solid = 0;
                for (int dx = 0; dx < 16; dx++) for (int dz = 0; dz < 16; dz++) for (int y = w.getBottomY(); y < base.getY() + 40; y++) {
                    var s = w.getBlockState(new BlockPos(x0 + dx, y, z0 + dz));
                    if (!s.isAir() && !s.isOf(Blocks.BEDROCK)) solid++;
                }
                BlockPos sk = base.add(0, 0, -60);
                SmpKits.LOG.info("STRIKETEST chunk eater: non-air blocks left={}; wither target surface y={} (was {})", solid, Compat.surfaceY(w, sk.getX(), sk.getZ()), skullY);
            }
        });
    }

    private static int skullY;
    private static long tickStart, worst;
    private static int index = -1, beforeY;
    private static BlockPos target;
    private static int stoneBefore;

    /** Stone-type blocks in a 15x15 area from the surface down 20 blocks around the current target. */
    private static int stone(ServerWorld w) {
        int n = 0;
        for (int dx = -7; dx <= 7; dx++) for (int dz = -7; dz <= 7; dz++) for (int y = beforeY - 20; y <= beforeY; y++) {
            var b = w.getBlockState(new BlockPos(target.getX() + dx, y, target.getZ() + dz));
            if (b.isOf(Blocks.STONE) || b.isOf(Blocks.DEEPSLATE) || b.isOf(Blocks.ANDESITE) || b.isOf(Blocks.DIORITE) || b.isOf(Blocks.GRANITE) || b.isOf(Blocks.TUFF)) n++;
        }
        return n;
    }

    static void timing() {
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents.START_SERVER_TICK.register(s -> tickStart = System.nanoTime());
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents.END_SERVER_TICK.register(s -> worst = Math.max(worst, System.nanoTime() - tickStart));
    }

    /** Fires every strike type in turn on a circle around the player, one every 80 ticks, and logs each. */
    private static void all(ServerWorld w, ServerPlayerEntity p) {
        if (ticks < 100) return;
        if (base == null) { base = p.getBlockPos(); timing(); }
        if ((ticks - 100) % 80 != 0) return;
        Strikes.Type[] types = Strikes.Type.values();
        if (index >= 0) {
            int after = Compat.surfaceY(w, target.getX(), target.getZ());
            SmpKits.LOG.info("STRIKEALL {} done: surface {} -> {}, stone {} -> {}, worst tick {} ms, tnt={} jobs={}", types[index].id, beforeY, after, stoneBefore, stone(w),
                    worst / 1_000_000, w.getEntitiesByType(EntityType.TNT, e -> true).size(), Strikes.running());
        }
        index++;
        if (index >= types.length) { if (index == types.length) SmpKits.LOG.info("STRIKEALL finished"); return; }
        double a = index * 2 * Math.PI / types.length;
        int x = base.getX() + (int) (Math.cos(a) * 75), z = base.getZ() + (int) (Math.sin(a) * 75);
        beforeY = Compat.surfaceY(w, x, z);
        target = new BlockPos(x, beforeY - 1, z);
        stoneBefore = stone(w);
        worst = 0;
        Strikes.launch(w, p, types[index], target);
    }

    private static void fire(ServerWorld w, ServerPlayerEntity p, Strikes.Type t, int dx, int dz) {
        BlockPos at = base.add(dx, 0, dz);
        int y = Compat.surfaceY(w, at.getX(), at.getZ());
        if (t == Strikes.Type.WITHER) skullY = y;
        Strikes.launch(w, p, t, new BlockPos(at.getX(), y - 1, at.getZ()));
    }
}
