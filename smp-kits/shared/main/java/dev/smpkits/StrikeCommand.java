package dev.smpkits;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import dev.smpkits.compat.Compat;
import net.minecraft.command.argument.BlockPosArgumentType;
import net.minecraft.command.argument.EntityArgumentType;
import net.minecraft.item.ItemStack;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.BlockPos;

import java.util.Collection;
import java.util.List;

/** /strike: fire orbital strikes and hand out strike items (operators only). */
final class StrikeCommand {
    private StrikeCommand() {}

    private static final SuggestionProvider<ServerCommandSource> TYPES = (c, b) -> {
        for (Strikes.Type t : Strikes.Type.values()) if (t.id.startsWith(b.getRemainingLowerCase())) b.suggest(t.id, Text.literal(t.desc));
        return b.buildFuture();
    };

    private static final SuggestionProvider<ServerCommandSource> SHULKER = (c, b) -> {
        for (String g : new String[]{"all", "classic", "custom"}) if (g.startsWith(b.getRemainingLowerCase())) b.suggest(g);
        for (Strikes.Type t : Strikes.Type.values()) if (t.id.startsWith(b.getRemainingLowerCase())) b.suggest(t.id, Text.literal(t.desc));
        return b.buildFuture();
    };

    /** Shulker boxes full of strike rods: one box for a type, or one box per type for classic, custom or all. */
    static int giveShulkers(ServerCommandSource src, Collection<ServerPlayerEntity> players, String what) {
        List<Strikes.Type> types = new java.util.ArrayList<>();
        String w = what.toLowerCase();
        for (Strikes.Type t : Strikes.Type.values())
            if (w.equals("all") || (w.equals("classic") && t.classic) || (w.equals("custom") && !t.classic)) types.add(t);
        if (types.isEmpty()) {
            Strikes.Type t = Strikes.Type.of(what);
            if (t == null) { src.sendError(Text.literal("Unknown strike \"" + what + "\": use a strike name, classic, custom or all")); return 0; }
            types.add(t);
        }
        for (ServerPlayerEntity p : players) {
            for (Strikes.Type t : types) {
                ItemStack box = Strikes.shulker(t);
                if (!p.getInventory().insertStack(box) || !box.isEmpty()) p.dropItem(box, false);
            }
            p.playerScreenHandler.sendContentUpdates();
        }
        int n = types.size();
        src.sendFeedback(() -> Text.literal("Gave " + n + " shulker box" + (n == 1 ? "" : "es") + " of orbital rods (" + n * 27 + " rods) to " + players.size() + " player(s)").formatted(Formatting.GREEN), true);
        return n;
    }

    static void register(CommandDispatcher<ServerCommandSource> d) {
        d.register(CommandManager.literal("strike").requires(Compat::isOp)
                .executes(c -> help(c.getSource()))
                .then(CommandManager.literal("shulker")
                        .then(CommandManager.argument("what", StringArgumentType.word()).suggests(SHULKER)
                                .executes(c -> giveShulkers(c.getSource(), List.of(c.getSource().getPlayerOrThrow()), StringArgumentType.getString(c, "what")))
                                .then(CommandManager.argument("players", EntityArgumentType.players())
                                        .executes(c -> giveShulkers(c.getSource(), EntityArgumentType.getPlayers(c, "players"), StringArgumentType.getString(c, "what"))))))
                .then(CommandManager.literal("give")
                        .then(CommandManager.argument("type", StringArgumentType.word()).suggests(TYPES)
                                .executes(c -> give(c, List.of(c.getSource().getPlayerOrThrow()), 1))
                                .then(CommandManager.argument("players", EntityArgumentType.players())
                                        .executes(c -> give(c, EntityArgumentType.getPlayers(c, "players"), 1))
                                        .then(CommandManager.argument("count", IntegerArgumentType.integer(1, 64))
                                                .executes(c -> give(c, EntityArgumentType.getPlayers(c, "players"), IntegerArgumentType.getInteger(c, "count")))))))
                .then(CommandManager.argument("type", StringArgumentType.word()).suggests(TYPES)
                        .executes(c -> fire(c, null))
                        .then(CommandManager.literal("at")
                                .then(CommandManager.argument("pos", BlockPosArgumentType.blockPos())
                                        .executes(c -> fire(c, BlockPosArgumentType.getBlockPos(c, "pos")))))));
    }

    private static int help(ServerCommandSource src) {
        src.sendFeedback(() -> Text.literal("Orbital strikes").formatted(Formatting.GOLD, Formatting.BOLD), false);
        for (Strikes.Type t : Strikes.Type.values())
            src.sendFeedback(() -> Text.literal("  " + t.id).formatted(t.color).append(Text.literal(" · " + t.desc).formatted(Formatting.GRAY)), false);
        src.sendFeedback(() -> Text.literal("/strike <type> · strike where you look\n/strike <type> at <x y z>\n/strike give <type> [players] [count] · strike rods (right-click to fire)\n/strike shulker <type|classic|custom|all> [players] · shulker boxes full of rods\n/kit orbital · the 5 classic rods · /kit orbital_custom · the 30 custom rods").formatted(Formatting.YELLOW), false);
        return 1;
    }

    private static Strikes.Type type(CommandContext<ServerCommandSource> c) {
        String s = StringArgumentType.getString(c, "type");
        Strikes.Type t = Strikes.Type.of(s);
        if (t == null) c.getSource().sendError(Text.literal("Unknown strike \"" + s + "\": see /strike for the list"));
        return t;
    }

    private static int fire(CommandContext<ServerCommandSource> c, BlockPos pos) throws CommandSyntaxException {
        Strikes.Type t = type(c);
        if (t == null) return 0;
        ServerCommandSource src = c.getSource();
        ServerPlayerEntity p = src.getPlayer();
        if (pos == null) {
            if (p == null) { src.sendError(Text.literal("Use /strike <type> at <x y z> from the console")); return 0; }
            pos = Strikes.aim(p);
            if (pos == null) { src.sendError(Text.literal("No target: look at a block (up to 320 blocks away)")); return 0; }
        }
        Strikes.launch(src.getWorld(), p, t, pos);
        return 1;
    }

    private static int give(CommandContext<ServerCommandSource> c, Collection<ServerPlayerEntity> players, int count) {
        Strikes.Type t = type(c);
        if (t == null) return 0;
        for (ServerPlayerEntity p : players) {
            ItemStack st = Strikes.stack(t, count);
            if (!p.getInventory().insertStack(st) || !st.isEmpty()) p.dropItem(st, false);
            p.playerScreenHandler.sendContentUpdates();
        }
        c.getSource().sendFeedback(() -> Text.literal("Gave " + count + " Orbital " + t.title + " to " + players.size() + " player(s)"), true);
        return players.size();
    }
}
