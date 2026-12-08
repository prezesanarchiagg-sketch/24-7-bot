package dev.pocketphone.client;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.text.OrderedText;
import net.minecraft.text.Text;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Draws the phone at the side of the screen while you hold it, plus notification banners. */
public final class PhoneHud {
    private PhoneHud() {}

    public static void render(DrawContext ctx, RenderTickCounter tick) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null || mc.options.hudHidden) return;
        TextRenderer tr = mc.textRenderer;
        int w = ctx.getScaledWindowWidth(), h = ctx.getScaledWindowHeight();
        boolean screenOpen = mc.currentScreen instanceof PhoneScreen;

        if (mc.currentScreen == null && PocketPhoneClient.holdingPhone(mc.player)) {
            drawLockScreen(ctx, tr, w, h);
        }

        // Call banner
        ClientPhone.Call call = ClientPhone.call;
        if (call != null && !screenOpen) {
            String key = PocketPhoneClient.openKey.getBoundKeyLocalizedText().getString();
            String text = switch (call.state) {
                case "INCOMING" -> "☎ " + call.name + " is calling — press " + key + " to answer";
                case "OUTGOING" -> "☎ Calling " + call.name + "…";
                default -> "☎ " + call.name + "  " + PhoneScreen.duration(System.currentTimeMillis() - call.startedLocal);
            };
            int tw = tr.getWidth(text) + 16;
            int x = (w - tw) / 2;
            int color = "INCOMING".equals(call.state) ? 0xE030B050 : 0xE0202024;
            Gfx.roundRect(ctx, x, 4, x + tw, 20, 7, color);
            ctx.drawText(tr, text, x + 8, 8, 0xFFFFFFFF, false);
        }

        // Toasts (top-right)
        int y = 4;
        for (ClientPhone.Toast t : new ArrayList<>(ClientPhone.toasts)) {
            int bw = 160;
            List<OrderedText> lines = tr.wrapLines(Text.literal(t.body()), bw - 30);
            if (lines.size() > 2) lines = lines.subList(0, 2);
            int bh = 16 + lines.size() * 10;
            long age = System.currentTimeMillis() - t.shownAt();
            int slide = age < 200 ? (int) ((200 - age) * bw / 200) : 0;
            int x = w - bw - 4 + slide;
            Gfx.roundRect(ctx, x, y, x + bw, y + bh, 6, 0xF0F2F2F7);
            Gfx.fillCircle(ctx, x + 12, y + 12, 7, kindColor(t.kind()));
            ctx.drawCenteredTextWithShadow(tr, kindIcon(t.kind()), x + 12, y + 8, 0xFFFFFFFF);
            ctx.drawText(tr, Text.literal(t.title()).formatted(net.minecraft.util.Formatting.BOLD), x + 24, y + 4, 0xFF1C1C1E, false);
            int ly = y + 15;
            for (OrderedText line : lines) { ctx.drawText(tr, line, x + 24, ly, 0xFF3A3A3C, false); ly += 10; }
            y += bh + 4;
        }
    }

    private static void drawLockScreen(DrawContext ctx, TextRenderer tr, int w, int h) {
        int ph = Math.min(150, h - 60), pw = (int) (ph * 0.52);
        int x = w - pw - 10, y = h - ph - 30;
        Gfx.roundRect(ctx, x, y, x + pw, y + ph, 8, 0xEE111114);
        ctx.fillGradient(x + 3, y + 3, x + pw - 3, y + ph - 3, 0xE0334A8C, 0xE0A04A86);
        ctx.fill(x + pw / 2 - 10, y + 5, x + pw / 2 + 10, y + 9, 0xFF000000);
        LocalDateTime now = LocalDateTime.now();
        ctx.getMatrices().pushMatrix();
        ctx.getMatrices().translate(x + pw / 2f, y + 16);
        ctx.getMatrices().scale(1.6f, 1.6f);
        ctx.drawCenteredTextWithShadow(tr, now.format(DateTimeFormatter.ofPattern("HH:mm")), 0, 0, 0xFFFFFFFF);
        ctx.getMatrices().popMatrix();
        ctx.getMatrices().pushMatrix();
        ctx.getMatrices().translate(x + pw / 2f, y + 32);
        ctx.getMatrices().scale(0.6f, 0.6f);
        ctx.drawCenteredTextWithShadow(tr, now.format(DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.ENGLISH)), 0, 0, 0xFFE0E0FF);
        ctx.getMatrices().popMatrix();

        // Latest unread messages as small cards
        int cy = y + 42;
        ctx.getMatrices().pushMatrix();
        ctx.getMatrices().translate(x + 4, 0);
        ctx.getMatrices().scale(0.6f, 0.6f);
        int cw = (int) ((pw - 8) / 0.6f);
        int shown = 0;
        for (ClientPhone.Friend f : ClientPhone.friends.stream().sorted((a, b) -> Long.compare(b.lastTime(), a.lastTime())).toList()) {
            int unread = ClientPhone.unread(f);
            if (unread == 0 || shown >= 3) continue;
            int sy = (int) (cy / 0.6f);
            String last = f.msgs.get(f.msgs.size() - 1).text();
            Gfx.roundRect(ctx, 0, sy, cw, sy + 28, 5, 0xD0F2F2F7);
            ctx.drawText(tr, "✉ " + f.name + (unread > 1 ? " (" + unread + ")" : ""), 4, sy + 4, 0xFF1C1C1E, false);
            ctx.drawText(tr, tr.trimToWidth(last, cw - 8), 4, sy + 16, 0xFF48484A, false);
            cy += 19;
            shown++;
        }
        if (!ClientPhone.requests.isEmpty() && shown < 3) {
            int sy = (int) (cy / 0.6f);
            Gfx.roundRect(ctx, 0, sy, cw, sy + 16, 5, 0xD0F2F2F7);
            ctx.drawText(tr, "☺ " + ClientPhone.requests.size() + " friend request(s)", 4, sy + 4, 0xFF1C1C1E, false);
        }
        ctx.getMatrices().popMatrix();

        String key = PocketPhoneClient.openKey.getBoundKeyLocalizedText().getString();
        ctx.getMatrices().pushMatrix();
        ctx.getMatrices().translate(x + pw / 2f, y + ph - 16);
        ctx.getMatrices().scale(0.6f, 0.6f);
        ctx.drawCenteredTextWithShadow(tr, "Press " + key + " or right-click", 0, 0, 0xFFFFFFFF);
        ctx.getMatrices().popMatrix();
        ctx.fill(x + pw / 2 - 12, y + ph - 7, x + pw / 2 + 12, y + ph - 5, 0xFFFFFFFF);
    }

    static int kindColor(String kind) {
        return switch (kind) {
            case "msg" -> 0xFF34C759;
            case "call", "call_end" -> 0xFF30B050;
            case "friend" -> 0xFFFF9500;
            case "post" -> 0xFFAF52DE;
            case "error" -> 0xFFFF3B30;
            default -> 0xFF0A84FF;
        };
    }

    static String kindIcon(String kind) {
        return switch (kind) {
            case "msg" -> "✉";
            case "call", "call_end" -> "☎";
            case "friend" -> "☺";
            case "post" -> "❀";
            case "error" -> "!";
            default -> "i";
        };
    }
}
