package dev.pocketphone.net;

import dev.pocketphone.PocketPhone;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;

/** Packets for Tikitakis clip sharing (only used when the server has the mod). */
public final class ClipPayloads {
    private ClipPayloads() {}

    public static final int UP_CHUNK = 30000;
    public static final int DOWN_CHUNK = 500_000;
    public static final int MAX_CLIP_BYTES = 6_000_000;

    /** Client -> server: one piece of a clip upload. meta is JSON (title, text, handle) on every chunk. */
    public record Upload(int uploadId, int index, int total, String meta, byte[] data) implements CustomPayload {
        public static final Id<Upload> ID = new Id<>(PocketPhone.id("clip_upload"));
        public static final PacketCodec<PacketByteBuf, Upload> CODEC = PacketCodec.of(
                (v, b) -> { b.writeVarInt(v.uploadId); b.writeVarInt(v.index); b.writeVarInt(v.total); b.writeString(v.meta, 2000); b.writeByteArray(v.data); },
                b -> new Upload(b.readVarInt(), b.readVarInt(), b.readVarInt(), b.readString(2000), b.readByteArray(UP_CHUNK)));
        @Override public Id<? extends CustomPayload> getId() { return ID; }
    }

    /** Client -> server: list, get, like, view or delete a clip. */
    public record Action(String type, long id) implements CustomPayload {
        public static final Id<Action> ID = new Id<>(PocketPhone.id("clip_action"));
        public static final PacketCodec<PacketByteBuf, Action> CODEC = PacketCodec.of(
                (v, b) -> { b.writeString(v.type, 32); b.writeVarLong(v.id); },
                b -> new Action(b.readString(32), b.readVarLong()));
        @Override public Id<? extends CustomPayload> getId() { return ID; }
    }

    /** Server -> client: the feed (JSON array of clip info). */
    public record Feed(String json) implements CustomPayload {
        public static final Id<Feed> ID = new Id<>(PocketPhone.id("clip_feed"));
        public static final PacketCodec<PacketByteBuf, Feed> CODEC = PacketCodec.of(
                (v, b) -> b.writeString(v.json, 1 << 20), b -> new Feed(b.readString(1 << 20)));
        @Override public Id<? extends CustomPayload> getId() { return ID; }
    }

    /** Server -> client: one piece of a clip's video data. */
    public record Data(long id, int index, int total, byte[] data) implements CustomPayload {
        public static final Id<Data> ID = new Id<>(PocketPhone.id("clip_data"));
        public static final PacketCodec<PacketByteBuf, Data> CODEC = PacketCodec.of(
                (v, b) -> { b.writeVarLong(v.id); b.writeVarInt(v.index); b.writeVarInt(v.total); b.writeByteArray(v.data); },
                b -> new Data(b.readVarLong(), b.readVarInt(), b.readVarInt(), b.readByteArray(DOWN_CHUNK)));
        @Override public Id<? extends CustomPayload> getId() { return ID; }
    }

    /** Server -> client: a short message ("Clip posted!", "@steve posted a clip"...). */
    public record Notice(String kind, String text) implements CustomPayload {
        public static final Id<Notice> ID = new Id<>(PocketPhone.id("clip_notice"));
        public static final PacketCodec<PacketByteBuf, Notice> CODEC = PacketCodec.of(
                (v, b) -> { b.writeString(v.kind, 32); b.writeString(v.text, 300); },
                b -> new Notice(b.readString(32), b.readString(300)));
        @Override public Id<? extends CustomPayload> getId() { return ID; }
    }

    public static void register() {
        PayloadTypeRegistry.playC2S().register(Upload.ID, Upload.CODEC);
        PayloadTypeRegistry.playC2S().register(Action.ID, Action.CODEC);
        PayloadTypeRegistry.playS2C().register(Feed.ID, Feed.CODEC);
        PayloadTypeRegistry.playS2C().register(Data.ID, Data.CODEC);
        PayloadTypeRegistry.playS2C().register(Notice.ID, Notice.CODEC);
    }
}
