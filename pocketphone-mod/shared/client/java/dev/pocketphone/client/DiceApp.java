package dev.pocketphone.client;

import java.util.Random;

/** Dice, a coin and a random number, for games with friends. */
public final class DiceApp extends MiniApp {
    private static final Random R = new Random();
    private int tab, count = 2, sides = 6, lo = 1, hi = 100;
    private int[] dice = {6, 6};
    private boolean heads = true;
    private int number = 42;
    private long rolledAt;
    private String history = "";

    @Override
    public void draw(PhoneScreen.Ui ui) {
        ui.header("Dice");
        int y = ui.top + 16, x0 = ui.x + 5, x1 = ui.x + ui.w - 5, cx = ui.x + ui.w / 2;
        ui.tabs(new String[]{"Dice", "Coin", "Number"}, tab, y, 0xFF34C759, i -> tab = i);
        y += 22;
        float shake = Math.max(0, 1 - (System.currentTimeMillis() - rolledAt) / 500f);
        int jig = (int) (Math.sin(System.currentTimeMillis() / 30.0) * 3 * shake);
        switch (tab) {
            case 0 -> {
                int size = Math.min(34, (x1 - x0 - 6 * count) / count);
                int total = 0, sx = cx - (count * (size + 6) - 6) / 2;
                for (int i = 0; i < count; i++) {
                    int v = shake > 0 ? 1 + R.nextInt(sides) : dice[i];
                    total += dice[i];
                    int dx = sx + i * (size + 6), dy = y + (i % 2 == 0 ? jig : -jig);
                    ui.round(dx, dy, dx + size, dy + size, 6, 0xFFFFFFFF);
                    ui.round(dx, dy + size - 3, dx + size, dy + size, 3, 0xFFD1D1D6);
                    if (sides == 6) pips(ui, dx, dy, size, v);
                    else ui.big(Integer.toString(v), dx + size / 2f, dy + size / 2f - 6, 0xFF000000, 1.3f, true);
                }
                y += size + 8;
                ui.center(shake > 0 ? "…" : "Total " + total, cx, y, ui.text(), 0.9f);
                y += 14;
                int bw = (x1 - x0 - 6) / 2;
                ui.pill(x0, y, bw, "Dice: " + count, 0xFF636366, () -> { count = count % 4 + 1; dice = new int[count]; java.util.Arrays.fill(dice, 1); });
                ui.pill(x0 + bw + 6, y, bw, "Sides: " + sides, 0xFF636366, () -> sides = sides == 6 ? 8 : sides == 8 ? 12 : sides == 12 ? 20 : 6);
                y += 20;
                ui.pill(x0, y, x1 - x0, "Roll", 0xFF34C759, () -> {
                    dice = new int[count];
                    StringBuilder sb = new StringBuilder();
                    for (int i = 0; i < count; i++) { dice[i] = 1 + R.nextInt(sides); sb.append(i == 0 ? "" : "+").append(dice[i]); }
                    roll(sb.toString());
                });
            }
            case 1 -> {
                int r = 26 + (int) (shake * 4);
                float squash = shake > 0 ? (float) Math.abs(Math.cos(System.currentTimeMillis() / 40.0)) : 1;
                int rx = Math.max(2, (int) (r * squash));
                ui.round(cx - rx, y + 30 - r, cx + rx, y + 30 + r, Math.min(rx, r), 0xFFFFC107);
                ui.round(cx - rx + 3, y + 33 - r, cx + rx - 3, y + 27 + r, Math.max(1, Math.min(rx, r) - 3), 0xFFFFD54F);
                if (shake == 0) ui.big(heads ? "H" : "T", cx, y + 24, 0xFF8D6E00, 1.6f, true);
                y += 66;
                ui.center(shake > 0 ? "…" : heads ? "Heads" : "Tails", cx, y, ui.text(), 1f);
                y += 16;
                ui.pill(x0, y, x1 - x0, "Flip", 0xFFFFC107, () -> { heads = R.nextBoolean(); roll(heads ? "H" : "T"); });
            }
            default -> {
                ui.big(shake > 0 ? Integer.toString(lo + R.nextInt(hi - lo + 1)) : Integer.toString(number), cx, y + 6, ui.text(), 2f, true);
                y += 34;
                ui.center("Between " + lo + " and " + hi, cx, y, ui.sub(), 0.7f);
                y += 12;
                int bw = (x1 - x0 - 9) / 4;
                ui.pill(x0, y, bw, "1–6", 0xFF636366, () -> { lo = 1; hi = 6; });
                ui.pill(x0 + bw + 3, y, bw, "1–10", 0xFF636366, () -> { lo = 1; hi = 10; });
                ui.pill(x0 + 2 * (bw + 3), y, bw, "1–100", 0xFF636366, () -> { lo = 1; hi = 100; });
                ui.pill(x0 + 3 * (bw + 3), y, bw, "×10", 0xFF636366, () -> hi = Math.min(1_000_000, hi * 10));
                y += 20;
                ui.pill(x0, y, x1 - x0, "Pick a number", 0xFF0A84FF, () -> { number = lo + R.nextInt(hi - lo + 1); roll(Integer.toString(number)); });
            }
        }
        if (!history.isEmpty()) ui.center(ui.trim("Last: " + history, (int) ((x1 - x0) / 0.55f)), cx, ui.bottom - 10, ui.sub(), 0.55f);
    }

    private void roll(String result) {
        rolledAt = System.currentTimeMillis();
        history = history.isEmpty() ? result : result + ", " + history;
        if (history.length() > 60) history = history.substring(0, 60);
        ClientPhone.notifySound(0.8f + R.nextFloat() * 0.6f);
    }

    private static void pips(PhoneScreen.Ui ui, int x, int y, int s, int v) {
        int a = s / 4, b = s / 2, c = s * 3 / 4, pr = Math.max(2, s / 10);
        int[][] at = switch (v) {
            case 1 -> new int[][]{{b, b}};
            case 2 -> new int[][]{{a, a}, {c, c}};
            case 3 -> new int[][]{{a, a}, {b, b}, {c, c}};
            case 4 -> new int[][]{{a, a}, {c, a}, {a, c}, {c, c}};
            case 5 -> new int[][]{{a, a}, {c, a}, {b, b}, {a, c}, {c, c}};
            default -> new int[][]{{a, a}, {c, a}, {a, b}, {c, b}, {a, c}, {c, c}};
        };
        for (int[] p : at) ui.circle(x + p[0], y + p[1], pr, v == 1 ? 0xFFFF3B30 : 0xFF1C1C1E);
    }
}
