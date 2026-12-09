package dev.pocketphone.client;

/** Turn the 30 {@link Visuals} on and pick a style for each. */
public final class VisualsApp extends MiniApp {
    private static final int[] GROUP_COLORS = {0xFF0A84FF, 0xFFFF2D55, 0xFF34C759};
    private int tab;

    @Override
    public void draw(PhoneScreen.Ui ui) {
        ui.header("Visuals");
        int y = ui.top + 16;
        String[] tabs = new String[Visuals.GROUPS.length];
        for (int g = 0; g < tabs.length; g++) {
            int n = 0, on = 0;
            for (Visuals.Feature f : Visuals.ALL) if (f.group() == g) { n++; if (Visuals.get(f.id()) > 0) on++; }
            tabs[g] = Visuals.GROUPS[g] + (on > 0 ? " " + on : "");
        }
        ui.tabs(tabs, tab, y, GROUP_COLORS[tab], i -> tab = i);
        int listTop = y + 16;
        ui.clip(ui.x, listTop, ui.x + ui.w, ui.bottom);
        int ry = listTop - ui.scroll(), start = ry;
        int x0 = ui.x + 4, x1 = ui.x + ui.w - 4;
        for (int i = 0; i < Visuals.ALL.size(); i++) {
            Visuals.Feature f = Visuals.ALL.get(i);
            if (f.group() != tab) continue;
            int v = Visuals.get(f.id());
            boolean on = v > 0;
            int color = GROUP_COLORS[f.group()];
            ui.round(x0, ry, x1, ry + 30, 7, ui.card());
            ui.round(x0 + 5, ry + 4, x0 + 27, ry + 26, 6, on ? color : 0xFF8E8E93);
            ui.big(f.name().substring(0, 1), x0 + 16, ry + 10, 0xFFFFFFFF, 1.2f, true);
            ui.text(f.name(), x0 + 32, ry + 5, ui.text(), 0.75f);
            ui.text(ui.trim(f.about(), (int) ((ui.w - 90) / 0.55f)), x0 + 32, ry + 15, ui.sub(), 0.55f);
            if (on && f.styles().length > 1) {
                // style chip: tap to go to the next one
                String st = "◂ " + f.styles()[v - 1] + " ▸";
                ui.text(st, x0 + 32, ry + 22, color, 0.55f);
                ui.button(x0 + 30, ry + 20, x1 - x0 - 70, 10, () -> Visuals.set(f.id(), v % f.styles().length + 1));
            }
            ui.toggle(x1 - 26, ry + 8, on, () -> Visuals.set(f.id(), on ? 0 : 1));
            ry += 32;
        }
        ry += 2;
        if (Visuals.on() > 0) {
            ui.pill(x0, ry, x1 - x0, "Turn all off (" + Visuals.on() + " on)", 0xFF8E8E93, () -> {
                Settings.get().visuals.clear();
                Settings.get().save();
            });
            ry += 20;
        }
        ui.center("Only you can see these.", ui.x + ui.w / 2, ry + 4, ui.sub(), 0.55f);
        ry += 14;
        ui.unclip();
        ui.maxScroll(ry - start - (ui.bottom - listTop));
    }
}
