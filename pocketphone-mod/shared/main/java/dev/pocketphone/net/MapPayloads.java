package dev.pocketphone.net;

import dev.pocketphone.PocketPhone;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;

/** Packets for the shared server map (only used when the server has the mod). */
public final class MapPayloads {
    private MapPayloads() {}

    public static final int UP_MAX = 30000;
    public static final int DOWN_MAX = 900_000;

    /** Client -> server: terrain this player explored (encoded MapTiles). */
    public record Up(String dim, byte[] data) implements CustomPayload {
        public static final Id<Up> ID = new Id<>(PocketPhone.id("map_up"));
        public static final PacketCodec<PacketByteBuf, Up> CODEC = PacketCodec.of(
                (v, b) -> { b.writeString(v.dim, 100); b.writeByteArray(v.data); },
                b -> new Up(b.readString(100), b.readByteArray(UP_MAX)));
        @Override public Id<? extends CustomPayload> getId() { return ID; }
    }

    /** Client -> server: send me every tile of this dimension that changed after "since" (server time). */
    public record Since(String dim, long since) implements CustomPayload {
        public static final Id<Since> ID = new Id<>(PocketPhone.id("map_since"));
        public static final PacketCodec<PacketByteBuf, Since> CODEC = PacketCodec.of(
                (v, b) -> { b.writeString(v.dim, 100); b.writeVarLong(v.since); },
                b -> new Since(b.readString(100), b.readVarLong()));
        @Override public Id<? extends CustomPayload> getId() { return ID; }
    }

    /** Server -> client: part of the shared map. serverNow is what to ask "since" next time. */
    public record Down(String dim, long serverNow, byte[] data) implements CustomPayload {
        public static final Id<Down> ID = new Id<>(PocketPhone.id("map_down"));
        public static final PacketCodec<PacketByteBuf, Down> CODEC = PacketCodec.of(
                (v, b) -> { b.writeString(v.dim, 100); b.writeVarLong(v.serverNow); b.writeByteArray(v.data); },
                b -> new Down(b.readString(100), b.readVarLong(), b.readByteArray(DOWN_MAX)));
        @Override public Id<? extends CustomPayload> getId() { return ID; }
    }

    public static void register() {
        PayloadTypeRegistry.playC2S().register(Up.ID, Up.CODEC);
        PayloadTypeRegistry.playC2S().register(Since.ID, Since.CODEC);
        PayloadTypeRegistry.playS2C().register(Down.ID, Down.CODEC);
    }
}
