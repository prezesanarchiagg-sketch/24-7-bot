package dev.pocketphone.compat;

import com.mojang.authlib.GameProfile;
import dev.pocketphone.PocketPhone;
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

    private static net.minecraft.client.gl.SimpleFramebuffer small;

    /**
     * A small picture of the screen. The GPU shrinks the frame first, so only a few kilobytes are read back
     * (reading the whole screen many times a second used to halve the FPS).
     */
    public static void captureSmall(int w, int h, Consumer<NativeImage> consumer) {
        MinecraftClient mc = MinecraftClient.getInstance();
        net.minecraft.client.gl.Framebuffer main = mc.getFramebuffer();
        NativeImage img;
        try {
            if (small == null || small.textureWidth != w || small.textureHeight != h) {
                if (small != null) small.delete();
                small = new net.minecraft.client.gl.SimpleFramebuffer(w, h, false, MinecraftClient.IS_SYSTEM_MAC);
                small.setTexFilter(org.lwjgl.opengl.GL11.GL_LINEAR);
            }
            small.beginWrite(true);
            main.draw(w, h, true);
            img = ScreenshotRecorder.takeScreenshot(small);
        } catch (Throwable t) {
            main.beginWrite(true);
            PocketPhone.LOG.debug("Pocket Phone: small capture failed, using a full one", t);
            capture(consumer);
            return;
        }
        main.beginWrite(true);
        consumer.accept(img);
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

    public static void particle(net.minecraft.particle.ParticleEffect e, double x, double y, double z, double vx, double vy, double vz) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.world != null) mc.world.addParticle(e, x, y, z, vx, vy, vz);
    }

    public static net.minecraft.particle.ParticleEffect dust(int rgb, float size) {
        return new net.minecraft.particle.DustParticleEffect(new org.joml.Vector3f(((rgb >> 16) & 255) / 255f, ((rgb >> 8) & 255) / 255f, (rgb & 255) / 255f), size);
    }

    public static void soundAt(net.minecraft.sound.SoundEvent e, double x, double y, double z, float volume, float pitch) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.world != null) mc.world.playSound(x, y, z, e, net.minecraft.sound.SoundCategory.PLAYERS, volume, pitch, false);
    }

    public static void fireworks(double x, double y, double z, java.util.List<net.minecraft.component.type.FireworkExplosionComponent> fx) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.world != null) mc.world.addFireworkParticle(x, y, z, 0, 0, 0, fx);
    }

    private static int fakeIds = -1_000_000;

    /** A lightning bolt only this player sees (no fire, no damage). */
    public static void lightning(double x, double y, double z) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.world == null) return;
        net.minecraft.entity.LightningEntity bolt = new net.minecraft.entity.LightningEntity(net.minecraft.entity.EntityType.LIGHTNING_BOLT, mc.world);
        bolt.setId(fakeIds--);
        bolt.setCosmetic(true);
        bolt.refreshPositionAfterTeleport(x, y, z);
        mc.world.addEntity(bolt);
    }

    public static net.minecraft.util.math.Vec3d pos(net.minecraft.entity.Entity e) { return e.getPos(); }

    /** Draws an entity turned to any angle (for the cosmetics preview). */
    public static void drawEntitySpin(DrawContext ctx, int x1, int y1, int x2, int y2, float size, float yOff, float yaw, net.minecraft.entity.LivingEntity e) {
        float by = e.bodyYaw, py = e.prevBodyYaw, ey = e.getYaw(), pey = e.prevYaw, pitch = e.getPitch(), ppitch = e.prevPitch, hy = e.headYaw, phy = e.prevHeadYaw;
        e.bodyYaw = e.prevBodyYaw = 180 + yaw;
        e.setYaw(180 + yaw);
        e.prevYaw = 180 + yaw;
        e.setPitch(0);
        e.prevPitch = 0;
        e.headYaw = e.prevHeadYaw = 180 + yaw;
        org.joml.Quaternionf cam = new org.joml.Quaternionf().rotateX((float) Math.toRadians(8));
        org.joml.Quaternionf rot = new org.joml.Quaternionf().rotateZ((float) Math.PI).mul(cam);
        ctx.enableScissor(x1, y1, x2, y2);
        PhoneInHand.gui = true;
        try {
            net.minecraft.client.gui.screen.ingame.InventoryScreen.drawEntity(ctx, (x1 + x2) / 2f, (y1 + y2) / 2f, size,
                    new org.joml.Vector3f(0, e.getHeight() / 2 + yOff, 0), rot, cam, e);
        } finally {
            PhoneInHand.gui = false;
        }
        ctx.disableScissor();
        e.bodyYaw = by; e.prevBodyYaw = py; e.setYaw(ey); e.prevYaw = pey; e.setPitch(pitch); e.prevPitch = ppitch; e.headYaw = hy; e.prevHeadYaw = phy;
    }

    // ------------------------------------------------------------------ join intros

    private static int fakeId = -900_000;

    /** A falling block only you can see (for join intros). */
    public static net.minecraft.entity.Entity fakeFallingBlock(net.minecraft.block.BlockState state, double x, double y, double z) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.world == null) return null;
        net.minecraft.entity.FallingBlockEntity e = dev.pocketphone.compat.mixin.FallingBlockAccess.pocketphone$create(mc.world, x, y, z, state);
        e.setNoGravity(true);
        e.setVelocity(0, 0, 0);
        e.setId(--fakeId);
        mc.world.addEntity(e);
        return e;
    }

    /** A lightning bolt only you can see. */
    public static net.minecraft.entity.Entity fakeLightning(double x, double y, double z) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.world == null) return null;
        net.minecraft.entity.LightningEntity e = new net.minecraft.entity.LightningEntity(net.minecraft.entity.EntityType.LIGHTNING_BOLT, mc.world);
        e.setPosition(x, y, z);
        e.setCosmetic(true);
        e.setId(--fakeId);
        mc.world.addEntity(e);
        return e;
    }

    /** Any entity only you can see (toys). It doesn't move by itself: the caller moves it every tick. */
    public static <T extends net.minecraft.entity.Entity> T fakeEntity(net.minecraft.entity.EntityType<T> type, double x, double y, double z) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.world == null) return null;
        T e = type.create(mc.world);
        if (e == null) return null;
        return addFake(e, x, y, z);
    }

    /** Adds an entity you built yourself (items, TNT) as a client-only fake. */
    public static <T extends net.minecraft.entity.Entity> T addFake(T e, double x, double y, double z) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.world == null) return null;
        e.setPosition(x, y, z);
        e.setNoGravity(true);
        e.setSilent(true);
        e.setVelocity(0, 0, 0);
        if (e instanceof net.minecraft.entity.mob.MobEntity m) m.setAiDisabled(true);
        e.setId(--fakeId);
        mc.world.addEntity(e);
        return e;
    }

    public static void removeFake(net.minecraft.entity.Entity e) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (e != null && mc.world != null) mc.world.removeEntity(e.getId(), net.minecraft.entity.Entity.RemovalReason.DISCARDED);
    }
    /** Draws the title-screen panorama with the camera turned to pitch/yaw. */
    public static void panorama(DrawContext ctx, float pitch, float yaw) {
        MinecraftClient mc = MinecraftClient.getInstance();
        try {
            dev.pocketphone.compat.mixin.PanoramaAccess.pocketphone$cubeMap().draw(mc, pitch, yaw, 1f);
        } catch (Throwable t) {
            ctx.fillGradient(0, 0, ctx.getScaledWindowWidth(), ctx.getScaledWindowHeight(), 0xFF101830, 0xFF000000);
        }
    }
    public static int selectedSlot(net.minecraft.entity.player.PlayerEntity p) { return p.getInventory().selectedSlot; }
    public static void selectSlot(net.minecraft.entity.player.PlayerEntity p, int slot) { p.getInventory().selectedSlot = slot; }

    // ------------------------------------------------------------------ toy items

    /**
     * Stops right-clicks from reaching the game (no block placed, nothing thrown, nothing sent to the server) while
     * {@code block} says the hand holds a toy item. Only on this client.
     */
    public static void blockToyUse(java.util.function.BiPredicate<net.minecraft.entity.player.PlayerEntity, net.minecraft.util.Hand> block) {
        net.fabricmc.fabric.api.event.player.UseItemCallback.EVENT.register((p, w, h) -> w.isClient && block.test(p, h) ? net.minecraft.util.TypedActionResult.fail(p.getStackInHand(h)) : net.minecraft.util.TypedActionResult.pass(p.getStackInHand(h)));
        net.fabricmc.fabric.api.event.player.UseBlockCallback.EVENT.register((p, w, h, hit) -> w.isClient && block.test(p, h) ? net.minecraft.util.ActionResult.FAIL : net.minecraft.util.ActionResult.PASS);
        net.fabricmc.fabric.api.event.player.UseEntityCallback.EVENT.register((p, w, h, e, hit) -> w.isClient && block.test(p, h) ? net.minecraft.util.ActionResult.FAIL : net.minecraft.util.ActionResult.PASS);
    }

    /** A shiny named item that fires a toy when held. */
    public static net.minecraft.item.ItemStack toyStack(net.minecraft.item.Item icon, String id, String name, String about, int color) {
        net.minecraft.item.ItemStack st = new net.minecraft.item.ItemStack(icon);
        net.minecraft.nbt.NbtCompound nbt = new net.minecraft.nbt.NbtCompound();
        nbt.putString("pocketphone_toy", id);
        st.set(net.minecraft.component.DataComponentTypes.CUSTOM_DATA, net.minecraft.component.type.NbtComponent.of(nbt));
        st.set(net.minecraft.component.DataComponentTypes.CUSTOM_NAME, net.minecraft.text.Text.literal(name).styled(s -> s.withItalic(false).withColor(color & 0xFFFFFF)));
        st.set(net.minecraft.component.DataComponentTypes.LORE, new net.minecraft.component.type.LoreComponent(java.util.List.of(
                net.minecraft.text.Text.literal(about).styled(s -> s.withItalic(false).withColor(0xAAAAAA)),
                net.minecraft.text.Text.literal("Right-click to use · only you see it").styled(s -> s.withItalic(false).withColor(0xFFD54F)))));
        st.set(net.minecraft.component.DataComponentTypes.ENCHANTMENT_GLINT_OVERRIDE, true);
        st.set(net.minecraft.component.DataComponentTypes.MAX_STACK_SIZE, 1);
        return st;
    }

    /** The toy id on a toy item, or "" for any other item. */
    public static String toyId(net.minecraft.item.ItemStack st) {
        if (st == null || st.isEmpty()) return "";
        net.minecraft.component.type.NbtComponent c = st.get(net.minecraft.component.DataComponentTypes.CUSTOM_DATA);
        if (c == null) return "";
        net.minecraft.nbt.NbtCompound nbt = c.copyNbt();
        return nbt.getString("pocketphone_toy");
    }

    /** True while a key is held down (works on any screen). */
    public static boolean keyDown(int glfwKey) {
        return org.lwjgl.glfw.GLFW.glfwGetKey(MinecraftClient.getInstance().getWindow().getHandle(), glfwKey) == org.lwjgl.glfw.GLFW.GLFW_PRESS;
    }
}
