package dev.pocketphone.client;

import java.util.List;

/** Control your SwarmBots bots from the phone (shows up only when the SwarmBots mod is installed). */
public final class SwarmApp extends MiniApp {
    private static final int COLOR = 0xFFFF9500;
    private int tab = Integer.getInteger("pocketphone.debugSwarmTab", 0);
    /** "all" or one bot's name. */
    private String target = "all";
    private String status = "";
    private long statusAt;

    private void say(String s) {
        status = s == null ? "" : s;
        statusAt = System.currentTimeMillis();
    }

    private void order(String label, String command) {
        int n = Swarm.send(target, command);
        say(n > 0 ? label + " → " + (n == 1 && !target.equals("all") ? target : n + " bots") : "No bots online");
    }

    @Override
    public boolean submit(PhoneScreen.Ui ui, String name, String text) {
        if (name.equals("spot") && !text.isBlank()) {
            say(Swarm.saveSpot(text.strip()));
            ui.setValue("spot", "");
        }
        return false;
    }

    @Override
    public void draw(PhoneScreen.Ui ui) {
        ui.header("Swarm");
        int y = ui.top + 16;
        ui.tabs(new String[]{"Bots", "Orders", "Places"}, tab, y, COLOR, i -> tab = i);
        int listTop = y + 16;
        int bottom = ui.bottom - (status.isEmpty() || System.currentTimeMillis() - statusAt > 5000 ? 0 : 14);
        ui.clip(ui.x, listTop, ui.x + ui.w, bottom);
        int ry = listTop - ui.scroll(), start = ry;
        switch (tab) {
            case 0 -> ry = drawBots(ui, ry);
            case 1 -> ry = drawOrders(ui, ry);
            default -> ry = drawPlaces(ui, ry);
        }
        ui.unclip();
        ui.maxScroll(ry - start - (bottom - listTop));
        if (bottom != ui.bottom) {
            float a = Math.min(1f, (5000 - (System.currentTimeMillis() - statusAt)) / 400f);
            int alpha = (int) (0xE0 * Math.max(0, a)) << 24;
            ui.round(ui.x + 4, bottom + 1, ui.x + ui.w - 4, ui.bottom - 1, 6, alpha | 0x202024);
            ui.center(ui.trim(status, (int) ((ui.w - 14) / 0.62f)), ui.x + ui.w / 2, bottom + 4, alpha | 0xFFFFFF, 0.62f);
        }
    }

    // ------------------------------------------------------------------ Bots

    private int drawBots(PhoneScreen.Ui ui, int ry) {
        int x0 = ui.x + 4, x1 = ui.x + ui.w - 4;
        List<Swarm.Bot> bots = Swarm.bots();
        int running = Math.max(Swarm.running(), bots.size());

        // status card
        ui.round(x0, ry, x1, ry + 44, 7, ui.card());
        ui.circle(x0 + 12, ry + 12, 7, running > 0 ? 0xFF34C759 : ui.line());
        ui.big(running > 0 ? "●" : "○", x0 + 12, ry + 8.5f, 0xFFFFFFFF, 0.6f, true);
        ui.text(running > 0 ? bots.size() + " online · " + running + " running" : "No bots running", x0 + 23, ry + 5, ui.text(), 0.78f);
        ui.text(ui.trim((Swarm.light() ? "Light bots" : "Full game bots") + " · " + Swarm.server(), (int) ((ui.w - 34) / 0.58f)), x0 + 23, ry + 14, ui.sub(), 0.58f);
        // count stepper + launch/stop
        int sy = ry + 26;
        ui.round(x0 + 6, sy, x0 + 52, sy + 14, 7, ui.bubble());
        ui.center("−", x0 + 13, sy + 3, ui.text(), 0.8f);
        ui.center(Integer.toString(Swarm.wanted()), x0 + 29, sy + 3, ui.text(), 0.75f);
        ui.center("+", x0 + 45, sy + 3, ui.text(), 0.8f);
        ui.button(x0 + 6, sy, 16, 14, () -> Swarm.setWanted(Swarm.wanted() - 1));
        ui.button(x0 + 36, sy, 16, 14, () -> Swarm.setWanted(Swarm.wanted() + 1));
        int bw = (x1 - x0 - 64) / 2;
        ui.pill(x0 + 56, sy - 1, bw, "Launch", 0xFF34C759, () -> say(Swarm.launch()));
        ui.pill(x0 + 58 + bw, sy - 1, bw, "Stop all", 0xFFFF3B30, () -> { say(Swarm.stopAll()); target = "all"; });
        ry += 49;

        // who gets orders
        ui.text("Orders go to", x0 + 2, ry + 2, ui.sub(), 0.62f);
        String t = target.equals("all") ? "All bots" : target;
        ui.text(t, x1 - 2 - (int) (ui.width(t) * 0.7f), ry + 1, COLOR, 0.7f);
        ry += 11;

        if (bots.isEmpty()) {
            ui.center(running > 0 ? "Bots are joining…" : "Tap Launch to start your bots", ui.x + ui.w / 2, ry + 18, ui.text(), 0.75f);
            ui.center("Set them up in the full menu", ui.x + ui.w / 2, ry + 29, ui.sub(), 0.6f);
            ry += 44;
        } else {
            boolean allOn = target.equals("all");
            ui.round(x0, ry, x1, ry + 16, 6, allOn ? COLOR : ui.card());
            ui.text("All bots", x0 + 8, ry + 5, allOn ? 0xFFFFFFFF : ui.text(), 0.72f);
            ui.button(x0, ry, x1 - x0, 16, () -> target = "all");
            ry += 18;
            for (Swarm.Bot b : bots) {
                boolean on = target.equals(b.name());
                ui.round(x0, ry, x1, ry + 26, 6, on ? 0x33FF9500 | (ui.card() & 0xFF000000) : ui.card());
                if (on) ui.round(x0, ry, x0 + 3, ry + 26, 1, COLOR);
                ui.circle(x0 + 12, ry + 13, 8, b.inWorld() ? COLOR : ui.line());
                ui.big(Integer.toString(b.index() + 1), x0 + 12, ry + 9.5f, 0xFFFFFFFF, 0.6f, true);
                ui.text(b.name(), x0 + 24, ry + 4, ui.text(), 0.75f);
                String task = b.inWorld() ? (b.task().isEmpty() ? "idle" : b.task()) : "connecting…";
                ui.text(ui.trim(task, (int) (60 / 0.58f)), x1 - 4 - (int) (Math.min(ui.width(task), 60 / 0.58f) * 0.58f), ry + 5, ui.sub(), 0.58f);
                if (b.inWorld()) {
                    String line = "❤ " + b.health() + "  Food " + b.food() + "  " + b.pos();
                    ui.text(ui.trim(line, (int) ((ui.w - 34) / 0.55f)), x0 + 24, ry + 15, ui.sub(), 0.55f);
                }
                ui.button(x0, ry, x1 - x0, 26, () -> target = on ? "all" : b.name());
                ry += 28;
            }
        }
        ry += 4;
        ui.pill(x0, ry, x1 - x0, "Open full SwarmBots menu", 0xFF3A3A3C, Swarm::openFullMenu);
        return ry + 22;
    }

    // ------------------------------------------------------------------ Orders

    private record Order(String glyph, String label, int color, Runnable run) {}

    private int drawOrders(PhoneScreen.Ui ui, int ry) {
        int x0 = ui.x + 4, x1 = ui.x + ui.w - 4;
        String who = target.equals("all") ? "all bots" : target;
        ui.center("Orders go to " + who + " (pick in Bots)", ui.x + ui.w / 2, ry + 1, ui.sub(), 0.6f);
        ry += 11;

        // follow toggle card
        boolean f = Swarm.following();
        ui.round(x0, ry, x1, ry + 20, 7, ui.card());
        ui.text("Follow me", x0 + 8, ry + 3, ui.text(), 0.75f);
        ui.text("Formation: " + Swarm.formation(), x0 + 8, ry + 12, ui.sub(), 0.55f);
        ui.button(x0 + 4, ry + 10, 70, 9, () -> { Swarm.nextFormation(); say("Formation: " + Swarm.formation()); });
        ui.toggle(x1 - 26, ry + 4, f, () -> { Swarm.setFollowing(!f); say(!f ? "Bots follow you" : "Bots stopped following"); });
        ry += 24;

        ry = grid(ui, ry, "Move", new Order[]{
                new Order("⌖", "Come here", 0xFF0A84FF, () -> say(Swarm.comeHere(target) > 0 ? "Bots are coming" : "No bots online")),
                new Order("◉", "Copy look", 0xFF5AC8FA, () -> say(Swarm.lookLikeMe(target) > 0 ? "Bots copied your view" : "No bots online")),
                new Order("⤒", "Jump", 0xFF34C759, () -> order("Jump", "JUMP")),
                new Order("■", "Stop", 0xFFFF3B30, () -> { Swarm.setFollowing(false); order("Stop", "STOP"); })});
        ry = grid(ui, ry, "Fight", new Order[]{
                new Order("⚔", "Fight mobs", 0xFFFF453A, () -> order("Fight mobs", "FIGHT mobs")),
                new Order("✦", "Hit target", 0xFFFF9F0A, () -> order("Attack", "ATTACK")),
                new Order("⛨", "Hold spot", 0xFF8E8E93, () -> order("Hold spot", "HOLD")),
                new Order("⛉", "Best gear", 0xFF5856D6, () -> order("Gear up", "GEAR")),
                new Order("♨", "Eat", 0xFFFFCC00, () -> order("Eat", "EAT")),
                new Order("↺", "Respawn", 0xFF64D2FF, () -> order("Respawn", "RESPAWN"))});
        ry = grid(ui, ry, "Work", new Order[]{
                new Order("♣", "Chop trees", 0xFF8D6E63, () -> order("Chop trees", "CHOP 24 10")),
                new Order("❀", "Farm", 0xFF34C759, () -> order("Farm", "FARM 12")),
                new Order("≈", "Fish", 0xFF0A84FF, () -> order("Fish", "FISH 0")),
                new Order("⇩", "Pick up", 0xFFAF52DE, () -> order("Pick up items", "COLLECT 16"))});
        return ry + 4;
    }

    /** A titled grid of round order buttons, 4 per row. */
    private int grid(PhoneScreen.Ui ui, int ry, String title, Order[] orders) {
        ui.text(title.toUpperCase(), ui.x + 7, ry + 1, ui.sub(), 0.55f);
        ry += 9;
        int cols = 4, cw = (ui.w - 8) / cols;
        for (int i = 0; i < orders.length; i++) {
            Order o = orders[i];
            int cx = ui.x + 4 + (i % cols) * cw + cw / 2, cy = ry + (i / cols) * 32;
            ui.circle(cx, cy + 9, 9, o.color());
            ui.big(o.glyph(), cx, cy + 5.5f, 0xFFFFFFFF, 0.9f, true);
            ui.center(ui.trim(o.label(), (int) ((cw - 2) / 0.55f)), cx, cy + 21, ui.text(), 0.55f);
            ui.button(cx - cw / 2 + 1, cy - 1, cw - 2, 30, o.run());
        }
        return ry + ((orders.length + cols - 1) / cols) * 32 + 2;
    }

    // ------------------------------------------------------------------ Places (waypoints + presets)

    private int drawPlaces(PhoneScreen.Ui ui, int ry) {
        int x0 = ui.x + 4, x1 = ui.x + ui.w - 4;
        ui.input("spot", x0, ry, ui.w - 50, "Name this spot");
        ui.pill(x1 - 40, ry, 40, "+ Save", 0xFF34C759, () -> submit(ui, "spot", ui.value("spot")));
        ry += 20;
        ry = ui.section("Send bots to", ry);
        List<Swarm.Waypoint> wps = Swarm.waypoints();
        if (wps.isEmpty()) {
            ui.center("No saved spots yet", ui.x + ui.w / 2, ry + 4, ui.sub(), 0.62f);
            ry += 16;
        }
        for (Swarm.Waypoint w : wps) {
            ui.round(x0, ry, x1, ry + 20, 6, ui.card());
            ui.text(w.name(), x0 + 8, ry + 3, ui.text(), 0.72f);
            ui.text(w.x() + " " + w.y() + " " + w.z(), x0 + 8, ry + 12, ui.sub(), 0.55f);
            ui.pill(x1 - 34, ry + 2, 30, "Go", COLOR, () -> say(Swarm.gotoWaypoint(target, w.name())));
            ry += 22;
        }
        ry += 2;
        ry = ui.section("Presets", ry);
        List<String> ps = Swarm.presets();
        if (ps.isEmpty()) {
            ui.center("Record presets in the full menu", ui.x + ui.w / 2, ry + 4, ui.sub(), 0.62f);
            ry += 16;
        }
        for (int i = 0; i < ps.size(); i++) {
            int idx = i;
            ui.round(x0, ry, x1, ry + 18, 6, ui.card());
            ui.text("▶  " + ps.get(i), x0 + 8, ry + 5, ui.text(), 0.72f);
            ui.button(x0, ry, x1 - x0, 18, () -> say(Swarm.runPreset(idx)));
            ry += 20;
        }
        return ry + 4;
    }
}
