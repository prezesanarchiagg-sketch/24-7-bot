package dev.pocketphone.client;

import dev.pocketphone.compat.Compat;
import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.command.argument.BlockArgumentParser;
import net.minecraft.item.Item;
import net.minecraft.item.Items;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.util.BlockRotation;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * The schematic builder: puts a schematic at a spot in the world, shows it as a hologram outline and builds it.
 * Three ways to build: auto-place from your hotbar as you walk around it, instant /setblock commands (needs
 * permission), or let SwarmBots bots build it.
 */
final class Builder {
    private Builder() {}

    static final int OFF = 0, AUTO = 1, COMMANDS = 2;
    static final String[] MODES = {"Paused", "Auto-place", "Commands"};

    static Schem schem;
    static Path file;
    static BlockPos origin;
    static int rotation;          // 0..3 quarter turns clockwise
    static int mode = OFF;
    static int speed = 6;         // blocks per second (auto-place)
    static boolean hologram = true;
    static int done, total;       // progress from the last scan
    static String status = "";
    /** Blocks it needs but you don't have in your hotbar. */
    static final List<String> missingItems = new ArrayList<>();

    private static float budget;
    private static int ticks, cmdIndex;
    private static List<Schem.B> ordered = List.of();
    private static final List<BlockPos> nextUp = new ArrayList<>();

    static BlockRotation rot() {
        return switch (rotation & 3) { case 1 -> BlockRotation.CLOCKWISE_90; case 2 -> BlockRotation.CLOCKWISE_180; case 3 -> BlockRotation.COUNTERCLOCKWISE_90; default -> BlockRotation.NONE; };
    }

    static BlockPos at(Schem.B b) { return origin.add(new BlockPos(b.x(), b.y(), b.z()).rotate(rot())); }

    static BlockState stateOf(Schem.B b) { return b.state().rotate(rot()); }

    static void open(Path p) throws java.io.IOException {
        Schem s = Schem.load(p);
        schem = s;
        file = p;
        mode = OFF;
        rotation = 0;
        placeHere();
        // bottom layer first, so blocks always have something under them
        List<Schem.B> list = new ArrayList<>(s.blocks);
        list.sort(Comparator.comparingInt(Schem.B::y).thenComparingInt(Schem.B::x).thenComparingInt(Schem.B::z));
        ordered = list;
        total = list.size();
        done = 0;
        cmdIndex = 0;
        status = "Loaded " + s.name + " · " + s.w + "×" + s.h + "×" + s.l;
    }

    static void close() {
        schem = null;
        file = null;
        mode = OFF;
        ordered = List.of();
        nextUp.clear();
        missingItems.clear();
    }

    /** Moves it so it starts 2 blocks in front of you, on your floor. */
    static void placeHere() {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null) { origin = BlockPos.ORIGIN; return; }
        Direction d = mc.player.getHorizontalFacing();
        origin = mc.player.getBlockPos().offset(d, 2);
        cmdIndex = 0;
    }

    static void nudge(int dx, int dy, int dz) {
        if (origin != null) origin = origin.add(dx, dy, dz);
        cmdIndex = 0;
    }

    static void turn() {
        rotation = (rotation + 1) & 3;
        cmdIndex = 0;
    }

    // ------------------------------------------------------------------ every tick

    static void tick(MinecraftClient mc) {
        if (schem == null || mc.world == null || mc.player == null || origin == null) return;
        ticks++;
        if (ticks % 10 == 0) scan(mc);
        if (hologram && ticks % 8 == 0) drawHologram();
        if (mode == AUTO) autoPlace(mc);
        else if (mode == COMMANDS) commands(mc);
    }

    /** Counts what's done and finds the next blocks to place near you. */
    private static void scan(MinecraftClient mc) {
        int d = 0;
        nextUp.clear();
        missingItems.clear();
        Vec3d eye = mc.player.getEyePos();
        List<BlockPos> near = new ArrayList<>();
        int lowest = Integer.MAX_VALUE;
        for (Schem.B b : ordered) {
            BlockPos p = at(b);
            BlockState want = stateOf(b), have = mc.world.getBlockState(p);
            if (have.getBlock() == want.getBlock()) { d++; continue; }
            if (b.y() < lowest) lowest = b.y();
            if (near.size() < 400 && p.getSquaredDistance(eye) < 30) near.add(p);
            Item it = want.getBlock().asItem();
            if (it != Items.AIR && missingItems.size() < 6 && !inHotbar(mc, it)) {
                String n = want.getBlock().getName().getString();
                if (!missingItems.contains(n)) missingItems.add(n);
            }
        }
        done = d;
        near.sort(Comparator.comparingInt((BlockPos p) -> p.getY()).thenComparingDouble(p -> p.getSquaredDistance(eye)));
        nextUp.addAll(near);
        if (done >= total && total > 0 && mode != OFF) {
            mode = OFF;
            status = "Finished " + schem.name + "!";
            ClientPhone.toast("info", "Builder", schem.name + " is finished.");
        }
    }

    private static boolean inHotbar(MinecraftClient mc, Item it) {
        for (int i = 0; i < 9; i++) if (mc.player.getInventory().getStack(i).isOf(it)) return true;
        return false;
    }

    private static void drawHologram() {
        BlockPos a = origin, b = origin.add(new BlockPos(schem.w - 1, schem.h - 1, schem.l - 1).rotate(rot()));
        int x0 = Math.min(a.getX(), b.getX()), y0 = a.getY(), z0 = Math.min(a.getZ(), b.getZ());
        int x1 = Math.max(a.getX(), b.getX()) + 1, y1 = y0 + schem.h, z1 = Math.max(a.getZ(), b.getZ()) + 1;
        int step = Math.max(1, Math.max(x1 - x0, Math.max(y1 - y0, z1 - z0)) / 24);
        // the 12 edges of its box
        for (int x = x0; x <= x1; x += step) for (int[] yz : new int[][]{{y0, z0}, {y0, z1}, {y1, z0}, {y1, z1}}) dot(x, yz[0], yz[1]);
        for (int y = y0; y <= y1; y += step) for (int[] xz : new int[][]{{x0, z0}, {x0, z1}, {x1, z0}, {x1, z1}}) dot(xz[0], y, xz[1]);
        for (int z = z0; z <= z1; z += step) for (int[] xy : new int[][]{{x0, y0}, {x1, y0}, {x0, y1}, {x1, y1}}) dot(xy[0], xy[1], z);
        // where the next blocks go
        for (int i = 0; i < Math.min(24, nextUp.size()); i++) {
            BlockPos p = nextUp.get(i);
            Compat.particle(ParticleTypes.WAX_ON, p.getX() + 0.5, p.getY() + 0.5, p.getZ() + 0.5, 0, 0, 0);
        }
    }

    private static void dot(double x, double y, double z) {
        Compat.particle(ParticleTypes.END_ROD, x, y, z, 0, 0, 0);
    }

    // ------------------------------------------------------------------ auto-place

    private static void autoPlace(MinecraftClient mc) {
        budget = Math.min(2, budget + speed / 20f);
        if (budget < 1 || mc.currentScreen != null && !(mc.currentScreen instanceof PhoneScreen)) return;
        Vec3d eye = mc.player.getEyePos();
        for (BlockPos p : nextUp) {
            if (p.getSquaredDistance(eye) > 4.4 * 4.4) continue;
            Schem.B b = find(p);
            if (b == null) continue;
            BlockState want = stateOf(b);
            if (mc.world.getBlockState(p).getBlock() == want.getBlock()) continue;
            if (!mc.world.getBlockState(p).isReplaceable()) continue;
            if (mc.player.getBoundingBox().intersects(new Box(p))) continue;
            Item it = want.getBlock().asItem();
            int slot = -1;
            for (int i = 0; i < 9; i++) if (mc.player.getInventory().getStack(i).isOf(it)) { slot = i; break; }
            if (slot < 0) continue;
            // something solid next to it to click on
            for (Direction dir : Direction.values()) {
                BlockPos n = p.offset(dir);
                BlockState ns = mc.world.getBlockState(n);
                if (ns.isAir() || ns.isReplaceable()) continue;
                Direction face = dir.getOpposite();
                Vec3d hit = Vec3d.ofCenter(n).add(face.getOffsetX() * 0.5, face.getOffsetY() * 0.5, face.getOffsetZ() * 0.5);
                if (hit.squaredDistanceTo(eye) > 4.5 * 4.5) continue;
                int before = Compat.selectedSlot(mc.player);
                Compat.selectSlot(mc.player, slot);
                mc.interactionManager.interactBlock(mc.player, Hand.MAIN_HAND, new BlockHitResult(hit, face, n, false));
                mc.player.swingHand(Hand.MAIN_HAND);
                Compat.selectSlot(mc.player, before);
                budget -= 1;
                nextUp.remove(p);
                return;
            }
        }
    }

    private static Schem.B find(BlockPos p) {
        for (Schem.B b : ordered) if (at(b).equals(p)) return b;
        return null;
    }

    // ------------------------------------------------------------------ commands

    /** True if the server lets you use /setblock (it only sends you the commands you may use). */
    static boolean canUseCommands() {
        MinecraftClient mc = MinecraftClient.getInstance();
        return mc.getNetworkHandler() != null && mc.getNetworkHandler().getCommandDispatcher().getRoot().getChild("setblock") != null;
    }

    private static long lastCommandAt;
    private static int commandsSent;

    /** True for a few seconds after the builder sent commands (to hide their chat replies). */
    static boolean busyWithCommands() { return System.currentTimeMillis() - lastCommandAt < 4000; }

    private static void commands(MinecraftClient mc) {
        if (mc.getNetworkHandler() == null) return;
        if (!canUseCommands()) {
            mode = OFF;
            status = "You can't use /setblock here. Turn on cheats, or ask for operator. Auto-place works anywhere.";
            ClientPhone.toast("error", "Builder", "No permission for /setblock here.");
            return;
        }
        int perTick = mc.isInSingleplayer() ? 60 : 3; // don't flood servers
        int sent = 0;
        while (sent < perTick && cmdIndex < ordered.size()) {
            Schem.B b = ordered.get(cmdIndex++);
            BlockPos p = at(b);
            BlockState want = stateOf(b);
            if (mc.world.getBlockState(p) == want) continue;
            mc.getNetworkHandler().sendChatCommand("setblock " + p.getX() + " " + p.getY() + " " + p.getZ() + " " + BlockArgumentParser.stringifyBlockState(want));
            sent++;
            commandsSent++;
            lastCommandAt = System.currentTimeMillis();
        }
        if (cmdIndex >= ordered.size()) {
            mode = OFF;
            cmdIndex = 0;
            status = "Placed " + commandsSent + " blocks with commands.";
            commandsSent = 0;
        }
    }

    /** Copies the schematic into SwarmBots' folder and tells your bots to build it where you stand. */
    static String buildWithBots() {
        if (file == null) return "Open a schematic first.";
        return Swarm.buildSchematic(file);
    }
}
