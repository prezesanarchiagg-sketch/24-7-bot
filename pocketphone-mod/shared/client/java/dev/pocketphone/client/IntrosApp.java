package dev.pocketphone.client;

/** Pick, preview and star your join intros, and choose when they play. */
public final class IntrosApp extends MiniApp {
    private static final String[] GLYPHS = {"☄", "☾", "⌨", "⚒", "⚡", "◎", "⌖", "✧", "♨", "✈", "▣", "✹", "◆", "▮", "☼",
            "↓", "◉", "≡", "◀", "♥", "◍", "☥", "➶", "★", "✺", "❄", "☁", "▤", "♪", "◈"};
    private static final int[] COLORS = {0xFFFF6A00, 0xFF5C6BC0, 0xFF00C853, 0xFF616161, 0xFF2962FF, 0xFFFFB300, 0xFF00897B, 0xFF7B1FA2,
            0xFFD84315, 0xFF0288D1, 0xFF3E2723, 0xFFE53935, 0xFF26C6DA, 0xFF212121, 0xFF4FC3F7, 0xFF90A4AE, 0xFFEC407A, 0xFF1B5E20,
            0xFF3949AB, 0xFFC62828, 0xFF004D40, 0xFFFBC02D, 0xFF6D4C41, 0xFFFFD54F, 0xFFBF360C, 0xFF81D4FA, 0xFFF8BBD0, 0xFF546E7A,
            0xFF6200EA, 0xFF311B92};
    private int tab;

    static int color(int i) { return COLORS[i % COLORS.length]; }

    static String glyph(int i) { return GLYPHS[i % GLYPHS.length]; }

    @Override
    public void draw(PhoneScreen.Ui ui) {
        Settings st = Settings.get();
        Runnable save = st::save;
        ui.header("Intros");
        int y = ui.top + 16;
        ui.tabs(new String[]{"All 30", "★ Starred", "When"}, tab, y, 0xFFFF2D55, i -> tab = i);
        int listTop = y + 16;
        ui.clip(ui.x, listTop, ui.x + ui.w, ui.bottom);
        int ry = listTop - ui.scroll(), start = ry;
        int x0 = ui.x + 4, x1 = ui.x + ui.w - 4;
        if (tab == 2) {
            ry = toggle(ui, ry, "Play an intro when I join", st.introOn, () -> { st.introOn = !st.introOn; save.run(); });
            ry = toggle(ui, ry, "Servers: play while connecting", st.introBeforeJoin, () -> { st.introBeforeJoin = !st.introBeforeJoin; save.run(); });
            ui.text("Nobody can hit you while it plays.", x0 + 6, ry - 3, ui.sub(), 0.55f);
            ry += 6;
            ry = toggle(ui, ry, "Stop when I get hurt", st.introStopHurt, () -> { st.introStopHurt = !st.introStopHurt; save.run(); });
            ry = toggle(ui, ry, "Also when I respawn", st.introOnRespawn, () -> { st.introOnRespawn = !st.introOnRespawn; save.run(); });
            ry = toggle(ui, ry, "Also through portals", st.introOnPortal, () -> { st.introOnPortal = !st.introOnPortal; save.run(); });
            // volume
            ui.round(x0, ry, x1, ry + 18, 6, ui.card());
            ui.text("Volume", x0 + 8, ry + 5, ui.text(), 0.72f);
            String v = Math.round(st.introVolume * 100) + "%";
            ui.center(v, x1 - 30, ry + 5, ui.text(), 0.72f);
            ui.center("−", x1 - 50, ry + 4, 0xFF0A84FF, 0.9f);
            ui.center("+", x1 - 10, ry + 4, 0xFF0A84FF, 0.9f);
            ui.button(x1 - 58, ry, 16, 18, () -> { st.introVolume = Math.max(0, st.introVolume - 0.1f); save.run(); });
            ui.button(x1 - 18, ry, 16, 18, () -> { st.introVolume = Math.min(1, st.introVolume + 0.1f); save.run(); });
            ry += 22;
            String mode = st.introPick >= 0 ? "Always " + Intro.ALL.get(st.introPick).name : st.introFavs.isEmpty() ? "A random one" : "A random starred one";
            ui.round(x0, ry, x1, ry + 18, 6, ui.card());
            ui.text("Plays", x0 + 8, ry + 5, ui.sub(), 0.65f);
            ui.text(ui.trim(mode, (int) ((ui.w - 50) / 0.68f)), x0 + 36, ry + 5, ui.text(), 0.68f);
            ry += 22;
            if (st.introPick >= 0) {
                ui.pill(x0, ry, x1 - x0, "Back to random", 0xFF8E8E93, () -> { st.introPick = -1; save.run(); });
                ry += 20;
            }
            ui.pill(x0, ry, x1 - x0, "▶  Watch one now", 0xFFFF2D55, () -> IntroPlayer.play(IntroPlayer.pick()));
            ry += 22;
        } else {
            boolean starredOnly = tab == 1;
            int shown = 0;
            for (int i = 0; i < Intro.ALL.size(); i++) {
                Intro in = Intro.ALL.get(i);
                boolean fav = st.introFavs.contains(in.name);
                if (starredOnly && !fav) continue;
                shown++;
                boolean chosen = st.introPick == i;
                int idx = i;
                ui.round(x0, ry, x1, ry + 30, 7, ui.card());
                if (chosen) ui.round(x0, ry, x0 + 3, ry + 30, 1, 0xFFFF2D55);
                ui.round(x0 + 5, ry + 4, x0 + 27, ry + 26, 6, color(i));
                ui.big(glyph(i), x0 + 16, ry + 10, 0xFFFFFFFF, 1.1f, true);
                ui.text(in.name + (chosen ? "  ✔" : ""), x0 + 32, ry + 5, ui.text(), 0.75f);
                ui.text(ui.trim(in.about, (int) ((ui.w - 80) / 0.55f)), x0 + 32, ry + 15, ui.sub(), 0.55f);
                ui.text(String.format(java.util.Locale.ROOT, "%.0fs", in.len), x0 + 32, ry + 22, ui.sub(), 0.5f);
                // select (tap the card), star, preview
                ui.button(x0, ry, x1 - x0 - 40, 30, () -> { st.introPick = chosen ? -1 : idx; save.run(); });
                ui.center(fav ? "★" : "☆", x1 - 30, ry + 10, fav ? 0xFFFFCC00 : ui.sub(), 1f);
                ui.button(x1 - 38, ry, 16, 30, () -> { if (fav) st.introFavs.remove(in.name); else st.introFavs.add(in.name); save.run(); });
                ui.circle(x1 - 11, ry + 15, 8, 0xFFFF2D55);
                ui.big("▶", x1 - 10, ry + 11, 0xFFFFFFFF, 0.8f, true);
                ui.button(x1 - 20, ry + 5, 18, 20, () -> IntroPlayer.play(idx));
                ry += 32;
            }
            if (shown == 0) {
                ui.center("No starred intros yet", ui.x + ui.w / 2, ry + 20, ui.text(), 0.75f);
                ui.center("Tap ☆ on the ones you like: random", ui.x + ui.w / 2, ry + 31, ui.sub(), 0.6f);
                ui.center("picks then only use those.", ui.x + ui.w / 2, ry + 39, ui.sub(), 0.6f);
                ry += 52;
            }
        }
        ui.unclip();
        ui.maxScroll(ry - start - (ui.bottom - listTop));
    }

    private int toggle(PhoneScreen.Ui ui, int ry, String label, boolean on, Runnable flip) {
        ui.round(ui.x + 4, ry, ui.x + ui.w - 4, ry + 18, 6, ui.card());
        ui.text(label, ui.x + 12, ry + 5, ui.text(), 0.7f);
        ui.toggle(ui.x + ui.w - 30, ry + 3, on, flip);
        return ry + 22;
    }
}
