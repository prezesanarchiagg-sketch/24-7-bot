package pl.napojhelper;

import net.minecraft.client.MinecraftClient;
import net.minecraft.scoreboard.Scoreboard;
import net.minecraft.scoreboard.ScoreboardDisplaySlot;
import net.minecraft.scoreboard.ScoreboardEntry;
import net.minecraft.scoreboard.ScoreboardObjective;
import net.minecraft.scoreboard.Team;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Czyta scoreboard z danych gry (pakiety od serwera), a nie z ekranu. Dzięki temu działa
 * niezależnie od tego, gdzie Dawn Client albo inny mod HUD przesunął albo czy schował sidebar.
 */
public final class ScoreboardReader {
    private ScoreboardReader() {}

    private static final Pattern INT = Pattern.compile("-?\\d+");
    private static final Pattern AMOUNT = Pattern.compile("(\\d[\\d .,]*)\\s*([kKmM])?");
    private static final Pattern FORMAT_CODES = Pattern.compile("§.");

    public static String title = "";
    public static List<String> lines = List.of();
    public static long lastRead = 0;

    public static Integer drinks = null;
    public static String drinksLine = null;

    public static boolean llamaFound = false;
    public static boolean llamaHasY = false;
    public static int llamaX, llamaY, llamaZ;
    public static String llamaLine = null;
    public static long llamaSeenAt = 0;

    public static List<String> watched = List.of();

    public static void tick(MinecraftClient mc) {
        Config cfg = NapojHelper.cfg;
        if (!cfg.sbEnabled || mc.world == null || mc.player == null) return;
        Scoreboard sb = mc.world.getScoreboard();
        ScoreboardObjective obj = sidebarObjective(mc, sb);
        lastRead = System.currentTimeMillis();
        if (obj == null) {
            title = ""; lines = List.of(); drinks = null; drinksLine = null; watched = List.of();
            return;
        }
        title = clean(obj.getDisplayName().getString());
        List<ScoreboardEntry> entries = new ArrayList<>(sb.getScoreboardEntries(obj));
        entries.removeIf(ScoreboardEntry::hidden);
        // ta sama kolejność co vanilla: wynik malejąco, potem nazwa
        entries.sort(Comparator.comparingInt(ScoreboardEntry::value).reversed()
                .thenComparing(ScoreboardEntry::owner, String.CASE_INSENSITIVE_ORDER));
        List<String> out = new ArrayList<>();
        List<Integer> values = new ArrayList<>();
        for (ScoreboardEntry e : entries) {
            if (out.size() >= 15) break;
            Team team = sb.getScoreHolderTeam(e.owner());
            Text name = Team.decorateName(team, e.name());
            out.add(clean(name.getString()));
            values.add(e.value());
        }
        lines = out;
        parse(cfg, out, values);
    }

    private static ScoreboardObjective sidebarObjective(MinecraftClient mc, Scoreboard sb) {
        // jak w vanilla: najpierw sidebar koloru drużyny gracza, potem zwykły
        Team team = sb.getScoreHolderTeam(mc.player.getNameForScoreboard());
        if (team != null) {
            Formatting color = team.getColor();
            if (color != null) {
                ScoreboardDisplaySlot slot = ScoreboardDisplaySlot.fromFormatting(color);
                if (slot != null) {
                    ScoreboardObjective o = sb.getObjectiveForSlot(slot);
                    if (o != null) return o;
                }
            }
        }
        return sb.getObjectiveForSlot(ScoreboardDisplaySlot.SIDEBAR);
    }

    static String clean(String s) {
        return FORMAT_CODES.matcher(s).replaceAll("").replace(' ', ' ').trim();
    }

    private static boolean has(String line, String kw) {
        return kw != null && !kw.isBlank() && line.toLowerCase(Locale.ROOT).contains(kw.toLowerCase(Locale.ROOT));
    }

    /** Tekst za słowem kluczowym (żeby nie łapać cyfr z np. „Lama #2”). */
    private static String after(String line, String kw) {
        int i = line.toLowerCase(Locale.ROOT).indexOf(kw.toLowerCase(Locale.ROOT));
        return i < 0 ? line : line.substring(i + kw.length());
    }

    static Integer parseAmount(String s) {
        Matcher m = AMOUNT.matcher(s);
        if (!m.find()) return null;
        String num = m.group(1).trim();
        String suf = m.group(2);
        try {
            if (suf != null) {
                double d = Double.parseDouble(num.replace(" ", "").replace(',', '.'));
                return (int) Math.round(d * (suf.equalsIgnoreCase("k") ? 1_000 : 1_000_000));
            }
            String digits = num.replaceAll("[^0-9]", "");
            return digits.isEmpty() ? null : Integer.parseInt(digits);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    static List<Integer> ints(String s) {
        List<Integer> r = new ArrayList<>();
        Matcher m = INT.matcher(s);
        while (m.find()) {
            try { r.add(Integer.parseInt(m.group())); } catch (NumberFormatException ignored) {}
        }
        return r;
    }

    private static void parse(Config cfg, List<String> ls, List<Integer> values) {
        // --- napoje ---
        Integer d = null;
        String dl = null;
        for (int i = 0; i < ls.size() && d == null; i++) {
            if (!has(ls.get(i), cfg.sbDrinksKeyword)) continue;
            d = parseAmount(after(ls.get(i), cfg.sbDrinksKeyword));
            dl = ls.get(i);
            if (d == null && i + 1 < ls.size()) { d = parseAmount(ls.get(i + 1)); if (d != null) dl += " | " + ls.get(i + 1); }
            if (d == null && cfg.sbUseScoreValue) d = values.get(i);
        }
        drinks = d;
        drinksLine = dl;
        if (d != null && cfg.drinks != d) {
            cfg.drinks = d;
            cfg.markDirty();
        }

        // --- lama ---
        boolean found = false;
        for (int i = 0; i < ls.size() && !found; i++) {
            if (!has(ls.get(i), cfg.sbLlamaKeyword)) continue;
            List<Integer> n = ints(after(ls.get(i), cfg.sbLlamaKeyword));
            String src = ls.get(i);
            if (n.size() < 2 && i + 1 < ls.size()) { n = ints(ls.get(i + 1)); src += " | " + ls.get(i + 1); }
            llamaLine = src;
            if (n.size() >= 3) {
                llamaX = n.get(0); llamaY = n.get(1); llamaZ = n.get(2); llamaHasY = true; found = true;
            } else if (n.size() == 2) {
                llamaX = n.get(0); llamaZ = n.get(1); llamaHasY = false; found = true;
            }
        }
        if (found) {
            llamaFound = true;
            llamaSeenAt = System.currentTimeMillis();
        } else if (llamaFound && System.currentTimeMillis() - llamaSeenAt > 10_000) {
            llamaFound = false; // zniknęła ze scoreboarda
        }
        if (!found) {
            // linia z lamą bez kordów (np. "Lama: brak") też jest przydatna
            String raw = null;
            for (String l : ls) if (has(l, cfg.sbLlamaKeyword)) { raw = l; break; }
            if (!llamaFound) llamaLine = raw;
        }

        // --- obserwowane linie ---
        List<String> w = new ArrayList<>();
        for (String l : ls) {
            if (has(l, cfg.sbDrinksKeyword) || has(l, cfg.sbLlamaKeyword)) continue;
            for (String kw : cfg.sbWatchKeywords) {
                if (has(l, kw)) { w.add(l); break; }
            }
        }
        watched = w;
    }

    public static String dump() {
        if (lines.isEmpty()) return "Scoreboard pusty albo brak sidebara na serwerze.";
        StringBuilder sb = new StringBuilder("§6Scoreboard: §f" + title);
        for (int i = 0; i < lines.size(); i++) sb.append("\n§7").append(i + 1).append(". §f").append(lines.get(i));
        sb.append("\n§7Napoje: ").append(drinks == null ? "nie wykryto (słowo: " + NapojHelper.cfg.sbDrinksKeyword + ")" : drinks);
        sb.append("\n§7Lama: ").append(llamaFound
                ? llamaX + (llamaHasY ? " " + llamaY : "") + " " + llamaZ
                : "nie wykryto kordów (słowo: " + NapojHelper.cfg.sbLlamaKeyword + ")");
        return sb.toString();
    }
}
