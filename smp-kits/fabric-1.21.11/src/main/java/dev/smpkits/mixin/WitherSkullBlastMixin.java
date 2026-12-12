package dev.smpkits.mixin;

import dev.smpkits.Boost;
import net.minecraft.entity.projectile.WitherSkullEntity;
import net.minecraft.util.hit.HitResult;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Wither skull cannon skulls: a TNT-strength blast where they hit, which breaks stone and ignores the
 * mobGriefing rule. The normal skull hit (damage and Wither effect) still happens.
 */
@Mixin(WitherSkullEntity.class)
public class WitherSkullBlastMixin {
    @Inject(method = "onCollision", at = @At("HEAD"))
    private void smpkits$blast(HitResult hit, CallbackInfo ci) {
        WitherSkullEntity self = (WitherSkullEntity) (Object) this;
        World w = ((net.minecraft.entity.Entity) (Object) this).getEntityWorld();
        if (w.isClient()) return;
        Float p = Boost.power(self);
        if (p == null) return;
        Boost.forget(self);
        w.createExplosion(self, hit.getPos().x, hit.getPos().y, hit.getPos().z, p, World.ExplosionSourceType.TNT);
    }
}
