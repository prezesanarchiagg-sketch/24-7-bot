package dev.pocketphone.net;

import dev.pocketphone.PocketPhone;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;

import java.util.UUID;

/** Cosmetics packets (only used when the server has the mod; otherwise friends swap them by /msg). */
public final class CosmeticPayloads {
    private CosmeticPayloads() {}

    /** Client -> server: this is what I'm wearing. */
    public record Set(String code) implements CustomPayload {
        public static final Id<Set> ID = new Id<>(PocketPhone.id("cos_set"));
        public static final PacketCodec<PacketByteBuf, Set> CODEC = PacketCodec.of(
                (v, b) -> b.writeString(v.code, 64), b -> new Set(b.readString(64)));
        @Override public Id<? extends CustomPayload> getId() { return ID; }
    }

    /** Server -> client: what one player is wearing. */
    public record One(UUID player, String code) implements CustomPayload {
        public static final Id<One> ID = new Id<>(PocketPhone.id("cos_one"));
        public static final PacketCodec<PacketByteBuf, One> CODEC = PacketCodec.of(
                (v, b) -> { b.writeUuid(v.player); b.writeString(v.code, 64); }, b -> new One(b.readUuid(), b.readString(64)));
        @Override public Id<? extends CustomPayload> getId() { return ID; }
    }

    public static void register() {
        PayloadTypeRegistry.playC2S().register(Set.ID, Set.CODEC);
        PayloadTypeRegistry.playS2C().register(One.ID, One.CODEC);
    }
}
