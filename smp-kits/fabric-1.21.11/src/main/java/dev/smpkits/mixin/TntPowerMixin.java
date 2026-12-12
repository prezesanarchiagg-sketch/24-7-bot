package dev.smpkits.mixin;

import dev.smpkits.Boost;
import net.minecraft.entity.TntEntity;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Orbital strike TNT explodes with the strike's power instead of the normal 4. */
@Mixin(TntEntity.class)
public class TntPowerMixin {
    @Inject(method = "explode", at = @At("HEAD"), cancellable = true)
    private void smpkits$power(CallbackInfo ci) {
        TntEntity self = (TntEntity) (Object) this;
        Float p = Boost.power(self);
        if (p == null) return;
        World w = ((net.minecraft.entity.Entity) (Object) this).getEntityWorld();
        w.createExplosion(self, self.getX(), self.getBodyY(0.0625), self.getZ(), p, World.ExplosionSourceType.TNT);
        ci.cancel();
    }
}
