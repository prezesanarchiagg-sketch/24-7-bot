package dev.pocketphone.net;

import dev.pocketphone.PocketPhone;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;

public final class Payloads {
    private Payloads() {}

    /** Client -> server: a generic phone action, e.g. ("msg", friendUuid, text). */
    public record Action(String type, String a, String b) implements CustomPayload {
        public static final Id<Action> ID = new Id<>(PocketPhone.id("action"));
        public static final PacketCodec<PacketByteBuf, Action> CODEC = PacketCodec.of(
                (v, buf) -> { buf.writeString(v.type, 64); buf.writeString(v.a, 512); buf.writeString(v.b, 512); },
                buf -> new Action(buf.readString(64), buf.readString(512), buf.readString(512)));
        public Action(String type, String a) { this(type, a, ""); }
        @Override public Id<? extends CustomPayload> getId() { return ID; }
    }

    /** Client -> server: one chunk of a photo upload (PNG bytes). */
    public record PhotoChunk(int uploadId, int index, int total, String caption, byte[] data) implements CustomPayload {
        public static final int CHUNK_SIZE = 30000;
        public static final int MAX_CHUNKS = 8;
        public static final Id<PhotoChunk> ID = new Id<>(PocketPhone.id("photo_chunk"));
        public static final PacketCodec<PacketByteBuf, PhotoChunk> CODEC = PacketCodec.of(
                (v, buf) -> { buf.writeVarInt(v.uploadId); buf.writeVarInt(v.index); buf.writeVarInt(v.total);
                    buf.writeString(v.caption, 200); buf.writeByteArray(v.data); },
                buf -> new PhotoChunk(buf.readVarInt(), buf.readVarInt(), buf.readVarInt(),
                        buf.readString(200), buf.readByteArray(CHUNK_SIZE)));
        @Override public Id<? extends CustomPayload> getId() { return ID; }
    }

    /** Server -> client: the player's complete phone state (friends, chats, feed, call). */
    public record State(NbtCompound nbt) implements CustomPayload {
        public static final Id<State> ID = new Id<>(PocketPhone.id("state"));
        public static final PacketCodec<PacketByteBuf, State> CODEC = PacketCodec.of(
                (v, buf) -> buf.writeNbt(v.nbt), buf -> new State(buf.readNbt()));
        @Override public Id<? extends CustomPayload> getId() { return ID; }
    }

    /** Server -> client: a notification (new message, friend request, incoming call...). */
    public record Notice(String kind, String title, String body) implements CustomPayload {
        public static final Id<Notice> ID = new Id<>(PocketPhone.id("notice"));
        public static final PacketCodec<PacketByteBuf, Notice> CODEC = PacketCodec.of(
                (v, buf) -> { buf.writeString(v.kind); buf.writeString(v.title); buf.writeString(v.body); },
                buf -> new Notice(buf.readString(), buf.readString(), buf.readString()));
        @Override public Id<? extends CustomPayload> getId() { return ID; }
    }

    /** Server -> client: the image bytes of one feed post. */
    public record Photo(long id, byte[] data) implements CustomPayload {
        public static final Id<Photo> ID = new Id<>(PocketPhone.id("photo"));
        public static final PacketCodec<PacketByteBuf, Photo> CODEC = PacketCodec.of(
                (v, buf) -> { buf.writeVarLong(v.id); buf.writeByteArray(v.data); },
                buf -> new Photo(buf.readVarLong(), buf.readByteArray()));
        @Override public Id<? extends CustomPayload> getId() { return ID; }
    }

    public static void register() {
        PayloadTypeRegistry.playC2S().register(Action.ID, Action.CODEC);
        PayloadTypeRegistry.playC2S().register(PhotoChunk.ID, PhotoChunk.CODEC);
        PayloadTypeRegistry.playS2C().register(State.ID, State.CODEC);
        PayloadTypeRegistry.playS2C().register(Notice.ID, Notice.CODEC);
        PayloadTypeRegistry.playS2C().register(Photo.ID, Photo.CODEC);
    }
}
