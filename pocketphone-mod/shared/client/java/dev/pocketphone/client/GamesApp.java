package dev.pocketphone.client;

import dev.pocketphone.compat.Compat;
import net.minecraft.sound.SoundEvents;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** Three small games: Slither Byte (snake), Buzz Dash (fly the bee through the cactus) and Ore Merge (slide and merge ores). */
public final class GamesApp extends MiniApp {
    private static final int UP = 0, RIGHT = 1, DOWN = 2, LEFT = 3;
    private final Random rnd = new Random();
    private int game = -1; // -1 menu, 0 snake, 1 bee, 2 merge
    private boolean over, paused;
    private int score;
    private long last;
    private double acc;
    private double dragX, dragY;
    private boolean dragging;

    @Override public boolean dark() { return true; }

    @Override public void closed() { paused = game >= 0 && !over; }

    static int best(int g) { return Settings.get().gameBest.getOrDefault(Integer.toString(g), 0); }

    private void finish() {
        over = true;
        if (score > best(game)) {
            Settings.get().gameBest.put(Integer.toString(game), score);
            Settings.get().save();
            Compat.sound(SoundEvents.ENTITY_PLAYER_LEVELUP, 1.2f, 0.5f);
        } else Compat.sound(SoundEvents.BLOCK_NOTE_BLOCK_BASS.value(), 0.6f, 0.6f);
    }

    private void start(int g) {
        game = g; over = false; paused = false; score = 0; acc = 0; last = System.currentTimeMillis();
        switch (g) {
            case 0 -> snakeReset();
            case 1 -> beeReset();
            case 2 -> mergeReset();
            default -> {}
        }
    }

    // ------------------------------------------------------------------ input

    private int dirOf(int key) {
        return switch (key) {
            case 265, 87 -> UP;
            case 262, 68 -> RIGHT;
            case 264, 83 -> DOWN;
            case 263, 65 -> LEFT;
            default -> -1;
        };
    }

    @Override
    public boolean key(PhoneScreen.Ui ui, int key) {
        if (game < 0) return false;
        if (key == 256) return false; // Esc closes the phone as usual
        if (over) { if (key == 32 || key == 257) start(game); return true; }
        if (key == 80) { paused = !paused; return true; } // P
        paused = false;
        int d = dirOf(key);
        switch (game) {
            case 0 -> { if (d >= 0) snakeTurn(d); }
            case 1 -> { if (key == 32 || d == UP) beeFlap(); }
            case 2 -> { if (d >= 0) mergeMove(d); }
            default -> {}
        }
        return true;
    }

    @Override
    public boolean mouseDown(PhoneScreen.Ui ui, double x, double y) {
        if (game < 0 || y < ui.top + 14) return false;
        if (over) { start(game); return false; }
        paused = false;
        if (game == 1) { beeFlap(); return false; }
        dragX = x; dragY = y; dragging = true;
        return true;
    }

    @Override
    public void mouseDrag(PhoneScreen.Ui ui, double x, double y) {
        if (!dragging) return;
        double dx = x - dragX, dy = y - dragY;
        if (Math.abs(dx) < 12 && Math.abs(dy) < 12) return;
        int d = Math.abs(dx) > Math.abs(dy) ? (dx > 0 ? RIGHT : LEFT) : (dy > 0 ? DOWN : UP);
        if (game == 0) snakeTurn(d); else if (game == 2) mergeMove(d);
        dragging = false;
    }

    @Override public void mouseUp(PhoneScreen.Ui ui) { dragging = false; }

    // ------------------------------------------------------------------ draw

    @Override
    public void draw(PhoneScreen.Ui ui) {
        if (game < 0) { drawMenu(ui); return; }
        String[] names = {"Slither Byte", "Buzz Dash", "Ore Merge"};
        ui.header(names[game], () -> { game = -1; });
        ui.text("Score " + score + "   Best " + Math.max(best(game), over ? score : 0), ui.x + 6, ui.top + 14, 0xAAFFFFFF, 0.65f);
        long now = System.currentTimeMillis();
        double dt = Math.min(0.1, (now - last) / 1000.0);
        last = now;
        if (!over && !paused) acc += dt;
        int gx = ui.x + 4, gy = ui.top + 24, gw = ui.w - 8, gh = ui.bottom - gy - 22;
        switch (game) {
            case 0 -> { while (acc >= snakeStep()) { acc -= snakeStep(); snakeTick(); if (over) break; } drawSnake(ui, gx, gy, gw, gh); }
            case 1 -> { if (!over && !paused) beeTick(dt); acc = 0; drawBee(ui, gx, gy, gw, gh); }
            case 2 -> { acc = 0; drawMerge(ui, gx, gy, gw, gh); }
            default -> {}
        }
        String help = switch (game) {
            case 0 -> "Arrows/WASD or swipe · P pause";
            case 1 -> "Space or click to fly";
            default -> "Arrows/WASD or swipe to slide";
        };
        ui.center(help, ui.x + ui.w / 2, ui.bottom - 14, 0x88FFFFFF, 0.6f);
        if (paused && !over) overlay(ui, gx, gy, gw, gh, "Paused", "Press any key");
        if (over) overlay(ui, gx, gy, gw, gh, game == 2 && mergeWon ? "Netherite!" : "Game over", "Score " + score + (score >= best(game) && score > 0 ? " · new best!" : "") + " · Space / click");
    }

    private void overlay(PhoneScreen.Ui ui, int x, int y, int w, int h, String title, String sub) {
        ui.fill(x, y, x + w, y + h, 0xAA000000);
        ui.big(title, x + w / 2f, y + h / 2f - 12, 0xFFFFFFFF, 1.4f, true);
        ui.center(sub, x + w / 2, y + h / 2 + 4, 0xCCFFFFFF, 0.6f);
    }

    private void drawMenu(PhoneScreen.Ui ui) {
        ui.gradient(ui.x, ui.y, ui.x + ui.w, ui.y + ui.h, 0xFF1A0B3A, 0xFF000000);
        ui.header("Games");
        String[][] g = {
                {"Slither Byte", "Eat apples, grow long, don't bite yourself", "≈"},
                {"Buzz Dash", "Fly the bee between the cactus walls", "✿"},
                {"Ore Merge", "Slide ores together: coal → … → netherite", "◆"}};
        int[] colors = {0xFF34C759, 0xFFFFC107, 0xFF00BCD4};
        int y = ui.top + 18;
        for (int i = 0; i < g.length; i++) {
            ui.round(ui.x + 5, y, ui.x + ui.w - 5, y + 44, 8, 0x33FFFFFF);
            ui.round(ui.x + 10, y + 6, ui.x + 42, y + 38, 7, colors[i]);
            ui.big(g[i][2], ui.x + 26, y + 15, 0xFFFFFFFF, 1.6f, true);
            ui.text(g[i][0], ui.x + 48, y + 8, 0xFFFFFFFF, 0.9f);
            ui.text(ui.trim(g[i][1], (int) ((ui.w - 58) / 0.58f)), ui.x + 48, y + 20, 0xAAFFFFFF, 0.58f);
            ui.text("Best: " + best(i), ui.x + 48, y + 30, colors[i], 0.62f);
            int k = i;
            ui.button(ui.x + 5, y, ui.w - 10, 44, () -> start(k));
            y += 50;
        }
    }

    // ------------------------------------------------------------------ Slither Byte

    private static final int SN = 16;
    private final List<int[]> snake = new ArrayList<>();
    private int dir, nextDir, appleX, appleY;

    private double snakeStep() { return Math.max(0.06, 0.16 - snake.size() * 0.002); }

    private void snakeReset() {
        snake.clear();
        for (int i = 0; i < 3; i++) snake.add(new int[]{SN / 2 - i, SN / 2});
        dir = nextDir = RIGHT;
        placeApple();
    }

    private void placeApple() {
        do { appleX = rnd.nextInt(SN); appleY = rnd.nextInt(SN); }
        while (snake.stream().anyMatch(s -> s[0] == appleX && s[1] == appleY) && snake.size() < SN * SN);
    }

    private void snakeTurn(int d) { if ((d + 2) % 4 != dir) nextDir = d; }

    private void snakeTick() {
        dir = nextDir;
        int[] h = snake.get(0);
        int nx = h[0] + (dir == RIGHT ? 1 : dir == LEFT ? -1 : 0), ny = h[1] + (dir == DOWN ? 1 : dir == UP ? -1 : 0);
        boolean eat = nx == appleX && ny == appleY;
        if (nx < 0 || ny < 0 || nx >= SN || ny >= SN) { finish(); return; }
        for (int i = 0; i < snake.size() - (eat ? 0 : 1); i++) if (snake.get(i)[0] == nx && snake.get(i)[1] == ny) { finish(); return; }
        snake.add(0, new int[]{nx, ny});
        if (eat) { score++; placeApple(); Compat.sound(SoundEvents.ENTITY_PLAYER_BURP, 1.4f, 0.4f); }
        else snake.remove(snake.size() - 1);
    }

    private void drawSnake(PhoneScreen.Ui ui, int x, int y, int w, int h) {
        int cell = Math.min(w, h) / SN, bw = cell * SN;
        int ox = x + (w - bw) / 2, oy = y + (h - bw) / 2;
        for (int i = 0; i < SN; i++) for (int j = 0; j < SN; j++)
            ui.fill(ox + i * cell, oy + j * cell, ox + (i + 1) * cell, oy + (j + 1) * cell, (i + j) % 2 == 0 ? 0xFF2E7D32 : 0xFF388E3C);
        ui.fill(ox + appleX * cell + 1, oy + appleY * cell + 1, ox + (appleX + 1) * cell - 1, oy + (appleY + 1) * cell - 1, 0xFFE53935);
        ui.fill(ox + appleX * cell + cell / 2, oy + appleY * cell, ox + appleX * cell + cell / 2 + 1, oy + appleY * cell + 2, 0xFF5D4037);
        for (int i = snake.size() - 1; i >= 0; i--) {
            int[] s = snake.get(i);
            int c = i == 0 ? 0xFFFFEB3B : (i % 2 == 0 ? 0xFF1565C0 : 0xFF1E88E5);
            ui.fill(ox + s[0] * cell, oy + s[1] * cell, ox + (s[0] + 1) * cell, oy + (s[1] + 1) * cell, c);
        }
        int[] hd = snake.get(0);
        ui.fill(ox + hd[0] * cell + 2, oy + hd[1] * cell + 2, ox + hd[0] * cell + 3, oy + hd[1] * cell + 3, 0xFF000000);
        ui.fill(ox + hd[0] * cell + cell - 3, oy + hd[1] * cell + 2, ox + hd[0] * cell + cell - 2, oy + hd[1] * cell + 3, 0xFF000000);
    }

    // ------------------------------------------------------------------ Buzz Dash

    private double beeY, beeV, scrollX;
    private final List<double[]> walls = new ArrayList<>(); // x, gapCenter (0..1), passed
    private boolean beeStarted;

    private void beeReset() {
        beeY = 0.5; beeV = 0; scrollX = 0; walls.clear(); beeStarted = false;
        for (int i = 0; i < 4; i++) walls.add(new double[]{1.3 + i * 0.75, 0.3 + rnd.nextDouble() * 0.4, 0});
    }

    private void beeFlap() { beeV = -0.85; beeStarted = true; Compat.sound(SoundEvents.ENTITY_BEE_POLLINATE, 1.6f, 0.3f); }

    private void beeTick(double dt) {
        if (!beeStarted) return;
        beeV += 2.6 * dt;
        beeY += beeV * dt;
        double speed = 0.42 + score * 0.008;
        for (double[] wl : walls) wl[0] -= speed * dt;
        if (walls.get(0)[0] < -0.2) {
            walls.remove(0);
            double gap = walls.get(walls.size() - 1)[1] + (rnd.nextDouble() - 0.5) * 0.5;
            walls.add(new double[]{walls.get(walls.size() - 1)[0] + 0.75, Math.max(0.22, Math.min(0.78, gap)), 0});
        }
        double gapH = Math.max(0.24, 0.34 - score * 0.004);
        for (double[] wl : walls) {
            if (wl[2] == 0 && wl[0] < 0.25) { wl[2] = 1; score++; Compat.sound(SoundEvents.ENTITY_EXPERIENCE_ORB_PICKUP, 1.5f, 0.3f); }
            if (Math.abs(wl[0] - 0.3) < 0.09 && Math.abs(beeY - wl[1]) > gapH / 2 - 0.03) { finish(); return; }
        }
        if (beeY > 0.97 || beeY < 0.0) finish();
    }

    private void drawBee(PhoneScreen.Ui ui, int x, int y, int w, int h) {
        ui.gradient(x, y, x + w, y + h, 0xFF4FC3F7, 0xFFB3E5FC);
        ui.fill(x, y + h - 6, x + w, y + h, 0xFFE0C068);
        double gapH = Math.max(0.24, 0.34 - score * 0.004);
        ui.clip(x, y, x + w, y + h);
        for (double[] wl : walls) {
            int wx = x + (int) (wl[0] * w) - 8;
            int gt = y + (int) ((wl[1] - gapH / 2) * h), gb = y + (int) ((wl[1] + gapH / 2) * h);
            for (int[] seg : new int[][]{{y, gt}, {gb, y + h - 6}}) {
                ui.fill(wx, seg[0], wx + 16, seg[1], 0xFF2E7D32);
                ui.fill(wx + 2, seg[0], wx + 4, seg[1], 0xFF43A047);
                for (int sy = seg[0] + 3; sy < seg[1]; sy += 6) { ui.fill(wx - 1, sy, wx, sy + 1, 0xFF1B5E20); ui.fill(wx + 16, sy + 3, wx + 17, sy + 4, 0xFF1B5E20); }
            }
        }
        // bee
        int bx = x + (int) (0.3 * w), by = y + (int) (beeY * h);
        boolean wing = (System.currentTimeMillis() / 80) % 2 == 0;
        ui.fill(bx - 3, by - 5 - (wing ? 2 : 0), bx + 2, by - 2, 0xDDFFFFFF);
        ui.fill(bx - 6, by - 3, bx + 6, by + 4, 0xFFFFC107);
        ui.fill(bx - 3, by - 3, bx - 1, by + 4, 0xFF3E2723);
        ui.fill(bx + 1, by - 3, bx + 3, by + 4, 0xFF3E2723);
        ui.fill(bx + 4, by - 1, bx + 5, by, 0xFF000000);
        ui.unclip();
        if (!beeStarted && !over) ui.center("Tap to start", x + w / 2, y + h / 2 + 20, 0xFF0D47A1, 0.8f);
    }

    // ------------------------------------------------------------------ Ore Merge

    private static final String[] ORES = {"Coal", "Copper", "Iron", "Redstone", "Lapis", "Gold", "Quartz", "Emerald", "Diamond", "Amethyst", "Netherite"};
    private static final int[] ORE_COL = {0xFF333333, 0xFFE07A3E, 0xFFD8AF93, 0xFFD32F2F, 0xFF1E4BC4, 0xFFFFD54F, 0xFFEDE7DE, 0xFF2ECC71, 0xFF4DD0E1, 0xFF9C6ADE, 0xFF4A3B3B};
    private final int[][] grid = new int[4][4]; // 0 empty, n = ore n-1
    private boolean mergeWon;

    private void mergeReset() {
        for (int[] r : grid) java.util.Arrays.fill(r, 0);
        mergeWon = false;
        spawn(); spawn();
    }

    private void spawn() {
        List<int[]> free = new ArrayList<>();
        for (int i = 0; i < 4; i++) for (int j = 0; j < 4; j++) if (grid[i][j] == 0) free.add(new int[]{i, j});
        if (free.isEmpty()) return;
        int[] c = free.get(rnd.nextInt(free.size()));
        grid[c[0]][c[1]] = rnd.nextInt(10) == 0 ? 2 : 1;
    }

    private void mergeMove(int d) {
        boolean moved = false;
        for (int line = 0; line < 4; line++) {
            int[] vals = new int[4];
            for (int k = 0; k < 4; k++) vals[k] = get(d, line, k);
            int[] out = new int[4];
            int n = 0;
            boolean merged = false;
            for (int k = 0; k < 4; k++) {
                if (vals[k] == 0) continue;
                if (n > 0 && !merged && out[n - 1] == vals[k] && vals[k] < ORES.length) {
                    out[n - 1]++;
                    score += 1 << out[n - 1];
                    if (out[n - 1] == ORES.length) mergeWon = true;
                    merged = true;
                } else { out[n++] = vals[k]; merged = false; }
            }
            for (int k = 0; k < 4; k++) { if (get(d, line, k) != out[k]) moved = true; set(d, line, k, out[k]); }
        }
        if (!moved) return;
        Compat.sound(SoundEvents.BLOCK_STONE_HIT, 1.2f, 0.4f);
        spawn();
        if (mergeWon || !canMove()) finish();
    }

    /** k = position along the line, counted from the side the ores slide to. */
    private int get(int d, int line, int k) { int[] p = cell(d, line, k); return grid[p[1]][p[0]]; }
    private void set(int d, int line, int k, int v) { int[] p = cell(d, line, k); grid[p[1]][p[0]] = v; }
    private int[] cell(int d, int line, int k) {
        return switch (d) {
            case LEFT -> new int[]{k, line};
            case RIGHT -> new int[]{3 - k, line};
            case UP -> new int[]{line, k};
            default -> new int[]{line, 3 - k};
        };
    }

    private boolean canMove() {
        for (int i = 0; i < 4; i++) for (int j = 0; j < 4; j++) {
            if (grid[i][j] == 0) return true;
            if (i < 3 && grid[i][j] == grid[i + 1][j]) return true;
            if (j < 3 && grid[i][j] == grid[i][j + 1]) return true;
        }
        return false;
    }

    private void drawMerge(PhoneScreen.Ui ui, int x, int y, int w, int h) {
        int size = Math.min(w, h - 20), cell = (size - 10) / 4;
        int ox = x + (w - size) / 2, oy = y + 4;
        ui.round(ox, oy, ox + size, oy + size, 6, 0xFF5D5D5D);
        for (int j = 0; j < 4; j++) for (int i = 0; i < 4; i++) {
            int cx = ox + 2 + i * (cell + 2), cy = oy + 2 + j * (cell + 2);
            int v = grid[j][i];
            ui.round(cx, cy, cx + cell, cy + cell, 4, v == 0 ? 0xFF7A7A7A : 0xFF8F8F8F);
            if (v == 0) continue;
            int col = ORE_COL[v - 1];
            // stone with ore specks
            for (int s = 0; s < 6; s++) {
                int px = cx + 4 + (s * 7 + v * 3) % (cell - 9), py = cy + 4 + (s * 11 + v * 5) % (cell - 9);
                ui.fill(px, py, px + 4, py + 4, col);
            }
            ui.center(ORES[v - 1], cx + cell / 2, cy + cell - 9, 0xFFFFFFFF, 0.55f);
        }
        ui.center("Next goal: " + ORES[Math.min(ORES.length - 1, maxOre() + 1)], x + w / 2, oy + size + 6, 0xAAFFFFFF, 0.65f);
    }

    private int maxOre() {
        int m = 0;
        for (int[] r : grid) for (int v : r) m = Math.max(m, v);
        return Math.max(0, m - 1);
    }
}
