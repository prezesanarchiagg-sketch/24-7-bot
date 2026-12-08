package dev.pocketphone.client;

import dev.pocketphone.compat.Compat;
import net.minecraft.client.MinecraftClient;

import java.util.Arrays;

/** Make your own ringtone on a note-block grid: 16 steps, 2 octaves, any note-block instrument. Share it as a code. */
public final class RingtoneApp extends MiniApp {
    static final int STEPS = 16;
    /** Semitones (note-block clicks) of the rows, bottom to top: a major scale over two octaves. */
    static final int[] SCALE = {0, 2, 4, 5, 7, 9, 11, 12, 14, 16, 17, 19, 21, 23, 24};
    static final String[] NOTE_NAMES = {"F#", "G#", "A#", "B", "C#", "D#", "F", "F#", "G#", "A#", "B", "C#", "D#", "F", "F#"};

    // player shared by the app (preview) and incoming calls
    private static int[] playing;
    private static int playInstr, playStep, playTick;
    private static boolean loopPlay;

    @Override public boolean dark() { return true; }

    static int[] tune() {
        Settings st = Settings.get();
        int[] t = new int[STEPS];
        Arrays.fill(t, -1);
        String[] p = st.customTune.split(",");
        for (int i = 0; i < Math.min(STEPS, p.length); i++) {
            try { t[i] = Math.max(-1, Math.min(SCALE.length - 1, Integer.parseInt(p[i].trim()))); } catch (NumberFormatException ignored) {}
        }
        return t;
    }

    static void save(int[] t) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < t.length; i++) b.append(i > 0 ? "," : "").append(t[i]);
        Settings.get().customTune = b.toString();
        Settings.get().save();
    }

    static float pitch(int row) { return (float) Math.pow(2, (SCALE[row] - 12) / 12.0); }

    static void note(int instr, int row) {
        Compat.sound(Settings.SOUNDS.get(Math.floorMod(instr, Settings.SOUNDS.size())).value(), pitch(row), Settings.get().volume);
    }

    /** Called by the phone when it rings. */
    public static boolean ringCustom() {
        Settings st = Settings.get();
        if (!st.useCustomTune) return false;
        if (playing == null) start(tune(), st.tuneInstrument, false);
        return true;
    }

    static void start(int[] t, int instr, boolean loop) {
        playing = t; playInstr = instr; playStep = 0; playTick = 0; loopPlay = loop;
    }

    static void stop() { playing = null; }

    public static void tick(MinecraftClient mc) {
        if (playing == null) return;
        if (playTick++ % 2 != 0) return;
        if (playStep >= STEPS) {
            if (loopPlay) playStep = 0; else { playing = null; return; }
        }
        if (playing[playStep] >= 0) note(playInstr, playing[playStep]);
        playStep++;
    }

    @Override
    public void closed() { if (loopPlay) stop(); }

    @Override
    public boolean submit(PhoneScreen.Ui ui, String name, String text) {
        if (name.equals("code")) {
            String s = text.trim();
            if (s.startsWith("RT")) {
                String[] p = s.substring(2).split(":", 2);
                try {
                    if (p.length == 2) {
                        Settings.get().tuneInstrument = Integer.parseInt(p[0]);
                        Settings.get().customTune = p[1];
                        save(tune());
                        ClientPhone.toast("system", "Ringtone", "Tune loaded!");
                    }
                } catch (NumberFormatException ignored) {}
            }
            ui.setValue("code", "");
        }
        return false;
    }

    @Override
    public void draw(PhoneScreen.Ui ui) {
        Settings st = Settings.get();
        ui.gradient(ui.x, ui.y, ui.x + ui.w, ui.y + ui.h, 0xFF2B1B10, 0xFF000000);
        ui.header("Ringtone maker");
        int[] t = tune();
        int gx = ui.x + 6, gy = ui.top + 16;
        int cw = (ui.w - 22) / STEPS, rh = 8;
        int rows = SCALE.length;
        // grid
        for (int r = 0; r < rows; r++) {
            int y = gy + (rows - 1 - r) * rh;
            ui.text(NOTE_NAMES[r], gx, y + 1, 0x88FFFFFF, 0.45f);
            for (int c = 0; c < STEPS; c++) {
                int x = gx + 10 + c * cw;
                boolean on = t[c] == r;
                boolean beat = c % 4 == 0;
                boolean now = playing != null && playStep - 1 == c;
                int col = on ? (now ? 0xFFFFFFFF : 0xFFFFB300) : (now ? 0x55FFFFFF : beat ? 0x33FFFFFF : 0x1FFFFFFF);
                ui.fill(x, y, x + cw - 1, y + rh - 1, col);
                int cc = c, rr = r;
                ui.button(x, y, cw, rh, () -> {
                    int[] tt = tune();
                    tt[cc] = tt[cc] == rr ? -1 : rr;
                    save(tt);
                    if (tt[cc] >= 0) note(st.tuneInstrument, rr);
                });
            }
        }
        int y = gy + rows * rh + 6;
        ui.text("Sound", ui.x + 8, y + 4, 0xAAFFFFFF, 0.65f);
        String name = Settings.SOUND_NAMES.get(Math.floorMod(st.tuneInstrument, Settings.SOUNDS.size()));
        ui.pill(ui.x + 40, y, ui.w - 46, "‹  " + name + "  ›", 0xFF8D6E63, () -> {
            st.tuneInstrument = Math.floorMod(st.tuneInstrument + 1, Settings.SOUNDS.size());
            st.save();
            note(st.tuneInstrument, 7);
        });
        y += 20;
        int bw = (ui.w - 16) / 3;
        boolean prev = playing != null && loopPlay;
        ui.pill(ui.x + 4, y, bw, prev ? "■ Stop" : "▶ Play", 0xFF34C759, () -> { if (prev) stop(); else start(tune(), st.tuneInstrument, true); });
        ui.pill(ui.x + 8 + bw, y, bw, "Clear", 0xFFFF3B30, () -> { int[] e = new int[STEPS]; Arrays.fill(e, -1); save(e); });
        ui.pill(ui.x + 12 + bw * 2, y, bw, "Random", 0xFF5856D6, () -> {
            int[] e = new int[STEPS];
            int r = 7;
            for (int i = 0; i < STEPS; i++) {
                if (Math.random() < 0.25) { e[i] = -1; continue; }
                r = Math.max(0, Math.min(SCALE.length - 1, r + (int) Math.round((Math.random() - 0.5) * 5)));
                e[i] = r;
            }
            save(e);
        });
        y += 22;
        ui.text("Use as my ringtone", ui.x + 8, y + 2, 0xFFFFFFFF, 0.72f);
        ui.toggle(ui.x + ui.w - 26, y, st.useCustomTune, () -> { st.useCustomTune = !st.useCustomTune; st.save(); });
        y += 16;
        ui.pill(ui.x + 4, y, ui.w - 8, "Copy share code", 0xFF0A84FF, () -> {
            MinecraftClient.getInstance().keyboard.setClipboard("RT" + st.tuneInstrument + ":" + st.customTune);
            ClientPhone.toast("system", "Ringtone", "Code copied. Send it to a friend!");
        });
        y += 20;
        ui.input("code", ui.x + 4, y, ui.w - 8, "Paste a code + Enter");
    }
}
