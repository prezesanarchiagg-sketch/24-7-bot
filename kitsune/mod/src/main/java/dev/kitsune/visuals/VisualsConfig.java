package dev.kitsune.visuals;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Settings written by the Kitsune launcher to config/kitsune-visuals.json.
 * The file is re-read automatically while the game runs, so changes in the launcher apply live.
 */
public final class VisualsConfig {
    public boolean enabled = true;
    public Chroma chroma = new Chroma();
    public ChinaHat chinaHat = new ChinaHat();
    public JumpCircles jumpCircles = new JumpCircles();
    public Fog fog = new Fog();
    public DeathEffects deathEffects = new DeathEffects();
    public HitSounds hitSounds = new HitSounds();
    public Heat heat = new Heat();
    public Animations animations = new Animations();
    public Emotes emotes = new Emotes();

    public static final class Chroma {
        /** "blue" (cyan → blue → violet) or "rainbow". */
        public String palette = "blue";
        public float speed = 1.0f;
    }

    public static final class ChinaHat {
        public boolean enabled = true;
        public boolean showOthers = false;
        /** "chroma" or a hex colour like "#3fa9ff". */
        public String color = "chroma";
        public float radius = 0.65f;
        public float height = 0.3f;
        public float opacity = 0.45f;
    }

    public static final class JumpCircles {
        public boolean enabled = true;
        public boolean showOthers = true;
        public String color = "chroma";
        public float radius = 1.1f;
        public int durationTicks = 18;
    }

    public static final class Fog {
        public boolean enabled = false;
        public String color = "#1b3a6b";
        /** Fractions of the render distance. */
        public float start = 0.1f;
        public float end = 0.85f;
    }

    public static final class DeathEffects {
        public boolean enabled = true;
        /** souls, explosion, hearts, totem, lightning */
        public String style = "souls";
        public boolean playersOnly = false;
    }

    public static final class HitSounds {
        public boolean enabled = true;
        /** none, pling, bell, orb, chime, arrow */
        public String hit = "pling";
        public String kill = "orb";
        public float volume = 0.8f;
    }

    public static final class Heat {
        public boolean enabled = true;
        public boolean onFire = true;
        public boolean inNether = true;
        public float intensity = 0.6f;
    }

    public static final class Animations {
        public boolean enabled = true;
        /** 1.0 = vanilla, 2.0 = twice as slow. */
        public float swingSpeed = 1.0f;
        public float itemX = 0f;
        public float itemY = 0f;
        public float itemZ = 0f;
        public float itemScale = 1.0f;
    }

    public static final class Emotes {
        public boolean enabled = true;
        public boolean thirdPerson = true;
    }

    // ---- Loading ----

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static VisualsConfig current = new VisualsConfig();
    private static long lastModified = -1;

    public static VisualsConfig get() {
        return current;
    }

    public static Path path() {
        return FabricLoader.getInstance().getConfigDir().resolve("kitsune-visuals.json");
    }

    /** Re-reads the file if it changed. Cheap enough to call once a second. */
    public static void reloadIfChanged() {
        Path p = path();
        try {
            if (!Files.exists(p)) {
                if (lastModified == -1) {
                    lastModified = 0;
                    try (Writer w = Files.newBufferedWriter(p)) {
                        GSON.toJson(current, w);
                    }
                }
                return;
            }
            long mod = Files.getLastModifiedTime(p).toMillis();
            if (mod == lastModified) return;
            lastModified = mod;
            try (Reader r = Files.newBufferedReader(p)) {
                VisualsConfig loaded = GSON.fromJson(r, VisualsConfig.class);
                if (loaded != null) current = loaded.fillDefaults();
            }
        } catch (Exception e) {
            KitsuneVisuals.LOG.warn("Could not read {}: {}", p, e.toString());
        }
    }

    private VisualsConfig fillDefaults() {
        if (chroma == null) chroma = new Chroma();
        if (chinaHat == null) chinaHat = new ChinaHat();
        if (jumpCircles == null) jumpCircles = new JumpCircles();
        if (fog == null) fog = new Fog();
        if (deathEffects == null) deathEffects = new DeathEffects();
        if (hitSounds == null) hitSounds = new HitSounds();
        if (heat == null) heat = new Heat();
        if (animations == null) animations = new Animations();
        if (emotes == null) emotes = new Emotes();
        return this;
    }
}
