package dev.pocketphone.client;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** Notes and checklists (shopping list for the base, todo for the build…). Saved in config/pocketphone/notes.json. */
public final class NotesApp extends MiniApp {
    public static final class Item { public String text = ""; public boolean done; }
    public static final class Note { public String title = ""; public List<Item> items = new ArrayList<>(); public long time; }

    private static List<Note> notes;
    private Note open;

    private static Path file() { return ClientPhone.baseDir().resolve("notes.json"); }

    static List<Note> notes() {
        if (notes == null) {
            notes = new ArrayList<>();
            try {
                if (Files.exists(file())) {
                    List<Note> l = new Gson().fromJson(Files.readString(file(), StandardCharsets.UTF_8), new TypeToken<List<Note>>() {}.getType());
                    if (l != null) for (Note n : l) if (n != null) { if (n.items == null) n.items = new ArrayList<>(); if (n.title == null) n.title = ""; notes.add(n); }
                }
            } catch (Exception e) {
                dev.pocketphone.PocketPhone.LOG.warn("Pocket Phone: couldn't read notes", e);
            }
        }
        return notes;
    }

    static void save() {
        try {
            Files.createDirectories(file().getParent());
            Files.writeString(file(), new Gson().toJson(notes()), StandardCharsets.UTF_8);
        } catch (Exception e) {
            dev.pocketphone.PocketPhone.LOG.warn("Pocket Phone: couldn't save notes", e);
        }
    }

    @Override
    public void closed() {
        if (open != null) open.time = System.currentTimeMillis();
        save();
    }

    @Override
    public boolean submit(PhoneScreen.Ui ui, String name, String text) {
        if (open == null) return false;
        if (name.equals("title")) { open.title = text.strip(); save(); ui.type("item"); return true; }
        if (name.equals("item")) {
            if (text.isBlank()) return false;
            Item it = new Item();
            it.text = text.strip();
            open.items.add(it);
            open.time = System.currentTimeMillis();
            ui.setValue("item", "");
            save();
            return true; // keep typing the next item
        }
        return false;
    }

    private void openNote(PhoneScreen.Ui ui, Note n) {
        open = n;
        ui.setValue("title", n.title);
        ui.setValue("item", "");
        ui.resetScroll();
    }

    @Override
    public void draw(PhoneScreen.Ui ui) {
        if (open == null) drawList(ui); else drawNote(ui);
    }

    private void drawList(PhoneScreen.Ui ui) {
        ui.header("Notes");
        ui.pill(ui.x + ui.w - 52, ui.top - 1, 46, "+ New", 0xFFFFB300, () -> {
            Note n = new Note();
            n.time = System.currentTimeMillis();
            notes().add(0, n);
            openNote(ui, n);
            ui.type("title");
        });
        int listTop = ui.top + 18;
        List<Note> l = notes();
        if (l.isEmpty()) {
            ui.center("No notes yet", ui.x + ui.w / 2, listTop + 40, ui.text(), 0.9f);
            ui.center("Shopping lists, build todos, coords…", ui.x + ui.w / 2, listTop + 52, ui.sub(), 0.65f);
            return;
        }
        ui.clip(ui.x, listTop, ui.x + ui.w, ui.bottom);
        int y = listTop - ui.scroll(), start = y;
        for (Note n : new ArrayList<>(l)) {
            ui.round(ui.x + 4, y, ui.x + ui.w - 4, y + 30, 6, ui.card());
            long done = n.items.stream().filter(i -> i.done).count();
            ui.text(ui.trim(n.title.isBlank() ? "Untitled" : n.title, (int) ((ui.w - 40) / 0.85f)), ui.x + 9, y + 5, ui.text(), 0.85f);
            String sub = n.items.isEmpty() ? "Empty" : done + "/" + n.items.size() + " done · " + n.items.get(0).text;
            ui.text(ui.trim(sub, (int) ((ui.w - 40) / 0.62f)), ui.x + 9, y + 17, ui.sub(), 0.62f);
            if (!n.items.isEmpty()) {
                int bw = ui.w - 50;
                ui.fill(ui.x + 9, y + 26, ui.x + 9 + bw, y + 27, ui.line());
                ui.fill(ui.x + 9, y + 26, ui.x + 9 + (int) (bw * done / (double) n.items.size()), y + 27, 0xFF34C759);
            }
            if (y + 30 > listTop && y < ui.bottom) {
                ui.button(ui.x + 4, y, ui.w - 30, 30, () -> openNote(ui, n));
                ui.rowButton(y + 5, 0, "✖", 0xFFFF3B30, () -> { notes().remove(n); save(); });
            }
            y += 33;
        }
        ui.unclip();
        ui.maxScroll(y - start - (ui.bottom - listTop));
    }

    private void drawNote(PhoneScreen.Ui ui) {
        ui.header("Notes", () -> { open.title = ui.value("title").strip(); open = null; ui.stopTyping(); save(); ui.resetScroll(); });
        int x0 = ui.x + 5, w = ui.w - 10;
        ui.input("title", x0, ui.top + 15, w, "Title");
        int listTop = ui.top + 34, listBottom = ui.bottom - 20;
        ui.clip(ui.x, listTop, ui.x + ui.w, listBottom);
        int y = listTop - ui.scroll(), start = y;
        for (Item it : new ArrayList<>(open.items)) {
            boolean vis = y + 16 > listTop && y < listBottom;
            ui.round(x0, y, x0 + w, y + 15, 5, ui.card());
            ui.round(x0 + 3, y + 3, x0 + 12, y + 12, 3, it.done ? 0xFF34C759 : ui.line());
            if (it.done) ui.text("✔", x0 + 4, y + 4, 0xFFFFFFFF, 0.7f);
            String t = ui.trim(it.text, (int) ((w - 34) / 0.75f));
            ui.text(t, x0 + 16, y + 4, it.done ? ui.sub() : ui.text(), 0.75f);
            if (it.done) ui.fill(x0 + 16, y + 7, x0 + 16 + (int) (ui.width(t) * 0.75f), y + 8, ui.sub());
            if (vis) {
                ui.button(x0, y, w - 16, 15, () -> { it.done = !it.done; save(); });
                ui.text("✖", x0 + w - 10, y + 4, 0xFFFF3B30, 0.7f);
                ui.button(x0 + w - 14, y, 14, 15, () -> { open.items.remove(it); save(); });
            }
            y += 17;
        }
        if (open.items.isEmpty()) ui.center("Add items below. Tap one to tick it off.", ui.x + ui.w / 2, listTop + 10, ui.sub(), 0.6f);
        ui.unclip();
        ui.maxScroll(y - start - (listBottom - listTop));
        ui.input("item", x0, ui.bottom - 17, w, "+ Add item (Enter)");
    }
}
