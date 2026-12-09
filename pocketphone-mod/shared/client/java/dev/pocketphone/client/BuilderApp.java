package dev.pocketphone.client;

import net.minecraft.block.Block;
import net.minecraft.client.MinecraftClient;
import net.minecraft.util.math.BlockPos;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Schematic builder: pick a schematic, see its layers and materials, place it and build it automatically. */
public final class BuilderApp extends MiniApp {
    private static final int COLOR = 0xFF00B894;
    private int tab;
    private int layer;
    private List<Path> files = List.of();
    private long listedAt;

    @Override
    public void opened(PhoneScreen.Ui ui) {
        files = Schem.list();
        listedAt = System.currentTimeMillis();
        if (Builder.schem != null) tab = 2;
    }

    @Override
    public void draw(PhoneScreen.Ui ui) {
        if (System.currentTimeMillis() - listedAt > 3000) { files = Schem.list(); listedAt = System.currentTimeMillis(); }
        ui.header("Builder");
        int y = ui.top + 16;
        ui.tabs(new String[]{"Files", "Plan", "Build"}, tab, y, COLOR, i -> tab = i);
        int listTop = y + 16;
        ui.clip(ui.x, listTop, ui.x + ui.w, ui.bottom);
        int ry = listTop - ui.scroll(), start = ry;
        if (tab == 0) ry = drawFiles(ui, ry);
        else if (Builder.schem == null) {
            ui.center("Open a schematic first", ui.x + ui.w / 2, ry + 30, ui.text(), 0.8f);
            ui.pill(ui.x + ui.w / 2 - 40, ry + 44, 80, "Files", COLOR, () -> tab = 0);
            ry += 70;
        } else if (tab == 1) ry = drawPlan(ui, ry);
        else ry = drawBuild(ui, ry);
        ui.unclip();
        ui.maxScroll(ry - start - (ui.bottom - listTop));
    }

    // ------------------------------------------------------------------ files

    private int drawFiles(PhoneScreen.Ui ui, int ry) {
        int x0 = ui.x + 4, x1 = ui.x + ui.w - 4;
        ui.text("Put .schem, .litematic or .nbt files in", x0 + 2, ry, ui.sub(), 0.58f);
        ui.text(".minecraft/schematics (or drag them onto the game)", x0 + 2, ry + 7, ui.sub(), 0.58f);
        ry += 17;
        ui.pill(x0, ry, x1 - x0, "Open schematics folder", 0xFF3A3A3C, () -> {
            try { net.minecraft.util.Util.getOperatingSystem().open(Schem.folder().toFile()); } catch (Throwable ignored) {}
        });
        ry += 20;
        if (files.isEmpty()) {
            ui.center("No schematics yet", ui.x + ui.w / 2, ry + 16, ui.text(), 0.75f);
            return ry + 34;
        }
        for (Path p : files) {
            boolean open = p.equals(Builder.file);
            ui.round(x0, ry, x1, ry + 22, 6, ui.card());
            if (open) ui.round(x0, ry, x0 + 3, ry + 22, 1, COLOR);
            ui.round(x0 + 5, ry + 3, x0 + 21, ry + 19, 4, COLOR);
            ui.big("▦", x0 + 13, ry + 6.5f, 0xFFFFFFFF, 0.9f, true);
            String name = p.getFileName().toString();
            ui.text(ui.trim(name, (int) ((ui.w - 40) / 0.7f)), x0 + 26, ry + 4, ui.text(), 0.7f);
            long kb = 0;
            try { kb = Files.size(p) / 1024; } catch (Exception ignored) {}
            ui.text((open ? "Open · " : "") + kb + " KB", x0 + 26, ry + 13, ui.sub(), 0.55f);
            ui.button(x0, ry, x1 - x0, 22, () -> {
                try {
                    Builder.open(p);
                    layer = 0;
                    tab = 1;
                } catch (Exception e) {
                    ClientPhone.toast("error", "Builder", "Couldn't open " + p.getFileName() + ": " + e.getMessage());
                }
            });
            ry += 24;
        }
        return ry + 4;
    }

    // ------------------------------------------------------------------ plan: layers + materials

    private int drawPlan(PhoneScreen.Ui ui, int ry) {
        Schem s = Builder.schem;
        int x0 = ui.x + 4, x1 = ui.x + ui.w - 4;
        ui.text(s.name, x0 + 2, ry, ui.text(), 0.8f);
        ui.text(s.w + " × " + s.h + " × " + s.l + " · " + String.format(Locale.ROOT, "%,d", s.blocks.size()) + " blocks", x0 + 2, ry + 9, ui.sub(), 0.58f);
        ry += 19;
        // layer picker
        layer = Math.max(0, Math.min(s.h - 1, layer));
        ui.round(x0, ry, x1, ry + 16, 8, ui.bubble());
        ui.center("‹", x0 + 10, ry + 4, ui.text(), 0.9f);
        ui.center("Layer " + (layer + 1) + " of " + s.h, ui.x + ui.w / 2, ry + 4, ui.text(), 0.7f);
        ui.center("›", x1 - 10, ry + 4, ui.text(), 0.9f);
        ui.button(x0, ry, 24, 16, () -> layer = Math.max(0, layer - 1));
        ui.button(x1 - 24, ry, 24, 16, () -> layer = Math.min(Builder.schem.h - 1, layer + 1));
        ry += 20;
        // top-down picture of that layer
        int box = Math.min(x1 - x0, 140);
        int px = Math.max(1, Math.min(box / Math.max(1, s.w), box / Math.max(1, s.l)));
        int pw = px * s.w, ph = px * s.l, ox = ui.x + (ui.w - pw) / 2;
        ui.fill(ox - 1, ry - 1, ox + pw + 1, ry + ph + 1, 0xFF202024);
        MinecraftClient mc = MinecraftClient.getInstance();
        for (Schem.B b : s.blocks) {
            if (b.y() != layer) continue;
            int c = 0xFF8E8E93;
            try { if (mc.world != null) c = 0xFF000000 | b.state().getMapColor(mc.world, BlockPos.ORIGIN).color; } catch (Throwable ignored) {}
            if ((c & 0xFFFFFF) == 0) c = 0xFF6A6A70;
            ui.fill(ox + b.x() * px, ry + b.z() * px, ox + b.x() * px + px, ry + b.z() * px + px, c);
        }
        ry += ph + 6;
        // materials
        ry = ui.section("Materials", ry);
        Map<Block, Integer> mats = s.materials();
        for (var e : mats.entrySet()) {
            int have = count(mc, e.getKey());
            boolean ok = have >= e.getValue();
            ui.round(x0, ry, x1, ry + 14, 5, ui.card());
            ui.text(ui.trim(e.getKey().getName().getString(), (int) ((ui.w - 70) / 0.65f)), x0 + 6, ry + 4, ui.text(), 0.65f);
            String n = have + " / " + e.getValue();
            ui.text(n, x1 - 6 - (int) (ui.width(n) * 0.65f), ry + 4, ok ? 0xFF34C759 : 0xFFFF3B30, 0.65f);
            ry += 16;
        }
        return ry + 4;
    }

    private static int count(MinecraftClient mc, Block b) {
        if (mc.player == null) return 0;
        int n = 0;
        var inv = mc.player.getInventory();
        for (int i = 0; i < inv.size(); i++) if (inv.getStack(i).isOf(b.asItem())) n += inv.getStack(i).getCount();
        return n;
    }

    // ------------------------------------------------------------------ build

    private int drawBuild(PhoneScreen.Ui ui, int ry) {
        Schem s = Builder.schem;
        int x0 = ui.x + 4, x1 = ui.x + ui.w - 4, bw = x1 - x0;
        // progress
        float k = Builder.total == 0 ? 0 : Builder.done / (float) Builder.total;
        ui.round(x0, ry, x1, ry + 30, 7, ui.card());
        ui.text(s.name, x0 + 7, ry + 4, ui.text(), 0.75f);
        String pct = Math.round(k * 100) + "%";
        ui.text(pct, x1 - 7 - (int) (ui.width(pct) * 0.75f), ry + 4, COLOR, 0.75f);
        ui.round(x0 + 7, ry + 16, x1 - 7, ry + 20, 2, ui.line());
        ui.round(x0 + 7, ry + 16, x0 + 7 + (int) ((bw - 14) * k), ry + 20, 2, COLOR);
        ui.text(String.format(Locale.ROOT, "%,d of %,d placed", Builder.done, Builder.total), x0 + 7, ry + 22, ui.sub(), 0.5f);
        ry += 34;

        // where
        BlockPos o = Builder.origin;
        ui.text("Spot " + o.getX() + " " + o.getY() + " " + o.getZ() + " · turned " + Builder.rotation * 90 + "°", x0 + 2, ry, ui.sub(), 0.58f);
        ry += 9;
        int third = (bw - 4) / 3;
        ui.pill(x0, ry, third, "Here", COLOR, Builder::placeHere);
        ui.pill(x0 + third + 2, ry, third, "↻ Turn", 0xFF5856D6, Builder::turn);
        ui.pill(x0 + 2 * third + 4, ry, third, Builder.hologram ? "Hide ghost" : "Show ghost", 0xFF8E8E93, () -> Builder.hologram = !Builder.hologram);
        ry += 19;
        String[] arrows = {"X−", "X+", "Z−", "Z+", "Y−", "Y+"};
        int sw6 = (bw - 10) / 6;
        for (int i = 0; i < 6; i++) {
            int ii = i;
            ui.round(x0 + i * (sw6 + 2), ry, x0 + i * (sw6 + 2) + sw6, ry + 14, 7, ui.bubble());
            ui.center(arrows[i], x0 + i * (sw6 + 2) + sw6 / 2, ry + 4, ui.text(), 0.6f);
            ui.button(x0 + i * (sw6 + 2), ry, sw6, 14, () -> Builder.nudge(ii == 0 ? -1 : ii == 1 ? 1 : 0, ii == 4 ? -1 : ii == 5 ? 1 : 0, ii == 2 ? -1 : ii == 3 ? 1 : 0));
        }
        ry += 20;

        // how
        ry = ui.section("Build it", ry);
        boolean auto = Builder.mode == Builder.AUTO;
        ui.round(x0, ry, x1, ry + 30, 7, ui.card());
        ui.text("Auto-place", x0 + 7, ry + 4, ui.text(), 0.75f);
        ui.text("Walk around it: blocks from your hotbar", x0 + 7, ry + 13, ui.sub(), 0.52f);
        ui.text("go in by themselves. Speed " + Builder.speed + "/s", x0 + 7, ry + 20, ui.sub(), 0.52f);
        ui.toggle(x1 - 26, ry + 4, auto, () -> { Builder.mode = auto ? Builder.OFF : Builder.AUTO; Builder.status = ""; });
        ui.center("−", x1 - 38, ry + 18, 0xFF0A84FF, 0.8f);
        ui.center("+", x1 - 12, ry + 18, 0xFF0A84FF, 0.8f);
        ui.button(x1 - 44, ry + 16, 12, 12, () -> Builder.speed = Math.max(1, Builder.speed - 1));
        ui.button(x1 - 18, ry + 16, 12, 12, () -> Builder.speed = Math.min(20, Builder.speed + 1));
        ry += 34;
        if (!Builder.missingItems.isEmpty()) {
            ui.text("Put in your hotbar:", x0 + 2, ry, 0xFFFF9500, 0.58f);
            ry += 8;
            ui.text(ui.trim(String.join(", ", Builder.missingItems), (int) ((bw - 4) / 0.55f)), x0 + 2, ry, ui.sub(), 0.55f);
            ry += 10;
        }
        ui.pill(x0, ry, bw, Builder.mode == Builder.COMMANDS ? "Placing with commands…" : "Instant build (commands)", 0xFFFF9500,
                () -> { Builder.mode = Builder.mode == Builder.COMMANDS ? Builder.OFF : Builder.COMMANDS; });
        ry += 18;
        ui.text("Needs cheats in singleplayer, or operator on a server.", x0 + 2, ry, ui.sub(), 0.52f);
        ry += 10;
        if (Swarm.installed()) {
            ui.pill(x0, ry, bw, "⚑ Let my bots build it", 0xFFFF9500, () -> { Builder.status = Builder.buildWithBots(); });
            ry += 20;
        }
        if (!Builder.status.isEmpty()) {
            ui.text(ui.trim(Builder.status, (int) ((bw - 4) / 0.58f)), x0 + 2, ry, ui.text(), 0.58f);
            ry += 10;
        }
        ui.pill(x0, ry + 2, bw, "Close schematic", 0xFF8E8E93, () -> { Builder.close(); tab = 0; });
        return ry + 26;
    }
}
