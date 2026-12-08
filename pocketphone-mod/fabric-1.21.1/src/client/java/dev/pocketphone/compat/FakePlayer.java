package dev.pocketphone.compat;

import com.mojang.authlib.GameProfile;
import net.minecraft.client.network.OtherClientPlayerEntity;
import net.minecraft.client.world.ClientWorld;

/** A copy of a player for video calls, with every outer skin layer (hat, jacket, sleeves, trousers) shown. */
public class FakePlayer extends OtherClientPlayerEntity {
    /** The skin-layer bits every client sends; Pocket Phone uses the spare top bit to say "phone out". */
    public static final net.minecraft.entity.data.TrackedData<Byte> PARTS = PLAYER_MODEL_PARTS;

    public FakePlayer(ClientWorld world, GameProfile profile) {
        super(world, profile);
        getDataTracker().set(PLAYER_MODEL_PARTS, (byte) 0x7F);
    }
}
