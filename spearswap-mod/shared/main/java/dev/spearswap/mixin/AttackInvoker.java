package dev.spearswap.mixin;

import net.minecraft.client.MinecraftClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Lets a swap key attack right after switching, like a left click. */
@Mixin(MinecraftClient.class)
public interface AttackInvoker {
    @Invoker("doAttack") boolean spearswap$doAttack();
}
