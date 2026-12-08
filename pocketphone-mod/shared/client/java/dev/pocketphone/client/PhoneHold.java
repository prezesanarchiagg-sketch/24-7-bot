package dev.pocketphone.client;

import dev.pocketphone.compat.Compat;
import net.minecraft.client.MinecraftClient;

/**
 * Lets other Pocket Phone players see the phone in your hand while you use it.
 * Works on any server: it rides on the skin-layer setting every client already sends.
 */
public final class PhoneHold {
    private PhoneHold() {}

    private static long lastSend;

    public static boolean wantOut(MinecraftClient mc) {
        if (!Settings.get().phoneInHand || mc.player == null) return false;
        if (mc.currentScreen instanceof PhoneScreen) return true;
        ClientPhone.Call c = ClientPhone.call;
        return c != null && "ACTIVE".equals(c.state);
    }

    public static void tick(MinecraftClient mc) {
        if (mc.player == null || mc.getNetworkHandler() == null) return;
        boolean want = wantOut(mc);
        if (want == Compat.phoneOut(mc.player)) return;
        long now = System.currentTimeMillis();
        if (now - lastSend < 1000) return;
        lastSend = now;
        Compat.sendPhoneOut(want);
    }
}
