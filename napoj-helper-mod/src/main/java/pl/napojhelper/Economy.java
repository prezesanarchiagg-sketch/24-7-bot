package pl.napojhelper;

import java.time.ZonedDateTime;

/** Kalkulator: budżet w zł -> kody -> napoje, cele "na co mnie stać", najlepsze godziny wejścia. */
public final class Economy {
    private Economy() {}

    /** Boss TOP1 wg regulaminu. */
    public static final int BOSS_TOP1 = 64, BOSS_TOP2 = 48, BOSS_TOP3 = 32;

    public static String budgetReport(Config cfg, double zl) {
        int codes = (int) Math.floor(zl / cfg.canPricePln + 1e-9);
        int minutes = codes * cfg.sessionMinutes;
        int perCodeCans = cfg.maxCatchesPerEvent; // 1 event z puszkami na 30 min
        int maxCans = codes * perCodeCans;
        int maxBoss = codes * BOSS_TOP1;
        double perDrinkBest = codes == 0 ? 0 : (codes * cfg.canPricePln) / (maxCans + maxBoss);
        double perDrinkCans = codes == 0 ? 0 : (codes * cfg.canPricePln) / Math.max(1, maxCans);
        StringBuilder sb = new StringBuilder();
        sb.append("§6Budżet ").append(String.format("%.2f", zl)).append(" zł")
          .append(" §f→ §e").append(codes).append(" puszek§f = §e").append(minutes / 60).append("h ").append(minutes % 60).append("min");
        sb.append("\n§fPuszki (max ").append(perCodeCans).append("/kod): §a0–").append(maxCans);
        sb.append("\n§fBoss (tylko TOP3: ").append(BOSS_TOP1).append("/").append(BOSS_TOP2).append("/").append(BOSS_TOP3).append("): §a0–").append(maxBoss);
        sb.append("\n§fSufit razem: §a").append(maxCans + maxBoss);
        sb.append("\n§7Koszt napoju: ").append(String.format("%.3f", perDrinkBest)).append(" zł (sufit) / ")
          .append(String.format("%.3f", perDrinkCans)).append(" zł (same puszki, max)");
        sb.append("\n§7Jeśli na rynku napój jest tańszy niż to — taniej kupić niż farmić.");
        if (!cfg.targets.isEmpty()) {
            int total = cfg.drinks + maxCans;
            sb.append("\n§fPo wydaniu budżetu (bez bossa, max puszek): ").append(total).append(" napojów");
            for (Config.Target t : cfg.targets) {
                sb.append("\n ").append(total >= t.price ? "§a✔ " : "§c✘ ").append(t.name).append(" (").append(t.price).append(")");
            }
        }
        return sb.toString();
    }

    public static String affordReport(Config cfg) {
        if (cfg.targets.isEmpty()) return "Brak celów. Dodaj: /napoj cel dodaj <cena w napojach> <nazwa>";
        StringBuilder sb = new StringBuilder("§6Masz " + cfg.drinks + " napojów:");
        for (Config.Target t : cfg.targets) {
            if (cfg.drinks >= t.price) {
                sb.append("\n§a✔ ").append(t.name).append(" (").append(t.price).append(") ×").append(cfg.drinks / t.price);
            } else {
                int missing = t.price - cfg.drinks;
                int codes = (int) Math.ceil(missing / (double) cfg.maxCatchesPerEvent);
                sb.append("\n§c✘ ").append(t.name).append(" (").append(t.price).append(") brakuje ").append(missing)
                  .append(" ≈ min. ").append(codes).append(" kod(ów) / ").append(String.format("%.2f", codes * cfg.canPricePln)).append(" zł bez bossa");
            }
        }
        return sb.toString();
    }

    /** Najlepsze momenty na wpisanie kodu: tak, by 30 min objęło event z puszkami i bossa. */
    public static String planReport(Config cfg) {
        StringBuilder sb = new StringBuilder("§6Najlepsze okna na wejście (30 min = puszki + boss):");
        ZonedDateTime t = Schedule.now();
        int found = 0;
        for (int guard = 0; guard < 200 && found < 6; guard++) {
            ZonedDateTime can = Schedule.next(t, cfg.canMinutes, cfg.canFrom, cfg.canTo);
            if (can == null) break;
            ZonedDateTime enter = can.minusMinutes(3);
            ZonedDateTime end = enter.plusMinutes(cfg.sessionMinutes);
            ZonedDateTime boss = Schedule.next(enter, cfg.bossMinutes, cfg.bossFrom, cfg.bossTo);
            boolean bossIn = boss != null && boss.isBefore(end);
            sb.append("\n§e").append(enter.format(NapojHelper.HM)).append("§f wejdź → puszki ").append(can.format(NapojHelper.HM));
            if (bossIn) sb.append(", boss ").append(boss.format(NapojHelper.HM));
            else sb.append(" §7(bez bossa)");
            sb.append("§f, koniec ").append(end.format(NapojHelper.HM));
            t = can;
            found++;
        }
        sb.append("\n§7Wpisz kod + zdjęcie zawleczki z zapasem — nie wiadomo, od kiedy liczy się 30 min.");
        return sb.toString();
    }
}
