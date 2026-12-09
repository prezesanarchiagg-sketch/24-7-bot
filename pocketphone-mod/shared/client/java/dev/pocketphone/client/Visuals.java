package dev.pocketphone.client;

import dev.pocketphone.compat.Compat;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.world.LightType;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Random;

/**
 * Thirty client-side visual extras, each with a few styles: HUD widgets, screen effects and world particles.
 * Only you see them. Settings live in {@link Settings#visuals} (0 = off, 1.. = style).
 */
public final class Visuals {
    public record Feature(String id, String name, int group, String about, String... styles) {}

    public static final String[] GROUPS = {"HUD", "Screen", "World"};

    public static final List<Feature> ALL = List.of(
            // HUD
            new Feature("coords", "Coordinates", 0, "Where you are", "Simple", "With Nether", "Compact"),
            new Feature("compass", "Compass bar", 0, "Directions across the top", "Top", "Bottom"),
            new Feature("fps", "FPS meter", 0, "How smooth the game runs", "Number", "Graph"),
            new Feature("clock", "Clock", 0, "Real time or game time", "Real", "Game", "Both"),
            new Feature("speed", "Speedometer", 0, "How fast you move", "Blocks/s", "km/h"),
            new Feature("keys", "Keystrokes", 0, "Shows the keys you press", "Full", "Mini"),
            new Feature("cps", "Click counter", 0, "Clicks per second", "Left", "Both"),
            new Feature("armor", "Armor health", 0, "Armor and tool durability", "Bars", "Numbers"),
            new Feature("days", "Day counter", 0, "Days in this world", "Day N", "With moon"),
            new Feature("biome", "Biome name", 0, "Which biome you're in", "Name", "With light"),
            new Feature("ping", "Ping", 0, "Your connection speed", "Number", "Bars"),
            new Feature("hotbar", "Hotbar glow", 0, "Lights up the held slot", "Rainbow", "Gold", "Ice"),
            new Feature("crosshair", "Crosshair dot", 0, "Extra aim marker", "Dot", "Ring", "Plus"),
            new Feature("target", "Target info", 0, "Name and health of what you look at", "Bar", "Hearts"),
            // Screen
            new Feature("tint", "Screen tint", 1, "Colour filter over the game", "Warm", "Cool", "Sepia", "Rose", "Night", "Mint"),
            new Feature("bars", "Cinema bars", 1, "Black bars like a film", "Thin", "Wide"),
            new Feature("lowhp", "Low health glow", 1, "Red edges when hurt badly", "Glow", "Heartbeat"),
            new Feature("hitmark", "Hit markers", 1, "A mark when your hit lands", "Cross", "Ring"),
            new Feature("hurt", "Damage flash", 1, "Edges flash when you take damage", "Red", "White"),
            new Feature("edge", "Rainbow edge", 1, "A glowing frame around the screen", "Rainbow", "Theme"),
            // World
            new Feature("fireflies", "Fireflies", 2, "Glowing bugs at night", "Few", "Many"),
            new Feature("weather", "Ambient weather", 2, "Things drifting through the air", "Snow", "Ash", "Spores", "Stars"),
            new Feature("steps", "Footprints", 2, "Particles where you walk", "Dust", "Sparkle", "Hearts", "Notes"),
            new Feature("landing", "Landing puff", 2, "A cloud when you land a jump", "Cloud", "Shockwave"),
            new Feature("breath", "Cold breath", 2, "See your breath in cold places", "On"),
            new Feature("spawns", "Mob spawn spots", 2, "Red marks where mobs can spawn", "Marks", "Dense"),
            new Feature("chunks", "Chunk borders", 2, "Shows the chunk you're in", "Lines", "Corners"),
            new Feature("hitfx", "Hit sparks", 2, "Bursts when you hit something", "Crits", "Sparks", "Hearts"),
            new Feature("levelup", "Level-up burst", 2, "Celebrate each XP level", "Totem", "Fireworks"),
            new Feature("shooting", "Shooting stars", 2, "Stars streak across the night", "Some", "Shower"));

    private static final Random R = new Random();
    private static final ArrayDeque<Integer> fpsHist = new ArrayDeque<>();
    private static final ArrayDeque<Long> clicks = new ArrayDeque<>(), rclicks = new ArrayDeque<>();
    private static boolean wasAttack, wasUse, wasGround = true;
    private static double lastVy, speed, px, pz;
    private static long hitAt, hurtAt, lastFps;
    private static Entity swingTarget;
    private static int swingTicks, lastLevel = -1, tick;

    private Visuals() {}

    public static int get(String id) {
        Integer v = Settings.get().visuals.get(id);
        return v == null ? 0 : v;
    }

    static void set(String id, int v) {
        if (v <= 0) Settings.get().visuals.remove(id); else Settings.get().visuals.put(id, v);
        Settings.get().save();
    }

    static int on() { return Settings.get().visuals.size(); }

    // ------------------------------------------------------------------ tick

    public static void tick(MinecraftClient mc) {
        PlayerEntity p = mc.player;
        if (p == null || mc.world == null || mc.isPaused()) return;
        if (Settings.get().visuals.isEmpty()) { lastLevel = p.experienceLevel; return; }
        tick++;
        double vx = p.getX() - px, vz = p.getZ() - pz;
        speed = Math.abs(vx) > 50 || Math.abs(vz) > 50 ? 0 : Math.sqrt(vx * vx + vz * vz) * 20;
        px = p.getX(); pz = p.getZ();

        // hit detection: remember what you swung at; if it gets hurt soon after, the hit landed
        if (p.handSwinging && p.handSwingTicks == 0 && mc.targetedEntity instanceof LivingEntity) { swingTarget = mc.targetedEntity; swingTicks = 0; }
        if (swingTarget != null) {
            if (swingTarget instanceof LivingEntity le && le.hurtTime > 0 && swingTicks < 6) {
                hitAt = System.currentTimeMillis();
                hitBurst(swingTarget);
                swingTarget = null;
            } else if (++swingTicks > 6) swingTarget = null;
        }
        if (p.hurtTime == p.maxHurtTime - 1 || (p.hurtTime > 0 && hurtAt == 0)) hurtAt = System.currentTimeMillis();
        if (p.hurtTime == 0) hurtAt = hurtAt > 0 && System.currentTimeMillis() - hurtAt > 600 ? 0 : hurtAt;

        boolean ground = p.isOnGround();
        int land = get("landing");
        if (land > 0 && ground && !wasGround && lastVy < -0.55) {
            int n = land == 2 ? 24 : 10;
            for (int i = 0; i < n; i++) {
                double a = i * Math.PI * 2 / n;
                Compat.particle(land == 2 ? ParticleTypes.SWEEP_ATTACK : ParticleTypes.CLOUD, p.getX() + Math.cos(a) * (land == 2 ? 1.2 : 0.4), p.getY() + 0.1,
                        p.getZ() + Math.sin(a) * (land == 2 ? 1.2 : 0.4), Math.cos(a) * 0.12, 0.02, Math.sin(a) * 0.12);
            }
        }
        wasGround = ground;
        lastVy = p.getVelocity().y;

        int steps = get("steps");
        if (steps > 0 && ground && speed > 1 && tick % 3 == 0) {
            var e = switch (steps) {
                case 2 -> ParticleTypes.END_ROD;
                case 3 -> ParticleTypes.HEART;
                case 4 -> ParticleTypes.NOTE;
                default -> ParticleTypes.POOF;
            };
            if (steps < 3 || tick % 9 == 0) Compat.particle(e, p.getX(), p.getY() + 0.05, p.getZ(), 0, steps == 2 ? 0.01 : 0, 0);
        }

        int lv = get("levelup");
        if (lastLevel >= 0 && p.experienceLevel > lastLevel && lv > 0) {
            for (int i = 0; i < 40; i++)
                Compat.particle(lv == 2 ? ParticleTypes.FIREWORK : ParticleTypes.TOTEM_OF_UNDYING, p.getX(), p.getY() + 1, p.getZ(),
                        (R.nextDouble() - 0.5) * 0.8, R.nextDouble() * 0.7, (R.nextDouble() - 0.5) * 0.8);
            Compat.sound(SoundEvents.ENTITY_FIREWORK_ROCKET_TWINKLE, 1f, 0.6f);
        }
        lastLevel = p.experienceLevel;

        long tod = mc.world.getTimeOfDay() % 24000;
        boolean night = tod > 13000 && tod < 23000;
        int ff = get("fireflies");
        if (ff > 0 && night && R.nextFloat() < (ff == 2 ? 0.8f : 0.3f)) {
            BlockPos at = p.getBlockPos().add(R.nextInt(25) - 12, R.nextInt(5) - 1, R.nextInt(25) - 12);
            if (mc.world.isAir(at) && !mc.world.isAir(at.down(2)))
                Compat.particle(ParticleTypes.GLOW, at.getX() + R.nextDouble(), at.getY() + R.nextDouble(), at.getZ() + R.nextDouble(), 0, 0.01, 0);
        }

        int w = get("weather");
        if (w > 0) {
            for (int i = 0; i < 3; i++) {
                double x = p.getX() + (R.nextDouble() - 0.5) * 24, z = p.getZ() + (R.nextDouble() - 0.5) * 24, y = p.getY() + 4 + R.nextDouble() * 8;
                switch (w) {
                    case 1 -> Compat.particle(ParticleTypes.SNOWFLAKE, x, y, z, 0.02, -0.06, 0.01);
                    case 2 -> Compat.particle(ParticleTypes.WHITE_ASH, x, y, z, 0, -0.02, 0);
                    case 3 -> Compat.particle(ParticleTypes.FALLING_SPORE_BLOSSOM, x, y, z, 0, 0, 0);
                    default -> { if (night) Compat.particle(ParticleTypes.END_ROD, x, y + 6, z, 0, -0.01, 0); }
                }
            }
        }

        if (get("breath") > 0 && tick % 50 == 0 && mc.world.getBiome(p.getBlockPos()).value().getTemperature() < 0.15f) {
            var look = p.getRotationVec(1f);
            for (int i = 0; i < 4; i++)
                Compat.particle(ParticleTypes.CLOUD, p.getX() + look.x * 0.5, p.getEyeY() - 0.15, p.getZ() + look.z * 0.5,
                        look.x * 0.03 + (R.nextDouble() - 0.5) * 0.01, 0.005, look.z * 0.03 + (R.nextDouble() - 0.5) * 0.01);
        }

        int sp = get("spawns");
        if (sp > 0 && tick % (sp == 2 ? 6 : 12) == 0) {
            BlockPos base = p.getBlockPos();
            int shown = 0;
            for (int dx = -8; dx <= 8 && shown < 120; dx++) for (int dz = -8; dz <= 8 && shown < 120; dz++) for (int dy = -3; dy <= 3; dy++) {
                BlockPos at = base.add(dx, dy, dz);
                if (!mc.world.isAir(at) || !mc.world.getBlockState(at.down()).isSideSolidFullSquare(mc.world, at.down(), Direction.UP)) continue;
                if (mc.world.getLightLevel(LightType.BLOCK, at) > 0) continue;
                if (mc.world.getLightLevel(LightType.SKY, at) > 7 && !night) continue;
                Compat.particle(Compat.dust(0xFF2020, 0.9f), at.getX() + 0.5, at.getY() + 0.08, at.getZ() + 0.5, 0, 0, 0);
                shown++;
            }
        }

        int ch = get("chunks");
        if (ch > 0 && tick % 10 == 0) {
            int cx = p.getBlockX() >> 4 << 4, cz = p.getBlockZ() >> 4 << 4;
            double y0 = p.getY();
            if (ch == 1) {
                for (int i = 0; i <= 16; i++) for (int dy = 0; dy < 3; dy++) {
                    double y = y0 + dy;
                    int c = 0x40C4FF;
                    Compat.particle(Compat.dust(c, 0.6f), cx + i, y, cz, 0, 0, 0);
                    Compat.particle(Compat.dust(c, 0.6f), cx + i, y, cz + 16, 0, 0, 0);
                    Compat.particle(Compat.dust(c, 0.6f), cx, y, cz + i, 0, 0, 0);
                    Compat.particle(Compat.dust(c, 0.6f), cx + 16, y, cz + i, 0, 0, 0);
                }
            } else {
                for (int k = -2; k <= 6; k++) for (int[] c : new int[][]{{0, 0}, {16, 0}, {0, 16}, {16, 16}})
                    Compat.particle(Compat.dust(0xFFD54F, 1f), cx + c[0], y0 + k, cz + c[1], 0, 0, 0);
            }
        }

        int sh = get("shooting");
        if (sh > 0 && night && R.nextFloat() < (sh == 2 ? 0.15f : 0.03f)) {
            double a = R.nextDouble() * Math.PI * 2;
            double x = p.getX() + Math.cos(a) * 30, z = p.getZ() + Math.sin(a) * 30, y = p.getY() + 30 + R.nextDouble() * 15;
            double dx = -Math.sin(a) * 1.4, dz = Math.cos(a) * 1.4;
            for (int i = 0; i < 6; i++) Compat.particle(ParticleTypes.END_ROD, x - dx * i * 0.3, y + i * 0.1, z - dz * i * 0.3, dx, -0.2, dz);
        }
    }

    private static void hitBurst(Entity e) {
        int fx = get("hitfx");
        if (fx == 0) return;
        double y = e.getY() + e.getHeight() * 0.6;
        for (int i = 0; i < (fx == 3 ? 5 : 14); i++)
            Compat.particle(fx == 1 ? ParticleTypes.CRIT : fx == 2 ? ParticleTypes.ELECTRIC_SPARK : ParticleTypes.HEART,
                    e.getX(), y, e.getZ(), (R.nextDouble() - 0.5) * 0.6, R.nextDouble() * 0.4, (R.nextDouble() - 0.5) * 0.6);
    }

    // ------------------------------------------------------------------ HUD

    public static void hud(DrawContext ctx, MinecraftClient mc, int w, int h) {
        if (Settings.get().visuals.isEmpty() || mc.player == null || mc.world == null) return;
        PlayerEntity p = mc.player;
        TextRenderer tr = mc.textRenderer;
        long now = System.currentTimeMillis();
        boolean debug = mc.getDebugHud().shouldShowDebugHud();

        // screen layers first, so the text sits on top
        int tint = get("tint");
        if (tint > 0) {
            int[] c = {0x26FF9800, 0x2200B0FF, 0x30704214, 0x22FF4F8A, 0x40000A30, 0x2200E5A0};
            ctx.fill(0, 0, w, h, c[tint - 1]);
        }
        int bars = get("bars");
        if (bars > 0) {
            int bh = (int) (h * (bars == 2 ? 0.11 : 0.06));
            ctx.fill(0, 0, w, bh, 0xFF000000);
            ctx.fill(0, h - bh, w, h, 0xFF000000);
        }
        int lowhp = get("lowhp");
        if (lowhp > 0 && p.getHealth() <= 6 && !p.isCreative()) {
            float a = lowhp == 2 ? (float) Math.pow(Math.max(0, Math.sin(now / 1000.0 * Math.PI * 1.6)), 4) : 0.7f;
            edges(ctx, w, h, 0xFF0000, (0.25f + 0.5f * a) * (1 - p.getHealth() / 8f));
        }
        int hurt = get("hurt");
        if (hurt > 0 && p.hurtTime > 0) edges(ctx, w, h, hurt == 2 ? 0xFFFFFF : 0xFF2020, p.hurtTime / 10f * 0.6f);
        int edge = get("edge");
        if (edge > 0) {
            int t = 2;
            for (int i = 0; i < 4; i++) {
                int col = edge == 1 ? hue(now / 3000.0 + i * 0.25) : Theme.wallpaper()[0];
                int c = 0xB0000000 | (col & 0xFFFFFF);
                switch (i) {
                    case 0 -> ctx.fill(0, 0, w, t, c);
                    case 1 -> ctx.fill(w - t, 0, w, h, c);
                    case 2 -> ctx.fill(0, h - t, w, h, c);
                    default -> ctx.fill(0, 0, t, h, c);
                }
            }
        }
        int hm = get("hitmark");
        if (hm > 0 && now - hitAt < 300) {
            int a = (int) (255 * (1 - (now - hitAt) / 300f));
            int c = (a << 24) | 0xFFFFFF, cx = w / 2, cy = h / 2;
            if (hm == 1) for (int i = 3; i < 7; i++) {
                ctx.fill(cx - i - 1, cy - i - 1, cx - i + 1, cy - i + 1, c); ctx.fill(cx + i - 1, cy - i - 1, cx + i + 1, cy - i + 1, c);
                ctx.fill(cx - i - 1, cy + i - 1, cx - i + 1, cy + i + 1, c); ctx.fill(cx + i - 1, cy + i - 1, cx + i + 1, cy + i + 1, c);
            }
            else ring(ctx, cx, cy, 7, c);
        }
        int cross = get("crosshair");
        if (cross > 0 && mc.currentScreen == null) {
            int cx = w / 2, cy = h / 2, c = 0xFF00E5FF;
            switch (cross) {
                case 1 -> Gfx.fillCircle(ctx, cx, cy, 1, c);
                case 2 -> ring(ctx, cx, cy, 5, c);
                default -> { ctx.fill(cx - 1, cy - 6, cx + 1, cy - 3, c); ctx.fill(cx - 1, cy + 3, cx + 1, cy + 6, c); ctx.fill(cx - 6, cy - 1, cx - 3, cy + 1, c); ctx.fill(cx + 3, cy - 1, cx + 6, cy + 1, c); }
            }
        }
        int hb = get("hotbar");
        if (hb > 0 && !p.isSpectator()) {
            int slot = Compat.selectedSlot(p);
            int x = w / 2 - 92 + slot * 20, y = h - 23;
            int c = hb == 1 ? hue(now / 1500.0) : hb == 2 ? 0xFFD54F : 0x80DEEA;
            float pulse = (float) (0.6 + 0.4 * Math.sin(now / 250.0));
            int col = ((int) (255 * pulse) << 24) | (c & 0xFFFFFF);
            ctx.fill(x, y, x + 24, y + 1, col); ctx.fill(x, y + 23, x + 24, y + 24, col);
            ctx.fill(x, y, x + 1, y + 24, col); ctx.fill(x + 23, y, x + 24, y + 24, col);
        }

        int comp = get("compass");
        if (comp > 0 && !debug) drawCompass(ctx, tr, p, w, comp == 1 ? (ClientPhone.call != null ? 24 : 2) : h - 58);

        if (debug) return;
        // info lines, top left
        List<String> lines = new ArrayList<>();
        int co = get("coords");
        if (co > 0) {
            BlockPos b = p.getBlockPos();
            if (co == 3) lines.add(b.getX() + " " + b.getY() + " " + b.getZ());
            else {
                lines.add("XYZ  " + b.getX() + " / " + b.getY() + " / " + b.getZ());
                if (co == 2) {
                    boolean nether = mc.world.getRegistryKey() == net.minecraft.world.World.NETHER;
                    lines.add((nether ? "Overworld  " : "Nether  ") + (nether ? b.getX() * 8 + " / " + b.getZ() * 8 : b.getX() / 8 + " / " + b.getZ() / 8));
                }
            }
        }
        int fps = get("fps");
        if (fps > 0) {
            int f = mc.getCurrentFps();
            if (now - lastFps > 250) { lastFps = now; fpsHist.addLast(f); while (fpsHist.size() > 40) fpsHist.removeFirst(); }
            lines.add((f >= 60 ? "§a" : f >= 30 ? "§e" : "§c") + f + " FPS");
        }
        int clock = get("clock");
        if (clock > 0) {
            long tod = (mc.world.getTimeOfDay() + 6000) % 24000;
            String game = String.format(Locale.ROOT, "%02d:%02d", tod / 1000, tod % 1000 * 60 / 1000);
            String real = LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm"));
            lines.add(clock == 1 ? "⌚ " + real : clock == 2 ? "☀ " + game : "⌚ " + real + "  ☀ " + game);
        }
        int spd = get("speed");
        if (spd > 0) lines.add(spd == 1 ? String.format(Locale.ROOT, "%.1f b/s", speed) : String.format(Locale.ROOT, "%.0f km/h", speed * 3.6));
        int days = get("days");
        if (days > 0) {
            long d = mc.world.getTimeOfDay() / 24000 + 1;
            String[] moons = {"● Full", "◕ Waning", "◑ Last q.", "◔ Crescent", "○ New", "◔ Crescent", "◐ First q.", "◕ Waxing"};
            lines.add("Day " + d + (days == 2 ? "  " + moons[(int) ((d - 1) % 8)] : ""));
        }
        int bio = get("biome");
        if (bio > 0) {
            String name = mc.world.getBiome(p.getBlockPos()).getKey().map(k -> k.getValue().getPath()).orElse("?").replace('_', ' ');
            name = Character.toUpperCase(name.charAt(0)) + name.substring(1);
            if (bio == 2) name += "  ☼" + mc.world.getLightLevel(p.getBlockPos());
            lines.add(name);
        }
        int ping = get("ping");
        if (ping > 0 && mc.getNetworkHandler() != null) {
            PlayerListEntry e = mc.getNetworkHandler().getPlayerListEntry(p.getUuid());
            int ms = e == null ? 0 : e.getLatency();
            String col = ms < 80 ? "§a" : ms < 200 ? "§e" : "§c";
            lines.add(ping == 1 ? col + ms + " ms" : col + (ms < 80 ? "▮▮▮▮" : ms < 150 ? "▮▮▮§7▮" : ms < 300 ? "▮▮§7▮▮" : "▮§7▮▮▮") + " §f" + ms + "ms");
        }
        int cps = get("cps");
        boolean atk = mc.options.attackKey.isPressed(), use = mc.options.useKey.isPressed();
        if (atk && !wasAttack) clicks.addLast(now);
        if (use && !wasUse) rclicks.addLast(now);
        wasAttack = atk; wasUse = use;
        while (!clicks.isEmpty() && now - clicks.peekFirst() > 1000) clicks.removeFirst();
        while (!rclicks.isEmpty() && now - rclicks.peekFirst() > 1000) rclicks.removeFirst();
        if (cps > 0) lines.add(cps == 1 ? clicks.size() + " CPS" : clicks.size() + " | " + rclicks.size() + " CPS");

        boolean phoneLeft = Settings.get().sidePhone && Settings.get().anchorX >= 0 && Settings.get().anchorX < 0.35f;
        int x0 = phoneLeft ? w - 4 : 4, y = 4;
        for (String s : lines) {
            int tw = tr.getWidth(s);
            int lx = phoneLeft ? x0 - tw - 6 : x0;
            ctx.fill(lx, y - 1, lx + tw + 6, y + 10, 0x60000000);
            ctx.drawText(tr, s, lx + 3, y + 1, 0xFFFFFFFF, true);
            y += 12;
        }
        if (fps == 2 && !fpsHist.isEmpty()) {
            int gx = phoneLeft ? x0 - 84 : x0, gy = y;
            ctx.fill(gx, gy, gx + 84, gy + 24, 0x60000000);
            int i = 0;
            for (int f : fpsHist) {
                int bh = Math.min(22, f * 22 / 144);
                ctx.fill(gx + 2 + i * 2, gy + 23 - bh, gx + 3 + i * 2, gy + 23, f >= 60 ? 0xFF4CAF50 : f >= 30 ? 0xFFFFC107 : 0xFFF44336);
                i++;
            }
            y += 28;
        }
        int armor = get("armor");
        if (armor > 0) y = drawArmor(ctx, tr, p, phoneLeft ? x0 - 60 : x0, y, armor);
        int keys = get("keys");
        if (keys > 0) drawKeys(ctx, tr, mc, phoneLeft ? x0 - (keys == 1 ? 62 : 40) : x0, y + 2, keys == 2);

        int tg = get("target");
        if (tg > 0 && mc.targetedEntity instanceof LivingEntity le && mc.currentScreen == null) {
            String name = le.getName().getString();
            float hp = le.getHealth(), max = le.getMaxHealth();
            int cx = w / 2, ty = h / 2 + 14;
            String s = tg == 2 ? name + "  §c" + "♥".repeat(Math.max(0, Math.min(10, (int) Math.ceil(hp / 2)))) : name;
            int tw = tr.getWidth(s);
            ctx.fill(cx - tw / 2 - 4, ty - 2, cx + tw / 2 + 4, ty + (tg == 1 ? 14 : 10), 0x80000000);
            ctx.drawText(tr, s, cx - tw / 2, ty, 0xFFFFFFFF, true);
            if (tg == 1) {
                int bw = Math.max(40, tw);
                ctx.fill(cx - bw / 2, ty + 10, cx + bw / 2, ty + 12, 0xFF3A0000);
                ctx.fill(cx - bw / 2, ty + 10, cx - bw / 2 + (int) (bw * Math.max(0, Math.min(1, hp / max))), ty + 12, 0xFFE53935);
            }
        }
    }

    private static void drawCompass(DrawContext ctx, TextRenderer tr, PlayerEntity p, int w, int y) {
        int bw = 180, x0 = w / 2 - bw / 2;
        ctx.fill(x0, y, x0 + bw, y + 13, 0x70000000);
        float yaw = ((p.getYaw() % 360) + 360) % 360; // 0 = south
        String[] labels = {"S", "SW", "W", "NW", "N", "NE", "E", "SE"};
        for (int i = 0; i < 72; i++) {
            float deg = i * 5;
            float d = ((deg - yaw + 540) % 360) - 180;
            if (Math.abs(d) > 88) continue;
            int x = (int) (w / 2 + d * (bw / 180f));
            if (i % 9 == 0) {
                String l = labels[i / 9];
                int c = l.equals("N") ? 0xFFFF5252 : 0xFFFFFFFF;
                ctx.drawText(tr, l, x - tr.getWidth(l) / 2, y + 3, c, true);
            } else if (i % 3 == 0) ctx.fill(x, y + 9, x + 1, y + 12, 0x90FFFFFF);
        }
        ctx.fill(w / 2, y + 11, w / 2 + 1, y + 14, 0xFFFFD54F);
    }

    private static int drawArmor(DrawContext ctx, TextRenderer tr, PlayerEntity p, int x, int y, int style) {
        EquipmentSlot[] slots = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET, EquipmentSlot.MAINHAND};
        for (EquipmentSlot s : slots) {
            ItemStack st = p.getEquippedStack(s);
            if (st.isEmpty()) continue;
            ctx.fill(x, y, x + 60, y + 18, 0x50000000);
            ctx.drawItem(st, x + 1, y + 1);
            if (st.isDamageable()) {
                float left = 1 - st.getDamage() / (float) st.getMaxDamage();
                int c = left > 0.5f ? 0xFF4CAF50 : left > 0.2f ? 0xFFFFC107 : 0xFFF44336;
                if (style == 1) {
                    ctx.fill(x + 20, y + 7, x + 56, y + 11, 0xFF202020);
                    ctx.fill(x + 20, y + 7, x + 20 + (int) (36 * left), y + 11, c);
                } else ctx.drawText(tr, (st.getMaxDamage() - st.getDamage()) + "", x + 20, y + 5, c, true);
            } else if (st.getCount() > 1) ctx.drawText(tr, "×" + st.getCount(), x + 20, y + 5, 0xFFFFFFFF, true);
            y += 19;
        }
        return y;
    }

    private static void drawKeys(DrawContext ctx, TextRenderer tr, MinecraftClient mc, int x, int y, boolean mini) {
        int s = mini ? 12 : 20, g = 1;
        var o = mc.options;
        key(ctx, tr, x + s + g, y, s, s, "W", o.forwardKey.isPressed(), mini);
        key(ctx, tr, x, y + s + g, s, s, "A", o.leftKey.isPressed(), mini);
        key(ctx, tr, x + s + g, y + s + g, s, s, "S", o.backKey.isPressed(), mini);
        key(ctx, tr, x + 2 * (s + g), y + s + g, s, s, "D", o.rightKey.isPressed(), mini);
        if (mini) return;
        int y2 = y + 2 * (s + g);
        int half = (3 * s + 2 * g - g) / 2;
        key(ctx, tr, x, y2, half, s, "LMB", o.attackKey.isPressed(), false);
        key(ctx, tr, x + half + g, y2, half, s, "RMB", o.useKey.isPressed(), false);
        key(ctx, tr, x, y2 + s + g, 3 * s + 2 * g, 10, "▁▁▁", o.jumpKey.isPressed(), true);
    }

    private static void key(DrawContext ctx, TextRenderer tr, int x, int y, int w, int h, String label, boolean down, boolean small) {
        ctx.fill(x, y, x + w, y + h, down ? 0xC0FFFFFF : 0x60000000);
        int c = down ? 0xFF000000 : 0xFFFFFFFF;
        if (small) Gfx.text(ctx, label, x + w / 2f, y + h / 2f - 2.5f, c, 0.6f, true, false);
        else ctx.drawText(tr, label, x + (w - tr.getWidth(label)) / 2, y + (h - 8) / 2, c, false);
    }

    private static void edges(DrawContext ctx, int w, int h, int rgb, float a) {
        if (a <= 0.01f) return;
        int strips = 10, size = Math.min(w, h) / 6;
        for (int i = 0; i < strips; i++) {
            int al = (int) (255 * a * (1 - i / (float) strips) * 0.35f);
            int c = (al << 24) | rgb;
            int o = i * size / strips, o2 = (i + 1) * size / strips;
            ctx.fill(0, o, w, o2, c);
            ctx.fill(0, h - o2, w, h - o, c);
            ctx.fill(o, o2, o2, h - o2, c);
            ctx.fill(w - o2, o2, w - o, h - o2, c);
        }
    }

    private static void ring(DrawContext ctx, int cx, int cy, int r, int c) {
        for (int i = 0; i < 32; i++) {
            double a = i * Math.PI / 16;
            int x = cx + (int) Math.round(Math.cos(a) * r), y = cy + (int) Math.round(Math.sin(a) * r);
            ctx.fill(x, y, x + 1, y + 1, c);
        }
    }

    static int hue(double h) { return 0xFF000000 | java.awt.Color.HSBtoRGB((float) (h % 1), 0.8f, 1f); }
}
