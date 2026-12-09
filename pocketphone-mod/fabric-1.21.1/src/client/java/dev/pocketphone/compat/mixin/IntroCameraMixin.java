package dev.pocketphone.compat.mixin;

import dev.pocketphone.client.IntroPlayer;
import net.minecraft.client.render.Camera;
import net.minecraft.entity.Entity;
import org.joml.Quaternionf;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Join intros move the camera on their own path for a few seconds. */
@Mixin(Camera.class)
public abstract class IntroCameraMixin {
    @Shadow protected abstract void setPos(double x, double y, double z);
    @Shadow protected abstract void setRotation(float yaw, float pitch);
    @Shadow private boolean thirdPerson;
    @Shadow @Final private Quaternionf rotation;

    @Inject(method = "update", at = @At("TAIL"))
    private void pocketphone$intro(net.minecraft.world.BlockView area, Entity focused, boolean third, boolean inverse, float tickDelta, CallbackInfo ci) {
        double[] c = IntroPlayer.camera(tickDelta);
        if (c == null) return;
        setRotation((float) c[3], (float) c[4]);
        setPos(c[0], c[1], c[2]);
        if (c[5] != 0) rotation.rotateZ((float) Math.toRadians(c[5]));
        thirdPerson = c[6] > 0;
    }
}
