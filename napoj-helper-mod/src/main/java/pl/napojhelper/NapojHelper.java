package pl.napojhelper;

import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.client.util.InputUtil;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;
import java.time.format.DateTimeFormatter;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static net.fabricmc.fabric.api.client.command.v2.ClientCommandManager.argument;
import static net.fabricmc.fabric.api.client.command.v2.ClientCommandManager.literal;

public class NapojHelper implements ClientModInitializer {
    public static final String MOD_ID = "napojhelper";
    public static final Logger LOG = LoggerFactory.getLogger(MOD_ID);
    static final DateTimeFormatter HM = DateTimeFormatter.ofPattern("HH:mm");

    public static Config cfg;

    private static KeyBinding addPallet, collected, session, toggleHud, openSettings;
    private int tickCount = 0;
    private final java.util.Map<String, Long> lastAlert = new java.util.HashMap<>();
    private long lastSessionAlert = 0;
    static boolean openGui = false;
    private Pattern drinkPattern;
    private String drinkPatternSrc;

    @Override
    public void onInitializeClient() {
        cfg = Config.load();

        KeyBinding.Category cat = KeyBinding.Category.create(Identifier.of(MOD_ID, "main"));
        addPallet = KeyBindingHelper.registerKeyBinding(new KeyBinding("key.napojhelper.add_pallet", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_J, cat));
        collected = KeyBindingHelper.registerKeyBinding(new KeyBinding("key.napojhelper.collected", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_O, cat));
        session = KeyBindingHelper.registerKeyBinding(new KeyBinding("key.napojhelper.session", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_I, cat));
        openSettings = KeyBindingHelper.registerKeyBinding(new KeyBinding("key.napojhelper.settings", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_H, cat));
        toggleHud = KeyBindingHelper.registerKeyBinding(new KeyBinding("key.napojhelper.toggle_hud", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_U, cat));

        ClientTickEvents.END_CLIENT_TICK.register(this::tick);
        // pod czatem, żeby HUD nie zasłaniał wiadomości
        HudElementRegistry.attachElementBefore(VanillaHudElements.CHAT, Identifier.of(MOD_ID, "hud"), Hud::render);
        ClientReceiveMessageEvents.GAME.register((message, overlay) -> onChat(message.getString()));
        ClientCommandRegistrationCallback.EVENT.register((d, ra) -> registerCommands(d));
    }

    // ------------------------------------------------------------------ tick

    private void tick(MinecraftClient mc) {
        if (mc.player == null) return;
        while (addPallet.wasPressed()) addPalletHere(mc, null);
        while (collected.wasPressed()) markNearestCollected(mc);
        while (session.wasPressed()) toggleSession(mc);
        while (toggleHud.wasPressed()) { cfg.hudVisible = !cfg.hudVisible; cfg.save(); }
        while (openSettings.wasPressed()) openGui = true;
        if (openGui) { openGui = false; mc.setScreen(new SettingsScreen(mc.currentScreen)); }
        if (++tickCount % 10 == 0) { ScoreboardReader.tick(mc); PalletTracker.tick(mc); }
        cfg.saveIfDirty();

        ZonedDateTime now = Schedule.now();
        long nowMs = now.toInstant().toEpochMilli();

        for (Config.EventDef e : cfg.events) {
            ZonedDateTime next = Schedule.next(now, e);
            if (next == null) continue;
            long left = next.toInstant().toEpochMilli() - nowMs;
            long key = next.toInstant().toEpochMilli();
            if (left <= cfg.alertSeconds * 1000L && !Long.valueOf(key).equals(lastAlert.get(e.id))) {
                lastAlert.put(e.id, key);
                String extra = e.id.equals("boss") && cfg.bossSet ? " — idź pod spawn bossa!" : "";
                alert(mc, e.name + " startuje za " + Schedule.fmt(left / 1000) + " (" + next.format(HM) + ")" + extra);
            }
        }
        if (cfg.sessionStart > 0) {
            long left = cfg.sessionStart + cfg.sessionMinutes * 60_000L - nowMs;
            long mark = left <= 60_000 ? 1 : left <= 300_000 ? 5 : 0;
            if (mark != 0 && lastSessionAlert != mark && left > 0) {
                lastSessionAlert = mark;
                alert(mc, "Sesja: zostało " + mark + " min!");
            }
            if (left <= 0) { cfg.sessionStart = 0; lastSessionAlert = 0; cfg.save(); alert(mc, "Sesja się skończyła."); }
        }
        // reset licznika złapań na nowy event
        long ev = currentCanEventKey();
        if (ev != cfg.caughtEventKey) { cfg.caughtEventKey = ev; cfg.caughtThisEvent = 0; }
    }

    static long currentCanEventKey() {
        ZonedDateTime last = Schedule.last(Schedule.now(), cfg.event("puszki"));
        return last == null ? 0 : last.toInstant().toEpochMilli();
    }

    private static void alert(MinecraftClient mc, String msg) {
        say(mc, Formatting.GOLD + "[Napój] " + Formatting.YELLOW + msg);
        try {
            mc.getSoundManager().play(PositionedSoundInstance.ui(SoundEvents.BLOCK_NOTE_BLOCK_PLING, 1.5f));
        } catch (Throwable ignored) {}
    }

    static void say(MinecraftClient mc, String msg) {
        if (mc.player != null) mc.player.sendMessage(Text.literal(msg), false);
    }

    static String dim(MinecraftClient mc) {
        return mc.world == null ? "" : mc.world.getRegistryKey().getValue().toString();
    }

    // ------------------------------------------------------------------ akcje

    private static void addPalletHere(MinecraftClient mc, String name) {
        BlockPos pos;
        HitResult hit = mc.crosshairTarget;
        if (hit instanceof net.minecraft.util.hit.EntityHitResult ehr && name == null) {
            String sig = PalletTracker.signature(ehr.getEntity());
            if (!cfg.palletSignatures.contains(sig)) cfg.palletSignatures.add(sig);
            cfg.palletAutoDetect = true;
            cfg.save();
            say(mc, Formatting.GREEN + "Nauczone: " + sig + " — takie entity będą wykrywane jako palety.");
            return;
        }
        if (hit != null && hit.getType() == HitResult.Type.BLOCK) pos = ((BlockHitResult) hit).getBlockPos();
        else pos = mc.player.getBlockPos();
        for (Config.Pallet p : cfg.pallets) {
            if (p.x == pos.getX() && p.y == pos.getY() && p.z == pos.getZ() && p.dim.equals(dim(mc))) {
                say(mc, Formatting.RED + "Ta paleta już jest zapisana (" + p.name + ").");
                return;
            }
        }
        String n = name != null ? name : "Paleta " + (cfg.pallets.size() + 1);
        cfg.pallets.add(new Config.Pallet(n, dim(mc), pos.getX(), pos.getY(), pos.getZ()));
        cfg.save();
        say(mc, Formatting.GREEN + "Dodano " + n + " @ " + pos.getX() + " " + pos.getY() + " " + pos.getZ());
    }

    private static Config.Pallet nearest(MinecraftClient mc, double maxDist) {
        Config.Pallet best = null;
        double bd = maxDist * maxDist;
        String d = dim(mc);
        for (Config.Pallet p : cfg.pallets) {
            if (!p.dim.equals(d)) continue;
            double dx = p.x + 0.5 - mc.player.getX(), dy = p.y + 0.5 - mc.player.getY(), dz = p.z + 0.5 - mc.player.getZ();
            double dd = dx * dx + dy * dy + dz * dz;
            if (dd < bd) { bd = dd; best = p; }
        }
        return best;
    }

    private static void markNearestCollected(MinecraftClient mc) {
        Config.Pallet p = nearest(mc, 8);
        if (p == null) { say(mc, Formatting.RED + "Brak zapisanej palety w promieniu 8 bloków."); return; }
        p.collectedAt = System.currentTimeMillis();
        cfg.caughtThisEvent++;
        boolean auto = ScoreboardReader.drinks != null || (cfg.drinkChatRegex != null && !cfg.drinkChatRegex.isBlank());
        if (!auto) cfg.drinks++;
        cfg.save();
        say(mc, Formatting.AQUA + p.name + " zebrana. Złapane w tym evencie: " + cfg.caughtThisEvent + "/" + cfg.maxCatchesPerEvent);
    }

    private static void toggleSession(MinecraftClient mc) {
        if (cfg.sessionStart > 0) { cfg.sessionStart = 0; say(mc, "Timer sesji zatrzymany."); }
        else { cfg.sessionStart = System.currentTimeMillis(); say(mc, Formatting.GREEN + "Timer sesji " + cfg.sessionMinutes + " min wystartował."); }
        cfg.save();
    }

    private void onChat(String s) {
        String src = cfg.drinkChatRegex;
        if (src == null || src.isBlank()) return;
        try {
            if (!src.equals(drinkPatternSrc)) { drinkPattern = Pattern.compile(src); drinkPatternSrc = src; }
            Matcher m = drinkPattern.matcher(s);
            if (m.find()) {
                int n = 1;
                if (m.groupCount() >= 1 && m.group(1) != null) {
                    try { n = Integer.parseInt(m.group(1).replaceAll("\\D", "")); } catch (NumberFormatException ignored) {}
                }
                cfg.drinks += n;
                cfg.save();
            }
        } catch (Exception e) {
            LOG.warn("Zły regex drinkChatRegex: {}", e.getMessage());
            drinkPatternSrc = src; drinkPattern = Pattern.compile("(?!)");
        }
    }

    // ------------------------------------------------------------------ komendy

    private static int ok(CommandContext<FabricClientCommandSource> c, String msg) {
        c.getSource().sendFeedback(Text.literal(msg));
        return 1;
    }

    private static void registerCommands(com.mojang.brigadier.CommandDispatcher<FabricClientCommandSource> d) {
        d.register(literal("napoj")
            .executes(c -> ok(c, HELP))
            .then(literal("pomoc").executes(c -> ok(c, HELP)))
            .then(literal("paleta")
                .then(literal("dodaj")
                    .executes(c -> { addPalletHere(MinecraftClient.getInstance(), null); return 1; })
                    .then(argument("nazwa", StringArgumentType.greedyString())
                        .executes(c -> { addPalletHere(MinecraftClient.getInstance(), StringArgumentType.getString(c, "nazwa")); return 1; })))
                .then(literal("kordy")
                    .then(argument("x", IntegerArgumentType.integer()).then(argument("y", IntegerArgumentType.integer()).then(argument("z", IntegerArgumentType.integer())
                        .executes(c -> {
                            MinecraftClient mc = MinecraftClient.getInstance();
                            cfg.pallets.add(new Config.Pallet("Paleta " + (cfg.pallets.size() + 1), dim(mc),
                                IntegerArgumentType.getInteger(c, "x"), IntegerArgumentType.getInteger(c, "y"), IntegerArgumentType.getInteger(c, "z")));
                            cfg.save();
                            return ok(c, "Dodano paletę z kordów.");
                        })))))
                .then(literal("lista").executes(c -> {
                    StringBuilder sb = new StringBuilder("Palety (" + cfg.pallets.size() + "):");
                    long now = System.currentTimeMillis();
                    for (int i = 0; i < cfg.pallets.size(); i++) {
                        Config.Pallet p = cfg.pallets.get(i);
                        long r = Route.readyAt(cfg, p) - now;
                        sb.append("\n").append(i + 1).append(". ").append(p.name).append(" ").append(p.x).append(" ").append(p.y).append(" ").append(p.z)
                          .append(r <= 0 ? " GOTOWA" : " za " + Schedule.fmt(r / 1000));
                    }
                    return ok(c, sb.toString());
                }))
                .then(literal("usun").then(argument("nr", IntegerArgumentType.integer(1)).executes(c -> {
                    int nr = IntegerArgumentType.getInteger(c, "nr");
                    if (nr > cfg.pallets.size()) return ok(c, "Nie ma palety nr " + nr);
                    Config.Pallet p = cfg.pallets.remove(nr - 1);
                    cfg.save();
                    return ok(c, "Usunięto " + p.name);
                })))
                .then(literal("zebrana").executes(c -> { markNearestCollected(MinecraftClient.getInstance()); return 1; }))
                .then(literal("reset").executes(c -> { cfg.pallets.forEach(p -> p.collectedAt = 0); cfg.save(); return ok(c, "Wszystkie palety oznaczone jako gotowe."); }))
                .then(literal("wyczysc").executes(c -> { cfg.pallets.clear(); cfg.save(); return ok(c, "Usunięto wszystkie palety."); })))
            .then(literal("respawn").then(argument("sekundy", IntegerArgumentType.integer(0)).executes(c -> {
                cfg.palletRespawnSec = IntegerArgumentType.getInteger(c, "sekundy");
                cfg.save();
                return ok(c, cfg.palletRespawnSec == 0 ? "Palety odnawiają się na następny event z puszkami." : "Odnowienie palety: " + cfg.palletRespawnSec + " s");
            })))
            .then(literal("boss")
                .then(literal("ustaw").executes(c -> {
                    MinecraftClient mc = MinecraftClient.getInstance();
                    BlockPos b = mc.player.getBlockPos();
                    cfg.bossSet = true; cfg.bossX = b.getX(); cfg.bossY = b.getY(); cfg.bossZ = b.getZ(); cfg.bossDim = dim(mc);
                    cfg.save();
                    return ok(c, "Spawn bossa ustawiony: " + b.getX() + " " + b.getY() + " " + b.getZ());
                }))
                .then(literal("usun").executes(c -> { cfg.bossSet = false; cfg.save(); return ok(c, "Usunięto spawn bossa."); })))
            .then(literal("sesja")
                .then(literal("start").executes(c -> { cfg.sessionStart = System.currentTimeMillis(); cfg.save(); return ok(c, "Sesja wystartowała (" + cfg.sessionMinutes + " min)."); }))
                .then(literal("stop").executes(c -> { cfg.sessionStart = 0; cfg.save(); return ok(c, "Sesja zatrzymana."); }))
                .then(literal("zostalo").then(argument("minuty", IntegerArgumentType.integer(1, 600)).executes(c -> {
                    int m = IntegerArgumentType.getInteger(c, "minuty");
                    cfg.sessionStart = System.currentTimeMillis() - (cfg.sessionMinutes - m) * 60_000L;
                    cfg.save();
                    return ok(c, "Ustawiono: zostało " + m + " min.");
                }))))
            .then(literal("zlapane").then(argument("n", IntegerArgumentType.integer(0)).executes(c -> {
                cfg.caughtThisEvent = IntegerArgumentType.getInteger(c, "n"); cfg.save();
                return ok(c, "Złapane w tym evencie: " + cfg.caughtThisEvent + "/" + cfg.maxCatchesPerEvent);
            })))
            .then(literal("napoje")
                .then(argument("ile", IntegerArgumentType.integer(0)).executes(c -> {
                    cfg.drinks = IntegerArgumentType.getInteger(c, "ile"); cfg.save();
                    return ok(c, "Masz " + cfg.drinks + " napojów.");
                }))
                .then(literal("dodaj").then(argument("ile", IntegerArgumentType.integer()).executes(c -> {
                    cfg.drinks += IntegerArgumentType.getInteger(c, "ile"); cfg.save();
                    return ok(c, "Masz " + cfg.drinks + " napojów.");
                }))))
            .then(literal("cel")
                .then(literal("dodaj").then(argument("cena", IntegerArgumentType.integer(1)).then(argument("nazwa", StringArgumentType.greedyString()).executes(c -> {
                    cfg.targets.add(new Config.Target(StringArgumentType.getString(c, "nazwa"), IntegerArgumentType.getInteger(c, "cena")));
                    cfg.targets.sort((a, b) -> Integer.compare(a.price, b.price));
                    cfg.save();
                    return ok(c, "Dodano cel.");
                }))))
                .then(literal("usun").then(argument("nazwa", StringArgumentType.greedyString()).executes(c -> {
                    String n = StringArgumentType.getString(c, "nazwa");
                    boolean r = cfg.targets.removeIf(t -> t.name.equalsIgnoreCase(n));
                    cfg.save();
                    return ok(c, r ? "Usunięto." : "Nie ma takiego celu.");
                }))))
            .then(literal("stac").executes(c -> ok(c, Economy.affordReport(cfg))))
            .then(literal("budzet").then(argument("zl", DoubleArgumentType.doubleArg(0)).executes(c ->
                ok(c, Economy.budgetReport(cfg, DoubleArgumentType.getDouble(c, "zl"))))))
            .then(literal("cenapuszki").then(argument("zl", DoubleArgumentType.doubleArg(0.01)).executes(c -> {
                cfg.canPricePln = DoubleArgumentType.getDouble(c, "zl"); cfg.save();
                return ok(c, "Cena puszki: " + cfg.canPricePln + " zł");
            })))
            .then(literal("plan").executes(c -> ok(c, Economy.planReport(cfg))))
            .then(literal("trasa").executes(c -> ok(c, Hud.routeReport())))
            .then(literal("regex").then(argument("wzor", StringArgumentType.greedyString()).executes(c -> {
                String w = StringArgumentType.getString(c, "wzor");
                cfg.drinkChatRegex = w.equals("off") ? "" : w; cfg.save();
                return ok(c, cfg.drinkChatRegex.isEmpty() ? "Liczenie z czatu wyłączone." : "Regex ustawiony: " + cfg.drinkChatRegex);
            })))
            .then(literal("hud")
                .executes(c -> { cfg.hudVisible = !cfg.hudVisible; cfg.save(); return ok(c, "HUD: " + (cfg.hudVisible ? "on" : "off")); })
                .then(argument("x", IntegerArgumentType.integer(0)).then(argument("y", IntegerArgumentType.integer(0)).executes(c -> {
                    cfg.hudX = IntegerArgumentType.getInteger(c, "x"); cfg.hudY = IntegerArgumentType.getInteger(c, "y"); cfg.save();
                    return ok(c, "HUD przesunięty.");
                }))))
            .then(literal("sb")
                .executes(c -> ok(c, ScoreboardReader.dump()))
                .then(literal("on").executes(c -> { cfg.sbEnabled = true; cfg.save(); return ok(c, "Czytanie scoreboarda: on"); }))
                .then(literal("off").executes(c -> { cfg.sbEnabled = false; ScoreboardReader.drinks = null; ScoreboardReader.llamaFound = false; cfg.save(); return ok(c, "Czytanie scoreboarda: off"); }))
                .then(literal("napoje").then(argument("slowo", StringArgumentType.greedyString()).executes(c -> {
                    cfg.sbDrinksKeyword = StringArgumentType.getString(c, "slowo"); cfg.save();
                    return ok(c, "Napoje szukam w linii ze słowem: " + cfg.sbDrinksKeyword);
                })))
                .then(literal("lama").then(argument("slowo", StringArgumentType.greedyString()).executes(c -> {
                    cfg.sbLlamaKeyword = StringArgumentType.getString(c, "slowo"); cfg.save();
                    return ok(c, "Lamę szukam w linii ze słowem: " + cfg.sbLlamaKeyword);
                })))
                .then(literal("wynik").executes(c -> {
                    cfg.sbUseScoreValue = !cfg.sbUseScoreValue; cfg.save();
                    return ok(c, "Liczba z prawej strony (wynik) jako napoje: " + (cfg.sbUseScoreValue ? "on" : "off"));
                }))
                .then(literal("obserwuj").then(argument("slowo", StringArgumentType.greedyString()).executes(c -> {
                    String w = StringArgumentType.getString(c, "slowo");
                    if (!cfg.sbWatchKeywords.remove(w)) cfg.sbWatchKeywords.add(w);
                    cfg.save();
                    return ok(c, "Obserwowane słowa: " + cfg.sbWatchKeywords);
                })))
                .then(literal("linie").executes(c -> { cfg.sbShowWatched = !cfg.sbShowWatched; cfg.save(); return ok(c, "Linie ze scoreboarda w HUD: " + (cfg.sbShowWatched ? "on" : "off")); })))
            .then(literal("gui").executes(c -> { openGui = true; return 1; }))
            .then(literal("skanuj")
                .executes(c -> ok(c, PalletTracker.scanReport(MinecraftClient.getInstance())))
                .then(literal("ucz").then(argument("nr", IntegerArgumentType.integer(1)).executes(c ->
                    ok(c, PalletTracker.learn(MinecraftClient.getInstance(), IntegerArgumentType.getInteger(c, "nr"))))))
                .then(literal("auto").executes(c -> { cfg.palletAutoDetect = !cfg.palletAutoDetect; cfg.save(); return ok(c, "Auto-wykrywanie palet: " + (cfg.palletAutoDetect ? "on" : "off")); }))
                .then(literal("slowo").then(argument("slowo", StringArgumentType.greedyString()).executes(c -> {
                    String w = StringArgumentType.getString(c, "slowo");
                    if (!cfg.palletMatch.remove(w)) cfg.palletMatch.add(w);
                    cfg.save();
                    return ok(c, "Słowa palet: " + cfg.palletMatch);
                }))))
            .then(literal("event")
                .executes(c -> ok(c, eventsReport()))
                .then(argument("id", StringArgumentType.word())
                    .then(literal("godziny").then(argument("minuty", StringArgumentType.word()).then(argument("od", StringArgumentType.word()).then(argument("do", StringArgumentType.word()).executes(c -> {
                        Config.EventDef e = cfg.event(StringArgumentType.getString(c, "id"));
                        if (e == null) return ok(c, "Nie ma eventu. Lista: /napoj event");
                        try {
                            List<Integer> mins = new ArrayList<>();
                            for (String m : StringArgumentType.getString(c, "minuty").split(",")) if (!m.isBlank()) mins.add(Integer.parseInt(m.trim()));
                            java.time.LocalTime.parse(StringArgumentType.getString(c, "od"));
                            java.time.LocalTime.parse(StringArgumentType.getString(c, "do"));
                            e.minutes = mins; e.from = StringArgumentType.getString(c, "od"); e.to = StringArgumentType.getString(c, "do");
                        } catch (Exception ex) { return ok(c, "Format: /napoj event <id> godziny 15,45 08:15 23:45"); }
                        cfg.save();
                        return ok(c, "Ustawiono godziny " + e.name);
                    })))))
                    .then(literal("nazwa").then(argument("t", StringArgumentType.greedyString()).executes(c -> setEv(c, ev -> ev.name = StringArgumentType.getString(c, "t")))))
                    .then(literal("opis").then(argument("t", StringArgumentType.greedyString()).executes(c -> setEv(c, ev -> ev.desc = StringArgumentType.getString(c, "t")))))
                    .then(literal("nagroda").then(argument("t", StringArgumentType.greedyString()).executes(c -> setEv(c, ev -> ev.reward = StringArgumentType.getString(c, "t")))))
                    .then(literal("ikona").then(argument("t", StringArgumentType.greedyString()).executes(c -> setEv(c, ev -> ev.icon = StringArgumentType.getString(c, "t")))))
                    .then(literal("trwa").then(argument("min", IntegerArgumentType.integer(1, 600)).executes(c -> setEv(c, ev -> ev.durationMin = IntegerArgumentType.getInteger(c, "min")))))
                    .then(literal("slowo").then(argument("t", StringArgumentType.greedyString()).executes(c -> setEv(c, ev -> ev.sbKeyword = StringArgumentType.getString(c, "t")))))
                    .then(literal("pokaz").executes(c -> setEv(c, ev -> ev.show = !ev.show)))))
            .then(literal("reload").executes(c -> { cfg = Config.load(); return ok(c, "Wczytano " + Config.file()); }))
        );
    }

    private static int setEv(CommandContext<FabricClientCommandSource> c, java.util.function.Consumer<Config.EventDef> f) {
        Config.EventDef e = cfg.event(StringArgumentType.getString(c, "id"));
        if (e == null) return ok(c, "Nie ma eventu. Lista: /napoj event");
        f.accept(e);
        cfg.save();
        return ok(c, "Zapisano: " + e.name);
    }

    private static String eventsReport() {
        StringBuilder sb = new StringBuilder("§6Eventy (id — nazwa — godziny):");
        for (Config.EventDef e : cfg.events) {
            sb.append("\n§e").append(e.id).append(" §f").append(e.name).append(" §7")
              .append(e.minutes.isEmpty() ? "godziny nieznane" : "min " + e.minutes + " " + e.from + "–" + e.to)
              .append(e.show ? "" : " (ukryty)");
        }
        sb.append("\n§7/napoj event <id> godziny|nazwa|opis|nagroda|ikona|trwa|slowo|pokaz");
        return sb.toString();
    }

    private static final String HELP = String.join("\n",
        "§6=== Napoj Helper ===",
        "§eH§f – ustawienia HUD (przesuwanie, skala, co pokazywać)",
        "§eJ§f – naucz paletę (celuj w entity) / dodaj blok   §eO§f – paleta zebrana ręcznie",
        "§eI§f – start/stop timera sesji 30 min      §eU§f – pokaż/ukryj HUD",
        "§7/napoj skanuj | skanuj ucz <nr> | skanuj slowo <słowo> | skanuj auto   /napoj event   /napoj gui",
        "§7/napoj paleta dodaj [nazwa] | kordy x y z | lista | usun <nr> | reset | wyczysc",
        "§7/napoj respawn <sek>  (0 = do następnego eventu)",
        "§7/napoj boss ustaw|usun",
        "§7/napoj sesja start|stop|zostalo <min>",
        "§7/napoj napoje <ile> | napoje dodaj <ile>   /napoj zlapane <n>",
        "§7/napoj cel dodaj <cena> <nazwa> | cel usun <nazwa>   /napoj stac",
        "§7/napoj budzet <zł>   /napoj cenapuszki <zł>   /napoj plan   /napoj trasa",
        "§7/napoj sb  (pokaż scoreboard) | sb napoje <słowo> | sb lama <słowo> | sb obserwuj <słowo> | sb wynik | sb linie | sb on|off",
        "§7/napoj regex <wzór|off>   /napoj hud [x y]   /napoj reload");
}
