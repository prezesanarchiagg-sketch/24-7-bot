package dev.pocketphone.compat.mixin;

import dev.pocketphone.client.PreJoin;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientConfigurationNetworkHandler;
import net.minecraft.network.packet.s2c.config.ReadyS2CPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Servers: when the server is ready to let you in, wait until the join intro has finished. */
@Mixin(ClientConfigurationNetworkHandler.class)
public abstract class JoinHoldMixin {
    @Inject(method = "onReady", at = @At("HEAD"), cancellable = true)
    private void pocketphone$holdForIntro(ReadyS2CPacket packet, CallbackInfo ci) {
        if (!MinecraftClient.getInstance().isOnThread()) return; // it comes back on the main thread
        ClientConfigurationNetworkHandler self = (ClientConfigurationNetworkHandler) (Object) this;
        if (PreJoin.hold(() -> self.onReady(packet))) ci.cancel();
    }
}
