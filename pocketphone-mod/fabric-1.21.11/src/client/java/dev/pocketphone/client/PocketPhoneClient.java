package dev.pocketphone.client;

import dev.pocketphone.PocketPhone;
import dev.pocketphone.net.Payloads;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.option.Perspective;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.util.InputUtil;
import net.minecraft.client.util.ScreenshotRecorder;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

import java.io.IOException;

public class PocketPhoneClient implements ClientModInitializer {
    public static KeyBinding openKey;

    private static int captureTicks = -1;
    private static boolean hudWasHidden;
    private static Perspective perspectiveAfterCapture;
    private static int ringTicks;

    @Override
    public void onInitializeClient() {
        openKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.pocketphone.open", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_P, KeyBinding.Category.create(PocketPhone.id("phone"))));

        PocketPhone.openPhoneHook = PocketPhoneClient::openPhone;

        ClientPlayNetworking.registerGlobalReceiver(Payloads.State.ID, (p, ctx) -> ClientPhone.apply(p.json()));
        ClientPlayNetworking.registerGlobalReceiver(Payloads.Notice.ID, (p, ctx) -> ClientPhone.onNotice(p));
        ClientPlayNetworking.registerGlobalReceiver(Payloads.Photo.ID, (p, ctx) -> ClientPhone.onPhoto(p));
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(ClientPhone::reset));

        HudRenderCallback.EVENT.register(PhoneHud::render);
        ClientTickEvents.END_CLIENT_TICK.register(PocketPhoneClient::tick);
    }

    public static boolean hasPhone(PlayerEntity player) {
        if (player == null) return false;
        if (player.isCreative()) return true;
        for (int i = 0; i < player.getInventory().size(); i++) {
            if (player.getInventory().getStack(i).isOf(PocketPhone.PHONE)) return true;
        }
        return false;
    }

    public static boolean holdingPhone(PlayerEntity player) {
        return player != null && (player.getMainHandStack().isOf(PocketPhone.PHONE) || player.getOffHandStack().isOf(PocketPhone.PHONE));
    }

    public static void openPhone() {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.currentScreen instanceof PhoneScreen || captureTicks >= 0) return;
        mc.setScreen(new PhoneScreen(null));
    }

    private static void tick(MinecraftClient mc) {
        while (openKey.wasPressed()) {
            if (mc.currentScreen == null) {
                if (hasPhone(mc.player)) openPhone();
                else if (mc.player != null) mc.player.sendMessage(Text.literal("You need a Phone in your inventory (craft one!)"), true);
            }
        }

        ClientPhone.Call call = ClientPhone.call;
        if (call != null && "INCOMING".equals(call.state)) {
            if (ringTicks++ % 30 == 0) ClientPhone.ring();
        } else {
            ringTicks = 0;
        }

        ClientPhone.toasts.removeIf(t -> System.currentTimeMillis() - t.shownAt() > 5000);

        if (captureTicks > 0 && --captureTicks == 0) {
            captureTicks = -1;
            ScreenshotRecorder.takeScreenshot(mc.getFramebuffer(), full -> {
                byte[] png = null;
                try (full) {
                    png = PhotoUtil.encodeForUpload(full);
                } catch (IOException e) {
                    PocketPhone.LOG.warn("Photo capture failed", e);
                }
                byte[] result = png;
                mc.execute(() -> {
                    mc.options.hudHidden = hudWasHidden;
                    if (perspectiveAfterCapture != null) mc.options.setPerspective(perspectiveAfterCapture);
                    mc.getSoundManager().play(net.minecraft.client.sound.PositionedSoundInstance.ui(
                            net.minecraft.sound.SoundEvents.BLOCK_NOTE_BLOCK_HAT.value(), 2.0f, 1.0f));
                    PhoneScreen screen = new PhoneScreen(PhoneScreen.App.POST);
                    screen.setCapturedPhoto(result);
                    mc.setScreen(screen);
                });
            });
        }
    }

    /** Closes the phone, hides the HUD for a few frames, then grabs the screen as a photo. */
    public static void capturePhoto(Perspective restoreTo) {
        MinecraftClient mc = MinecraftClient.getInstance();
        perspectiveAfterCapture = restoreTo;
        hudWasHidden = mc.options.hudHidden;
        mc.options.hudHidden = true;
        captureTicks = 3;
    }

    public static boolean capturing() {
        return captureTicks >= 0;
    }
}
