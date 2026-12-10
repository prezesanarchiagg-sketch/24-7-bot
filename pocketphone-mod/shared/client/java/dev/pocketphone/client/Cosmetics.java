package dev.pocketphone.client;

import dev.pocketphone.compat.Compat;
import dev.pocketphone.net.CosmeticPayloads;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.ActionResult;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Cosmetics: phone designs, things you wear (hats, wings), auras around you and effects when you kill something.
 * Everyone with Pocket Phone sees yours. Your look is a short code; it reaches friends by hidden /msg, everyone
 * on the server when the server has the mod, and anyone else once they see you take your phone out.
 */
public final class Cosmetics {
    private Cosmetics() {}

    /** badge: the badge code that unlocks it (' ' = free). */
    public record Item(String id, String name, String desc, int color, char badge) {
        public Item(String id, String name, String desc, int color) { this(id, name, desc, color, ' '); }
        public boolean unlocked() { return badge == ' ' || Badges.has(badge); }
    }

    public static final List<Item> PHONES = List.of(
            new Item("classic", "Classic", "Black glass", 0xFF2A2A30),
            new Item("arctic", "Arctic", "Clean white", 0xFFF2F2F5),
            new Item("gold", "Gold", "Shiny gold that gleams", 0xFFE6B84A),
            new Item("rose", "Rose", "Pink metal", 0xFFF4B6C6),
            new Item("ocean", "Ocean", "Deep blue waves", 0xFF1565C0),
            new Item("neon", "Neon", "Colours that cycle", 0xFF00E5FF),
            new Item("creeper", "Creeper", "Sssss…", 0xFF4CAF50),
            new Item("galaxy", "Galaxy", "Twinkling stars", 0xFF3A1F6E));
    public static final List<Item> HATS = List.of(
            new Item("none", "None", "Nothing on your head", 0xFF8E8E93),
            new Item("crown", "Crown", "Gold with glowing gems", 0xFFFFC83D),
            new Item("halo", "Halo", "A glowing ring that floats", 0xFFFFF0A0),
            new Item("horns", "Devil horns", "Red and pointy", 0xFFB02020),
            new Item("tophat", "Top hat", "Very fancy", 0xFF26262A),
            new Item("catears", "Cat ears", "They twitch", 0xFFFF9EC4),
            new Item("headphones", "Headphones", "RGB lights", 0xFF7C4DFF),
            new Item("party", "Party hat", "With a pom-pom", 0xFFFF4081),
            new Item("witch", "Witch hat", "Bent and pointy", 0xFF4A148C),
            new Item("viking", "Viking helmet", "Earn: Hunter badge", 0xFF9E9E9E, 'h'),
            new Item("flowers", "Flower crown", "Fresh flowers", 0xFFFFB3D1),
            new Item("bunny", "Bunny ears", "One of them flops", 0xFFFFA4C4),
            new Item("astronaut", "Space helmet", "Glass bubble and antenna", 0xFF80D8FF),
            new Item("chef", "Chef hat", "Big and puffy", 0xFFFAFAFA),
            new Item("pirate", "Pirate hat", "Skull and bones", 0xFF1E1E22),
            new Item("wizard", "Wizard hat", "Twinkling stars", 0xFF283593),
            new Item("santa", "Santa hat", "Ho ho ho", 0xFFD32F2F),
            new Item("cowboy", "Cowboy hat", "Yeehaw", 0xFF8D5A2B),
            new Item("frog", "Frog hat", "It blinks at people", 0xFF66BB6A));
    public static final List<Item> BACKS = List.of(
            new Item("none", "None", "Nothing on your back", 0xFF8E8E93),
            new Item("angel", "Angel wings", "White feathers that flap", 0xFFF4F4FF),
            new Item("demon", "Demon wings", "Dark and leathery", 0xFF7A1020),
            new Item("butterfly", "Butterfly wings", "Glowing colours", 0xFFFF6EC7),
            new Item("jetpack", "Jetpack", "With real flames", 0xFF8A8F99),
            new Item("dragon", "Dragon wings", "Big scaly wings", 0xFF2E7D32),
            new Item("fairy", "Fairy wings", "See-through and sparkly", 0xFF80DEEA),
            new Item("phoenix", "Phoenix wings", "Earn: Slayer badge", 0xFFFF6D00, 'H'),
            new Item("bat", "Bat wings", "Purple glowing veins", 0xFF4A2A6A),
            new Item("mech", "Mech wings", "Metal blades that open", 0xFF00E5FF),
            new Item("ice", "Ice wings", "Shimmering crystals", 0xFFB3E5FC),
            new Item("shell", "Turtle shell", "Slow and steady", 0xFF558B2F),
            new Item("backpack", "Adventure pack", "With a lantern", 0xFF8D6E63),
            new Item("sword", "Sword on back", "Enchanted glint", 0xFF4DD0E1));
    public static final List<Item> PETS = List.of(
            new Item("none", "None", "No pet", 0xFF8E8E93),
            new Item("fox", "Fox kit", "A tiny orange friend", 0xFFFF8A3D),
            new Item("slime", "Slime buddy", "Bouncy and green", 0xFF7CCB5B),
            new Item("bee", "Bumble", "Buzzes around you", 0xFFFFC107),
            new Item("ghost", "Ghost", "Spooky but friendly", 0xFFECEFF1),
            new Item("robot", "Robo drone", "Beeps and blinks", 0xFF90A4AE),
            new Item("dragon", "Baby dragon", "Earn: Diamond hands badge", 0xFF7E57C2, 'd'),
            new Item("penguin", "Penguin", "Waddles in the air", 0xFF263238),
            new Item("axolotl", "Axolotl", "Wiggly pink gills", 0xFFF8A5C2),
            new Item("cat", "Cat", "Glowing green eyes", 0xFF9E9E9E),
            new Item("ufo", "Mini UFO", "Spinning lights and a beam", 0xFFB0BEC5),
            new Item("jelly", "Jellyfish", "Glows and drifts", 0xFFE040FB),
            new Item("duck", "Duckling", "Bobs along", 0xFFFFEB3B));
    public static final List<Item> TRAILS = List.of(
            new Item("none", "None", "No trail", 0xFF8E8E93),
            new Item("sparkle", "Sparkles", "Glittery footsteps", 0xFFFFF59D),
            new Item("flame", "Fire steps", "Leave flames behind", 0xFFFF7043),
            new Item("notes", "Music notes", "Walk to the beat", 0xFF66BB6A),
            new Item("hearts", "Hearts", "Love everywhere", 0xFFFF4F8B),
            new Item("bubbles", "Bubbles", "Pop pop pop", 0xFF4FC3F7),
            new Item("soul", "Soul fire", "Blue flames", 0xFF4DD0E1),
            new Item("rainbow", "Rainbow", "Earn: Explorer badge", 0xFFFFEB3B, 'e'),
            new Item("glow", "Glow dust", "Glowing specks", 0xFF64FFDA),
            new Item("magic", "Magic", "Purple sparkles", 0xFFAB47BC),
            new Item("petals", "Petals", "Pink petals drift down", 0xFFF8BBD0));
    public static final List<Item> CAPES = List.of(
            new Item("none", "None", "No cape", 0xFF8E8E93),
            new Item("red", "Hero", "Classic red", 0xFFD32F2F),
            new Item("creeper", "Creeper", "Green with a face", 0xFF4CAF50),
            new Item("flame", "Blaze", "Fiery and glowing", 0xFFFF6D00),
            new Item("rainbow", "Rainbow", "Colours that flow", 0xFFFFEB3B),
            new Item("ender", "Ender", "Purple sparkles", 0xFF6A1B9A),
            new Item("galaxy", "Galaxy", "Earn: Pilot badge", 0xFF311B92, 'p'),
            new Item("royal", "Royal", "Earn: Veteran badge", 0xFF7B1FA2, 'V'),
            new Item("ocean", "Ocean", "Waves that roll", 0xFF1E88E5),
            new Item("checker", "Checkers", "Black and white", 0xFF111111),
            new Item("lava", "Lava", "Glowing and bubbling", 0xFFFF5722),
            new Item("forest", "Forest", "Leafy greens", 0xFF388E3C),
            new Item("sunset", "Sunset", "Orange into purple", 0xFFFFB74D));
    public static final List<Item> STICKERS = List.of(
            new Item("none", "None", "Plain back", 0xFF8E8E93),
            new Item("heart", "Heart", "On the back of your phone", 0xFFE6283C),
            new Item("star", "Star", "On the back of your phone", 0xFFFFD228),
            new Item("creeper", "Creeper", "On the back of your phone", 0xFF50BE46),
            new Item("diamond", "Diamond", "On the back of your phone", 0xFF50DCE6),
            new Item("smile", "Smiley", "On the back of your phone", 0xFFFFD228),
            new Item("skull", "Skull", "On the back of your phone", 0xFFFAFAFA),
            new Item("flame", "Flame", "On the back of your phone", 0xFFFF8C1E),
            new Item("rainbow", "Rainbow", "On the back of your phone", 0xFF3C78F0));
    public static final List<Item> AURAS = List.of(
            new Item("none", "None", "No aura", 0xFF8E8E93),
            new Item("flame", "Flame ring", "Fire circles your feet", 0xFFFF7A1A),
            new Item("galaxy", "Galaxy", "Stars orbit around you", 0xFFB388FF),
            new Item("hearts", "Hearts", "Floating love", 0xFFFF4F8B),
            new Item("electric", "Electric", "Crackling energy", 0xFF40C4FF),
            new Item("rainbow", "Rainbow", "Spinning rainbow rings", 0xFFFFEB3B),
            new Item("shadow", "Shadow", "Dark smoke rises", 0xFF4A148C),
            new Item("snow", "Snow cloud", "Your own little snowfall", 0xFFE3F2FD));
    public static final List<Item> KILLS = List.of(
            new Item("none", "None", "No kill effect", 0xFF8E8E93),
            new Item("lightning", "Lightning", "A bolt strikes them", 0xFFFFF59D),
            new Item("fireworks", "Fireworks", "Colourful explosion", 0xFFFF5252),
            new Item("souls", "Soul swirl", "Their soul spirals away", 0xFF4DD0E1),
            new Item("hearts", "Hearts", "A burst of hearts", 0xFFFF4F8B),
            new Item("totem", "Totem", "Green and gold sparkles", 0xFF9CCC65),
            new Item("ender", "Ender rift", "Sucked into the void", 0xFF9C27B0),
            new Item("confetti", "Confetti", "A party where they fell", 0xFFFF4081),
            new Item("ghost", "Ghost", "A ghost floats up", 0xFFECEFF1));

    /** One player's choices, as list indexes. */
    public record Look(int phone, int hat, int back, int aura, int kill, int pet, int trail, int cape, int sticker) {
        public static final Look NONE = new Look(0, 0, 0, 0, 0, 0, 0, 0, 0);

        /** "1.phone.hat.back.aura.kill.pet.trail.cape.sticker" (older phones read the first five and ignore the rest). */
        public String encode() {
            return "1." + phone + "." + hat + "." + back + "." + aura + "." + kill + "." + pet + "." + trail + "." + cape + "." + sticker;
        }

        public static Look decode(String s) {
            try {
                String[] p = s.trim().split("\\.");
                if (p.length < 6 || !p[0].equals("1")) return NONE;
                return new Look(clamp(p[1], PHONES), clamp(p[2], HATS), clamp(p[3], BACKS), clamp(p[4], AURAS), clamp(p[5], KILLS),
                        p.length > 6 ? clamp(p[6], PETS) : 0, p.length > 7 ? clamp(p[7], TRAILS) : 0,
                        p.length > 8 ? clamp(p[8], CAPES) : 0, p.length > 9 ? clamp(p[9], STICKERS) : 0);
            } catch (RuntimeException e) {
                return NONE;
            }
        }

        private static int clamp(String v, List<Item> list) {
            int i = Integer.parseInt(v);
            return i < 0 || i >= list.size() ? 0 : i;
        }
    }

    private static final Map<UUID, Look> others = new ConcurrentHashMap<>();
    private static final Set<UUID> sentTo = new HashSet<>();
    private static final Set<UUID> asked = new HashSet<>();
    private static final Map<UUID, Long> replied = new HashMap<>();
    private static boolean pending = true;
    private static long changedAt, lastWhisper, lastAsk;

    public static Look mine() {
        Settings st = Settings.get();
        return new Look(idx(st.cosPhone, PHONES), idx(st.cosHat, HATS), idx(st.cosBack, BACKS), idx(st.cosAura, AURAS), idx(st.cosKill, KILLS),
                idx(st.cosPet, PETS), idx(st.cosTrail, TRAILS), idx(st.cosCape, CAPES), idx(st.cosSticker, STICKERS));
    }

    /** Locked items (badge not earned yet) count as none. */
    private static int idx(int i, List<Item> l) {
        return i < 0 || i >= l.size() || !l.get(i).unlocked() ? 0 : i;
    }

    public static boolean isMe(UUID id) {
        MinecraftClient mc = MinecraftClient.getInstance();
        return id != null && (id.equals(ClientPhone.me) || (mc.player != null && id.equals(mc.player.getUuid())));
    }

    /** What this player is wearing (as far as we know). */
    public static Look of(UUID id) {
        if (id == null) return Look.NONE;
        if (isMe(id)) return mine();
        if (!Settings.get().showCosmetics) return Look.NONE;
        return others.getOrDefault(id, Look.NONE);
    }

    /** Call after changing a choice in the app. */
    public static void changed() {
        Settings.get().save();
        pending = true;
        changedAt = System.currentTimeMillis();
    }

    public static void reset() {
        others.clear();
        sentTo.clear();
        asked.clear();
        replied.clear();
        pending = true;
        changedAt = 0;
    }

    public static boolean serverMode() {
        return MinecraftClient.getInstance().getNetworkHandler() != null && ClientPlayNetworking.canSend(CosmeticPayloads.Set.ID);
    }

    // ------------------------------------------------------------------ network

    public static void onWhisper(UUID from, String name, String code, String text) {
        if ("cos".equals(code)) others.put(from, Look.decode(text));
        else if ("emote".equals(code)) Emotes.onRemote(from, text);
        else if ("cos?".equals(code)) {
            long now = System.currentTimeMillis();
            Long last = replied.get(from);
            if (last != null && now - last < 15_000) return;
            replied.put(from, now);
            ClientPhone.whisperTo(name, "[Phone*cos] " + mine().encode());
            sentTo.add(from);
        }
    }

    public static void onPayload(CosmeticPayloads.One p) {
        if (isMe(p.player())) return;
        if (p.code().startsWith("E")) Emotes.onRemote(p.player(), p.code().substring(1));
        else others.put(p.player(), Look.decode(p.code()));
    }

    // ------------------------------------------------------------------ every tick

    private static long lastAttackTime;
    private static int lastAttackId = -1;
    private static final LinkedHashSet<Integer> deadSeen = new LinkedHashSet<>();

    public static void init() {
        AttackEntityCallback.EVENT.register((player, world, hand, entity, hit) -> {
            if (player instanceof ClientPlayerEntity) {
                lastAttackId = entity.getId();
                lastAttackTime = System.currentTimeMillis();
            }
            return ActionResult.PASS;
        });
    }

    public static void tick(MinecraftClient mc) {
        if (mc.player == null || mc.world == null || mc.getNetworkHandler() == null) return;
        long now = System.currentTimeMillis();
        Look me = mine();
        // tell people what we're wearing
        if (pending && now - changedAt > 1200) {
            pending = false;
            sentTo.clear();
            if (serverMode()) ClientPlayNetworking.send(new CosmeticPayloads.Set(me.encode()));
        }
        boolean interesting = !me.equals(Look.NONE) || changedAt > 0;
        if (ClientPhone.synced && interesting && now - lastWhisper > 700) {
            for (ClientPhone.Friend f : ClientPhone.friends) {
                if (f.online && !sentTo.contains(f.uuid)) {
                    sentTo.add(f.uuid);
                    lastWhisper = now;
                    ClientPhone.whisperTo(f.name, "[Phone*cos] " + me.encode());
                    break;
                }
            }
        }
        // ask strangers who take their phone out (we know they have the mod then)
        if (!serverMode() && Settings.get().showCosmetics && now - lastAsk > 2000) {
            for (PlayerEntity p : mc.world.getPlayers()) {
                UUID id = p.getUuid();
                if (p == mc.player || others.containsKey(id) || asked.contains(id) || !Compat.phoneOut(p)) continue;
                asked.add(id);
                lastAsk = now;
                ClientPhone.whisperTo(p.getName().getString(), "[Phone*cos?] wants to see your phone style");
                break;
            }
        }
        CosmeticFx.tickRunning(mc);
        if (mc.isPaused()) return;
        // auras and jetpack flames
        for (PlayerEntity p : mc.world.getPlayers()) {
            if (p.isInvisible() || p.isSpectator() || p.squaredDistanceTo(mc.player) > 48 * 48) continue;
            Look l = of(p.getUuid());
            if (l.aura() > 0) CosmeticFx.auraParticles(mc, p, AURAS.get(l.aura()).id());
            String backId = BACKS.get(l.back()).id();
            if (backId.equals("jetpack")) CosmeticFx.jetpackParticles(mc, p);
            if (l.back() > 0) CosmeticFx.backParticles(mc, p, backId);
            if (l.hat() > 0) CosmeticFx.headParticles(mc, p, HATS.get(l.hat()).id());
            if (l.trail() > 0) CosmeticFx.trail(mc, p, TRAILS.get(l.trail()).id());
        }
        checkKills(mc, now);
    }

    private static void checkKills(MinecraftClient mc, long now) {
        for (Entity e : mc.world.getEntities()) {
            if (!(e instanceof LivingEntity le) || !le.isDead() || e == mc.player) continue;
            if (e.squaredDistanceTo(mc.player) > 64 * 64 || !deadSeen.add(e.getId())) continue;
            if (deadSeen.size() > 600) deadSeen.remove(deadSeen.iterator().next());
            PlayerEntity killer = killerOf(mc, le, now);
            if (killer == null) continue;
            Look l = of(killer.getUuid());
            if (l.kill() > 0) CosmeticFx.kill(mc, KILLS.get(l.kill()).id(), le.getX(), le.getY(), le.getZ(), le.getHeight());
        }
    }

    /** Who most likely killed it: us if we just hit it, otherwise the nearby player looking at it and swinging. */
    private static PlayerEntity killerOf(MinecraftClient mc, LivingEntity victim, long now) {
        if (victim.getId() == lastAttackId && now - lastAttackTime < 4000) return mc.player;
        PlayerEntity best = null;
        double bestScore = 0.55;
        Vec3d target = Compat.pos(victim).add(0, victim.getHeight() / 2, 0);
        for (PlayerEntity p : mc.world.getPlayers()) {
            if (p == victim || p == mc.player) continue;
            double d = p.getEyePos().distanceTo(target);
            if (d > 7) continue;
            double dot = p.getRotationVec(1f).dotProduct(target.subtract(p.getEyePos()).normalize());
            double score = dot - d * 0.03 + (p.handSwinging ? 0.3 : 0);
            if (score > bestScore) { bestScore = score; best = p; }
        }
        return best;
    }

    /** Shows your kill effect in front of you, just for you. */
    public static void preview(String kill) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null) return;
        Vec3d look = mc.player.getRotationVec(1f);
        Vec3d at = Compat.pos(mc.player).add(look.x * 4, 0, look.z * 4);
        CosmeticFx.kill(mc, kill, at.x, at.y, at.z, 1.8f);
    }

    /** We know this player has Pocket Phone (we've seen their look). */
    public static boolean knows(UUID id) { return others.containsKey(id); }

    public static List<String> known() {
        List<String> out = new ArrayList<>();
        others.forEach((k, v) -> out.add(k + "=" + v.encode()));
        return out;
    }

    /** What a badge unlocks, or null. */
    public static String unlockText(char badge) {
        for (List<Item> l : List.of(HATS, BACKS, PETS, TRAILS, CAPES)) for (Item i : l) if (i.badge() == badge) return i.name();
        return null;
    }
}
