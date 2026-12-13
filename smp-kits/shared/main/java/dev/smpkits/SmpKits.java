package dev.smpkits;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import dev.smpkits.compat.Compat;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.command.argument.EntityArgumentType;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * /kit gives character and army kits: armour with trims and enchantments, weapons, and shields with banner
 * patterns. The kits live in config/smpkits/kits.json so a server can change them without a new jar.
 */
public final class SmpKits implements ModInitializer {
    public static final Logger LOG = LoggerFactory.getLogger("SMP Kits");
    private static final Map<UUID, Long> lastUse = new HashMap<>();
    private static int testTicks;

    @Override
    public void onInitialize() {
        Kits.load();
        Compat.onUse(Strikes::onUse);
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents.END_SERVER_TICK.register(Strikes::tick);
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents.END_SERVER_TICK.register(SpearSwap::tick);
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, env) -> StrikeCommand.register(dispatcher));
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, env) -> dispatcher.register(
                CommandManager.literal("spearswap")
                        .executes(c -> spearSwap(c.getSource(), null))
                        .then(CommandManager.literal("on").executes(c -> spearSwap(c.getSource(), true)))
                        .then(CommandManager.literal("off").executes(c -> spearSwap(c.getSource(), false)))));
        if (System.getProperty("smpkits.striketest") != null) StrikeTest.register();
        String test = System.getProperty("smpkits.test");
        if (test != null) {
            // Developer test only: gives each listed kit to the first player and logs what the items carry.
            net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents.END_SERVER_TICK.register(server -> {
                if (++testTicks != 200 || server.getPlayerManager().getPlayerList().isEmpty()) return;
                ServerPlayerEntity p = server.getPlayerManager().getPlayerList().get(0);
                for (String id : test.split(",")) {
                    Kits.Kit k = Kits.get(id);
                    if (k == null) { LOG.info("KITTEST {} missing", id); continue; }
                    for (Kits.Item it : k.items) {
                        try { LOG.info("KITTEST {} {}", id, KitGiver.build(p, it).getComponents()); }
                        catch (RuntimeException e) { LOG.info("KITTEST {} {} FAILED {}", id, it.item, e.getMessage()); }
                    }
                }
                KitGiver.give(p, Kits.get(test.split(",")[0]));
                LOG.info("KITTEST gave {}", test.split(",")[0]);
            });
        }
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, env) -> dispatcher.register(
                CommandManager.literal("kit")
                        .executes(c -> list(c.getSource()))
                        .then(CommandManager.literal("list").executes(c -> list(c.getSource()))
                                .then(CommandManager.argument("filter", StringArgumentType.greedyString())
                                        .suggests((c, b) -> {
                                            java.util.Set<String> seen = new java.util.LinkedHashSet<>();
                                            for (Kits.Kit k : Kits.all()) { seen.add(Kits.seasonOf(k)); seen.add(Kits.armyOf(k)); }
                                            for (String s : seen) if (s.toLowerCase().startsWith(b.getRemainingLowerCase())) b.suggest(s);
                                            return b.buildFuture();
                                        })
                                        .executes(c -> list(c.getSource(), StringArgumentType.getString(c, "filter")))))
                        .then(CommandManager.literal("reload").requires(Compat::isOp).executes(c -> {
                            Kits.load();
                            c.getSource().sendFeedback(() -> Text.literal("Reloaded " + Kits.all().size() + " kits").formatted(Formatting.GREEN), true);
                            return 1;
                        }))
                        .then(CommandManager.argument("kit", StringArgumentType.word())
                                .suggests((c, b) -> {
                                    for (Kits.Kit k : Kits.all()) if (k.id.startsWith(b.getRemainingLowerCase())) b.suggest(k.id, Text.literal(k.name));
                                    return b.buildFuture();
                                })
                                .executes(c -> give(c, List.of(c.getSource().getPlayerOrThrow()), false))
                                .then(CommandManager.argument("players", EntityArgumentType.players()).requires(Compat::isOp)
                                        .executes(c -> give(c, EntityArgumentType.getPlayers(c, "players"), true))))));
    }

    private static int spearSwap(ServerCommandSource src, Boolean value) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        ServerPlayerEntity p = src.getPlayerOrThrow();
        if (!Compat.HAS_SPEARS) { src.sendError(Text.literal("Spear swap needs Minecraft 1.21.11 or newer (spears don't exist in this version)")); return 0; }
        if (!Kits.settings().spearSwapAllowed) { src.sendError(Text.literal("Spear swap mode is turned off on this server")); return 0; }
        boolean v = value == null ? !SpearSwap.isOn(p) : value;
        SpearSwap.set(p, v);
        src.sendFeedback(() -> Text.literal("Spear swap mode " + (v ? "ON: jab with a spear and you switch to your mace (falling) or sword/axe for the next hit, then back" : "OFF")).formatted(v ? Formatting.GREEN : Formatting.GRAY), false);
        return 1;
    }

    private static int list(ServerCommandSource src) { return list(src, null); }

    /** Lists kits under season and army headings; a filter keeps kits whose season, army, id or name contains it. */
    private static int list(ServerCommandSource src, String filter) {
        String f = filter == null ? null : filter.trim().toLowerCase();
        List<Kits.Kit> shown = new java.util.ArrayList<>();
        for (Kits.Kit k : Kits.all()) {
            if (f == null || f.isEmpty() || (Kits.seasonOf(k) + "|" + Kits.armyOf(k) + "|" + k.id + "|" + k.name).toLowerCase().contains(f)) shown.add(k);
        }
        if (shown.isEmpty()) { src.sendError(Text.literal("No kits match \"" + filter + "\"")); return 0; }
        src.sendFeedback(() -> Text.literal("Kits (" + shown.size() + ")" + (f == null ? " · /kit list <season or army> to narrow it" : "")).formatted(Formatting.GOLD), false);
        String season = null, army = null;
        for (Kits.Kit k : shown) {
            String s = Kits.seasonOf(k), a = Kits.armyOf(k);
            if (!s.equals(season)) { season = s; army = null; src.sendFeedback(() -> Text.literal("== " + s + " ==").formatted(Formatting.GOLD, Formatting.BOLD), false); }
            if (!a.equals(army)) { army = a; src.sendFeedback(() -> Text.literal(" " + a).formatted(Formatting.YELLOW), false); }
            src.sendFeedback(() -> Text.literal("  /kit " + k.id).formatted(Formatting.AQUA).append(Text.literal(" · " + k.name).formatted(Formatting.GRAY)), false);
        }
        return shown.size();
    }

    private static int give(CommandContext<ServerCommandSource> c, Collection<ServerPlayerEntity> players, boolean forOthers) {
        ServerCommandSource src = c.getSource();
        String id = StringArgumentType.getString(c, "kit");
        Kits.Kit kit = Kits.get(id);
        if (kit == null) { src.sendError(Text.literal("No kit called \"" + id + "\". Try /kit list")); return 0; }
        if (!forOthers && !Kits.settings().everyoneCanUse && !Compat.isOp(src)) { src.sendError(Text.literal("Only operators can take kits on this server")); return 0; }
        int cd = Kits.settings().cooldownSeconds;
        for (ServerPlayerEntity p : players) {
            if (!forOthers && KitGiver.hasStrikes(kit) && !Kits.settings().everyoneCanGetStrikes && !Compat.isOp(src)) {
            src.sendError(Text.literal("The " + kit.name + " kit has orbital strikes: only operators can take it"));
            return 0;
        }
        if (!forOthers && cd > 0 && !Compat.isOp(src)) {
                long left = lastUse.getOrDefault(p.getUuid(), 0L) + cd * 1000L - System.currentTimeMillis();
                if (left > 0) { src.sendError(Text.literal("Wait " + (left / 1000 + 1) + "s before the next kit")); return 0; }
                lastUse.put(p.getUuid(), System.currentTimeMillis());
            }
            int n = KitGiver.give(p, kit);
            p.sendMessage(Text.literal("You got the " + kit.name + " kit (" + n + " items)").formatted(Formatting.GREEN), false);
        }
        if (forOthers) src.sendFeedback(() -> Text.literal("Gave " + kit.name + " to " + players.size() + " player(s)"), true);
        return players.size();
    }
}
