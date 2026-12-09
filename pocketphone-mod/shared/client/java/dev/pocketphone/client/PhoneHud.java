package dev.pocketphone.client;

import dev.pocketphone.compat.Compat;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.text.OrderedText;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Draws on top of the game: the side phone (movable, auto-hiding, animated), notification pop-ups,
 * the call banner and markers for friends who share their location.
 */
public final class PhoneHud {
    private PhoneHud() {}

    private static float hide;          // 0 = fully shown, 1 = tucked away at the edge
    private static long lastFrame = System.currentTimeMillis();
    private static long bumpAt;
    private static double walkPhase;
    private static float walkAmount;

    /** A small hop of the side phone when a notification arrives. */
    public static void bump() { bumpAt = System.currentTimeMillis(); }

    public static void render(DrawContext ctx, RenderTickCounter tick) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null || mc.options.hudHidden) return;
        TextRenderer tr = mc.textRenderer;
        int w = ctx.getScaledWindowWidth(), h = ctx.getScaledWindowHeight();
        long now = System.currentTimeMillis();
        float dt = Math.min(0.1f, (now - lastFrame) / 1000f);
        lastFrame = now;
        Settings st = Settings.get();

        Visuals.hud(ctx, mc, w, h);
        Toys.hud(ctx, mc, w, h);
        drawWaypoints(ctx, tr, mc, w, h);
        Places.drawMarkers(ctx, tr, mc, w, h);

        // Side phone
        boolean open = mc.currentScreen instanceof PhoneScreen;
        boolean idle = st.autoHide && ClientPhone.call == null && now - ClientPhone.lastActivity > st.autoHideSeconds * 1000L;
        float target = (!st.sidePhone || open || idle || mc.currentScreen != null || mc.getDebugHud().shouldShowDebugHud()) ? 1 : 0;
        if (!st.animations) hide = target;
        else hide += Math.signum(target - hide) * Math.min(Math.abs(target - hide), dt * 4f);
        PlayerEntity p = mc.player;
        double speed = Math.sqrt(p.getVelocity().x * p.getVelocity().x + p.getVelocity().z * p.getVelocity().z);
        walkAmount += (float) ((Math.min(1, speed * 5) - walkAmount) * Math.min(1, dt * 6));
        walkPhase += speed * dt * 60;
        if (hide < 0.999f) drawSidePhone(ctx, tr, mc, w, h, now, st);

        // Call banner while the phone is away
        ClientPhone.Call call = ClientPhone.call;
        if (call != null && !open) {
            String key = PocketPhoneClient.openKey.getBoundKeyLocalizedText().getString();
            String text = switch (call.state) {
                case "INCOMING" -> "☎ " + call.name + " is calling. Press " + key + " to answer";
                case "OUTGOING" -> "☎ Calling " + call.name + "…";
                default -> "☎ " + call.name + "  " + PhoneScreen.duration(now - call.startedLocal);
            };
            int tw = tr.getWidth(text) + 16;
            int x = (w - tw) / 2;
            int color = "INCOMING".equals(call.state) ? 0xE030B050 : 0xE0202024;
            Gfx.roundRect(ctx, x, 4, x + tw, 20, 7, color);
            ctx.drawText(tr, text, x + 8, 8, 0xFFFFFFFF, false);
        }

        // Pop-ups (top right)
        int y = call != null && !open ? 26 : 4;
        for (ClientPhone.Toast t : new ArrayList<>(ClientPhone.toasts)) {
            int bw = 170;
            List<OrderedText> lines = tr.wrapLines(Text.literal(t.body()), bw - 30);
            if (lines.size() > 2) lines = lines.subList(0, 2);
            int bh = 16 + lines.size() * 10;
            long age = now - t.shownAt();
            int slide = st.animations && age < 220 ? (int) ((220 - age) * (bw + 8) / 220) : 0;
            int out = st.animations && age > 4700 ? (int) ((age - 4700) * (bw + 8) / 300) : 0;
            int x = w - bw - 4 + slide + out;
            Gfx.roundRect(ctx, x, y, x + bw, y + bh, 6, st.darkMode ? 0xF02C2C2E : 0xF0F2F2F7);
            Gfx.fillCircle(ctx, x + 12, y + 12, 7, kindColor(t.kind()));
            ctx.drawCenteredTextWithShadow(tr, kindIcon(t.kind()), x + 12, y + 8, 0xFFFFFFFF);
            ctx.drawText(tr, Text.literal(t.title()).formatted(Formatting.BOLD), x + 24, y + 4, st.darkMode ? 0xFFFFFFFF : 0xFF1C1C1E, false);
            int ly = y + 15;
            for (OrderedText line : lines) { ctx.drawText(tr, line, x + 24, ly, st.darkMode ? 0xFFD0D0D0 : 0xFF3A3A3C, false); ly += 10; }
            y += bh + 4;
        }
    }

    private static void drawSidePhone(DrawContext ctx, TextRenderer tr, MinecraftClient mc, int w, int h, long now, Settings st) {
        float s = PhoneLayout.sideScale(w, h);
        float[] c = PhoneLayout.centre(w, h, s, PhoneLayout.SIDE_W, PhoneLayout.SIDE_H);
        float pw = PhoneLayout.SIDE_W * s;
        boolean right = c[0] > w / 2f;
        float slide = Gfx.ease(hide) * (right ? (w - c[0] + pw / 2 + 4) : -(c[0] + pw / 2 + 4));
        float bump = st.animations ? Math.max(0, 1 - (now - bumpAt) / 350f) : 0;
        float bob = st.animations && st.walkBob ? (float) Math.sin(walkPhase) * 2.2f * walkAmount : 0;
        float sway = st.animations && st.walkBob ? (float) Math.cos(walkPhase * 0.5) * 1.2f * walkAmount : 0;
        float shake = 0;
        ClientPhone.Call call = ClientPhone.call;
        if (st.animations && call != null && "INCOMING".equals(call.state) && now % 1000 < 450) shake = (float) Math.sin(now / 18.0) * 2.5f;
        float k = s * (1 + 0.07f * (float) Math.sin(bump * Math.PI));

        Compat.push(ctx);
        Compat.translate(ctx, c[0] + slide + shake + sway, c[1] + bob);
        if (st.animations) Compat.rotate(ctx, shake * 1.2f + sway * 0.8f);
        Compat.scale(ctx, k, k);
        Compat.translate(ctx, -PhoneLayout.SIDE_W / 2f, -PhoneLayout.SIDE_H / 2f);
        drawLockScreen(ctx, tr, mc, now, st, s);
        Compat.pop(ctx);
    }

    /** The side phone's screen, drawn in local phone coordinates. */
    private static void drawLockScreen(DrawContext ctx, TextRenderer tr, MinecraftClient mc, long now, Settings st, float s) {
        int PW = PhoneLayout.SIDE_W, PH = PhoneLayout.SIDE_H;
        float tf = Math.max(1f, 0.8f / s); // keep text readable on a small phone
        PhoneSkin.drawPhone(ctx, Settings.get().cosPhone, PW, PH, 0, 0xF0);
        int[] wp = Theme.wallpaper();
        ctx.fillGradient(5, 5, PW - 5, PH - 5, Gfx.alpha(wp[0], 0.92f), Gfx.alpha(wp[1], 0.92f));
        ctx.fill(PW / 2 - 16, 7, PW / 2 + 16, 14, 0xFF000000);
        if (ReplayBuffer.recording()) {
            Gfx.fillCircle(ctx, 14, 11, 3, (now / 600) % 2 == 0 ? 0xFFFF3B30 : 0x80FF3B30);
            Gfx.text(ctx, "REC", 20, 8, 0xFFFFFFFF, 0.6f * tf, false, false);
        }
        LocalDateTime t = LocalDateTime.now();
        String clock = t.format(DateTimeFormatter.ofPattern(st.clock24 ? "HH:mm" : "h:mm"));
        Gfx.text(ctx, clock, PW / 2f, 24, 0xFFFFFFFF, 3.0f, true, true);
        Gfx.text(ctx, t.format(DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.ENGLISH)), PW / 2f, 54, 0xFFE8E8FF, 0.8f * Math.min(tf, 1.4f), true, true);

        int cy = 72;
        int cardH = (int) (30 * Math.min(tf, 1.6f));
        float ts = 0.75f * Math.min(tf, 1.6f);
        ClientPhone.Call call = ClientPhone.call;
        if (call != null) {
            Gfx.roundRect(ctx, 8, cy, PW - 8, cy + cardH, 7, 0xE030B050);
            Gfx.text(ctx, "☎ " + call.name, 14, cy + 4, 0xFFFFFFFF, ts, false, false);
            String sub = switch (call.state) {
                case "INCOMING" -> "Incoming call";
                case "OUTGOING" -> "Calling…";
                default -> PhoneScreen.duration(now - call.startedLocal);
            };
            Gfx.text(ctx, sub, 14, cy + 4 + 11 * ts, 0xFFE0FFE0, ts, false, false);
            cy += cardH + 4;
        }
        int shown = 0;
        for (ClientPhone.Friend f : ClientPhone.friends.stream().sorted((a, b) -> Long.compare(b.lastTime(), a.lastTime())).toList()) {
            int unread = ClientPhone.unread(f);
            if (unread == 0 || shown >= 3 || cy + cardH > PH - 30) continue;
            Gfx.roundRect(ctx, 8, cy, PW - 8, cy + cardH, 7, 0xD0F2F2F7);
            Gfx.text(ctx, "✉ " + f.name + (unread > 1 ? " (" + unread + ")" : ""), 14, cy + 4, 0xFF1C1C1E, ts, false, false);
            String last = f.msgs.get(f.msgs.size() - 1).text();
            int maxW = (int) ((PW - 28) / ts);
            Gfx.text(ctx, tr.getWidth(last) > maxW ? tr.trimToWidth(last, maxW - 6) + "…" : last, 14, cy + 4 + 11 * ts, 0xFF48484A, ts, false, false);
            cy += cardH + 4;
            shown++;
        }
        if (!ClientPhone.requests.isEmpty() && cy + cardH <= PH - 30) {
            Gfx.roundRect(ctx, 8, cy, PW - 8, cy + cardH / 2 + 6, 7, 0xD0F2F2F7);
            Gfx.text(ctx, "☺ " + ClientPhone.requests.size() + " friend request" + (ClientPhone.requests.size() > 1 ? "s" : ""), 14, cy + 4, 0xFF1C1C1E, ts, false, false);
            cy += cardH / 2 + 10;
        }
        if (!ClientPhone.waypoints.isEmpty() && cy + cardH <= PH - 30) {
            Gfx.roundRect(ctx, 8, cy, PW - 8, cy + cardH / 2 + 6, 7, 0xD0F2F2F7);
            Gfx.text(ctx, "⌖ Tracking " + ClientPhone.waypoints.size() + " friend" + (ClientPhone.waypoints.size() > 1 ? "s" : ""), 14, cy + 4, 0xFF1C1C1E, ts, false, false);
        }
        String key = PocketPhoneClient.openKey.getBoundKeyLocalizedText().getString();
        Gfx.text(ctx, key + " open · " + PocketPhoneClient.pinKey.getBoundKeyLocalizedText().getString() + " hide", PW / 2f, PH - 24, 0xFFFFFFFF, 0.7f * Math.min(tf, 1.5f), true, true);
        ctx.fill(PW / 2 - 20, PH - 10, PW / 2 + 20, PH - 8, 0xFFFFFFFF);
    }

    // ------------------------------------------------------------------ waypoints

    private static void drawWaypoints(DrawContext ctx, TextRenderer tr, MinecraftClient mc, int w, int h) {
        if (ClientPhone.waypoints.isEmpty()) return;
        PlayerEntity p = mc.player;
        String dim = ClientPhone.dimension();
        double vfov = Math.toRadians(mc.options.getFov().getValue());
        double hfov = 2 * Math.atan(Math.tan(vfov / 2) * w / (double) h);
        int otherRow = 0;
        for (ClientPhone.Waypoint wp : ClientPhone.waypoints.values()) {
            if (wp.updated == 0) continue;
            if (!wp.dim.isEmpty() && !wp.dim.equals(dim)) {
                String s = (wp.alert ? "⚠ " : "") + wp.name + " is in the " + wp.dim.replace("the_", "").replace('_', ' ');
                ctx.drawCenteredTextWithShadow(tr, s, w / 2, 24 + otherRow++ * 11, 0xFFFFD23F);
                continue;
            }
            double dx = wp.x - p.getX(), dy = wp.y + 1.0 - p.getEyeY(), dz = wp.z - p.getZ();
            double horiz = Math.sqrt(dx * dx + dz * dz);
            double dist = Math.sqrt(horiz * horiz + dy * dy);
            double yawTo = Math.toDegrees(Math.atan2(-dx, dz));
            double rel = wrap(yawTo - p.getYaw());
            double pitchTo = -Math.toDegrees(Math.atan2(dy, horiz));
            double relP = pitchTo - p.getPitch();
            int sx, sy;
            boolean onScreen = Math.abs(rel) < 89 && Math.abs(relP) < 89;
            if (onScreen) {
                sx = (int) (w / 2 + Math.tan(Math.toRadians(rel)) / Math.tan(hfov / 2) * w / 2);
                sy = (int) (h / 2 + Math.tan(Math.toRadians(relP)) / Math.tan(vfov / 2) * h / 2);
                onScreen = sx > 10 && sx < w - 10 && sy > 10 && sy < h - 10;
            } else {
                sx = rel < 0 ? 0 : w;
                sy = h / 2;
            }
            sx = Math.max(14, Math.min(w - 14, sx));
            sy = Math.max(20, Math.min(h - 40, sy));
            boolean alert = wp.alert;
            int col = alert ? ((System.currentTimeMillis() / 300) % 2 == 0 ? 0xFFFF3B30 : 0xFFFFFFFF) : 0xFFFFD23F;
            // diamond marker
            for (int i = 0; i < 6; i++) ctx.fill(sx - i, sy - 6 + i, sx + i + 1, sy - 5 + i, col);
            for (int i = 0; i < 6; i++) ctx.fill(sx - 5 + i, sy + i, sx + 6 - i, sy + i + 1, col);
            Gfx.head(ctx, wp.uuid, sx - 5, sy - 22, 10);
            String label = (alert ? "⚠ HELP " : "") + wp.name + " · " + (dist >= 1000 ? String.format(Locale.ROOT, "%.1fkm", dist / 1000) : (int) dist + "m");
            if (!onScreen) label = (rel < 0 ? "◀ " : "") + label + (rel >= 0 ? " ▶" : "");
            int lw = tr.getWidth(label);
            int lx = Math.max(2, Math.min(w - lw - 2, sx - lw / 2));
            ctx.fill(lx - 2, sy + 8, lx + lw + 2, sy + 19, alert ? 0xC0B00000 : 0x90000000);
            ctx.drawText(tr, label, lx, sy + 10, 0xFFFFFFFF, false);
        }
    }

    private static double wrap(double deg) {
        deg %= 360;
        if (deg >= 180) deg -= 360;
        if (deg < -180) deg += 360;
        return deg;
    }

    static int kindColor(String kind) {
        return switch (kind) {
            case "msg" -> 0xFF34C759;
            case "call", "call_end" -> 0xFF30B050;
            case "friend" -> 0xFFFF9500;
            case "post", "tiki" -> 0xFFFF2D55;
            case "location" -> 0xFFFFB300;
            case "alert" -> 0xFFFF3B30;
            case "error" -> 0xFFFF3B30;
            default -> 0xFF0A84FF;
        };
    }

    static String kindIcon(String kind) {
        return switch (kind) {
            case "msg" -> "✉";
            case "call", "call_end" -> "☎";
            case "friend" -> "☺";
            case "post", "tiki" -> "♪";
            case "location" -> "⌖";
            case "alert" -> "⚠";
            case "error" -> "!";
            default -> "i";
        };
    }
}
