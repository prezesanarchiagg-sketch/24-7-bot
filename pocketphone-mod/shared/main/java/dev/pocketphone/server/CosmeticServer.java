package dev.pocketphone.server;

import dev.pocketphone.net.CosmeticPayloads;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.network.ServerPlayerEntity;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Passes everyone's cosmetics on to everyone else on the server. Kept in memory only. */
public final class CosmeticServer {
    private CosmeticServer() {}

    private static final Map<UUID, String> looks = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> lastSet = new ConcurrentHashMap<>();

    public static void init() {
        ServerPlayNetworking.registerGlobalReceiver(CosmeticPayloads.Set.ID, (p, ctx) -> {
            ServerPlayerEntity player = ctx.player();
            String code = p.code();
            if (code.matches("E[0-9]{1,2}")) { // an emote: pass it on, don't keep it
                CosmeticPayloads.One e = new CosmeticPayloads.One(player.getUuid(), code);
                for (ServerPlayerEntity other : ctx.server().getPlayerManager().getPlayerList())
                    if (other != player && ServerPlayNetworking.canSend(other, CosmeticPayloads.One.ID)) ServerPlayNetworking.send(other, e);
                return;
            }
            if (code.length() > 40 || !code.matches("[0-9.]+")) return;
            long now = System.currentTimeMillis();
            Long last = lastSet.get(player.getUuid());
            if (last != null && now - last < 500) return;
            lastSet.put(player.getUuid(), now);
            looks.put(player.getUuid(), code);
            CosmeticPayloads.One one = new CosmeticPayloads.One(player.getUuid(), code);
            for (ServerPlayerEntity other : ctx.server().getPlayerManager().getPlayerList()) {
                if (other != player && ServerPlayNetworking.canSend(other, CosmeticPayloads.One.ID)) ServerPlayNetworking.send(other, one);
            }
        });
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            ServerPlayerEntity joined = handler.getPlayer();
            server.execute(() -> {
                if (!ServerPlayNetworking.canSend(joined, CosmeticPayloads.One.ID)) return;
                looks.forEach((id, code) -> {
                    if (!id.equals(joined.getUuid()) && server.getPlayerManager().getPlayer(id) != null)
                        ServerPlayNetworking.send(joined, new CosmeticPayloads.One(id, code));
                });
            });
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            looks.remove(handler.getPlayer().getUuid());
            lastSet.remove(handler.getPlayer().getUuid());
        });
    }
}
