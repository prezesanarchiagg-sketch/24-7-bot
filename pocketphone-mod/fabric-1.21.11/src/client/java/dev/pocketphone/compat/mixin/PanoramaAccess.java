package dev.pocketphone.compat.mixin;

import net.minecraft.client.gui.CubeMapRenderer;
import net.minecraft.client.gui.RotatingCubeMapRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** The title screen's 3D panorama, so the "before joining" intro can fly its own camera through it. */
@Mixin(RotatingCubeMapRenderer.class)
public interface PanoramaAccess {
    @Accessor("cubeMap")
    CubeMapRenderer pocketphone$cubeMap();
}
