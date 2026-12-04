package dev.kitsune.visuals;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class KitsuneVisuals implements ClientModInitializer {
    public static final Logger LOG = LoggerFactory.getLogger("kitsune-visuals");

    private static KeyBinding emoteKey;
    private static KeyBinding toggleKey;
    private static int reloadTimer;

    @Override
    public void onInitializeClient() {
        VisualsConfig.reloadIfChanged();

        emoteKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.kitsune-visuals.emotes", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_B, "category.kitsune-visuals"));
        toggleKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.kitsune-visuals.toggle", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_K, "category.kitsune-visuals"));

        ClientTickEvents.END_CLIENT_TICK.register(KitsuneVisuals::tick);
        WorldRenderEvents.AFTER_ENTITIES.register(WorldEffects::render);
        HudRenderCallback.EVENT.register((ctx, counter) -> HeatOverlay.render(ctx, counter.getTickDelta(true)));
        AttackEntityCallback.EVENT.register((player, world, hand, entity, hit) -> {
            if (world.isClient && player == MinecraftClient.getInstance().player) CombatEffects.onAttack(entity);
            return ActionResult.PASS;
        });
        LOG.info("Kitsune Visuals ready (config: {})", VisualsConfig.path());
    }

    private static void tick(MinecraftClient mc) {
        if (++reloadTimer >= 20) {
            reloadTimer = 0;
            VisualsConfig.reloadIfChanged();
        }
        while (emoteKey.wasPressed()) {
            if (mc.currentScreen == null && VisualsConfig.get().emotes.enabled) mc.setScreen(new EmoteScreen());
        }
        while (toggleKey.wasPressed()) {
            VisualsConfig cfg = VisualsConfig.get();
            cfg.enabled = !cfg.enabled;
            if (mc.player != null) {
                mc.player.sendMessage(Text.literal("Kitsune Visuals " + (cfg.enabled ? "on" : "off")), true);
            }
        }
        WorldEffects.tick(mc);
        CombatEffects.tick(mc);
        Emotes.tick(mc);
    }
}
