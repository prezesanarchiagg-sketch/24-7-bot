package pl.napojhelper;

import java.time.Instant;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Planowanie trasy po paletach. Zachłannie w czasie: z aktualnej pozycji wybiera
 * paletę, którą da się zebrać najwcześniej (max z czasu dojścia i czasu odnowienia),
 * potem poprawia kolejność 2-opt dla odcinków bez czekania.
 */
public final class Route {
    private Route() {}

    public record Stop(Config.Pallet pallet, int index, double distFromPrev, long etaMs, long waitMs) {}

    public static long readyAt(Config cfg, Config.Pallet p) {
        if (p.auto && p.present) return 0;
        if (p.collectedAt <= 0) return 0;
        int sec = cfg.palletRespawnSec > 0 ? cfg.palletRespawnSec : cfg.learnedRespawnSec;
        if (sec > 0) return p.collectedAt + sec * 1000L;
        ZonedDateTime after = Instant.ofEpochMilli(p.collectedAt).atZone(Schedule.PL);
        ZonedDateTime n = Schedule.next(after, cfg.event("puszki"));
        return n == null ? Long.MAX_VALUE : n.toInstant().toEpochMilli();
    }

    private static double dist(double ax, double ay, double az, Config.Pallet p) {
        double dx = p.x + 0.5 - ax, dy = p.y + 0.5 - ay, dz = p.z + 0.5 - az;
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    private static double dist(Config.Pallet a, Config.Pallet b) {
        return dist(a.x + 0.5, a.y + 0.5, a.z + 0.5, b);
    }

    /**
     * @param maxStops ile palet jeszcze można zebrać (limit złapań w evencie)
     * @param horizonMs nie planuj palet, które będą gotowe później niż now+horizon
     */
    public static List<Stop> plan(Config cfg, String dim, double px, double py, double pz,
                                  long now, int maxStops, long horizonMs) {
        List<Integer> idx = new ArrayList<>();
        for (int i = 0; i < cfg.pallets.size(); i++) {
            Config.Pallet p = cfg.pallets.get(i);
            if (dim.equals(p.dim) && readyAt(cfg, p) <= now + horizonMs) idx.add(i);
        }
        double speed = Math.max(0.5, cfg.walkSpeed) / 1000.0; // bloki/ms
        List<Integer> order = new ArrayList<>();
        double cx = px, cy = py, cz = pz;
        long t = now;
        while (!idx.isEmpty() && order.size() < maxStops) {
            int best = -1;
            long bestT = Long.MAX_VALUE;
            for (int i : idx) {
                Config.Pallet p = cfg.pallets.get(i);
                long arrive = t + (long) (dist(cx, cy, cz, p) / speed);
                long collect = Math.max(arrive, readyAt(cfg, p));
                if (collect < bestT) { bestT = collect; best = i; }
            }
            order.add(best);
            idx.remove(Integer.valueOf(best));
            Config.Pallet p = cfg.pallets.get(best);
            cx = p.x + 0.5; cy = p.y + 0.5; cz = p.z + 0.5;
            t = bestT;
        }
        twoOpt(cfg, order, px, py, pz, now, speed);
        return materialize(cfg, order, px, py, pz, now, speed);
    }

    private static long totalTime(Config cfg, List<Integer> order, double px, double py, double pz, long now, double speed) {
        double cx = px, cy = py, cz = pz;
        long t = now;
        for (int i : order) {
            Config.Pallet p = cfg.pallets.get(i);
            t = Math.max(t + (long) (dist(cx, cy, cz, p) / speed), readyAt(cfg, p));
            cx = p.x + 0.5; cy = p.y + 0.5; cz = p.z + 0.5;
        }
        return t;
    }

    private static void twoOpt(Config cfg, List<Integer> order, double px, double py, double pz, long now, double speed) {
        if (order.size() < 3 || order.size() > 40) return;
        boolean improved = true;
        int guard = 0;
        long best = totalTime(cfg, order, px, py, pz, now, speed);
        while (improved && guard++ < 50) {
            improved = false;
            for (int i = 0; i < order.size() - 1; i++) {
                for (int k = i + 1; k < order.size(); k++) {
                    List<Integer> cand = new ArrayList<>(order.subList(0, i));
                    List<Integer> mid = new ArrayList<>(order.subList(i, k + 1));
                    java.util.Collections.reverse(mid);
                    cand.addAll(mid);
                    cand.addAll(order.subList(k + 1, order.size()));
                    long tt = totalTime(cfg, cand, px, py, pz, now, speed);
                    if (tt < best) {
                        best = tt;
                        order.clear();
                        order.addAll(cand);
                        improved = true;
                    }
                }
            }
        }
    }

    private static List<Stop> materialize(Config cfg, List<Integer> order, double px, double py, double pz, long now, double speed) {
        List<Stop> out = new ArrayList<>();
        double cx = px, cy = py, cz = pz;
        long t = now;
        Config.Pallet prev = null;
        for (int i : order) {
            Config.Pallet p = cfg.pallets.get(i);
            double d = prev == null ? dist(cx, cy, cz, p) : dist(prev, p);
            long arrive = t + (long) (d / speed);
            long collect = Math.max(arrive, readyAt(cfg, p));
            out.add(new Stop(p, i, d, collect - now, collect - arrive));
            t = collect;
            prev = p;
        }
        return out;
    }
}
