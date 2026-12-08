package dev.pocketphone.compat.mixin;

import net.minecraft.client.sound.SoundInstance;
import net.minecraft.client.sound.SoundManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;

/** Lets Tikitakis clips remember the sounds you heard while recording. */
@Mixin(SoundManager.class)
public class SoundManagerMixin {
    @Inject(method = "play(Lnet/minecraft/client/sound/SoundInstance;)" + "Lnet/minecraft/client/sound/SoundSystem$PlayResult;", at = @At("TAIL"))
    private void pocketphone$heard(SoundInstance sound, org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable<net.minecraft.client.sound.SoundSystem.PlayResult> ci) {
        dev.pocketphone.client.ClipSounds.heard(sound);
    }
}
