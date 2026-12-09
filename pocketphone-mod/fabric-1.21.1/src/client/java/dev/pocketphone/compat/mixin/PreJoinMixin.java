package dev.pocketphone.compat.mixin;

import dev.pocketphone.client.PreJoin;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.multiplayer.ConnectScreen;
import net.minecraft.client.network.CookieStorage;
import net.minecraft.client.network.ServerAddress;
import net.minecraft.client.network.ServerInfo;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Servers: the join intro plays before connecting, so nobody can hit you while it plays. */
@Mixin(ConnectScreen.class)
public abstract class PreJoinMixin {
    @Inject(method = "connect(Lnet/minecraft/client/gui/screen/Screen;Lnet/minecraft/client/MinecraftClient;Lnet/minecraft/client/network/ServerAddress;Lnet/minecraft/client/network/ServerInfo;ZLnet/minecraft/client/network/CookieStorage;)V",
            at = @At("HEAD"), cancellable = true)
    private static void pocketphone$introFirst(Screen parent, MinecraftClient mc, ServerAddress address, ServerInfo info, boolean quickPlay, CookieStorage cookies, CallbackInfo ci) {
        String name = info != null ? info.name : address.getAddress();
        if (PreJoin.intercept(parent, name, () -> ConnectScreen.connect(parent, mc, address, info, quickPlay, cookies))) ci.cancel();
    }
}
