package dev.pocketphone.compat.mixin;

import net.minecraft.client.gui.CubeMapRenderer;
import net.minecraft.client.gui.screen.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** The title screen's 3D panorama, so the "before joining" intro can fly its own camera through it. */
@Mixin(Screen.class)
public interface PanoramaAccess {
    @Accessor("PANORAMA_RENDERER")
    static CubeMapRenderer pocketphone$cubeMap() { throw new AssertionError(); }
}
