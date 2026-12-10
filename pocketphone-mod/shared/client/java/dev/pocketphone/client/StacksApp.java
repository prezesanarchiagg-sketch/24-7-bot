package dev.pocketphone.client;

import java.util.Locale;

/** How much is that? Items to stacks, shulker boxes and chests, for building and trading. */
public final class StacksApp extends MiniApp {
    private int stackSize = 64;

    @Override
    public void opened(PhoneScreen.Ui ui) { if (ui.value("n").isEmpty()) ui.setValue("n", "1000"); }

    @Override
    public void draw(PhoneScreen.Ui ui) {
        ui.header("Stacks");
        int x0 = ui.x + 5, x1 = ui.x + ui.w - 5, y = ui.top + 16;
        ui.text("HOW MANY ITEMS", x0 + 2, y, ui.sub(), 0.6f);
        y += 9;
        ui.input("n", x0, y, x1 - x0, "1000");
        ui.button(x0, y, x1 - x0, 15, () -> ui.type("n"));
        y += 19;
        ui.tabs(new String[]{"64", "16", "1"}, stackSize == 64 ? 0 : stackSize == 16 ? 1 : 2, y, 0xFF0A84FF, i -> stackSize = i == 0 ? 64 : i == 1 ? 16 : 1);
        y += 18;
        long n;
        try { n = Math.max(0, Long.parseLong(ui.value("n").replaceAll("[^0-9]", ""))); } catch (NumberFormatException e) { n = 0; }
        long st = n / stackSize, rest = n % stackSize;
        long box = 27L * stackSize, chest = 54L * stackSize;
        String[][] rows = {
                {"Stacks", st + (rest > 0 ? " + " + rest : "")},
                {"Shulker boxes", String.format(Locale.ROOT, "%.2f", n / (double) box)},
                {"Double chests", String.format(Locale.ROOT, "%.2f", n / (double) chest)},
                {"Inventory (36 slots)", String.format(Locale.ROOT, "%.2f", n / (36.0 * stackSize))},
                {"As blocks (9 → 1)", n / 9 + (n % 9 > 0 ? " + " + n % 9 : "")},
                {"Chunk layers (256)", String.format(Locale.ROOT, "%.2f", n / 256.0)}};
        for (String[] r : rows) {
            ui.round(x0, y, x1, y + 15, 5, ui.card());
            ui.text(r[0], x0 + 5, y + 4, ui.sub(), 0.65f);
            ui.text(r[1], x1 - 5 - (int) (ui.width(r[1]) * 0.7f), y + 4, ui.text(), 0.7f);
            y += 17;
        }
        y += 2;
        int bw = (x1 - x0 - 9) / 4;
        String[] ls = {"1 stack", "1 box", "1 chest", "Clear"};
        long[] vs = {stackSize, box, chest, 0};
        for (int i = 0; i < 4; i++) {
            long v = vs[i];
            ui.pill(x0 + i * (bw + 3), y, bw, ls[i], i == 3 ? 0xFFFF453A : 0xFF636366, () -> ui.setValue("n", v == 0 ? "" : Long.toString(v)));
        }
    }

    @Override
    public boolean submit(PhoneScreen.Ui ui, String name, String text) { return false; }
}
