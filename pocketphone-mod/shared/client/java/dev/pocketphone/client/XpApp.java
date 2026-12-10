package dev.pocketphone.client;

import net.minecraft.client.MinecraftClient;

/** Your experience: how many points you have, and how many you need for a level (enchanting needs 30). */
public final class XpApp extends MiniApp {
    private int target = 30;

    /** Points needed to go from level l to l + 1 (Java Edition rules). */
    static int toNext(int l) { return l >= 31 ? 9 * l - 158 : l >= 16 ? 5 * l - 38 : 2 * l + 7; }

    static long total(int level) {
        long t = 0;
        for (int l = 0; l < level; l++) t += toNext(l);
        return t;
    }

    @Override
    public void draw(PhoneScreen.Ui ui) {
        ui.header("XP");
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null) return;
        int x0 = ui.x + 5, x1 = ui.x + ui.w - 5, cx = ui.x + ui.w / 2, y = ui.top + 18;
        int lvl = mc.player.experienceLevel;
        float prog = mc.player.experienceProgress;
        long have = total(lvl) + Math.round(prog * toNext(lvl));
        ui.circle(cx, y + 22, 22, 0xFF7CB342);
        ui.circle(cx, y + 22, 19, 0xFF33691E);
        ui.big(Integer.toString(lvl), cx, y + 15, 0xFFC6FF00, 1.6f, true);
        y += 50;
        ui.round(x0, y, x1, y + 6, 3, ui.line());
        ui.round(x0, y, x0 + Math.max(6, (int) ((x1 - x0) * prog)), y + 6, 3, 0xFF8BC34A);
        y += 10;
        ui.center(have + " points · " + Math.round((1 - prog) * toNext(lvl)) + " to level " + (lvl + 1), cx, y, ui.sub(), 0.62f);
        y += 16;
        ui.round(x0, y, x1, y + 60, 8, ui.card());
        ui.text("GOAL", x0 + 6, y + 5, ui.sub(), 0.6f);
        ui.big("Level " + target, cx, y + 14, ui.text(), 1.1f, true);
        long need = Math.max(0, total(target) - have);
        ui.center(need == 0 ? "You're there! ✔" : need + " more points", cx, y + 30, need == 0 ? 0xFF34C759 : ui.text(), 0.75f);
        // about 7 points from an average mob or ore
        if (need > 0) ui.center("≈ " + (need + 6) / 7 + " mobs, or " + (need + 2) / 3 + " bottles o' enchanting", cx, y + 42, ui.sub(), 0.55f);
        y += 64;
        int bw = (x1 - x0 - 9) / 4;
        int[] d = {-5, -1, 1, 5};
        for (int i = 0; i < 4; i++) {
            int dd = d[i];
            ui.pill(x0 + i * (bw + 3), y, bw, (dd > 0 ? "+" : "−") + Math.abs(dd), 0xFF636366, () -> target = Math.max(1, Math.min(200, target + dd)));
        }
        y += 20;
        ui.pill(x0, y, (x1 - x0 - 4) / 2, "Enchant (30)", 0xFF7E57C2, () -> target = 30);
        ui.pill(x0 + (x1 - x0 + 4) / 2, y, (x1 - x0 - 4) / 2, "Anvil (39)", 0xFF616161, () -> target = 39);
    }
}
