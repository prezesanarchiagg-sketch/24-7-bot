package dev.pocketphone.compat.mixin;

import dev.pocketphone.client.IntroPlayer;
import net.minecraft.client.render.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Hides the first-person hand while a join intro plays. */
@Mixin(GameRenderer.class)
public abstract class IntroHandMixin {
    @Inject(method = "renderHand", at = @At("HEAD"), cancellable = true)
    private void pocketphone$hand(CallbackInfo ci) {
        if (IntroPlayer.active()) ci.cancel();
    }
}
