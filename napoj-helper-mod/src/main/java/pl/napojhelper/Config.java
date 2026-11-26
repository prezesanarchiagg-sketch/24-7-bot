package pl.napojhelper;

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

/** Wszystko zapisywane w config/napojhelper.json — można edytować ręcznie i dzielić się z kumplami. */
public class Config {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("napojhelper.json");

    public static class Pallet {
        public String name;
        public String dim;
        public int x, y, z;
        /** epoch millis, kiedy paleta zebrana ostatnio (0 = gotowa) */
        public long collectedAt;
        public Pallet() {}
        public Pallet(String name, String dim, int x, int y, int z) {
            this.name = name; this.dim = dim; this.x = x; this.y = y; this.z = z;
        }
    }

    public static class Target {
        public String name;
        public int price;
        public Target() {}
        public Target(String name, int price) { this.name = name; this.price = price; }
    }

    // --- harmonogram (czas Europe/Warsaw) — wg regulaminu, zmień jeśli serwer zmieni ---
    public List<Integer> canMinutes = new ArrayList<>(List.of(15, 45));
    public String canFrom = "08:15";
    public String canTo = "23:45";
    public List<Integer> bossMinutes = new ArrayList<>(List.of(0, 30));
    public String bossFrom = "08:30";
    public String bossTo = "23:30";

    // --- limity eventu z puszkami ---
    public int maxCatchesPerEvent = 20;
    public int maxActiveCans = 4;
    /** ile minut po starcie event z puszkami traktujemy jako "TRWA" */
    public int eventActiveMinutes = 5;
    /** ile sekund przed eventem dać alert (czat + dźwięk) */
    public int alertSeconds = 60;

    // --- palety ---
    /** Ile sekund paleta się odnawia. 0 = odnawia się na następny event z puszkami. */
    public int palletRespawnSec = 0;
    public List<Pallet> pallets = new ArrayList<>();

    // --- boss ---
    public boolean bossSet = false;
    public int bossX, bossY, bossZ;
    public String bossDim = "";

    // --- sesja ---
    public int sessionMinutes = 30;
    /** epoch millis startu sesji, 0 = brak */
    public long sessionStart = 0;

    // --- ekonomia ---
    public double canPricePln = 3.99;
    public int drinks = 0;
    public int caughtThisEvent = 0;
    public long caughtEventKey = 0;
    public List<Target> targets = new ArrayList<>();

    /** Regex wiadomości z czatu, która oznacza zdobyty napój (grupa 1 = liczba, opcjonalnie). Puste = wyłączone. */
    public String drinkChatRegex = "";

    // --- scoreboard (czytany z danych gry, pozycja na ekranie / Dawn nie ma znaczenia) ---
    public boolean sbEnabled = true;
    /** słowo w linii z liczbą napojów */
    public String sbDrinksKeyword = "napo";
    /** słowo w linii z kordami lamy */
    public String sbLlamaKeyword = "lam";
    /** gdy w linii z napojami nie ma liczby, weź wynik (czerwoną liczbę) z prawej */
    public boolean sbUseScoreValue = false;
    /** linie scoreboarda zawierające te słowa są pokazywane w HUD */
    public List<String> sbWatchKeywords = new ArrayList<>(List.of("event", "boss", "puszk", "palet", "strefa", "czas"));
    public boolean sbShowWatched = true;

    // --- HUD ---
    public boolean hudVisible = true;
    public int hudX = 4, hudY = 4;
    public int hudMaxPallets = 5;
    /** prędkość sprintu w blokach/s do szacowania czasu dojścia */
    public double walkSpeed = 5.6;

    public static Config load() {
        try {
            if (Files.exists(FILE)) {
                try (Reader r = Files.newBufferedReader(FILE, StandardCharsets.UTF_8)) {
                    Config c = GSON.fromJson(r, Config.class);
                    if (c != null) return c;
                }
            }
        } catch (Exception e) {
            NapojHelper.LOG.error("Nie udało się wczytać configu", e);
        }
        Config c = new Config();
        c.save();
        return c;
    }

    private transient boolean dirty;
    private transient long lastSave;

    /** Zapis odroczony — do zmian robionych co tick (scoreboard). */
    public void markDirty() { dirty = true; }

    public void saveIfDirty() {
        long now = System.currentTimeMillis();
        if (dirty && now - lastSave > 5000) save();
    }

    public void save() {
        dirty = false;
        lastSave = System.currentTimeMillis();
        try {
            Files.createDirectories(FILE.getParent());
            try (Writer w = Files.newBufferedWriter(FILE, StandardCharsets.UTF_8)) {
                GSON.toJson(this, w);
            }
        } catch (Exception e) {
            NapojHelper.LOG.error("Nie udało się zapisać configu", e);
        }
    }

    public static Path file() { return FILE; }
}
