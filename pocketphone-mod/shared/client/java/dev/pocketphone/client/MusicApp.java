package dev.pocketphone.client;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.client.sound.SoundInstance;
import net.minecraft.registry.Registries;
import net.minecraft.sound.SoundCategory;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.random.Random;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Plays music discs and the game's soundtrack through the phone, like headphones. Keeps playing when the phone is closed. */
public final class MusicApp extends MiniApp {
    record Track(Identifier id, String name, String artist, boolean disc) {}

    private static final Map<String, String> ARTISTS = Map.ofEntries(
            Map.entry("13", "C418"), Map.entry("cat", "C418"), Map.entry("blocks", "C418"), Map.entry("chirp", "C418"),
            Map.entry("far", "C418"), Map.entry("mall", "C418"), Map.entry("mellohi", "C418"), Map.entry("stal", "C418"),
            Map.entry("strad", "C418"), Map.entry("ward", "C418"), Map.entry("11", "C418"), Map.entry("wait", "C418"),
            Map.entry("pigstep", "Lena Raine"), Map.entry("otherside", "Lena Raine"), Map.entry("5", "Samuel Åberg"),
            Map.entry("relic", "Aaron Cherof"), Map.entry("creator", "Lena Raine"), Map.entry("creator_music_box", "Lena Raine"),
            Map.entry("precipice", "Aaron Cherof"), Map.entry("tears", "Amos Roddy"), Map.entry("lava_chicken", "Hyper Potions"));

    private static List<Track> tracks;
    private static Track playing;
    private static SoundInstance sound;
    private static long started;
    private static boolean shuffle, loop;
    private int tab;

    @Override public boolean dark() { return true; }

    static List<Track> tracks() {
        if (tracks == null) {
            tracks = new ArrayList<>();
            for (Identifier id : Registries.SOUND_EVENT.getIds()) {
                if (!id.getNamespace().equals("minecraft")) continue;
                String p = id.getPath();
                if (p.startsWith("music_disc.")) {
                    String n = p.substring(11);
                    tracks.add(new Track(id, nice(n), ARTISTS.getOrDefault(n, "Music disc"), true));
                } else if (p.startsWith("music.")) {
                    String[] parts = p.substring(6).split("\\.");
                    String name = parts.length > 1 ? nice(parts[1]) : nice(parts[0]);
                    String group = parts.length > 1 ? nice(parts[0]) : "Minecraft";
                    tracks.add(new Track(id, name, group, false));
                }
            }
            tracks.sort((a, b) -> a.disc != b.disc ? (a.disc ? -1 : 1) : a.artist.equals(b.artist) ? a.name.compareTo(b.name) : a.artist.compareTo(b.artist));
        }
        return tracks;
    }

    private static String nice(String s) {
        s = s.replace('_', ' ');
        return s.isEmpty() ? s : s.substring(0, 1).toUpperCase(Locale.ROOT) + s.substring(1);
    }

    static void play(Track t) {
        stop();
        MinecraftClient mc = MinecraftClient.getInstance();
        mc.getMusicTracker().stop();
        sound = new PositionedSoundInstance(t.id, SoundCategory.RECORDS, 1.0f, 1.0f, Random.create(), false, 0,
                SoundInstance.AttenuationType.NONE, 0, 0, 0, true);
        mc.getSoundManager().play(sound);
        playing = t;
        started = System.currentTimeMillis();
    }

    static void stop() {
        if (sound != null) MinecraftClient.getInstance().getSoundManager().stop(sound);
        sound = null;
        playing = null;
    }

    static void skip(int dir) {
        List<Track> l = playing == null ? tracks() : tracks().stream().filter(t -> t.disc == playing.disc).toList();
        if (l.isEmpty()) return;
        int i = playing == null ? 0 : l.indexOf(playing);
        if (shuffle) i = (int) (Math.random() * l.size());
        else i = Math.floorMod(i + dir, l.size());
        play(l.get(i));
    }

    /** Every tick: keeps the game's own music quiet and moves to the next song. */
    public static void tick(MinecraftClient mc) {
        if (playing == null) return;
        if (mc.world == null) { stop(); return; }
        mc.getMusicTracker().stop();
        // a sound may need a moment to start; after that, when it stops the song is over
        if (System.currentTimeMillis() - started > 1500 && !mc.getSoundManager().isPlaying(sound)) {
            if (loop) play(playing); else skip(1);
        }
    }

    public static String nowPlaying() { return playing == null ? null : playing.name; }

    @Override
    public void draw(PhoneScreen.Ui ui) {
        ui.gradient(ui.x, ui.y, ui.x + ui.w, ui.y + ui.h, 0xFF3A0B24, 0xFF000000);
        ui.header("Music");
        int y = ui.top + 16;
        ui.tabs(new String[]{"Discs", "Soundtrack"}, tab, y, 0xFFFF2D55, i -> tab = i);
        int listTop = y + 16, playerH = 64, listBottom = ui.bottom - playerH;
        ui.clip(ui.x, listTop, ui.x + ui.w, listBottom);
        int ry = listTop - ui.scroll(), start = ry;
        for (Track t : tracks()) {
            if (t.disc != (tab == 0)) continue;
            boolean on = t == playing;
            if (ry + 20 > listTop && ry < listBottom) {
                ui.round(ui.x + 4, ry, ui.x + ui.w - 4, ry + 19, 5, on ? 0x66FF2D55 : 0x22FFFFFF);
                // little disc
                int dc = 0xFF000000 | (t.name.hashCode() * 0x9E3779B1 & 0x7F7F7F) + 0x404040;
                ui.circle(ui.x + 13, ry + 9, 6, 0xFF151515);
                ui.circle(ui.x + 13, ry + 9, 3, dc);
                ui.text(ui.trim(t.name, (int) ((ui.w - 50) / 0.8f)), ui.x + 23, ry + 3, 0xFFFFFFFF, 0.8f);
                ui.text(ui.trim(t.artist, (int) ((ui.w - 50) / 0.6f)), ui.x + 23, ry + 12, 0xAAFFFFFF, 0.6f);
                ui.text(on ? "■" : "▶", ui.x + ui.w - 15, ry + 6, on ? 0xFFFF2D55 : 0xFFFFFFFF, 0.8f);
                ui.button(ui.x + 4, ry, ui.w - 8, 19, () -> { if (playing == t) stop(); else play(t); });
            }
            ry += 21;
        }
        ui.unclip();
        ui.maxScroll(ry - start - (listBottom - listTop));

        // player
        int py = listBottom + 2;
        ui.round(ui.x + 4, py, ui.x + ui.w - 4, ui.bottom - 2, 8, 0x33FFFFFF);
        int cx = ui.x + ui.w / 2;
        if (playing != null) {
            // spinning record
            double a = (System.currentTimeMillis() - started) / 600.0;
            ui.circle(ui.x + 20, py + 18, 13, 0xFF111111);
            ui.circle(ui.x + 20, py + 18, 5, 0xFFFF2D55);
            ui.fill(ui.x + 20 + (int) (Math.cos(a) * 9), py + 18 + (int) (Math.sin(a) * 9), ui.x + 22 + (int) (Math.cos(a) * 9), py + 20 + (int) (Math.sin(a) * 9), 0xFF666666);
            ui.text(ui.trim(playing.name, (int) ((ui.w - 50) / 0.85f)), ui.x + 38, py + 8, 0xFFFFFFFF, 0.85f);
            long s = (System.currentTimeMillis() - started) / 1000;
            ui.text(playing.artist + " · " + s / 60 + ":" + String.format(Locale.ROOT, "%02d", s % 60), ui.x + 38, py + 19, 0xAAFFFFFF, 0.6f);
        } else {
            ui.center("Pick a song", cx, py + 14, 0xAAFFFFFF, 0.8f);
        }
        int by = py + 36;
        ui.text(shuffle ? "⤮" : "⤮", cx - 52, by + 3, shuffle ? 0xFFFF2D55 : 0x88FFFFFF, 1f);
        ui.button(cx - 56, by, 14, 14, () -> shuffle = !shuffle);
        ui.text("⏮", cx - 30, by + 3, 0xFFFFFFFF, 1f);
        ui.button(cx - 34, by, 16, 14, () -> skip(-1));
        ui.circle(cx, by + 7, 9, 0xFFFFFFFF);
        ui.center(playing != null ? "■" : "▶", cx + 1, by + 3, 0xFF000000, 1f);
        ui.button(cx - 9, by - 2, 18, 18, () -> { if (playing != null) stop(); else skip(0); });
        ui.text("⏭", cx + 20, by + 3, 0xFFFFFFFF, 1f);
        ui.button(cx + 16, by, 16, 14, () -> skip(1));
        ui.text("↻", cx + 42, by + 3, loop ? 0xFFFF2D55 : 0x88FFFFFF, 1f);
        ui.button(cx + 38, by, 14, 14, () -> loop = !loop);
    }
}
