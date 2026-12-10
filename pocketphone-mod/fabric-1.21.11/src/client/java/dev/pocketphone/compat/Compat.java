package dev.pocketphone.compat;

import com.mojang.authlib.GameProfile;
import dev.pocketphone.PocketPhone;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.PlayerSkinDrawer;
import net.minecraft.client.input.KeyInput;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.client.util.DefaultSkinHelper;
import net.minecraft.client.util.InputUtil;
import net.minecraft.client.util.ScreenshotRecorder;
import net.minecraft.entity.player.SkinTextures;
import net.minecraft.sound.SoundEvent;
import net.minecraft.util.Identifier;

import java.util.UUID;
import java.util.function.Consumer;

/** Everything that differs between Minecraft versions, for 1.21.11. */
public final class Compat {
    private Compat() {}

    private static KeyBinding.Category category;

    public static void push(DrawContext c) { c.getMatrices().pushMatrix(); }
    public static void pop(DrawContext c) { c.getMatrices().popMatrix(); }
    public static void translate(DrawContext c, float x, float y) { c.getMatrices().translate(x, y); }
    public static void scale(DrawContext c, float sx, float sy) { c.getMatrices().scale(sx, sy); }
    public static void rotate(DrawContext c, float degrees) { c.getMatrices().rotate((float) Math.toRadians(degrees)); }

    /** Scissor in phone-local coordinates; this version transforms scissor rects by the matrix itself. */
    public static void scissor(DrawContext c, int x1, int y1, int x2, int y2, float ox, float oy, float s) {
        c.enableScissor(x1, y1, x2, y2);
    }

    public static void texture(DrawContext c, Identifier id, int x, int y, int w, int h, int texW, int texH) {
        c.drawTexture(RenderPipelines.GUI_TEXTURED, id, x, y, 0, 0, w, h, texW, texH, texW, texH);
    }

    public static NativeImageBackedTexture texture(NativeImage img) {
        return new NativeImageBackedTexture(() -> PocketPhone.MOD_ID, img);
    }

    public static NativeImageBackedTexture texture(int w, int h) {
        return new NativeImageBackedTexture(() -> PocketPhone.MOD_ID, w, h, false);
    }

    public static int getArgb(NativeImage img, int x, int y) { return img.getColorArgb(x, y); }
    public static void setArgb(NativeImage img, int x, int y, int argb) { img.setColorArgb(x, y, argb); }

    public static void sound(SoundEvent e, float pitch, float volume) {
        MinecraftClient.getInstance().getSoundManager().play(PositionedSoundInstance.ui(e, pitch, volume));
    }

    /** Grabs the game's screen. The consumer may run later and must close the image. */
    public static void capture(Consumer<NativeImage> consumer) {
        ScreenshotRecorder.takeScreenshot(MinecraftClient.getInstance().getFramebuffer(), consumer);
    }

    private static net.minecraft.client.gl.SimpleFramebuffer small;

    /**
     * A small picture of the screen. The game's GPU shrinks the frame first, so only a few kilobytes are copied
     * back (copying the whole screen many times a second used to halve the FPS).
     */
    public static void captureSmall(int w, int h, Consumer<NativeImage> consumer) {
        MinecraftClient mc = MinecraftClient.getInstance();
        net.minecraft.client.gl.Framebuffer main = mc.getFramebuffer();
        try {
            if (small == null || small.textureWidth != w || small.textureHeight != h) {
                if (small != null) small.delete();
                small = new net.minecraft.client.gl.SimpleFramebuffer("Pocket Phone capture", w, h, false);
            }
            try (com.mojang.blaze3d.systems.RenderPass pass = com.mojang.blaze3d.systems.RenderSystem.getDevice().createCommandEncoder()
                    .createRenderPass(() -> "Pocket Phone capture", small.getColorAttachmentView(), java.util.OptionalInt.empty())) {
                pass.setPipeline(RenderPipelines.TRACY_BLIT);
                com.mojang.blaze3d.systems.RenderSystem.bindDefaultUniforms(pass);
                pass.bindTexture("InSampler", main.getColorAttachmentView(),
                        com.mojang.blaze3d.systems.RenderSystem.getSamplerCache().get(com.mojang.blaze3d.textures.FilterMode.LINEAR));
                pass.draw(0, 3);
            }
            ScreenshotRecorder.takeScreenshot(small, consumer);
        } catch (Throwable t) {
            PocketPhone.LOG.debug("Pocket Phone: small capture failed, using a full one", t);
            capture(consumer);
        }
    }

    public static String name(GameProfile p) { return p.name(); }
    public static UUID id(GameProfile p) { return p.id(); }

    public static KeyBinding key(String translationKey, int glfwKey) {
        if (category == null) category = KeyBinding.Category.create(PocketPhone.id("phone"));
        return new KeyBinding(translationKey, InputUtil.Type.KEYSYM, glfwKey, category);
    }

    public static boolean matches(KeyBinding k, int key, int scancode) { return k.matchesKey(new KeyInput(key, scancode, 0)); }
    public static InputUtil.Key keyOf(int key, int scancode) { return InputUtil.fromKeyCode(new KeyInput(key, scancode, 0)); }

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

    public static Identifier skinTexture(UUID uuid) { SkinTextures skin = skin(uuid); return skin.body().texturePath(); }

    public static boolean slimArms(UUID uuid) { SkinTextures skin = skin(uuid); return skin.model() == net.minecraft.entity.player.PlayerSkinType.SLIM; }

    /** Draws part of a 64x64 skin: region (u, v, rw, rh) stretched to w x h. */
    public static void skinPart(DrawContext c, Identifier id, int x, int y, int w, int h, int u, int v, int rw, int rh) {
        c.drawTexture(RenderPipelines.GUI_TEXTURED, id, x, y, u, v, w, h, rw, rh, 64, 64);
    }

    /** After drawing an entity in the GUI: lets later 2D drawing show on top of it. */
    public static void afterEntity(DrawContext c) {
        // 1.21.11 draws entities into their own picture, nothing to clean up.
    }

    /** Tells the server (and so everyone nearby) whether our phone is out, using a spare skin-layer bit. */
    public static void sendPhoneOut(boolean out) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.getNetworkHandler() == null) return;
        net.minecraft.network.packet.c2s.common.SyncedClientOptions o = mc.options.getSyncedOptions();
        int parts = out ? o.playerModelParts() | PhoneInHand.BIT : o.playerModelParts() & ~PhoneInHand.BIT;
        mc.getNetworkHandler().sendPacket(new net.minecraft.network.packet.c2s.common.ClientOptionsC2SPacket(
                new net.minecraft.network.packet.c2s.common.SyncedClientOptions(o.language(), o.viewDistance(), o.chatVisibility(),
                        o.chatColorsEnabled(), parts, o.mainArm(), o.filtersText(), o.allowsServerListing(), o.particleStatus())));
    }

    /** Whether this player has their phone out (as their game told everyone). */
    public static boolean phoneOut(net.minecraft.entity.player.PlayerEntity p) {
        return PhoneInHand.holding(p);
    }

    public static void particle(net.minecraft.particle.ParticleEffect e, double x, double y, double z, double vx, double vy, double vz) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.world != null) mc.world.addParticleClient(e, x, y, z, vx, vy, vz);
    }

    public static net.minecraft.particle.ParticleEffect dust(int rgb, float size) {
        return new net.minecraft.particle.DustParticleEffect(rgb, size);
    }

    public static void soundAt(net.minecraft.sound.SoundEvent e, double x, double y, double z, float volume, float pitch) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.world != null) mc.world.playSoundClient(x, y, z, e, net.minecraft.sound.SoundCategory.PLAYERS, volume, pitch, false);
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

    public static net.minecraft.util.math.Vec3d pos(net.minecraft.entity.Entity e) { return e.getEntityPos(); }

    /** Draws an entity turned to any angle (for the cosmetics preview). */
    public static void drawEntitySpin(DrawContext ctx, int x1, int y1, int x2, int y2, float size, float yOff, float yaw, net.minecraft.entity.LivingEntity e) {
        MinecraftClient mc = MinecraftClient.getInstance();
        var renderer = mc.getEntityRenderDispatcher().getRenderer(e);
        var st = renderer.getAndUpdateRenderState(e, 1f);
        st.light = 0xF000F0;
        st.outlineColor = 0;
        PhoneInHand.markGui(st);
        if (st instanceof net.minecraft.client.render.entity.state.LivingEntityRenderState ls) {
            ls.bodyYaw = 180 + yaw;
            ls.relativeHeadYaw = 0;
            ls.pitch = 0;
        }
        org.joml.Quaternionf cam = new org.joml.Quaternionf().rotateX((float) Math.toRadians(8));
        org.joml.Quaternionf rot = new org.joml.Quaternionf().rotateZ((float) Math.PI).mul(cam);
        ctx.addEntity(st, size, new org.joml.Vector3f(0, st.height / 2 + yOff, 0), rot, cam, x1, y1, x2, y2);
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
        T e = type.create(mc.world, net.minecraft.entity.SpawnReason.LOAD);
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
            ((dev.pocketphone.compat.mixin.PanoramaAccess) mc.gameRenderer.getRotatingPanoramaRenderer()).pocketphone$cubeMap().draw(mc, pitch, yaw);
        } catch (Throwable t) {
            ctx.fillGradient(0, 0, ctx.getScaledWindowWidth(), ctx.getScaledWindowHeight(), 0xFF101830, 0xFF000000);
        }
    }
    public static int selectedSlot(net.minecraft.entity.player.PlayerEntity p) { return p.getInventory().getSelectedSlot(); }
    public static void selectSlot(net.minecraft.entity.player.PlayerEntity p, int slot) { p.getInventory().setSelectedSlot(slot); }

    // ------------------------------------------------------------------ toy items

    /**
     * Stops right-clicks from reaching the game (no block placed, nothing thrown, nothing sent to the server) while
     * {@code block} says the hand holds a toy item. Only on this client.
     */
    public static void blockToyUse(java.util.function.BiPredicate<net.minecraft.entity.player.PlayerEntity, net.minecraft.util.Hand> block) {
        net.fabricmc.fabric.api.event.player.UseItemCallback.EVENT.register((p, w, h) -> w.isClient() && block.test(p, h) ? net.minecraft.util.ActionResult.FAIL : net.minecraft.util.ActionResult.PASS);
        net.fabricmc.fabric.api.event.player.UseBlockCallback.EVENT.register((p, w, h, hit) -> w.isClient() && block.test(p, h) ? net.minecraft.util.ActionResult.FAIL : net.minecraft.util.ActionResult.PASS);
        net.fabricmc.fabric.api.event.player.UseEntityCallback.EVENT.register((p, w, h, e, hit) -> w.isClient() && block.test(p, h) ? net.minecraft.util.ActionResult.FAIL : net.minecraft.util.ActionResult.PASS);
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
        return nbt.getString("pocketphone_toy", "");
    }

    /** True while a key is held down (works on any screen). */
    public static boolean keyDown(int glfwKey) {
        return org.lwjgl.glfw.GLFW.glfwGetKey(MinecraftClient.getInstance().getWindow().getHandle(), glfwKey) == org.lwjgl.glfw.GLFW.GLFW_PRESS;
    }
}
