package pl.obsifarm;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** config/obsifarm.json */
public class ObsiConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("obsifarm.json");

    /** Szablon komendy (bez /). {name} = nazwa home. */
    public String homeCommand = "home {name}";
    /** Home ustawiony tuż przed portalem. */
    public String farmHome = "farma";
    /** Home przy skrzynkach; puste = nie odkładaj, zatrzymaj się przy pełnym ekwipunku. */
    public String chestHome = "skrzynki";

    /** Odkładaj do skrzynek, gdy wolnych slotów jest tyle albo mniej. */
    public int depositWhenFreeSlots = 0;
    /** Co odkładać. */
    public List<String> depositItems = new ArrayList<>(List.of("minecraft:obsidian", "minecraft:crying_obsidian"));

    /** Kop też narożniki ramy. */
    public boolean mineCorners = true;
    /** Poniżej tego HP (2 = 1 serce): /home do farmy i stop. */
    public float minHealth = 10;
    /** Ile sekund czekać na teleport po /home. */
    public int teleportTimeoutSec = 20;
    /** Ile sekund zbierać wypadnięty obsydian. */
    public int collectSec = 6;
    /** Trzymaj shift w drugim wymiarze (nie spadniesz z krawędzi). */
    public boolean sneakOnOtherSide = true;

    // statystyki
    public long totalObsidian = 0;
    public long totalCycles = 0;

    // HUD
    public boolean hudVisible = true;
    public int hudX = -1, hudY = 4; // -1 = prawy górny róg

    public static ObsiConfig load() {
        try {
            if (Files.exists(FILE)) {
                try (Reader r = Files.newBufferedReader(FILE, StandardCharsets.UTF_8)) {
                    ObsiConfig c = GSON.fromJson(r, ObsiConfig.class);
                    if (c != null) return c;
                }
            }
        } catch (Exception e) {
            ObsiFarm.LOG.error("Nie udało się wczytać configu", e);
        }
        ObsiConfig c = new ObsiConfig();
        c.save();
        return c;
    }

    public void save() {
        try {
            Files.createDirectories(FILE.getParent());
            try (Writer w = Files.newBufferedWriter(FILE, StandardCharsets.UTF_8)) {
                GSON.toJson(this, w);
            }
        } catch (Exception e) {
            ObsiFarm.LOG.error("Nie udało się zapisać configu", e);
        }
    }

    public String cmdFor(String home) {
        return homeCommand.replace("{name}", home);
    }
}
