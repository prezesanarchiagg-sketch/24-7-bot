package dev.pocketphone.client;

import net.minecraft.client.MinecraftClient;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Homes (base finder): save places, share them with friends and follow the marker back.
 * With deaths = true it lists where you died instead.
 */
public final class PlacesApp extends MiniApp {
    private final boolean deaths;
    private Places.Place sharing, editing;

    PlacesApp(boolean deaths) { this.deaths = deaths; }

    @Override
    public void opened(PhoneScreen.Ui ui) {
        Places.ensure();
        if (!deaths) Places.unseenShared = 0;
        sharing = editing = null;
    }

    @Override
    public boolean submit(PhoneScreen.Ui ui, String name, String text) {
        if (name.equals("name")) {
            Places.Place p = Places.addHere(text.isBlank() ? "Home" : text.strip(), "home");
            if (p != null) ClientPhone.toast("location", "Saved", p.name + " · " + p.x + " " + p.y + " " + p.z);
            ui.setValue("name", "");
        } else if (name.equals("rename") && editing != null) {
            if (!text.isBlank()) editing.name = text.strip();
            Places.save();
            editing = null;
        }
        return false;
    }

    private List<Places.Place> list() {
        List<Places.Place> l = new ArrayList<>();
        for (Places.Place p : Places.places) if (p.kind.equals("death") == deaths) l.add(p);
        return l;
    }

    @Override
    public void draw(PhoneScreen.Ui ui) {
        if (sharing != null) { drawShare(ui); return; }
        Settings st = Settings.get();
        ui.header(deaths ? "Deaths" : "Homes");
        int x0 = ui.x + 5, w = ui.w - 10;
        int y = ui.top + 15;
        if (deaths) {
            ui.text("Tell friends when I die", x0 + 2, y + 2, ui.text(), 0.7f);
            ui.toggle(ui.x + ui.w - 26, y, st.tellFriendsDeath, () -> { st.tellFriendsDeath = !st.tellFriendsDeath; st.save(); });
            y += 14;
        } else {
            if (editing != null) {
                ui.input("rename", x0, y, w - 34, "New name");
                ui.pill(x0 + w - 30, y, 30, "OK", 0xFF34C759, () -> submit(ui, "rename", ui.value("rename")));
            } else {
                ui.input("name", x0, y, w - 44, "Name (Home, Farm…)");
                ui.pill(x0 + w - 40, y, 40, "+ Here", 0xFF34C759, () -> submit(ui, "name", ui.value("name")));
            }
            y += 19;
        }
        ui.text("Show markers on screen", x0 + 2, y + 2, ui.text(), 0.7f);
        ui.toggle(ui.x + ui.w - 26, y, st.showPlaces, () -> { st.showPlaces = !st.showPlaces; st.save(); });
        y += 14;

        int listTop = y;
        List<Places.Place> l = list();
        if (l.isEmpty()) {
            ui.center(deaths ? "No deaths here. Nice!" : "No places saved yet", ui.x + ui.w / 2, listTop + 30, ui.text(), 0.85f);
            ui.center(deaths ? "When you die, the spot is saved here" : "Stand at your base and tap + Here", ui.x + ui.w / 2, listTop + 42, ui.sub(), 0.62f);
            if (deaths) ui.center("and a red marker leads you back.", ui.x + ui.w / 2, listTop + 50, ui.sub(), 0.62f);
            return;
        }
        MinecraftClient mc = MinecraftClient.getInstance();
        String dim = ClientPhone.dimension();
        ui.clip(ui.x, listTop, ui.x + ui.w, ui.bottom);
        int ry = listTop - ui.scroll(), start = ry;
        for (Places.Place p : l) {
            boolean vis = ry + 34 > listTop && ry < ui.bottom;
            ui.round(x0, ry, x0 + w, ry + 32, 6, ui.card());
            ui.round(x0 + 3, ry + 3, x0 + 6, ry + 29, 1, p.color);
            String glyph = switch (p.kind) { case "death" -> "☠ "; case "portal" -> "◈ "; case "shared" -> "⌂ "; case "clan" -> "⚑ "; default -> ""; };
            ui.text(ui.trim(glyph + p.name, (int) ((w - 70) / 0.8f)), x0 + 10, ry + 4, ui.text(), 0.8f);
            String where = p.x + " " + p.y + " " + p.z + " · " + p.dim.replace("the_", "").replace('_', ' ');
            ui.text(ui.trim(where, (int) ((w - 70) / 0.6f)), x0 + 10, ry + 14, ui.sub(), 0.6f);
            String extra;
            if (mc.player != null && p.dim.equals(dim)) {
                double d = Math.sqrt(mc.player.squaredDistanceTo(p.x + 0.5, p.y, p.z + 0.5));
                extra = (d >= 1000 ? String.format(Locale.ROOT, "%.1f km", d / 1000) : (int) d + " m") + " away";
            } else if (mc.player != null && p.dim.equals("the_nether") && dim.equals("overworld")) {
                extra = "Overworld: " + p.x * 8 + " " + p.z * 8;
            } else if (mc.player != null && p.dim.equals("overworld") && dim.equals("the_nether")) {
                extra = "Nether: " + Math.floorDiv(p.x, 8) + " " + Math.floorDiv(p.z, 8);
            } else extra = "In another dimension";
            if (!p.from.isEmpty()) extra = "from " + p.from + " · " + extra;
            ui.text(ui.trim(extra, (int) ((w - 70) / 0.58f)), x0 + 10, ry + 23, p.dim.equals(dim) ? 0xFF30A14E : ui.sub(), 0.58f);
            if (vis) {
                // buttons: show marker, share, more (rename/colour), delete
                int bx = x0 + w - 13;
                ui.circle(bx, ry + 9, 6, p.show ? 0xFF34C759 : ui.line());
                ui.center("👁", bx, ry + 6, 0xFFFFFFFF, 0.6f);
                ui.button(bx - 7, ry + 2, 14, 14, () -> { p.show = !p.show; Places.save(); });
                ui.circle(bx - 15, ry + 9, 6, 0xFF0A84FF);
                ui.center("➦", bx - 15, ry + 6, 0xFFFFFFFF, 0.6f);
                ui.button(bx - 22, ry + 2, 14, 14, () -> { sharing = p; ui.resetScroll(); });
                ui.circle(bx - 30, ry + 9, 6, 0xFFFF3B30);
                ui.center("✖", bx - 30, ry + 6, 0xFFFFFFFF, 0.6f);
                ui.button(bx - 37, ry + 2, 14, 14, () -> { Places.places.remove(p); Places.save(); });
                // colour dot cycles colours, long names: rename
                ui.circle(bx, ry + 24, 4, p.color);
                ui.button(bx - 6, ry + 18, 12, 12, () -> {
                    int i = 0;
                    for (int k = 0; k < Places.COLORS.length; k++) if (Places.COLORS[k] == p.color) i = k + 1;
                    p.color = Places.COLORS[i % Places.COLORS.length];
                    Places.save();
                });
                if (!deaths) {
                    ui.text("✎", bx - 18, ry + 21, ui.sub(), 0.7f);
                    ui.button(bx - 22, ry + 18, 12, 12, () -> { editing = p; ui.setValue("rename", p.name); ui.type("rename"); });
                }
            }
            ry += 35;
        }
        ui.unclip();
        ui.maxScroll(ry - start - (ui.bottom - listTop));
    }

    private void drawShare(PhoneScreen.Ui ui) {
        Places.Place p = sharing;
        ui.header("Share " + ui.trim(p.name, 70), () -> sharing = null);
        int y = ui.top + 16;
        ui.center(p.x + " " + p.y + " " + p.z + " · " + p.dim.replace('_', ' '), ui.x + ui.w / 2, y, ui.sub(), 0.65f);
        y += 12;
        y = ui.section("SEND TO A FRIEND (ONLINE)", y);
        boolean any = false;
        for (ClientPhone.Friend f : ClientPhone.friends) {
            if (!f.online) continue;
            any = true;
            ui.row(f.uuid, f.name, "Gets a marker to this place", y);
            String n = f.name;
            y = ui.rowButton(y, 0, "➦", 0xFF0A84FF, () -> {
                Places.share(p, n);
                ClientPhone.toast("location", "Shared", p.name + " → " + n);
            });
        }
        for (Groups.Group c : Groups.mineClans()) {
            any = true;
            ui.round(ui.x + 3, y, ui.x + ui.w - 3, y + 21, 4, ui.card());
            ui.circle(ui.x + 13, y + 10, 7, c.color);
            ui.center(c.tag.isEmpty() ? "⚑" : c.tag.substring(0, 1), ui.x + 13, y + 7, 0xFFFFFFFF, 0.7f);
            ui.text("Clan [" + c.tag + "] " + c.name, ui.x + 24, y + 3, ui.text(), 0.75f);
            ui.text("Everyone online gets it", ui.x + 24, y + 12, ui.sub(), 0.6f);
            y = ui.rowButton(y, 0, "⚑", 0xFFFFD60A, () -> {
                int sent = Groups.sharePlace(c, p);
                ClientPhone.toast("location", "Shared with clan", p.name + " → " + sent + " online");
            });
        }
        if (!any) ui.center("No friends online right now", ui.x + ui.w / 2, y + 10, ui.sub(), 0.7f);
    }
}
