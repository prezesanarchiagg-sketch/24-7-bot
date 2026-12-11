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
                        .then(CommandManager.literal("list").executes(c -> list(c.getSource())))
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

    private static int list(ServerCommandSource src) {
        src.sendFeedback(() -> Text.literal("Kits (" + Kits.all().size() + "): ").formatted(Formatting.GOLD), false);
        String army = null;
        for (Kits.Kit k : Kits.all()) {
            String a = k.army == null || k.army.isEmpty() ? "Characters" : k.army;
            if (!a.equals(army)) { army = a; String fa = a; src.sendFeedback(() -> Text.literal(" " + fa).formatted(Formatting.YELLOW), false); }
            src.sendFeedback(() -> Text.literal("  /kit " + k.id).formatted(Formatting.AQUA).append(Text.literal(" · " + k.name).formatted(Formatting.GRAY)), false);
        }
        return Kits.all().size();
    }

    private static int give(CommandContext<ServerCommandSource> c, Collection<ServerPlayerEntity> players, boolean forOthers) {
        ServerCommandSource src = c.getSource();
        String id = StringArgumentType.getString(c, "kit");
        Kits.Kit kit = Kits.get(id);
        if (kit == null) { src.sendError(Text.literal("No kit called \"" + id + "\". Try /kit list")); return 0; }
        if (!forOthers && !Kits.settings().everyoneCanUse && !Compat.isOp(src)) { src.sendError(Text.literal("Only operators can take kits on this server")); return 0; }
        int cd = Kits.settings().cooldownSeconds;
        for (ServerPlayerEntity p : players) {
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
