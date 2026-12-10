package dev.pocketphone.client;

import java.util.Locale;

/** A calculator, with a quick "stacks" line under the answer (handy for counting blocks). */
public final class CalcApp extends MiniApp {
    private String expr = "";
    private String last = "";

    private static final String[][] KEYS = {
            {"C", "(", ")", "÷"}, {"7", "8", "9", "×"}, {"4", "5", "6", "−"}, {"1", "2", "3", "+"}, {"0", ".", "DEL", "="}};

    @Override
    public void draw(PhoneScreen.Ui ui) {
        ui.header("Calculator");
        int x0 = ui.x + 5, x1 = ui.x + ui.w - 5, y = ui.top + 16;
        ui.round(x0, y, x1, y + 40, 8, 0xFF1C1C1E);
        String shown = expr.isEmpty() ? "0" : expr;
        ui.text(ui.trim(last, (int) ((x1 - x0 - 10) / 0.6f)), x0 + 6, y + 4, 0xFF8E8E93, 0.6f);
        float sc = shown.length() > 14 ? 0.8f : 1.2f;
        int tw = (int) (ui.width(shown) * sc);
        ui.big(shown, Math.max(x0 + 4, x1 - 6 - tw), y + 14, 0xFFFFFFFF, sc, false);
        Double v = eval(expr);
        if (v != null && !expr.isEmpty()) {
            long n = Math.round(v);
            if (Math.abs(v - n) < 1e-9 && n > 0 && n < 10_000_000) {
                String st = n / 64 + " stacks + " + n % 64 + " · " + String.format(Locale.ROOT, "%.2f", n / 1728.0) + " shulkers";
                ui.text(ui.trim(st, (int) ((x1 - x0 - 10) / 0.5f)), x0 + 6, y + 31, 0xFF64D2FF, 0.5f);
            }
        }
        y += 46;
        int cols = 4, gap = 3, bw = (x1 - x0 - gap * (cols - 1)) / cols;
        int bh = Math.max(16, Math.min(24, (ui.bottom - y - gap * 5) / 5));
        for (int r = 0; r < KEYS.length; r++) {
            for (int c = 0; c < cols; c++) {
                String k = KEYS[r][c];
                int bx = x0 + c * (bw + gap), by = y + r * (bh + gap);
                boolean op = c == 3 || k.equals("=");
                int col = k.equals("C") ? 0xFFFF453A : op ? 0xFFFF9F0A : r == 0 ? 0xFF636366 : 0xFF3A3A3C;
                ui.round(bx, by, bx + bw, by + bh, bh / 2, col);
                ui.big(k, bx + bw / 2f, by + bh / 2f - 4, 0xFFFFFFFF, 1f, true);
                ui.button(bx, by, bw, bh, () -> press(k));
            }
        }
    }

    private void press(String k) {
        switch (k) {
            case "C" -> { expr = ""; last = ""; }
            case "DEL" -> { if (!expr.isEmpty()) expr = expr.substring(0, expr.length() - 1); }
            case "=" -> {
                Double v = eval(expr);
                if (v == null) { last = "Error"; return; }
                last = expr + " =";
                expr = fmt(v);
            }
            default -> { if (expr.length() < 40) expr += k; }
        }
    }

    @Override
    public boolean key(PhoneScreen.Ui ui, int key) {
        if (key >= 48 && key <= 57) { press(String.valueOf((char) key)); return true; }
        return switch (key) {
            case 257, 335 -> { press("="); yield true; }
            case 259 -> { press("DEL"); yield true; }
            case 46, 330 -> { press("."); yield true; }
            case 334 -> { press("+"); yield true; }
            case 333, 45 -> { press("−"); yield true; }
            case 332 -> { press("×"); yield true; }
            case 331, 47 -> { press("÷"); yield true; }
            default -> false;
        };
    }

    static String fmt(double v) {
        if (Double.isInfinite(v) || Double.isNaN(v)) return "∞";
        if (Math.abs(v - Math.rint(v)) < 1e-9 && Math.abs(v) < 1e15) return Long.toString(Math.round(v));
        String s = String.format(Locale.ROOT, "%.8f", v).replaceAll("0+$", "");
        return s.endsWith(".") ? s.substring(0, s.length() - 1) : s;
    }

    // ------------------------------------------------------------------ a tiny parser

    private static String src;
    private static int pos;

    static Double eval(String e) {
        if (e == null || e.isEmpty()) return null;
        src = e.replace("×", "*").replace("÷", "/").replace("−", "-");
        pos = 0;
        try {
            double v = sum();
            return pos == src.length() ? v : null;
        } catch (RuntimeException ex) {
            return null;
        }
    }

    private static double sum() {
        double v = product();
        while (pos < src.length()) {
            char c = src.charAt(pos);
            if (c == '+') { pos++; v += product(); } else if (c == '-') { pos++; v -= product(); } else break;
        }
        return v;
    }

    private static double product() {
        double v = unary();
        while (pos < src.length()) {
            char c = src.charAt(pos);
            if (c == '*') { pos++; v *= unary(); } else if (c == '/') { pos++; v /= unary(); } else break;
        }
        return v;
    }

    private static double unary() {
        if (pos < src.length() && src.charAt(pos) == '-') { pos++; return -unary(); }
        if (pos < src.length() && src.charAt(pos) == '(') {
            pos++;
            double v = sum();
            if (pos < src.length() && src.charAt(pos) == ')') pos++;
            return v;
        }
        int s = pos;
        while (pos < src.length() && (Character.isDigit(src.charAt(pos)) || src.charAt(pos) == '.')) pos++;
        if (s == pos) throw new IllegalArgumentException();
        return Double.parseDouble(src.substring(s, pos));
    }
}
