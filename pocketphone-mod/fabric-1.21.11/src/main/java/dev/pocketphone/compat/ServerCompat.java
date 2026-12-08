package dev.pocketphone.compat;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.PlayerConfigEntry;
import net.minecraft.server.network.ServerPlayerEntity;

public final class ServerCompat {
    private ServerCompat() {}
    public static MinecraftServer server(ServerPlayerEntity p) { return p.getEntityWorld().getServer(); }
    public static boolean isOp(ServerPlayerEntity p) {
        MinecraftServer s = server(p);
        return s != null && s.getPlayerManager().isOperator(new PlayerConfigEntry(p.getGameProfile()));
    }
}
