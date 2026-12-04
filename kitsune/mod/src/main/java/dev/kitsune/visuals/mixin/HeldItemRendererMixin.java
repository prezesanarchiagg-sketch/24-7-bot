package dev.kitsune.visuals.mixin;

import dev.kitsune.visuals.VisualsConfig;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.item.HeldItemRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Arm;
import net.minecraft.util.Hand;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Moves and scales the item in your hand (first person). */
@Mixin(HeldItemRenderer.class)
public abstract class HeldItemRendererMixin {
    @Inject(method = "renderFirstPersonItem",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/util/math/MatrixStack;push()V", shift = At.Shift.AFTER, ordinal = 0))
    private void kitsune$itemTransform(AbstractClientPlayerEntity player, float tickDelta, float pitch, Hand hand, float swingProgress,
                                       ItemStack item, float equipProgress, MatrixStack matrices, VertexConsumerProvider vertexConsumers,
                                       int light, CallbackInfo ci) {
        VisualsConfig cfg = VisualsConfig.get();
        if (!cfg.enabled || !cfg.animations.enabled) return;
        VisualsConfig.Animations a = cfg.animations;
        boolean right = (hand == Hand.MAIN_HAND) == (player.getMainArm() == Arm.RIGHT);
        matrices.translate(right ? a.itemX : -a.itemX, a.itemY, a.itemZ);
        float s = Math.max(0.1f, Math.min(3f, a.itemScale));
        if (s != 1f) matrices.scale(s, s, s);
    }
}
