package dev.pocketphone.compat.mixin;

import dev.pocketphone.compat.PhoneInHand;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.client.render.entity.state.PlayerEntityRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PlayerEntityModel.class)
abstract class PlayerEntityModelMixin {
    @Inject(method = "setAngles(Lnet/minecraft/client/render/entity/state/PlayerEntityRenderState;)V", at = @At("TAIL"))
    private void pocketphone$raisePhoneArm(PlayerEntityRenderState state, CallbackInfo ci) {
        PhoneInHand.adjustArms((PlayerEntityModel) (Object) this, state);
    }
}
