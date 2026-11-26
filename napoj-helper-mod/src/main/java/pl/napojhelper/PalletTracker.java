package pl.napojhelper;

import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import net.minecraft.entity.decoration.DisplayEntity;
import net.minecraft.registry.Registries;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * Palety na serwerze to entity (np. block_display / item_display / armor stand z nazwą).
 * Co pół sekundy skanuje entity w świecie, rozpoznaje palety i sam zapisuje ich pozycje.
 * Kiedy entity znika (ktoś ją zebrał/zniszczył), startuje odliczanie; kiedy wraca —
 * mod mierzy prawdziwy czas odnowienia i uczy się go.
 */
public final class PalletTracker {
    private PalletTracker() {}

    /** Paleta uznana za zniknięta tylko, jeśli gracz jest bliżej niż to (entity są wtedy na pewno załadowane). */
    private static final double TRACK_RANGE = 40;
    private static final double MERGE_DIST = 2.5;

    public record Seen(Entity entity, String signature, String text, double dist) {}

    /** Opis entity do rozpoznawania: typ + blok/item + nazwa/tekst. */
    public static String signature(Entity e) {
        StringBuilder sb = new StringBuilder(Registries.ENTITY_TYPE.getId(e.getType()).toString());
        if (e instanceof DisplayEntity.BlockDisplayEntity bd && bd.getData() != null) {
            sb.append('|').append(Registries.BLOCK.getId(bd.getData().blockState().getBlock()));
        } else if (e instanceof DisplayEntity.ItemDisplayEntity id && id.getData() != null) {
            sb.append('|').append(Registries.ITEM.getId(id.getData().itemStack().getItem()));
        }
        return sb.toString();
    }

    public static String text(Entity e) {
        String t = "";
        if (e.hasCustomName() && e.getCustomName() != null) t = e.getCustomName().getString();
        if (e instanceof DisplayEntity.TextDisplayEntity td && td.getData() != null && td.getData().text() != null) {
            t = (t + " " + td.getData().text().getString()).trim();
        }
        return ScoreboardReader.clean(t);
    }

    public static boolean isPallet(Config cfg, Entity e) {
        String sig = signature(e);
        if (cfg.palletSignatures.contains(sig)) return true;
        String hay = (sig + " " + text(e)).toLowerCase(Locale.ROOT);
        for (String kw : cfg.palletMatch) {
            if (!kw.isBlank() && hay.contains(kw.toLowerCase(Locale.ROOT))) return true;
        }
        return false;
    }

    public static List<Seen> scanNearby(MinecraftClient mc, double radius) {
        List<Seen> out = new ArrayList<>();
        if (mc.world == null || mc.player == null) return out;
        for (Entity e : mc.world.getEntities()) {
            if (e == mc.player) continue;
            double d = e.distanceTo(mc.player);
            if (d <= radius) out.add(new Seen(e, signature(e), text(e), d));
        }
        out.sort(Comparator.comparingDouble(Seen::dist));
        return out;
    }

    public static void tick(MinecraftClient mc) {
        Config cfg = NapojHelper.cfg;
        if (!cfg.palletAutoDetect || mc.world == null || mc.player == null) return;
        String dim = NapojHelper.dim(mc);
        long now = System.currentTimeMillis();
        boolean changed = false;

        for (Entity e : mc.world.getEntities()) {
            if (e == mc.player || !isPallet(cfg, e)) continue;
            Vec3d pos = e.getEntityPos();
            Config.Pallet hit = null;
            for (Config.Pallet p : cfg.pallets) {
                if (!p.dim.equals(dim)) continue;
                double dx = p.x + 0.5 - pos.x, dy = p.y - pos.y, dz = p.z + 0.5 - pos.z;
                if (dx * dx + dy * dy + dz * dz <= MERGE_DIST * MERGE_DIST) { hit = p; break; }
            }
            if (hit == null) {
                hit = new Config.Pallet("Paleta " + (cfg.pallets.size() + 1), dim,
                        (int) Math.floor(pos.x), (int) Math.floor(pos.y), (int) Math.floor(pos.z));
                hit.auto = true;
                cfg.pallets.add(hit);
                changed = true;
            }
            if (!hit.present && hit.collectedAt > 0) {
                // wróciła — zmierz czas odnowienia
                int sec = (int) ((now - hit.collectedAt) / 1000);
                if (sec > 5 && sec < 3 * 3600) {
                    cfg.learnedRespawnSec = cfg.learnedRespawnSec == 0 ? sec : (cfg.learnedRespawnSec * 2 + sec) / 3;
                }
                hit.collectedAt = 0;
                changed = true;
            }
            hit.present = true;
            hit.lastSeen = now;
        }

        // palety blisko gracza, których entity zniknęło = zebrane / zniszczone
        for (Config.Pallet p : cfg.pallets) {
            if (!p.auto || !p.dim.equals(dim)) continue;
            double dx = p.x + 0.5 - mc.player.getX(), dz = p.z + 0.5 - mc.player.getZ();
            boolean inRange = dx * dx + dz * dz < TRACK_RANGE * TRACK_RANGE;
            if (p.lastSeen != now) {
                if (p.present && inRange) {
                    p.present = false;
                    p.collectedAt = now;
                    changed = true;
                } else if (!inRange && p.present) {
                    // poza zasięgiem — nie wiemy, zostaw jak było
                }
            }
        }
        if (changed) cfg.markDirty();
    }

    public static String scanReport(MinecraftClient mc) {
        List<Seen> seen = scanNearby(mc, 16);
        if (seen.isEmpty()) return "Brak entity w promieniu 16 bloków.";
        StringBuilder sb = new StringBuilder("§6Entity w pobliżu (§fnr, dystans, typ, nazwa§6):");
        int n = 0;
        for (Seen s : seen) {
            if (++n > 12) break;
            boolean pal = isPallet(NapojHelper.cfg, s.entity());
            sb.append("\n").append(pal ? "§a" : "§7").append(n).append(". ").append((int) s.dist()).append("m §f")
              .append(s.signature()).append(s.text().isEmpty() ? "" : " §e\"" + s.text() + "\"").append(pal ? " §a← paleta" : "");
        }
        sb.append("\n§7Jeśli paleta nie jest zielona: §f/napoj skanuj ucz <nr>");
        return sb.toString();
    }

    public static String learn(MinecraftClient mc, int nr) {
        List<Seen> seen = scanNearby(mc, 16);
        if (nr < 1 || nr > Math.min(12, seen.size())) return "Nie ma entity nr " + nr + ". Wpisz najpierw /napoj skanuj";
        String sig = seen.get(nr - 1).signature();
        Config cfg = NapojHelper.cfg;
        if (!cfg.palletSignatures.contains(sig)) cfg.palletSignatures.add(sig);
        cfg.palletAutoDetect = true;
        cfg.save();
        return "§aNauczone: §f" + sig + "§a — wszystkie takie entity będą liczone jako palety.";
    }
}
