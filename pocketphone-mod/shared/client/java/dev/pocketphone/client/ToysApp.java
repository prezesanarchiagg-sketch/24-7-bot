package dev.pocketphone.client;

import net.minecraft.client.MinecraftClient;
import net.minecraft.item.ItemStack;

/** Pick a toy, then press the toy key (G) in game, or get it as an item and right-click with it. */
public final class ToysApp extends MiniApp {
    @Override
    public void draw(PhoneScreen.Ui ui) {
        Settings st = Settings.get();
        ui.header("Toys");
        String key = PocketPhoneClient.toyKey.getBoundKeyLocalizedText().getString();
        int listTop = ui.top + 14;
        ui.clip(ui.x, listTop, ui.x + ui.w, ui.bottom);
        int ry = listTop + 2 - ui.scroll(), start = ry;
        int x0 = ui.x + 4, x1 = ui.x + ui.w - 4;
        Toys.Toy cur = Toys.current();
        // the toy you hold
        ui.round(x0, ry, x1, ry + 34, 8, cur == null ? ui.card() : cur.color());
        if (cur != null) {
            item(ui, cur, x0 + 6, ry + 9, 1f);
            int tc = luminance(cur.color()) > 0.6 ? 0xFF000000 : 0xFFFFFFFF;
            ui.text(cur.name(), x0 + 28, ry + 7, tc, 0.8f);
            ui.text("Press " + key + " in game" + (cur.hold() ? " (hold it)" : ""), x0 + 28, ry + 19, tc, 0.58f);
            ui.button(x0, ry, x1 - x0 - 46, 34, () -> { st.toy = -1; st.save(); });
            // get it as a real item: hold it in your hand and right-click
            ui.round(x1 - 44, ry + 6, x1 - 4, ry + 28, 6, 0x50000000);
            ui.center("Get", x1 - 24, ry + 9, 0xFFFFFFFF, 0.62f);
            ui.center("item", x1 - 24, ry + 18, 0xFFFFFFFF, 0.62f);
            ui.button(x1 - 44, ry + 6, 40, 22, () -> Toys.giveItem(MinecraftClient.getInstance(), cur));
        } else {
            ui.text("No toy picked", x0 + 8, ry + 7, ui.text(), 0.8f);
            ui.text("Tap one below, then press " + key + " in game", x0 + 8, ry + 19, ui.sub(), 0.58f);
        }
        ry += 38;
        ui.text("Only you see them. They break nothing.", x0 + 2, ry, ui.sub(), 0.55f);
        ry += 8;
        ui.text(ui.trim("Get item, hold it, right-click to shoot", (int) ((x1 - x0 - 4) / 0.55f)), x0 + 2, ry, ui.sub(), 0.55f);
        ry += 9;
        // grid of toys
        int cols = Math.max(2, (x1 - x0) / 66), cw = (x1 - x0) / cols, chH = 40;
        for (int i = 0; i < Toys.ALL.size(); i++) {
            Toys.Toy t = Toys.ALL.get(i);
            int cx = x0 + (i % cols) * cw, cy = ry + (i / cols) * (chH + 3);
            boolean on = st.toy == i;
            ui.round(cx + 1, cy, cx + cw - 1, cy + chH, 7, on ? t.color() : ui.card());
            ui.round(cx + cw / 2 - 11, cy + 3, cx + cw / 2 + 11, cy + 25, 6, on ? 0x40FFFFFF : t.color());
            item(ui, t, cx + cw / 2 - 8, cy + 6, 1f);
            int tc = on ? (luminance(t.color()) > 0.6 ? 0xFF000000 : 0xFFFFFFFF) : ui.text();
            ui.center(ui.trim(t.name(), (int) ((cw - 4) / 0.5f)), cx + cw / 2, cy + 29, tc, 0.5f);
            int k = i;
            ui.button(cx + 1, cy, cw - 2, chH, () -> { st.toy = on ? -1 : k; st.save(); });
        }
        ry += ((Toys.ALL.size() + cols - 1) / cols) * (chH + 3) + 4;
        ui.round(x0, ry, x1, ry + 18, 6, ui.card());
        ui.text("Show the toy next to the hotbar", x0 + 8, ry + 5, ui.text(), 0.65f);
        ui.toggle(x1 - 26, ry + 3, st.toyHud, () -> { st.toyHud = !st.toyHud; st.save(); });
        ry += 24;
        ui.unclip();
        ui.maxScroll(ry - start - (ui.bottom - listTop));
    }

    private static void item(PhoneScreen.Ui ui, Toys.Toy t, int x, int y, float s) {
        ui.ctx.drawItem(new ItemStack(t.icon()), x, y);
    }

    private static double luminance(int c) {
        return (0.299 * ((c >> 16) & 255) + 0.587 * ((c >> 8) & 255) + 0.114 * (c & 255)) / 255.0;
    }
}
