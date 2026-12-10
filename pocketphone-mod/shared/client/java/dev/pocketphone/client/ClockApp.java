package dev.pocketphone.client;

import net.minecraft.client.MinecraftClient;

import java.util.Locale;

/** Stopwatch, a timer that rings even with the phone closed, and the Minecraft day clock. */
public final class ClockApp extends MiniApp {
    private int tab;
    private static long swStart, swAcc;
    private static boolean swRun;
    private static final java.util.List<Long> laps = new java.util.ArrayList<>();
    private static long timerEnd, timerLen = 5 * 60_000L;
    private static boolean timerRun;

    @Override
    public void draw(PhoneScreen.Ui ui) {
        ui.header("Clock");
        int y = ui.top + 16, x0 = ui.x + 5, x1 = ui.x + ui.w - 5, cx = ui.x + ui.w / 2;
        ui.tabs(new String[]{"Game", "Stopwatch", "Timer"}, tab, y, 0xFFFF9F0A, i -> tab = i);
        y += 20;
        MinecraftClient mc = MinecraftClient.getInstance();
        switch (tab) {
            case 0 -> {
                long t = mc.world == null ? 0 : mc.world.getTimeOfDay();
                long day = t / 24000, tod = Math.floorMod(t, 24000);
                int hour = (int) ((tod / 1000 + 6) % 24), min = (int) (tod % 1000 * 60 / 1000);
                boolean night = tod >= 13000 && tod < 23000;
                int r = Math.min(34, (x1 - x0) / 3);
                int cy = y + r + 4;
                ui.circle(cx, cy, r + 2, night ? 0xFF1A237E : 0xFF4FC3F7);
                ui.circle(cx, cy, r, night ? 0xFF0D1440 : 0xFF81D4FA);
                // the sun or moon on its way across the sky
                double a = tod / 24000.0 * Math.PI * 2;
                int sx = cx + (int) (Math.sin(a) * (r - 8)), sy = cy - (int) (Math.cos(a) * (r - 8));
                ui.circle(sx, sy, 6, night ? 0xFFECEFF1 : 0xFFFFD54F);
                y = cy + r + 8;
                ui.big(String.format(Locale.ROOT, "%02d:%02d", hour, min), cx, y, ui.text(), 1.6f, true);
                y += 18;
                ui.center("Day " + (day + 1) + " · " + (night ? "night" : "daytime"), cx, y, ui.sub(), 0.7f);
                y += 11;
                long toNext = night ? Math.floorMod(23000 - tod, 24000) : 13000 - tod;
                ui.center((night ? "Sunrise" : "Nightfall") + " in " + mmss(toNext * 50), cx, y, ui.sub(), 0.65f);
                y += 11;
                ui.center("Real time " + java.time.LocalTime.now().withNano(0), cx, y, ui.sub(), 0.6f);
            }
            case 1 -> {
                long ms = swAcc + (swRun ? System.currentTimeMillis() - swStart : 0);
                ui.big(watch(ms), cx, y + 8, ui.text(), 1.7f, true);
                y += 32;
                int bw = (x1 - x0 - 6) / 2;
                ui.pill(x0, y, bw, swRun ? "Pause" : (ms > 0 ? "Go on" : "Start"), swRun ? 0xFFFF9F0A : 0xFF34C759, () -> {
                    if (swRun) { swAcc += System.currentTimeMillis() - swStart; swRun = false; }
                    else { swStart = System.currentTimeMillis(); swRun = true; }
                });
                ui.pill(x0 + bw + 6, y, bw, swRun ? "Lap" : "Reset", 0xFF636366, () -> {
                    if (swRun) laps.add(0, swAcc + System.currentTimeMillis() - swStart);
                    else { swAcc = 0; laps.clear(); }
                });
                y += 22;
                for (int i = 0; i < Math.min(laps.size(), 8); i++) {
                    ui.text("Lap " + (laps.size() - i), x0 + 4, y, ui.sub(), 0.7f);
                    String s = watch(laps.get(i));
                    ui.text(s, x1 - 4 - (int) (ui.width(s) * 0.7f), y, ui.text(), 0.7f);
                    y += 11;
                }
            }
            default -> {
                long left = timerRun ? Math.max(0, timerEnd - System.currentTimeMillis()) : timerLen;
                float frac = timerRun ? left / (float) Math.max(1, timerLen) : 1;
                int r = Math.min(34, (x1 - x0) / 3), cy = y + r + 4;
                ui.circle(cx, cy, r + 2, 0xFFFF9F0A);
                ui.circle(cx, cy, r, ui.card());
                int segs = 48;
                for (int i = 0; i < segs * frac; i++) {
                    double a = i / (double) segs * Math.PI * 2;
                    ui.circle(cx + (int) (Math.sin(a) * (r - 4)), cy - (int) (Math.cos(a) * (r - 4)), 2, 0xFFFF9F0A);
                }
                ui.big(mmss(left), cx, cy - 6, ui.text(), 1.3f, true);
                y = cy + r + 8;
                if (!timerRun) {
                    int bw = (x1 - x0 - 9) / 4;
                    String[] ls = {"−1m", "+1m", "+5m", "+10s"};
                    long[] d = {-60_000, 60_000, 300_000, 10_000};
                    for (int i = 0; i < 4; i++) {
                        long dd = d[i];
                        ui.pill(x0 + i * (bw + 3), y, bw, ls[i], 0xFF636366, () -> timerLen = Math.max(10_000, Math.min(99 * 60_000L, timerLen + dd)));
                    }
                    y += 20;
                }
                ui.pill(x0, y, x1 - x0, timerRun ? "Cancel" : "Start timer", timerRun ? 0xFFFF453A : 0xFF34C759, () -> {
                    if (timerRun) timerRun = false;
                    else { timerRun = true; timerEnd = System.currentTimeMillis() + timerLen; }
                });
                y += 20;
                ui.center("It rings even with the phone closed", cx, y, ui.sub(), 0.55f);
            }
        }
    }

    /** Rings the timer when it runs out (every client tick). */
    public static void tick() {
        if (timerRun && System.currentTimeMillis() >= timerEnd) {
            timerRun = false;
            ClientPhone.toast("info", "Timer", "Time's up! (" + mmss(timerLen) + ")");
            for (int i = 0; i < 3; i++) ClientPhone.notifySound(1.6f + i * 0.2f);
        }
    }

    private static String mmss(long ms) {
        long s = (ms + 999) / 1000;
        return String.format(Locale.ROOT, "%d:%02d", s / 60, s % 60);
    }

    private static String watch(long ms) {
        return String.format(Locale.ROOT, "%02d:%02d.%02d", ms / 60000, ms / 1000 % 60, ms / 10 % 100);
    }
}
