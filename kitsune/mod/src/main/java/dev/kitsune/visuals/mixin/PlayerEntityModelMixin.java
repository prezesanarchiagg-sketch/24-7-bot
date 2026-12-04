package dev.kitsune.visuals.mixin;

import dev.kitsune.visuals.Emotes;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Applies the active emote pose to your own player model. */
@Mixin(PlayerEntityModel.class)
public abstract class PlayerEntityModelMixin {
    @Inject(method = "setAngles(Lnet/minecraft/entity/LivingEntity;FFFFF)V", at = @At("TAIL"))
    private void kitsune$emote(LivingEntity entity, float limbAngle, float limbDistance, float animationProgress,
                               float headYaw, float headPitch, CallbackInfo ci) {
        if (Emotes.current() == null || entity != MinecraftClient.getInstance().player) return;
        Emotes.pose((PlayerEntityModel<?>) (Object) this, animationProgress);
    }
}
