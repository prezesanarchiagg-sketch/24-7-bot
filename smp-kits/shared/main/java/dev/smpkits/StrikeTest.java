package dev.smpkits;

import dev.smpkits.compat.Compat;
import net.minecraft.block.Blocks;
import net.minecraft.entity.EntityType;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;

/** Developer test only (-Dsmpkits.striketest): fires every strike near the first player and logs what happened. */
final class StrikeTest {
    private StrikeTest() {}
    private static int ticks;
    private static BlockPos base;

    static void register() {
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (server.getPlayerManager().getPlayerList().isEmpty()) return;
            ServerPlayerEntity p = server.getPlayerManager().getPlayerList().get(0);
            ServerWorld w = Compat.world(p);
            ticks++;
            if (ticks == 100) {
                base = p.getBlockPos();
                // The item path: look down at the ground and right-click a stab item.
                p.refreshPositionAndAngles(p.getX(), p.getY(), p.getZ(), 0, 80);
                Kits.settings().strikeCooldownSeconds = 0;
                boolean used = Strikes.onUse(p, Strikes.stack(Strikes.Type.STAB, 1));
                SmpKits.LOG.info("STRIKETEST stab item used={} jobs={}", used, Strikes.running());
                fire(w, p, Strikes.Type.NUKE, 70, 0);
                fire(w, p, Strikes.Type.DOG, 0, 30);
                fire(w, p, Strikes.Type.CHUNK_EATER, -48, 0);
                fire(w, p, Strikes.Type.WITHER, 0, -90);
            }
            if (ticks > 100 && ticks % 100 == 0) {
                int tnt = w.getEntitiesByType(EntityType.TNT, e -> true).size();
                int wolves = w.getEntitiesByType(EntityType.WOLF, e -> e.isTamed()).size();
                int withers = w.getEntitiesByType(EntityType.WITHER, e -> true).size();
                SmpKits.LOG.info("STRIKETEST t={} jobs={} tnt={} tamedWolves={} withers={}", ticks, Strikes.running(), tnt, wolves, withers);
            }
            if (ticks == 900) {
                BlockPos c = base.add(-48, 0, 0);
                int x0 = c.getX() & ~15, z0 = c.getZ() & ~15, solid = 0, bedrock = 0;
                for (int dx = 0; dx < 16; dx++) for (int dz = 0; dz < 16; dz++) for (int y = w.getBottomY(); y < base.getY() + 40; y++) {
                    var s = w.getBlockState(new BlockPos(x0 + dx, y, z0 + dz));
                    if (s.isOf(Blocks.BEDROCK)) bedrock++; else if (!s.isAir()) solid++;
                }
                SmpKits.LOG.info("STRIKETEST chunk eater: non-air blocks left={} bedrock={}", solid, bedrock);
                int y = base.getY();
                while (y > w.getBottomY() && w.getBlockState(new BlockPos(base.getX(), y, base.getZ())).isAir()) y--;
                SmpKits.LOG.info("STRIKETEST stab: player y={} shaft bottom y={} block={}", base.getY(), y, w.getBlockState(new BlockPos(base.getX(), y, base.getZ())).getBlock());
                p.refreshPositionAndAngles(base.getX() + 0.5, base.getY() + 30, base.getZ() + 0.5, 0, 90);
            }
        });
    }

    private static void fire(ServerWorld w, ServerPlayerEntity p, Strikes.Type t, int dx, int dz) {
        BlockPos at = base.add(dx, 0, dz);
        Strikes.launch(w, p, t, new BlockPos(at.getX(), Compat.surfaceY(w, at.getX(), at.getZ()) - 1, at.getZ()));
    }
}
