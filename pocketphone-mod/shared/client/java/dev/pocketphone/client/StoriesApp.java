package dev.pocketphone.client;

import java.util.List;

/** See your friends' 24-hour stories and post your own. */
public final class StoriesApp extends MiniApp {
    private List<Stories.Story> viewing;
    private int index;
    private long shownAt;

    @Override public boolean dark() { return true; }

    @Override
    public void opened(PhoneScreen.Ui ui) {
        viewing = null;
        Stories.askFriends();
    }

    @Override
    public boolean submit(PhoneScreen.Ui ui, String name, String text) {
        if (name.equals("caption")) { Stories.post(text); ui.setValue("caption", ""); }
        return false;
    }

    @Override
    public boolean key(PhoneScreen.Ui ui, int key) {
        if (viewing == null) return false;
        if (key == 262 || key == 32) { next(); return true; }
        if (key == 263) { if (index > 0) { index--; shownAt = System.currentTimeMillis(); } return true; }
        return false;
    }

    private void next() {
        if (viewing == null) return;
        if (index + 1 < viewing.size()) { index++; shownAt = System.currentTimeMillis(); }
        else viewing = null;
    }

    @Override
    public void draw(PhoneScreen.Ui ui) {
        if (viewing != null) { drawViewer(ui); return; }
        ui.gradient(ui.x, ui.y, ui.x + ui.w, ui.y + ui.h, 0xFF2A0F3A, 0xFF000000);
        ui.header("Stories");
        int y = ui.top + 18;
        ui.text("Post a story (friends see it for 24 h)", ui.x + 6, y, 0xAAFFFFFF, 0.6f);
        y += 9;
        ui.input("caption", ui.x + 4, y, ui.w - 50, "Caption (optional)");
        ui.pill(ui.x + ui.w - 44, y, 40, "◉ Snap", 0xFFFF2D55, () -> Stories.post(ui.value("caption")));
        y += 18;
        if (Stories.status != null) { ui.center(Stories.status, ui.x + ui.w / 2, y, 0xFFFFB300, 0.65f); y += 10; }
        y += 4;
        List<List<Stories.Story>> people = Stories.byPerson();
        if (people.isEmpty()) {
            ui.center("No stories right now", ui.x + ui.w / 2, y + 30, 0xFFFFFFFF, 0.85f);
            ui.center("Friends' stories show up here", ui.x + ui.w / 2, y + 42, 0xAAFFFFFF, 0.62f);
            return;
        }
        int cols = 3, cw = (ui.w - 8) / cols;
        ui.clip(ui.x, y, ui.x + ui.w, ui.bottom);
        int start = y;
        y -= ui.scroll();
        for (int i = 0; i < people.size(); i++) {
            List<Stories.Story> l = people.get(i);
            Stories.Story first = l.get(0);
            boolean unseen = l.stream().anyMatch(s -> !s.seen);
            boolean mine = first.author.equals(ClientPhone.me);
            int cx = ui.x + 4 + (i % cols) * cw + cw / 2, cy = y + (i / cols) * 50 + 18;
            ui.circle(cx, cy, 17, unseen ? 0xFFFF2D55 : 0xFF5E5E66);
            ui.circle(cx, cy, 15, 0xFF000000);
            ui.head(first.author, cx - 11, cy - 11, 22);
            ui.center(ui.trim(mine ? "You" : first.name, (int) ((cw - 4) / 0.6f)), cx, cy + 20, 0xFFFFFFFF, 0.6f);
            ui.center(l.size() + " · " + ago(l.get(l.size() - 1).time), cx, cy + 27, 0x88FFFFFF, 0.5f);
            ui.button(cx - cw / 2, cy - 18, cw, 50, () -> {
                viewing = l;
                index = 0;
                for (int k = 0; k < l.size(); k++) if (!l.get(k).seen) { index = k; break; }
                shownAt = System.currentTimeMillis();
            });
        }
        int end = y + ((people.size() + cols - 1) / cols) * 50 + 10;
        ui.unclip();
        ui.maxScroll(end - y - (ui.bottom - start));
    }

    static String ago(long t) {
        long m = (System.currentTimeMillis() - t) / 60000;
        return m < 60 ? m + "m" : (m / 60) + "h";
    }

    private void drawViewer(PhoneScreen.Ui ui) {
        if (index >= viewing.size()) { viewing = null; return; }
        Stories.Story s = viewing.get(index);
        if (!s.seen) { s.seen = true; Stories.save(); }
        ui.fill(ui.x, ui.y, ui.x + ui.w, ui.y + ui.h, 0xFF000000);
        ClientPhone.PhotoTex t = Stories.texture(s);
        if (t != null) {
            // fit the picture (usually landscape) into the phone, centred
            float k = Math.min(ui.w / (float) t.w(), (ui.h - 40) / (float) t.h());
            int iw = (int) (t.w() * k), ih = (int) (t.h() * k);
            ui.image(t.id(), ui.x + (ui.w - iw) / 2, ui.y + (ui.h - ih) / 2, iw, ih, t.w(), t.h());
        } else {
            ui.center(Stories.failed(s) ? "Couldn't load this story" : "Loading…", ui.x + ui.w / 2, ui.y + ui.h / 2, 0xAAFFFFFF, 0.8f);
            shownAt = System.currentTimeMillis();
        }
        // progress bars
        long dur = 6000;
        float p = Math.min(1f, (System.currentTimeMillis() - shownAt) / (float) dur);
        int n = viewing.size(), bw = (ui.w - 8 - (n - 1) * 2) / n;
        for (int i = 0; i < n; i++) {
            int bx = ui.x + 4 + i * (bw + 2);
            ui.fill(bx, ui.top, bx + bw, ui.top + 2, 0x55FFFFFF);
            int fw = i < index ? bw : i == index ? (int) (bw * p) : 0;
            ui.fill(bx, ui.top, bx + fw, ui.top + 2, 0xFFFFFFFF);
        }
        ui.head(s.author, ui.x + 5, ui.top + 5, 12);
        ui.text(s.name + "  " + ago(s.time), ui.x + 20, ui.top + 8, 0xFFFFFFFF, 0.7f);
        ui.text("✖", ui.x + ui.w - 11, ui.top + 7, 0xFFFFFFFF, 0.8f);
        ui.button(ui.x + ui.w - 16, ui.top + 3, 16, 14, () -> viewing = null);
        if (!s.caption.isEmpty()) {
            ui.fill(ui.x, ui.bottom - 30, ui.x + ui.w, ui.bottom - 14, 0x88000000);
            ui.center(ui.trim(s.caption, (int) ((ui.w - 8) / 0.75f)), ui.x + ui.w / 2, ui.bottom - 26, 0xFFFFFFFF, 0.75f);
        }
        if (s.author.equals(ClientPhone.me)) {
            ui.pill(ui.x + ui.w / 2 - 25, ui.bottom - 12, 50, "Delete", 0xFFFF3B30, () -> { Stories.delete(s); viewing = null; });
        }
        // tap left half = back, right half = next
        ui.button(ui.x, ui.top + 20, ui.w / 3, ui.bottom - ui.top - 52, () -> { if (index > 0) { index--; shownAt = System.currentTimeMillis(); } });
        ui.button(ui.x + ui.w / 3, ui.top + 20, ui.w * 2 / 3, ui.bottom - ui.top - 52, this::next);
        if (p >= 1f) next();
    }
}
