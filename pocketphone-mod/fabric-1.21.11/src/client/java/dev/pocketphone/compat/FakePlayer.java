package dev.pocketphone.compat;

import com.mojang.authlib.GameProfile;
import net.minecraft.client.network.OtherClientPlayerEntity;
import net.minecraft.client.world.ClientWorld;

/** A copy of a player for video calls, with every outer skin layer (hat, jacket, sleeves, trousers) shown. */
public class FakePlayer extends OtherClientPlayerEntity {
    public FakePlayer(ClientWorld world, GameProfile profile) {
        super(world, profile);
        getDataTracker().set(PLAYER_MODE_CUSTOMIZATION_ID, (byte) 0x7F);
    }
}
