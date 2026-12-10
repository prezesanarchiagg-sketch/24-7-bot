package dev.pocketphone.client;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import dev.pocketphone.PocketPhone;
import net.minecraft.client.MinecraftClient;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Everything you can change in the Settings app. Saved in config/pocketphone/settings.json. */
public final class Settings {
    // Phone
    public float scale = 1.0f;          // size of the open phone
    public float sideSize = 0.55f;      // size of the side phone compared to the open one
    public float anchorX = -1;          // phone centre as a fraction of the screen; -1 = right edge
    public float anchorY = 0.5f;
    public boolean sidePhone = true;
    public boolean autoHide = true;
    public int autoHideSeconds = 8;
    public boolean animations = true;
    public boolean walkBob = true;
    public boolean petFollow = true;
    public boolean trailRibbon = true;
    public java.util.List<String> todos = new java.util.ArrayList<>();
    public boolean darkMode = false;
    public int wallpaper = 0;
    public boolean clock24 = true;

    // Sound
    public float volume = 0.8f;
    public int ringtone = 0;
    public int notifySound = 0;
    public boolean keyClicks = true;
    public boolean callVoice = true;
    public boolean callScenery = true;
    public boolean recordMap = true;
    public boolean shareMap = true;
    public boolean doNotDisturb = false;

    // Notification channels: popup + sound for each
    public Map<String, Channel> channels = new LinkedHashMap<>();

    // Privacy / profile
    public boolean shareLocation = true;
    public boolean phoneInHand = true;
    public boolean showCosmetics = true;
    public boolean shareFriendList = true;
    public boolean tellFriendsDeath = true;
    public boolean showPlaces = true;
    public String badges = "";
    public String customTune = "7,-1,9,-1,11,9,7,-1,4,-1,7,-1,11,-1,-1,-1";
    public int tuneInstrument = 0;
    public boolean useCustomTune = false;
    public boolean customWall = false;
    public java.util.List<String> browserBookmarks = new java.util.ArrayList<>();
    public java.util.List<String> browserHistory = new java.util.ArrayList<>();
    public int wallTop, wallBottom;
    public java.util.Map<String, Integer> gameBest = new java.util.HashMap<>();
    public int toy = -1;                // selected toy in the Toys app, -1 = none
    public boolean toyHud = true;
    public java.util.Map<String, Integer> visuals = new java.util.LinkedHashMap<>();
    public java.util.Map<String, Integer> iconColors = new java.util.HashMap<>();
    public int cosPhone, cosHat, cosBack, cosAura, cosKill, cosPet, cosTrail, cosCape, cosSticker;
    public boolean shareCoords = true;
    public boolean sharePlaytime = true;
    public boolean shareServer = true;
    public String status = "Playing";
    public String bio = "";

    // Tikitakis
    public String handle = "";
    public String tikiBio = "";
    public int clipSeconds = 15;
    public int clipFps = 10;
    public int clipQuality = 1;
    public boolean recordClips = true;
    /** Join intros: on/off, which one (-1 = a random one each time) and how loud. */
    public boolean introOn = true;
    /** 0 phone, 1 tablet, 2 laptop. */
    public int device = 0;
    public int introPick = -1;
    public float introVolume = 0.8f;
    /** Servers: play the intro before connecting, so nobody can hit you while it plays. */
    public boolean introBeforeJoin = true;
    /** Stop the intro the moment you take damage. */
    public boolean introStopHurt = true;
    /** Also play an intro when you respawn / go through a portal. */
    public boolean introOnRespawn = false;
    public boolean introOnPortal = false;
    /** Random picks only from these (names); empty = all of them. */
    public java.util.List<String> introFavs = new java.util.ArrayList<>();
    public boolean clipSounds = true;
    public java.util.List<String> tikiFollow = new java.util.ArrayList<>();

    public static final class Channel {
        public boolean popup = true, sound = true;
        public Channel() {}
    }

    public static final String[][] CHANNELS = {
            {"msg", "Messages"}, {"friend", "Friend requests"}, {"call", "Calls"},
            {"tiki", "Tikitakis"}, {"location", "Location"}, {"alert", "Alerts"}, {"system", "Phone"}};

    public static final List<String> SOUND_NAMES = List.of("Bell", "Chime", "Pling", "Flute", "Xylophone", "Bit", "Banjo", "Cow bell");
    public static final List<RegistryEntry<SoundEvent>> SOUNDS = List.of(
            SoundEvents.BLOCK_NOTE_BLOCK_BELL, SoundEvents.BLOCK_NOTE_BLOCK_CHIME, SoundEvents.BLOCK_NOTE_BLOCK_PLING,
            SoundEvents.BLOCK_NOTE_BLOCK_FLUTE, SoundEvents.BLOCK_NOTE_BLOCK_XYLOPHONE, SoundEvents.BLOCK_NOTE_BLOCK_BIT,
            SoundEvents.BLOCK_NOTE_BLOCK_BANJO, SoundEvents.BLOCK_NOTE_BLOCK_COW_BELL);

    public static final String[] WALLPAPER_NAMES = {"Sunset", "Ocean", "Forest", "Nether", "Night", "Candy"};
    public static final int[][] WALLPAPERS = {
            {0xFF2B3A78, 0xFFB0508A}, {0xFF0B486B, 0xFF3BB3C3}, {0xFF1E4D2B, 0xFF8BC34A},
            {0xFF3A0A0A, 0xFFD84315}, {0xFF0B0B1A, 0xFF3A3A6A}, {0xFFFF8FB1, 0xFF8FD3FF}};

    public static final String[] QUALITY_NAMES = {"Small", "Medium", "Large"};
    public static final int[][] QUALITY = {{160, 90}, {240, 135}, {320, 180}};

    private static Settings instance;
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    public static Settings get() {
        if (instance == null) instance = load();
        return instance;
    }

    /** Back to defaults (keeps nothing). */
    public static void reset() {
        instance = new Settings();
        for (String[] c : CHANNELS) instance.channel(c[0]);
        instance.save();
    }

    public Channel channel(String id) {
        return channels.computeIfAbsent(id, k -> new Channel());
    }

    private static Path file() {
        return MinecraftClient.getInstance().runDirectory.toPath().resolve("config").resolve("pocketphone").resolve("settings.json");
    }

    private static Settings load() {
        Settings s = null;
        try {
            if (Files.exists(file())) s = GSON.fromJson(Files.readString(file(), StandardCharsets.UTF_8), Settings.class);
        } catch (Exception e) {
            PocketPhone.LOG.warn("Couldn't read phone settings, using defaults", e);
        }
        if (s == null) s = new Settings();
        if (s.channels == null) s.channels = new LinkedHashMap<>();
        for (String[] c : CHANNELS) s.channel(c[0]);
        if (s.status == null) s.status = "";
        if (s.bio == null) s.bio = "";
        if (s.handle == null) s.handle = "";
        if (s.tikiBio == null) s.tikiBio = "";
        if (s.gameBest == null) s.gameBest = new java.util.HashMap<>();
        if (s.visuals == null) s.visuals = new java.util.LinkedHashMap<>();
        if (s.todos == null) s.todos = new java.util.ArrayList<>();
        if (s.customTune == null) s.customTune = "";
        if (s.tikiFollow == null) s.tikiFollow = new java.util.ArrayList<>();
        if (s.browserBookmarks == null) s.browserBookmarks = new java.util.ArrayList<>();
        if (s.browserHistory == null) s.browserHistory = new java.util.ArrayList<>();
        if (s.badges == null) s.badges = "";
        if (s.iconColors == null) s.iconColors = new java.util.HashMap<>();
        s.clamp();
        return s;
    }

    public void clamp() {
        scale = clamp(scale, 0.5f, 1.6f);
        sideSize = clamp(sideSize, 0.3f, 1.0f);
        autoHideSeconds = Math.max(3, Math.min(60, autoHideSeconds));
        volume = clamp(volume, 0f, 1f);
        ringtone = Math.floorMod(ringtone, SOUNDS.size());
        notifySound = Math.floorMod(notifySound, SOUNDS.size());
        wallpaper = Math.floorMod(wallpaper, WALLPAPERS.length);
        clipSeconds = Math.max(5, Math.min(30, clipSeconds));
        clipFps = Math.max(5, Math.min(20, clipFps));
        introPick = Math.max(-1, Math.min(29, introPick));
        device = Math.max(0, Math.min(2, device));
        introVolume = Math.max(0f, Math.min(1f, introVolume));
        if (introFavs == null) introFavs = new java.util.ArrayList<>();
        clipQuality = Math.floorMod(clipQuality, QUALITY.length);
        if (anchorX != -1) anchorX = clamp(anchorX, 0f, 1f);
        anchorY = clamp(anchorY, 0f, 1f);
    }

    public void save() {
        clamp();
        try {
            Files.createDirectories(file().getParent());
            Files.writeString(file(), GSON.toJson(this), StandardCharsets.UTF_8);
        } catch (Exception e) {
            PocketPhone.LOG.warn("Couldn't save phone settings", e);
        }
    }

    private static float clamp(float v, float lo, float hi) {
        return Math.max(lo, Math.min(hi, v));
    }
}
