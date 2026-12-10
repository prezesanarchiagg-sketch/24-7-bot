package dev.pocketphone.compat.mixin;

import dev.pocketphone.client.PreJoin;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.multiplayer.ConnectScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** While you connect to a server the join intro fills the screen instead of the "Connecting…" text. */
@Mixin(ConnectScreen.class)
public abstract class ConnectIntroMixin {
    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private void pocketphone$intro(DrawContext ctx, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        if (PreJoin.playing()) {
            PreJoin.renderOver(ctx, delta);
            ci.cancel();
        }
    }
}
