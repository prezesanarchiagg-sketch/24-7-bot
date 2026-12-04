package dev.kitsune.visuals.mixin;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.kitsune.visuals.Colors;
import dev.kitsune.visuals.VisualsConfig;
import net.minecraft.client.render.BackgroundRenderer;
import net.minecraft.client.render.Camera;
import net.minecraft.block.enums.CameraSubmersionType;
import net.minecraft.client.world.ClientWorld;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Custom fog: colour plus start/end distance, only for normal terrain fog (not water/lava/blindness). */
@Mixin(BackgroundRenderer.class)
public abstract class BackgroundRendererMixin {
    private static boolean kitsune$active(Camera camera) {
        VisualsConfig cfg = VisualsConfig.get();
        return cfg.enabled && cfg.fog.enabled && camera.getSubmersionType() == CameraSubmersionType.NONE;
    }

    private static boolean kitsune$lastActive;

    @Inject(method = "render", at = @At("TAIL"))
    private static void kitsune$clearColor(Camera camera, float tickDelta, ClientWorld world, int viewDistance, float skyDarkness, CallbackInfo ci) {
        kitsune$lastActive = kitsune$active(camera);
        if (!kitsune$lastActive) return;
        float[] c = Colors.resolve(VisualsConfig.get().fog.color, 0f);
        RenderSystem.clearColor(c[0], c[1], c[2], 0f);
    }

    @Inject(method = "applyFogColor", at = @At("TAIL"))
    private static void kitsune$fogColor(CallbackInfo ci) {
        if (!kitsune$lastActive) return;
        float[] c = Colors.resolve(VisualsConfig.get().fog.color, 0f);
        RenderSystem.setShaderFogColor(c[0], c[1], c[2]);
    }

    @Inject(method = "applyFog", at = @At("TAIL"))
    private static void kitsune$fogDistance(Camera camera, BackgroundRenderer.FogType fogType, float viewDistance, boolean thickFog, float tickDelta, CallbackInfo ci) {
        if (fogType != BackgroundRenderer.FogType.FOG_TERRAIN || !kitsune$active(camera)) return;
        VisualsConfig.Fog f = VisualsConfig.get().fog;
        float start = Math.max(0f, Math.min(f.start, f.end - 0.01f));
        RenderSystem.setShaderFogStart(viewDistance * start);
        RenderSystem.setShaderFogEnd(viewDistance * Math.max(0.02f, f.end));
    }
}
