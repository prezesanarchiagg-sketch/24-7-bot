package dev.pocketphone.client;

import java.util.List;

/** A to-do list that stays between games. */
public final class TodoApp extends MiniApp {
    @Override
    public void draw(PhoneScreen.Ui ui) {
        ui.header("To-do");
        List<String> todos = Settings.get().todos;
        int x0 = ui.x + 5, x1 = ui.x + ui.w - 5, y = ui.top + 16;
        ui.input("todo", x0, y, x1 - x0 - 20, "New task… (Enter)");
        ui.round(x1 - 16, y, x1, y + 15, 7, 0xFF34C759);
        ui.big("+", x1 - 8, y + 3, 0xFFFFFFFF, 1f, true);
        ui.button(x1 - 16, y, 16, 15, () -> add(ui, ui.value("todo")));
        ui.button(x0, y, x1 - x0 - 20, 15, () -> ui.type("todo"));
        y += 20;
        long done = todos.stream().filter(t -> t.startsWith("1|")).count();
        ui.text(todos.isEmpty() ? "Nothing to do. Add something above!" : done + " of " + todos.size() + " done", x0 + 2, y, ui.sub(), 0.6f);
        y += 10;
        int listTop = y;
        ui.clip(ui.x, listTop, ui.x + ui.w, ui.bottom);
        int ry = listTop - ui.scroll(), start = ry;
        for (int i = 0; i < todos.size(); i++) {
            String t = todos.get(i);
            boolean d = t.startsWith("1|");
            String text = t.length() > 2 ? t.substring(2) : t;
            ui.round(x0, ry, x1, ry + 18, 6, ui.card());
            ui.circle(x0 + 10, ry + 9, 5, d ? 0xFF34C759 : ui.line());
            if (d) ui.big("✔", x0 + 10, ry + 5, 0xFFFFFFFF, 0.6f, true);
            ui.text(ui.trim(text, (int) ((x1 - x0 - 40) / 0.72f)), x0 + 20, ry + 5, d ? ui.sub() : ui.text(), 0.72f);
            ui.text("✕", x1 - 11, ry + 5, 0xFFFF453A, 0.72f);
            int k = i;
            ui.button(x0, ry, x1 - x0 - 18, 18, () -> { todos.set(k, (d ? "0|" : "1|") + text); Settings.get().save(); });
            ui.button(x1 - 18, ry, 18, 18, () -> { todos.remove(k); Settings.get().save(); });
            ry += 20;
        }
        if (done > 0) {
            ui.pill(x0, ry + 2, x1 - x0, "Clear done", 0xFF636366, () -> { todos.removeIf(t -> t.startsWith("1|")); Settings.get().save(); });
            ry += 22;
        }
        ui.unclip();
        ui.maxScroll(ry - start - (ui.bottom - listTop));
    }

    private void add(PhoneScreen.Ui ui, String text) {
        text = text == null ? "" : text.trim();
        if (text.isEmpty()) return;
        Settings.get().todos.add("0|" + text);
        Settings.get().save();
        ui.setValue("todo", "");
    }

    @Override
    public boolean submit(PhoneScreen.Ui ui, String name, String text) {
        add(ui, text);
        return true;
    }
}
