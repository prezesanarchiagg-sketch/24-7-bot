package dev.pocketphone.compat.mixin;

import dev.pocketphone.client.IntroPlayer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.hud.InGameHud;
import net.minecraft.client.render.RenderTickCounter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** During a join intro the normal HUD is hidden and the intro's own effects are drawn instead. */
@Mixin(InGameHud.class)
public abstract class IntroHudMixin {
    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private void pocketphone$intro(DrawContext ctx, RenderTickCounter counter, CallbackInfo ci) {
        if (!IntroPlayer.active()) return;
        IntroPlayer.hud(ctx);
        ci.cancel();
    }
}
