package dev.pocketphone.compat;

import com.mojang.authlib.GameProfile;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.PlayerSkinDrawer;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.client.util.DefaultSkinHelper;
import net.minecraft.client.util.InputUtil;
import net.minecraft.client.util.ScreenshotRecorder;
import net.minecraft.client.util.SkinTextures;
import net.minecraft.sound.SoundEvent;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.RotationAxis;

import java.util.UUID;
import java.util.function.Consumer;

/** Everything that differs between Minecraft versions, for 1.21.1. */
public final class Compat {
    private Compat() {}

    public static void push(DrawContext c) { c.getMatrices().push(); }
    public static void pop(DrawContext c) { c.getMatrices().pop(); }
    public static void translate(DrawContext c, float x, float y) { c.getMatrices().translate(x, y, 0); }
    public static void scale(DrawContext c, float sx, float sy) { c.getMatrices().scale(sx, sy, 1); }
    public static void rotate(DrawContext c, float degrees) { c.getMatrices().multiply(RotationAxis.POSITIVE_Z.rotationDegrees(degrees)); }

    /** Scissor in phone-local coordinates; this version's scissor ignores the matrix, so transform by hand. */
    public static void scissor(DrawContext c, int x1, int y1, int x2, int y2, float ox, float oy, float s) {
        c.enableScissor((int) Math.floor(ox + x1 * s), (int) Math.floor(oy + y1 * s), (int) Math.ceil(ox + x2 * s), (int) Math.ceil(oy + y2 * s));
    }

    public static void texture(DrawContext c, Identifier id, int x, int y, int w, int h, int texW, int texH) {
        c.drawTexture(id, x, y, w, h, 0, 0, texW, texH, texW, texH);
    }

    public static NativeImageBackedTexture texture(NativeImage img) { return new NativeImageBackedTexture(img); }
    public static NativeImageBackedTexture texture(int w, int h) { return new NativeImageBackedTexture(w, h, false); }

    /** NativeImage stores ABGR in this version. */
    public static int getArgb(NativeImage img, int x, int y) {
        int c = img.getColor(x, y);
        return (c & 0xFF00FF00) | ((c & 0xFF) << 16) | ((c >> 16) & 0xFF);
    }

    public static void setArgb(NativeImage img, int x, int y, int argb) {
        img.setColor(x, y, (argb & 0xFF00FF00) | ((argb & 0xFF) << 16) | ((argb >> 16) & 0xFF));
    }

    public static void sound(SoundEvent e, float pitch, float volume) {
        MinecraftClient.getInstance().getSoundManager().play(PositionedSoundInstance.master(e, pitch, volume));
    }

    /** Grabs the game's screen. The consumer must close the image. */
    public static void capture(Consumer<NativeImage> consumer) {
        consumer.accept(ScreenshotRecorder.takeScreenshot(MinecraftClient.getInstance().getFramebuffer()));
    }

    public static String name(GameProfile p) { return p.getName(); }
    public static UUID id(GameProfile p) { return p.getId(); }

    public static KeyBinding key(String translationKey, int glfwKey) {
        return new KeyBinding(translationKey, InputUtil.Type.KEYSYM, glfwKey, "key.category.pocketphone.phone");
    }

    public static boolean matches(KeyBinding k, int key, int scancode) { return k.matchesKey(key, scancode); }
    public static InputUtil.Key keyOf(int key, int scancode) { return InputUtil.fromKeyCode(key, scancode); }

    public static void head(DrawContext c, UUID uuid, int x, int y, int size) {
        MinecraftClient mc = MinecraftClient.getInstance();
        SkinTextures skin = null;
        if (mc.getNetworkHandler() != null) {
            PlayerListEntry e = mc.getNetworkHandler().getPlayerListEntry(uuid);
            if (e != null) skin = e.getSkinTextures();
        }
        if (skin == null) skin = DefaultSkinHelper.getSkinTextures(uuid);
        PlayerSkinDrawer.draw(c, skin, x, y, size);
    }

    public static SkinTextures skin(UUID uuid) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.getNetworkHandler() != null) {
            PlayerListEntry e = mc.getNetworkHandler().getPlayerListEntry(uuid);
            if (e != null) return e.getSkinTextures();
        }
        return DefaultSkinHelper.getSkinTextures(uuid);
    }

    public static Identifier skinTexture(UUID uuid) { SkinTextures skin = skin(uuid); return skin.texture(); }

    public static boolean slimArms(UUID uuid) { SkinTextures skin = skin(uuid); return skin.model() == SkinTextures.Model.SLIM; }

    /** Draws part of a 64x64 skin: region (u, v, rw, rh) stretched to w x h. */
    public static void skinPart(DrawContext c, Identifier id, int x, int y, int w, int h, int u, int v, int rw, int rh) {
        c.drawTexture(id, x, y, w, h, u, v, rw, rh, 64, 64);
    }

    /** After drawing an entity in the GUI: lets later 2D drawing show on top of it. */
    public static void afterEntity(DrawContext c) {
        c.draw();
        com.mojang.blaze3d.systems.RenderSystem.clear(org.lwjgl.opengl.GL11.GL_DEPTH_BUFFER_BIT, MinecraftClient.IS_SYSTEM_MAC);
    }

    /** Tells the server (and so everyone nearby) whether our phone is out, using a spare skin-layer bit. */
    public static void sendPhoneOut(boolean out) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.getNetworkHandler() == null) return;
        net.minecraft.network.packet.c2s.common.SyncedClientOptions o = mc.options.getSyncedOptions();
        int parts = out ? o.playerModelParts() | PhoneInHand.BIT : o.playerModelParts() & ~PhoneInHand.BIT;
        mc.getNetworkHandler().sendPacket(new net.minecraft.network.packet.c2s.common.ClientOptionsC2SPacket(
                new net.minecraft.network.packet.c2s.common.SyncedClientOptions(o.language(), o.viewDistance(), o.chatVisibility(),
                        o.chatColorsEnabled(), parts, o.mainArm(), o.filtersText(), o.allowsServerListing())));
    }

    /** Whether this player has their phone out (as their game told everyone). */
    public static boolean phoneOut(net.minecraft.entity.player.PlayerEntity p) {
        return PhoneInHand.holding(p);
    }
}
