package dev.pocketphone.client;

import net.minecraft.client.MinecraftClient;

/** Type Overworld coordinates and see exactly where to build the portal in the Nether (and back). */
public final class NetherCalcApp extends MiniApp {
    private int mode; // 0 = Overworld → Nether, 1 = Nether → Overworld
    private String marked;

    @Override
    public void opened(PhoneScreen.Ui ui) {
        // start in the direction that fits where you are
        mode = ClientPhone.dimension().equals("the_nether") ? 1 : 0;
        if (ui.value("x").isEmpty() && ui.value("z").isEmpty()) useMine(ui);
    }

    private void useMine(PhoneScreen.Ui ui) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null) return;
        ui.setValue("x", Integer.toString((int) Math.floor(mc.player.getX())));
        ui.setValue("y", Integer.toString((int) Math.floor(mc.player.getY())));
        ui.setValue("z", Integer.toString((int) Math.floor(mc.player.getZ())));
        marked = null;
    }

    /** Reads a number; also accepts "100 64 -200" pasted into one box. */
    private static Integer num(String s) {
        s = s.trim().replace(",", " ");
        if (s.isEmpty() || s.equals("-")) return null;
        try { return (int) Math.floor(Double.parseDouble(s)); } catch (NumberFormatException e) { return null; }
    }

    @Override
    public boolean submit(PhoneScreen.Ui ui, String name, String text) {
        String[] parts = text.trim().split("[\\s,]+");
        if (parts.length >= 3 && name.equals("x")) {
            ui.setValue("x", parts[0]); ui.setValue("y", parts[1]); ui.setValue("z", parts[2]);
            return false;
        }
        if (parts.length == 2 && name.equals("x")) {
            ui.setValue("x", parts[0]); ui.setValue("z", parts[1]);
            return false;
        }
        marked = null;
        // Enter jumps to the next box
        switch (name) {
            case "x" -> ui.type("y");
            case "y" -> ui.type("z");
            default -> { return false; }
        }
        return true;
    }

    @Override
    public void draw(PhoneScreen.Ui ui) {
        ui.header("Nether travel");
        int x0 = ui.x + 6, w = ui.w - 12;
        int y = ui.top + 16;
        ui.tabs(new String[]{"Overworld → Nether", "Nether → Overworld"}, mode, y, mode == 0 ? 0xFFB71C1C : 0xFF34C759, i -> { mode = i; marked = null; });
        y += 18;

        // input card
        ui.round(x0, y, x0 + w, y + 72, 8, ui.card());
        ui.text(mode == 0 ? "OVERWORLD COORDS" : "NETHER COORDS", x0 + 6, y + 5, ui.sub(), 0.6f);
        int bw = (w - 16) / 3;
        String[] names = {"x", "y", "z"};
        for (int i = 0; i < 3; i++) {
            int bx = x0 + 4 + i * (bw + 4);
            ui.text(names[i].toUpperCase(), bx + 2, y + 14, ui.sub(), 0.6f);
            ui.input(names[i], bx, y + 21, bw, i == 1 ? "64" : "0");
        }
        ui.pill(x0 + 4, y + 42, w - 8, "⌖ Use my position", 0xFF5E5E66, () -> useMine(ui));
        ui.text("Tip: paste \"x y z\" into X", x0 + 6, y + 62, ui.sub(), 0.55f);
        y += 78;

        Integer ix = num(ui.value("x")), iy = num(ui.value("y")), iz = num(ui.value("z"));
        // result card
        int resH = 92;
        int col = mode == 0 ? 0xFF7F1010 : 0xFF1E6B33;
        ui.gradient(x0, y, x0 + w, y + resH, col, mode == 0 ? 0xFF3A0505 : 0xFF0D3319);
        ui.text(mode == 0 ? "BUILD THE NETHER PORTAL AT" : "BUILD THE OVERWORLD PORTAL AT", x0 + 6, y + 5, 0xCCFFFFFF, 0.6f);
        if (ix == null || iz == null) {
            ui.center("Type X and Z", ui.x + ui.w / 2, y + 36, 0xFFFFFFFF, 0.9f);
        } else {
            int rx, rz, ry = iy == null ? 64 : iy;
            if (mode == 0) { rx = Math.floorDiv(ix, 8); rz = Math.floorDiv(iz, 8); ry = Math.max(1, Math.min(122, ry)); }
            else { rx = ix * 8; rz = iz * 8; }
            int cx = ui.x + ui.w / 2;
            ui.big("X " + rx, cx, y + 18, 0xFFFFFFFF, 1.3f, true);
            ui.big("Y " + ry + "   Z " + rz, cx, y + 34, 0xFFFFFFFF, 1.0f, true);
            String note = mode == 0
                    ? "÷8 · stay within Y 1–122 in the Nether"
                    : "×8 · the game links portals within ~128 blocks";
            ui.center(note, cx, y + 50, 0xCCFFFFFF, 0.55f);
            String dim = mode == 0 ? "the_nether" : "overworld";
            int fx = rx, fy = ry, fz = rz;
            String label = marked != null ? "✔ Saved in Homes" : "◈ Mark it (shows a marker)";
            ui.pill(x0 + 6, y + 66, w - 12, label, marked != null ? 0xFF34C759 : 0xFF0A84FF, () -> {
                if (marked != null) return;
                Places.add(mode == 0 ? "Nether portal" : "Overworld portal", fx, fy, fz, dim, "portal", "");
                marked = dim;
                ClientPhone.toast("location", "Portal spot saved", fx + " " + fy + " " + fz + " in the " + (mode == 0 ? "Nether" : "Overworld"));
            });
            // how far it is from you if you're already in that dimension
            MinecraftClient mc = MinecraftClient.getInstance();
            if (mc.player != null && ClientPhone.dimension().equals(dim)) {
                double d = Math.sqrt(Math.pow(mc.player.getX() - fx, 2) + Math.pow(mc.player.getZ() - fz, 2));
                ui.center("You are " + (int) d + " blocks away", cx, y + resH + 4, ui.sub(), 0.65f);
            }
        }
        y += resH + 16;
        ui.text("Overworld ÷ 8 = Nether   ·   Nether × 8 = Overworld", x0, y, ui.sub(), 0.5f);
    }
}
