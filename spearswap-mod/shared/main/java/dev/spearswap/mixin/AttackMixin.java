package dev.spearswap.mixin;

import dev.spearswap.SpearSwapClient;
import net.minecraft.client.MinecraftClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Notices an attack (a jab, with a spear) so auto swap can follow up. */
@Mixin(MinecraftClient.class)
public class AttackMixin {
    @Inject(method = "doAttack", at = @At("HEAD"))
    private void spearswap$attack(CallbackInfoReturnable<Boolean> cir) {
        SpearSwapClient.onAttack();
    }
}
