package dev.pocketphone.client;

import net.minecraft.client.MinecraftClient;
import net.minecraft.item.ItemStack;

import java.util.ArrayList;

/** Post trade offers to your friends and answer theirs. */
public final class TradeApp extends MiniApp {
    @Override
    public boolean submit(PhoneScreen.Ui ui, String name, String text) {
        if (name.equals("give")) { ui.type("want"); return true; }
        if (name.equals("want")) { postIt(ui); }
        return false;
    }

    private void postIt(PhoneScreen.Ui ui) {
        if (ui.value("give").isBlank() || ui.value("want").isBlank()) return;
        Trades.post(ui.value("give"), ui.value("want"));
        ui.setValue("give", "");
        ui.setValue("want", "");
        ui.stopTyping();
    }

    @Override
    public void draw(PhoneScreen.Ui ui) {
        Trades.prune();
        ui.header("Trade");
        int x0 = ui.x + 5, w = ui.w - 10, y = ui.top + 16;
        ui.round(x0, y, x0 + w, y + 58, 7, ui.card());
        ui.text("I GIVE", x0 + 5, y + 4, ui.sub(), 0.55f);
        ui.input("give", x0 + 4, y + 10, w - 40, "32 iron ingots");
        ui.pill(x0 + w - 34, y + 10, 30, "Hand", 0xFF8E8E93, () -> {
            MinecraftClient mc = MinecraftClient.getInstance();
            if (mc.player == null) return;
            ItemStack st = mc.player.getMainHandStack();
            if (!st.isEmpty()) ui.setValue("give", st.getCount() + " " + st.getName().getString());
        });
        ui.text("I WANT", x0 + 5, y + 28, ui.sub(), 0.55f);
        ui.input("want", x0 + 4, y + 34, w - 40, "2 diamonds");
        boolean ok = !ui.value("give").isBlank() && !ui.value("want").isBlank();
        ui.pill(x0 + w - 34, y + 34, 30, "Post", ok ? 0xFF00A86B : 0xFF8E8E93, () -> postIt(ui));
        y += 62;
        int listTop = y;
        if (Trades.offers.isEmpty()) {
            ui.center("No offers yet", ui.x + ui.w / 2, y + 30, ui.text(), 0.85f);
            ui.center("Offers from friends show up here (3 h)", ui.x + ui.w / 2, y + 42, ui.sub(), 0.6f);
            return;
        }
        ui.clip(ui.x, listTop, ui.x + ui.w, ui.bottom);
        int ry = listTop - ui.scroll(), start = ry;
        for (Trades.Offer o : new ArrayList<>(Trades.offers)) {
            boolean mine = o.author.equals(ClientPhone.me);
            o.seen = true;
            int h = 36 + (mine && !o.takers.isEmpty() ? 9 : 0);
            ui.round(x0, ry, x0 + w, ry + h, 6, ui.card());
            ui.head(o.author, x0 + 4, ry + 4, 10);
            ui.text((mine ? "You" : o.name) + " · " + StoriesApp.ago(o.time) + " ago", x0 + 17, ry + 6, ui.sub(), 0.6f);
            ui.text("Gives: " + ui.trim(o.give, (int) ((w - 50) / 0.7f)), x0 + 5, ry + 16, 0xFF30A14E, 0.7f);
            ui.text("Wants: " + ui.trim(o.want, (int) ((w - 50) / 0.7f)), x0 + 5, ry + 26, 0xFFFF9500, 0.7f);
            if (mine && !o.takers.isEmpty()) ui.text("Interested: " + String.join(", ", o.takers), x0 + 5, ry + 36, 0xFF0A84FF, 0.6f);
            if (ry + h > listTop && ry < ui.bottom) {
                if (mine) ui.pill(x0 + w - 38, ry + 4, 34, "Remove", 0xFFFF3B30, () -> Trades.delete(o));
                else {
                    ui.pill(x0 + w - 38, ry + 4, 34, "I'm in", 0xFF00A86B, () -> Trades.accept(o));
                    ui.pill(x0 + w - 38, ry + 20, 34, "Chat", 0xFF0A84FF, () -> ui.openChat(o.author));
                }
            }
            ry += h + 3;
        }
        ui.unclip();
        ui.maxScroll(ry - start - (ui.bottom - listTop));
    }
}
