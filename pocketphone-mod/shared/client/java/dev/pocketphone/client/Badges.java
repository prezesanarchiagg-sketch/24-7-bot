package dev.pocketphone.client;

import net.minecraft.block.Block;
import net.minecraft.block.Blocks;
import net.minecraft.client.MinecraftClient;
import net.minecraft.registry.Registries;
import net.minecraft.stat.StatHandler;
import net.minecraft.stat.Stats;
import net.minecraft.util.Identifier;

import java.util.ArrayList;
import java.util.List;
import java.util.function.ToLongFunction;

/**
 * Achievements you earn by playing. Earned badges are kept for good (config) and shown on your profile; some
 * unlock cosmetics.
 */
public final class Badges {
    /** code = one letter sent in the profile. goal is in the unit of value(). */
    public record Badge(char code, String glyph, int color, String name, String how, long goal, ToLongFunction<Snapshot> value) {}

    /** The numbers of this world/server (from the game's statistics). */
    public record Snapshot(long playTicks, long walkCm, long flyCm, long mined, long diamonds, long mobKills, long playerKills,
                           long deaths, long jumps, long sinceDeath, int friends) {}

    public static final List<Badge> ALL = List.of(
            new Badge('w', "⛏", 0xFF8D6E63, "Miner", "Mine 1,000 blocks", 1000, Snapshot::mined),
            new Badge('W', "⛏", 0xFF5D4037, "Deep digger", "Mine 10,000 blocks", 10000, Snapshot::mined),
            new Badge('d', "◆", 0xFF4DD0E1, "Diamond hands", "Mine 10 diamond ores", 10, Snapshot::diamonds),
            new Badge('e', "⚑", 0xFF66BB6A, "Explorer", "Walk 10 km", 10_000, s -> s.walkCm() / 100),
            new Badge('E', "⚑", 0xFF2E7D32, "Marathon", "Walk 100 km", 100_000, s -> s.walkCm() / 100),
            new Badge('p', "✈", 0xFF90CAF9, "Pilot", "Fly 10 km with elytra", 10_000, s -> s.flyCm() / 100),
            new Badge('h', "⚔", 0xFFEF5350, "Hunter", "Defeat 100 mobs", 100, Snapshot::mobKills),
            new Badge('H', "⚔", 0xFFB71C1C, "Slayer", "Defeat 1,000 mobs", 1000, Snapshot::mobKills),
            new Badge('k', "☠", 0xFF7E57C2, "Duelist", "Win 10 player fights", 10, Snapshot::playerKills),
            new Badge('j', "⇡", 0xFFFFEE58, "Bunny", "Jump 10,000 times", 10000, Snapshot::jumps),
            new Badge('v', "⌛", 0xFFFFB300, "Regular", "Play 10 hours", 10, s -> s.playTicks() / 72000),
            new Badge('V', "⌛", 0xFFFF6F00, "Veteran", "Play 100 hours", 100, s -> s.playTicks() / 72000),
            new Badge('u', "✚", 0xFFE91E63, "Unkillable", "Stay alive 5 hours", 5, s -> s.sinceDeath() / 72000),
            new Badge('s', "☺", 0xFFFF9500, "Popular", "Have 5 phone friends", 5, s -> s.friends()));

    private static Snapshot cached;
    private static long cachedAt;

    public static Snapshot snapshot() {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null) return null;
        if (cached != null && System.currentTimeMillis() - cachedAt < 1000) return cached;
        StatHandler st = mc.player.getStatHandler();
        long mined = 0;
        for (Block b : Registries.BLOCK) mined += st.getStat(Stats.MINED, b);
        long dia = st.getStat(Stats.MINED, Blocks.DIAMOND_ORE) + st.getStat(Stats.MINED, Blocks.DEEPSLATE_DIAMOND_ORE);
        cached = new Snapshot(c(st, Stats.PLAY_TIME), c(st, Stats.WALK_ONE_CM) + c(st, Stats.SPRINT_ONE_CM), c(st, Stats.AVIATE_ONE_CM),
                mined, dia, c(st, Stats.MOB_KILLS), c(st, Stats.PLAYER_KILLS), c(st, Stats.DEATHS), c(st, Stats.JUMP),
                c(st, Stats.TIME_SINCE_DEATH), ClientPhone.friends.size());
        cachedAt = System.currentTimeMillis();
        return cached;
    }

    private static long c(StatHandler st, Identifier id) {
        return st.getStat(Stats.CUSTOM.getOrCreateStat(id));
    }

    public static boolean has(char code) {
        return Settings.get().badges.indexOf(code) >= 0;
    }

    public static Badge byCode(char code) {
        for (Badge b : ALL) if (b.code() == code) return b;
        return null;
    }

    /** Checks for newly earned badges every few seconds. */
    public static void tick(MinecraftClient mc) {
        if (mc.player == null || mc.world == null || mc.world.getTime() % 100 != 0) return;
        Snapshot s = snapshot();
        if (s == null || s.playTicks() == 0) return; // stats not received yet
        Settings st = Settings.get();
        List<Badge> got = new ArrayList<>();
        for (Badge b : ALL) if (!has(b.code()) && b.value().applyAsLong(s) >= b.goal()) got.add(b);
        if (got.isEmpty()) return;
        StringBuilder sb = new StringBuilder(st.badges);
        for (Badge b : got) {
            sb.append(b.code());
            ClientPhone.toast("system", "🏅 Badge earned: " + b.name(), b.how());
        }
        st.badges = sb.toString();
        st.save();
    }

    private Badges() {}
}
