package dev.pocketphone.client;

import net.minecraft.client.MinecraftClient;

import java.util.ArrayList;
import java.util.List;

/** Theme editor: wallpaper colours, icon colours and share codes. */
public final class ThemeApp extends MiniApp {
    static final int[] PALETTE = {
            0xFF000000, 0xFF1C1C1E, 0xFF5E5E66, 0xFFB0B0B8, 0xFFFFFFFF,
            0xFFFF3B30, 0xFFFF9500, 0xFFFFCC00, 0xFF34C759, 0xFF00C7BE,
            0xFF0A84FF, 0xFF5856D6, 0xFFAF52DE, 0xFFFF2D55, 0xFF8D6E63,
            0xFF2B3A78, 0xFF0B486B, 0xFF1E4D2B, 0xFF3A0A0A, 0xFFFF8FB1};
    private int target; // 0 wallpaper top, 1 wallpaper bottom, 2 icon
    private String icon;

    static List<String> labels() {
        List<String> l = new ArrayList<>(List.of("Messages", "Phone", "Friends", "Camera", "Photos", "Tikitakis", "Map", "Settings", "Cosmetics"));
        for (Apps.Entry e : Apps.ALL) l.add(e.label());
        return l;
    }

    @Override
    public boolean submit(PhoneScreen.Ui ui, String name, String text) {
        if (name.equals("code")) {
            ClientPhone.toast("system", "Theme", Theme.load(text) ? "Theme loaded!" : "That code doesn't look right");
            ui.setValue("code", "");
        }
        return false;
    }

    @Override
    public void draw(PhoneScreen.Ui ui) {
        Settings st = Settings.get();
        int[] wp = Theme.wallpaper();
        ui.header("Themes");
        int x0 = ui.x + 5, w = ui.w - 10;
        int y = ui.top + 15;
        ui.clip(ui.x, y, ui.x + ui.w, ui.bottom);
        int ry = y - ui.scroll(), start = ry;
        // preview
        ui.gradient(x0, ry, x0 + w, ry + 56, wp[0], wp[1]);
        List<String> labels = labels();
        for (int i = 0; i < 5; i++) {
            int ix = x0 + 6 + i * 27;
            ui.round(ix, ry + 8, ix + 20, ry + 28, 5, Theme.iconColor(labels.get(i), defaultColor(labels.get(i))));
        }
        ui.center("Preview", ui.x + ui.w / 2, ry + 40, 0xFFFFFFFF, 0.65f);
        ry += 60;
        ui.text("Custom wallpaper", x0 + 2, ry + 2, ui.text(), 0.72f);
        ui.toggle(ui.x + ui.w - 26, ry, st.customWall, () -> { st.customWall = !st.customWall; if (st.customWall && st.wallTop == 0) { st.wallTop = wp[0]; st.wallBottom = wp[1]; } st.save(); });
        ry += 14;
        ui.tabs(new String[]{"Top", "Bottom", "Icons"}, target, ry, 0xFF5856D6, i -> target = i);
        ry += 16;
        if (target == 2) {
            ry = ui.section("PICK AN APP", ry);
            int cols = 3, cw = (w - 4) / cols;
            for (int i = 0; i < labels.size(); i++) {
                String l = labels.get(i);
                int cx = x0 + (i % cols) * (cw + 2), cy = ry + (i / cols) * 15;
                boolean sel = l.equals(icon);
                ui.round(cx, cy, cx + cw, cy + 13, 4, sel ? 0xFF5856D6 : ui.card());
                ui.round(cx + 2, cy + 2, cx + 11, cy + 11, 3, Theme.iconColor(l, defaultColor(l)));
                ui.text(ui.trim(l, (int) ((cw - 16) / 0.6f)), cx + 14, cy + 4, sel ? 0xFFFFFFFF : ui.text(), 0.6f);
                ui.button(cx, cy, cw, 13, () -> icon = l);
            }
            ry += ((labels.size() + cols - 1) / cols) * 15 + 4;
        }
        ry = ui.section("COLOUR", ry);
        int per = 10, sz = (w - 4) / per;
        for (int i = 0; i < PALETTE.length; i++) {
            int cx = x0 + (i % per) * sz, cy = ry + (i / per) * sz;
            ui.round(cx + 1, cy + 1, cx + sz - 1, cy + sz - 1, 3, PALETTE[i]);
            int c = PALETTE[i];
            ui.button(cx, cy, sz, sz, () -> pick(c));
        }
        ry += ((PALETTE.length + per - 1) / per) * sz + 6;
        if (target == 2 && icon != null) {
            ui.pill(x0, ry, w, "Reset " + icon + " colour", 0xFF8E8E93, () -> { st.iconColors.remove(icon); st.save(); });
            ry += 20;
        }
        ui.pill(x0, ry, w, "Copy theme code", 0xFF0A84FF, () -> {
            MinecraftClient.getInstance().keyboard.setClipboard(Theme.code());
            ClientPhone.toast("system", "Theme", "Code copied. Share it with friends!");
        });
        ry += 20;
        ui.input("code", x0, ry, w, "Paste a theme code + Enter");
        ry += 20;
        ui.pill(x0, ry, w, "Reset theme", 0xFFFF3B30, () -> { st.customWall = false; st.iconColors.clear(); st.save(); });
        ry += 22;
        ui.unclip();
        ui.maxScroll(ry - start - (ui.bottom - y));
    }

    private void pick(int c) {
        Settings st = Settings.get();
        switch (target) {
            case 0 -> { if (!st.customWall) { int[] wp = Theme.wallpaper(); st.wallBottom = wp[1]; } st.wallTop = c; st.customWall = true; }
            case 1 -> { if (!st.customWall) { int[] wp = Theme.wallpaper(); st.wallTop = wp[0]; } st.wallBottom = c; st.customWall = true; }
            default -> { if (icon != null) st.iconColors.put(icon, c); }
        }
        st.save();
    }

    static int defaultColor(String label) {
        for (Apps.Entry e : Apps.ALL) if (e.label().equals(label)) return e.color();
        return switch (label) {
            case "Messages" -> 0xFF34C759; case "Phone" -> 0xFF30B050; case "Friends" -> 0xFFFF9500; case "Camera" -> 0xFF5E5E66;
            case "Photos" -> 0xFFAF52DE; case "Tikitakis" -> 0xFF111111; case "Map" -> 0xFFFFB300; case "Cosmetics" -> 0xFFE040FB;
            default -> 0xFF8E8E93;
        };
    }
}
