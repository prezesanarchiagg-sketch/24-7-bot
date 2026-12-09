package dev.pocketphone.compat.mixin;

import net.minecraft.block.BlockState;
import net.minecraft.entity.FallingBlockEntity;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Lets join intros make a falling block that only you can see. */
@Mixin(FallingBlockEntity.class)
public interface FallingBlockAccess {
    @Invoker("<init>")
    static FallingBlockEntity pocketphone$create(World world, double x, double y, double z, BlockState state) {
        throw new AssertionError();
    }
}
