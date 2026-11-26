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
        /** wykryta automatycznie z entity */
        public boolean auto;
        /** epoch millis, kiedy entity palety było ostatnio widziane */
        public transient long lastSeen;
        public transient boolean present;
        public Pallet() {}
        public Pallet(String name, String dim, int x, int y, int z) {
            this.name = name; this.dim = dim; this.x = x; this.y = y; this.z = z;
        }
    }

    /** Jeden event na serwerze — karta w HUD. */
    public static class EventDef {
        public String id;
        public String name;
        /** id itemu na ikonę, np. minecraft:honey_bottle */
        public String icon = "minecraft:clock";
        /** kolor ARGB paska karty */
        public int color = 0xFF55FFFF;
        public String desc = "";
        public String reward = "";
        /** minuty w godzinie, kiedy startuje; puste = godziny nieznane */
        public List<Integer> minutes = new ArrayList<>();
        public String from = "08:00";
        public String to = "23:59";
        /** ile minut trwa (do pokazania „TRWA”) */
        public int durationMin = 5;
        /** słowo na scoreboardzie, które oznacza, że event trwa */
        public String sbKeyword = "";
        public boolean show = true;
        public EventDef() {}
        public EventDef(String id, String name, String icon, int color, String desc, String reward,
                        List<Integer> minutes, String from, String to, int durationMin, String sbKeyword) {
            this.id = id; this.name = name; this.icon = icon; this.color = color; this.desc = desc; this.reward = reward;
            this.minutes = new ArrayList<>(minutes); this.from = from; this.to = to; this.durationMin = durationMin; this.sbKeyword = sbKeyword;
        }
    }

    public static class Target {
        public String name;
        public int price;
        public Target() {}
        public Target(String name, int price) { this.name = name; this.price = price; }
    }

    // --- eventy (karty w HUD). Godziny w czasie polskim. ---
    public List<EventDef> events = new ArrayList<>(List.of(
        new EventDef("puszki", "Łapanie puszek", "minecraft:honey_bottle", 0xFF55FFFF,
            "Na mapie pojawiają się puszki — klikaj je.", "1 puszka = 1 napój · max 20 · 4 naraz",
            List.of(15, 45), "08:15", "23:45", 5, "puszk"),
        new EventDef("boss", "Miniboss", "minecraft:wither_skeleton_skull", 0xFFFF5555,
            "Bij bossa — liczy się liczba uderzeń.", "TOP 3: 64 / 48 / 32 napoje",
            List.of(0, 30), "08:30", "23:30", 5, "boss"),
        new EventDef("druzyny", "Event drużynowy", "minecraft:barrel", 0xFFFFAA00,
            "Drużyny zbierają punkty: niszcz palety, moby i graczy.", "mob 1 pkt · paleta 5 pkt · gracz 10 pkt",
            List.of(), "08:00", "23:59", 10, "druzyn"),
        new EventDef("event4", "Event 4", "minecraft:clock", 0xFF55FF55,
            "Uzupełnij: /napoj event event4 ...", "", List.of(), "08:00", "23:59", 5, ""),
        new EventDef("event5", "Event 5", "minecraft:clock", 0xFFFF55FF,
            "Uzupełnij: /napoj event event5 ...", "", List.of(), "08:00", "23:59", 5, "")
    ));

    // --- wykrywanie palet (entity) ---
    /** słowa w nazwie / typie / bloku entity, które oznaczają paletę */
    public List<String> palletMatch = new ArrayList<>(List.of("palet", "pallet"));
    /** dokładne sygnatury nauczone z /napoj skanuj ucz <nr> */
    public List<String> palletSignatures = new ArrayList<>();
    public boolean palletAutoDetect = true;
    /** średni zmierzony czas odnowienia palety (sek), 0 = jeszcze nie zmierzony */
    public int learnedRespawnSec = 0;

    // --- HUD: wygląd ---
    public double hudScale = 1.0;
    public int hudBgAlpha = 0x90;
    public boolean hudCompact = false;
    public boolean showClock = true;
    public boolean showEvents = true;
    public boolean showSession = true;
    public boolean showDrinks = true;
    public boolean showLlama = true;
    public boolean showRoute = true;
    /** pokazuj eventy bez znanych godzin (gdy nie trwają) */
    public boolean showUnknownEvents = false;
    /** rozwijaj opis tylko najbliższego eventu */
    public boolean expandOnlyNext = true;

    public EventDef event(String id) {
        for (EventDef e : events) if (e.id.equalsIgnoreCase(id)) return e;
        return null;
    }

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
