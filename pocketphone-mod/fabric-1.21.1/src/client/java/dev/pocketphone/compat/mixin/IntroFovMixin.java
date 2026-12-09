package dev.pocketphone.compat.mixin;

import dev.pocketphone.client.IntroPlayer;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Zooms during join intros. */
@Mixin(GameRenderer.class)
public abstract class IntroFovMixin {
    @Inject(method = "getFov", at = @At("RETURN"), cancellable = true)
    private void pocketphone$fov(Camera camera, float tickDelta, boolean changingFov, CallbackInfoReturnable<Double> cir) {
        float k = IntroPlayer.fovScale();
        if (k != 1f) cir.setReturnValue(cir.getReturnValue() * k);
    }
}
