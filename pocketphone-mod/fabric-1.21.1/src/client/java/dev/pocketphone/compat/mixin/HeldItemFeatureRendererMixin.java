package dev.pocketphone.compat.mixin;

import dev.pocketphone.compat.PhoneInHand;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.feature.FeatureRenderer;
import net.minecraft.client.render.entity.feature.HeldItemFeatureRenderer;
import net.minecraft.client.render.entity.model.ModelWithArms;
import net.minecraft.client.render.model.json.ModelTransformationMode;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Arm;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(HeldItemFeatureRenderer.class)
abstract class HeldItemFeatureRendererMixin {
    @Redirect(method = "render(Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/VertexConsumerProvider;ILnet/minecraft/entity/LivingEntity;FFFFFF)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/entity/LivingEntity;getOffHandStack()Lnet/minecraft/item/ItemStack;"))
    private ItemStack pocketphone$phoneInOffHand(LivingEntity entity) {
        return PhoneInHand.offHand(entity);
    }

    @Inject(method = "renderItem", at = @At("HEAD"), cancellable = true)
    private void pocketphone$drawPhone(LivingEntity entity, ItemStack stack, ModelTransformationMode mode, Arm arm, MatrixStack matrices,
                                       VertexConsumerProvider vertices, int light, CallbackInfo ci) {
        if (stack != PhoneInHand.PHONE) return;
        PhoneInHand.renderPhone(entity, (ModelWithArms) ((FeatureRenderer<?, ?>) (Object) this).getContextModel(), arm, matrices, vertices, light);
        ci.cancel();
    }
}
