package pl.obsifarm;

import com.mojang.brigadier.arguments.FloatArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.block.Blocks;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.client.util.InputUtil;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.List;

import static net.fabricmc.fabric.api.client.command.v2.ClientCommandManager.argument;
import static net.fabricmc.fabric.api.client.command.v2.ClientCommandManager.literal;

public class ObsiFarm implements ClientModInitializer {
    public static final String MOD_ID = "obsifarm";
    public static final Logger LOG = LoggerFactory.getLogger(MOD_ID);
    public static ObsiConfig cfg;
    public static final Bot bot = new Bot();
    private static KeyBinding toggle;

    @Override
    public void onInitializeClient() {
        cfg = ObsiConfig.load();
        KeyBinding.Category cat = KeyBinding.Category.create(Identifier.of(MOD_ID, "main"));
        toggle = KeyBindingHelper.registerKeyBinding(new KeyBinding("key.obsifarm.toggle", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_K, cat));

        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            while (toggle.wasPressed()) {
                if (bot.running()) bot.stop(mc, "wyłączone klawiszem");
                else bot.start(mc);
            }
            bot.tick(mc);
        });
        ClientPlayConnectionEvents.DISCONNECT.register((h, mc) -> bot.stop(mc, null));
        HudElementRegistry.attachElementBefore(VanillaHudElements.CHAT, Identifier.of(MOD_ID, "hud"), ObsiFarm::hud);
        ClientCommandRegistrationCallback.EVENT.register((d, ra) -> commands(d));
    }

    private static void hud(DrawContext ctx, RenderTickCounter t) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null || !cfg.hudVisible || mc.options.hudHidden) return;
        TextRenderer tr = mc.textRenderer;
        List<String> lines = new ArrayList<>();
        List<Integer> colors = new ArrayList<>();
        lines.add("ObsiFarm: " + bot.status(mc)); colors.add(bot.running() ? 0xFF55FF55 : 0xFFAAAAAA);
        int obs = Bot.count(mc, Blocks.OBSIDIAN.asItem());
        lines.add("Obsydian w eq: " + obs + " · wolne sloty: " + Bot.freeSlots(mc)); colors.add(0xFFDDAAFF);
        if (bot.running() && bot.sessionStart > 0) {
            double h = (System.currentTimeMillis() - bot.sessionStart) / 3_600_000.0;
            long rate = h > 0.01 ? Math.round(bot.sessionObsidian / h) : 0;
            lines.add("Sesja: +" + bot.sessionObsidian + " · ~" + rate + "/h"); colors.add(0xFFFFFFFF);
        }
        lines.add("Razem: " + cfg.totalObsidian + " · cykle " + cfg.totalCycles); colors.add(0xFFAAAAAA);
        if (!bot.lastMessage.isEmpty()) { lines.add(bot.lastMessage); colors.add(0xFF888888); }
        lines.add("K = start/stop"); colors.add(0xFF666666);

        int w = 0;
        for (String l : lines) w = Math.max(w, tr.getWidth(l));
        int x = cfg.hudX < 0 ? mc.getWindow().getScaledWidth() - w - 6 : cfg.hudX;
        int y = cfg.hudY;
        ctx.fill(x - 3, y - 3, x + w + 3, y + lines.size() * 10 + 1, 0x90000000);
        ctx.fill(x - 3, y - 3, x - 1, y + lines.size() * 10 + 1, 0xFF7A3FBF);
        for (int i = 0; i < lines.size(); i++) ctx.drawTextWithShadow(tr, lines.get(i), x, y + i * 10, colors.get(i));
    }

    private static int ok(CommandContext<FabricClientCommandSource> c, String m) {
        c.getSource().sendFeedback(Text.literal(m));
        return 1;
    }

    private static void commands(com.mojang.brigadier.CommandDispatcher<FabricClientCommandSource> d) {
        d.register(literal("obsi")
            .executes(c -> ok(c, HELP))
            .then(literal("start").executes(c -> { bot.start(MinecraftClient.getInstance()); return 1; }))
            .then(literal("stop").executes(c -> { bot.stop(MinecraftClient.getInstance(), "komenda"); return 1; }))
            .then(literal("status").executes(c -> ok(c, "§5Stan: §f" + bot.status(MinecraftClient.getInstance())
                    + "\n§5Home farmy: §f/" + cfg.cmdFor(cfg.farmHome) + "\n§5Home skrzynek: §f" + (cfg.chestHome.isBlank() ? "(brak)" : "/" + cfg.cmdFor(cfg.chestHome))
                    + "\n§5Odkładam gdy wolnych slotów ≤ §f" + cfg.depositWhenFreeSlots + "\n§5Itemy: §f" + cfg.depositItems
                    + "\n§5Min HP: §f" + cfg.minHealth + "  §5Narożniki: §f" + (cfg.mineCorners ? "tak" : "nie"))))
            .then(literal("home").then(argument("nazwa", StringArgumentType.greedyString()).executes(c -> {
                cfg.farmHome = StringArgumentType.getString(c, "nazwa"); cfg.save();
                return ok(c, "Home farmy: /" + cfg.cmdFor(cfg.farmHome));
            })))
            .then(literal("skrzynki")
                .then(literal("off").executes(c -> { cfg.chestHome = ""; cfg.save(); return ok(c, "Bez skrzynek — przy pełnym eq bot się zatrzyma."); }))
                .then(argument("nazwa", StringArgumentType.greedyString()).executes(c -> {
                    cfg.chestHome = StringArgumentType.getString(c, "nazwa"); cfg.save();
                    return ok(c, "Home skrzynek: /" + cfg.cmdFor(cfg.chestHome));
                })))
            .then(literal("komenda").then(argument("szablon", StringArgumentType.greedyString()).executes(c -> {
                String s = StringArgumentType.getString(c, "szablon");
                if (s.startsWith("/")) s = s.substring(1);
                if (!s.contains("{name}")) return ok(c, "Szablon musi mieć {name}, np. home {name}");
                cfg.homeCommand = s; cfg.save();
                return ok(c, "Komenda home: /" + s);
            })))
            .then(literal("wolne").then(argument("sloty", IntegerArgumentType.integer(0, 36)).executes(c -> {
                cfg.depositWhenFreeSlots = IntegerArgumentType.getInteger(c, "sloty"); cfg.save();
                return ok(c, "Odkładam, gdy wolnych slotów ≤ " + cfg.depositWhenFreeSlots);
            })))
            .then(literal("hp").then(argument("min", FloatArgumentType.floatArg(1, 20)).executes(c -> {
                cfg.minHealth = FloatArgumentType.getFloat(c, "min"); cfg.save();
                return ok(c, "Stop poniżej " + cfg.minHealth + " HP");
            })))
            .then(literal("narozniki").executes(c -> { cfg.mineCorners = !cfg.mineCorners; cfg.save(); return ok(c, "Narożniki: " + (cfg.mineCorners ? "kopię" : "pomijam")); }))
            .then(literal("item")
                .then(literal("dodaj").then(argument("id", StringArgumentType.greedyString()).executes(c -> {
                    String id = StringArgumentType.getString(c, "id"); if (!id.contains(":")) id = "minecraft:" + id;
                    if (!cfg.depositItems.contains(id)) cfg.depositItems.add(id); cfg.save();
                    return ok(c, "Odkładam: " + cfg.depositItems);
                })))
                .then(literal("usun").then(argument("id", StringArgumentType.greedyString()).executes(c -> {
                    String id = StringArgumentType.getString(c, "id"); if (!id.contains(":")) id = "minecraft:" + id;
                    cfg.depositItems.remove(id); cfg.save();
                    return ok(c, "Odkładam: " + cfg.depositItems);
                }))))
            .then(literal("hud").executes(c -> { cfg.hudVisible = !cfg.hudVisible; cfg.save(); return ok(c, "HUD: " + (cfg.hudVisible ? "on" : "off")); }))
            .then(literal("reset").executes(c -> { cfg.totalObsidian = 0; cfg.totalCycles = 0; cfg.save(); return ok(c, "Statystyki wyzerowane."); }))
        );
    }

    private static final String HELP = String.join("\n",
        "§5=== ObsiFarm ===",
        "§fUstaw /sethome tuż przed portalem i przy skrzynkach, potem:",
        "§7/obsi home <nazwa>        §fhome przed portalem",
        "§7/obsi skrzynki <nazwa|off> §fhome przy skrzynkach",
        "§7/obsi start | stop | status   §e(albo klawisz K)",
        "§7/obsi komenda home {name}  §fjak wygląda komenda home na serwerze",
        "§7/obsi wolne <sloty>  /obsi hp <min>  /obsi narozniki",
        "§7/obsi item dodaj|usun <id>  /obsi hud  /obsi reset",
        "§fPotrzebny kilof diamentowy/netherytowy na pasku. Stop: K, mało HP albo śmierć.");
}
