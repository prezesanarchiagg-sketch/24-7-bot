package dev.kitsune.visuals.mixin;

import dev.kitsune.visuals.VisualsConfig;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Slower or faster arm swing animation for your own player (visual only). */
@Mixin(LivingEntity.class)
public abstract class LivingEntityMixin {
    @Inject(method = "getHandSwingDuration", at = @At("RETURN"), cancellable = true)
    private void kitsune$swingSpeed(CallbackInfoReturnable<Integer> cir) {
        VisualsConfig cfg = VisualsConfig.get();
        if (!cfg.enabled || !cfg.animations.enabled || cfg.animations.swingSpeed == 1f) return;
        if ((Object) this != MinecraftClient.getInstance().player) return;
        float mult = Math.max(0.25f, Math.min(4f, cfg.animations.swingSpeed));
        cir.setReturnValue(Math.max(1, Math.round(cir.getReturnValue() * mult)));
    }
}
