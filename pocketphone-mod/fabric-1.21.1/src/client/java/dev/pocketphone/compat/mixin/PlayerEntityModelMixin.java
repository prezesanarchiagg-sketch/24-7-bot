package dev.pocketphone.compat.mixin;

import dev.pocketphone.compat.PhoneInHand;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PlayerEntityModel.class)
abstract class PlayerEntityModelMixin {
    @Inject(method = "setAngles(Lnet/minecraft/entity/LivingEntity;FFFFF)V", at = @At("TAIL"))
    private void pocketphone$raisePhoneArm(LivingEntity entity, float a, float b, float c, float d, float e, CallbackInfo ci) {
        PhoneInHand.adjustArms((PlayerEntityModel<?>) (Object) this, entity);
    }
}
