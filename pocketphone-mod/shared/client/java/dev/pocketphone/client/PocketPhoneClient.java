package dev.pocketphone.client;

import dev.pocketphone.PocketPhone;
import dev.pocketphone.compat.Compat;
import dev.pocketphone.net.ClipPayloads;
import dev.pocketphone.net.MapPayloads;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.option.Perspective;
import net.minecraft.sound.SoundEvents;
import org.lwjgl.glfw.GLFW;

public class PocketPhoneClient implements ClientModInitializer {
    public static KeyBinding openKey, pinKey, clipKey, alertKey, emoteKey, toyKey;

    private static int captureTicks = -1;
    private static boolean hudWasHidden;
    private static Perspective perspectiveAfterCapture;
    private static int ringTicks, debugTicks;
    private static double[] debugWalk;
    private static final boolean DEBUG_CALL = Boolean.getBoolean("pocketphone.debugCall");

    @Override
    public void onInitializeClient() {
        dev.pocketphone.compat.PhoneInHand.init();
        Cosmetics.init();
        openKey = KeyBindingHelper.registerKeyBinding(Compat.key("key.pocketphone.open", GLFW.GLFW_KEY_P));
        pinKey = KeyBindingHelper.registerKeyBinding(Compat.key("key.pocketphone.pin", GLFW.GLFW_KEY_O));
        clipKey = KeyBindingHelper.registerKeyBinding(Compat.key("key.pocketphone.clip", GLFW.GLFW_KEY_F8));
        alertKey = KeyBindingHelper.registerKeyBinding(Compat.key("key.pocketphone.alert", GLFW.GLFW_KEY_K));
        emoteKey = KeyBindingHelper.registerKeyBinding(Compat.key("key.pocketphone.emote", GLFW.GLFW_KEY_B));
        toyKey = KeyBindingHelper.registerKeyBinding(Compat.key("key.pocketphone.toy", GLFW.GLFW_KEY_G));
        Toys.init();

        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> client.execute(() -> {
            ClientPhone.onJoin(client);
            ClipClient.onJoin();
            MapStore.onJoin();
            Cosmetics.reset();
            Suggestions.reset();
            Places.reset();
            Groups.reset();
            Stories.reset();
            Trades.reset();
            MapExtras.reset();
            Emotes.reset();
            IntroPlayer.onJoin();
        }));
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(() -> {
            ClientPhone.reset();
            ClipClient.reset();
            MapStore.reset();
            Cosmetics.reset();
            Suggestions.reset();
            Places.reset();
            Groups.reset();
            Stories.reset();
            Trades.reset();
            MapExtras.reset();
            Emotes.reset();
            ReplayBuffer.clear();
            BehindView.clear();
            IntroPlayer.disconnected();
        }));
        ClientReceiveMessageEvents.ALLOW_CHAT.register((message, signed, sender, params, time) -> ClientPhone.onChatMessage(message));
        ClientReceiveMessageEvents.ALLOW_GAME.register((message, overlay) -> overlay || ClientPhone.onChatMessage(message));

        ClientPlayNetworking.registerGlobalReceiver(ClipPayloads.Feed.ID, (p, ctx) -> ctx.client().execute(() -> ClipClient.onFeed(p.json())));
        ClientPlayNetworking.registerGlobalReceiver(ClipPayloads.Data.ID, (p, ctx) -> ctx.client().execute(() -> ClipClient.onData(p)));
        ClientPlayNetworking.registerGlobalReceiver(ClipPayloads.Notice.ID, (p, ctx) -> ctx.client().execute(() -> ClipClient.onNotice(p)));

        ClientPlayNetworking.registerGlobalReceiver(dev.pocketphone.net.CosmeticPayloads.One.ID, (p, ctx) -> ctx.client().execute(() -> Cosmetics.onPayload(p)));
        ClientPlayNetworking.registerGlobalReceiver(MapPayloads.Down.ID, (p, ctx) -> ctx.client().execute(() -> MapStore.onDown(p)));

        HudRenderCallback.EVENT.register(PhoneHud::render);
        ClientTickEvents.END_CLIENT_TICK.register(PocketPhoneClient::tick);
    }

    public static void openPhone() {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.currentScreen instanceof PhoneScreen || captureTicks >= 0 || mc.player == null) return;
        mc.setScreen(new PhoneScreen(null));
    }

    private static void tick(MinecraftClient mc) {
        while (openKey.wasPressed()) if (mc.currentScreen == null) openPhone();
        while (pinKey.wasPressed()) {
            Settings st = Settings.get();
            st.sidePhone = !st.sidePhone;
            st.save();
            PhoneHud.bump();
        }
        while (clipKey.wasPressed()) ClipClient.saveLastSeconds();
        while (alertKey.wasPressed()) ClientPhone.sendAlert();
        while (emoteKey.wasPressed()) if (mc.currentScreen == null) mc.setScreen(new EmoteScreen(net.minecraft.client.util.InputUtil.fromTranslationKey(emoteKey.getBoundKeyTranslationKey()).getCode()));

        String debugApps = System.getProperty("pocketphone.debugApps");
        if (debugApps != null && mc.player != null) {
            // Developer preview only: opens each app in turn (screenshots are taken from outside).
            int t = ++debugTicks;
            if (t == 150) {
                Places.addHere("Base", "home");
                NotesApp.Note n = new NotesApp.Note();
                n.title = "Shopping";
                for (String s : new String[]{"Iron x32", "Redstone", "Glass panes"}) { NotesApp.Item it = new NotesApp.Item(); it.text = s; n.items.add(it); }
                n.items.get(0).done = true;
                NotesApp.notes().add(n);
                mc.setScreen(new PhoneScreen(PhoneScreen.App.HOME));
            }
            java.util.List<String> labels = new java.util.ArrayList<>();
            for (Apps.Entry e : Apps.ALL) labels.add(e.label());
            int k = (t - 250) / 80;
            if (t >= 250 && (t - 250) % 80 == 0 && k <= labels.size() && mc.currentScreen instanceof PhoneScreen ps) {
                if (k == labels.size()) ps.debugOpenHome(1);
                else {
                    String want = debugApps.isBlank() || debugApps.equals("all") ? labels.get(k) : debugApps;
                    for (Apps.Entry e : Apps.ALL) if (e.label().equalsIgnoreCase(want)) ps.debugOpen(e.app());
                }
                PocketPhone.LOG.info("DEBUGAPP {}", k < labels.size() ? labels.get(k) : "home2");
            }
        }
        if (System.getProperty("pocketphone.debugPerf") != null && mc.player != null) {
            // Developer test only: FPS in the log, and one recorded clip frame saved as a picture.
            int t = ++debugTicks;
            if (t % 100 == 0) PocketPhone.LOG.info("DEBUGPERF t={} fps={} clipSeconds={}", t, mc.getCurrentFps(), ReplayBuffer.seconds());
            if (t == 600 && ReplayBuffer.lastFrame() != null) {
                short[] f = ReplayBuffer.lastFrame();
                int fw = ReplayBuffer.frameW(), fh = ReplayBuffer.frameH();
                java.awt.image.BufferedImage bi = new java.awt.image.BufferedImage(fw, fh, java.awt.image.BufferedImage.TYPE_INT_RGB);
                for (int y = 0; y < fh; y++) for (int x = 0; x < fw; x++) bi.setRGB(x, y, ClipCodec.argb(f[y * fw + x]));
                try { javax.imageio.ImageIO.write(bi, "png", mc.runDirectory.toPath().resolve("debug-clipframe.png").toFile()); } catch (Exception ignored) {}
                PocketPhone.LOG.info("DEBUGPERF saved clip frame {}x{}", fw, fh);
            }
        }
        String debugVis = System.getProperty("pocketphone.debugVisuals");
        if (debugVis != null && mc.player != null) {
            // Developer preview only: turn on some visuals, show the app and the HUD, then the new games.
            int t = ++debugTicks;
            if (t == 150) {
                for (String id : new String[]{"coords", "compass", "fps", "clock", "speed", "keys", "armor", "days", "biome", "hotbar", "crosshair", "edge", "steps", "fireflies", "chunks"})
                    Settings.get().visuals.put(id, id.equals("fps") ? 2 : 1);
                mc.setScreen(new PhoneScreen(PhoneScreen.App.HOME));
            }
            if (t == 170 && mc.currentScreen instanceof PhoneScreen ps) { ps.debugOpen(Apps.VISUALS); PocketPhone.LOG.info("DEBUGAPP visuals"); }
            if (t == 260) { mc.setScreen(null); PocketPhone.LOG.info("DEBUGAPP hud"); }
            for (int g = 3; g <= 5; g++) if (t == 360 + (g - 3) * 120) {
                PhoneScreen ps = new PhoneScreen(PhoneScreen.App.HOME);
                mc.setScreen(ps);
                ps.debugOpen(Apps.GAMES);
                Apps.GAMES.debugStart(g);
                PocketPhone.LOG.info("DEBUGAPP game{}", g);
            }
            if (t == 320) {
                PhoneScreen ps = new PhoneScreen(PhoneScreen.App.HOME);
                mc.setScreen(ps);
                ps.debugOpen(Apps.GAMES);
                Apps.GAMES.debugStart(-1);
                PocketPhone.LOG.info("DEBUGAPP games");
            }
        }
        if (System.getProperty("pocketphone.debugToys") != null && mc.player != null) {
            // Developer preview only: the Toys app, then every toy once.
            int t = ++debugTicks;
            if (t == 150) { PhoneScreen ps = new PhoneScreen(PhoneScreen.App.HOME); mc.setScreen(ps); ps.debugOpen(Apps.TOYS); Settings.get().toy = 1; }
            if (t == 175) PocketPhone.LOG.info("DEBUGAPP toys");
            if (Boolean.getBoolean("pocketphone.debugToyItem")) {
                // the toy as an item: right-click it while looking at the ground (no real TNT may be placed)
                if (t == 190) Toys.giveItem(mc, Toys.ALL.get(1));
                if (t == 200) { mc.setScreen(null); mc.player.setPitch(75); }
                if (t == 210) mc.options.useKey.setPressed(true);
                if (t == 216) mc.options.useKey.setPressed(false);
                if (t == 214) { PocketPhone.LOG.info("DEBUGAPP item_fire"); PocketPhone.LOG.info("TOYITEM held={} stack={}", Toys.held(mc) == null ? "none" : Toys.held(mc).id(), mc.player.getMainHandStack().getName().getString()); }
                if (t == 250) {
                    var hit = mc.crosshairTarget;
                    String below = hit instanceof net.minecraft.util.hit.BlockHitResult bh ? mc.world.getBlockState(bh.getBlockPos()).toString() + " up=" + mc.world.getBlockState(bh.getBlockPos().up()) : "none";
                    PocketPhone.LOG.info("TOYITEM after {}", below); PocketPhone.LOG.info("DEBUGAPP item_after");
                }
                if (t > 250) debugTicks = 100000;
            }
            if (t == 260) {
                mc.setScreen(null);
                if (mc.getServer() != null) {
                    java.util.UUID id = mc.player.getUuid();
                    mc.getServer().execute(() -> {
                        var sp = mc.getServer().getPlayerManager().getPlayer(id);
                        if (sp == null) return;
                        sp.getAbilities().allowFlying = true;
                        sp.getAbilities().flying = true;
                        sp.sendAbilitiesUpdate();
                        sp.requestTeleport(sp.getX(), sp.getY() + 14, sp.getZ());
                    });
                }
            }
            if (t == 290) { mc.player.setPitch(28); mc.player.setYaw(mc.player.getYaw() + 180); }
            int k = (t - 300) / 40;
            if (t >= 300 && k < Toys.ALL.size()) {
                if ((t - 300) % 40 == 0) Toys.debugFire(k);
                if ((t - 300) % 40 == 14) PocketPhone.LOG.info("DEBUGAPP toy{}_{}", k < 10 ? "0" + k : k, Toys.ALL.get(k).id());
            }
        }
        if (System.getProperty("pocketphone.debugThumbs") != null && mc.player != null) {
            // Developer preview only: home icons, then the cosmetics with their 3D previews.
            int t = ++debugTicks;
            if (t == 150) mc.setScreen(new PhoneScreen(PhoneScreen.App.HOME));
            if (t == 200) PocketPhone.LOG.info("DEBUGAPP home");
            int[][] views = {{0, 0}, {0, 200}, {0, 420}, {1, 0}, {2, 0}, {3, 0}, {3, 260}};
            for (int i = 0; i < views.length; i++) {
                if (t == 240 + i * 50 && mc.currentScreen instanceof PhoneScreen ps) ps.debugCos(views[i][0], views[i][1]);
                if (t == 270 + i * 50) PocketPhone.LOG.info("DEBUGAPP cos{}", i);
            }
        }
        String debugBuild = System.getProperty("pocketphone.debugBuilder");
        if (debugBuild != null && mc.player != null) {
            // Developer test only: open a schematic, build it with commands, then show the app.
            int t = ++debugTicks;
            if (t == 60 && mc.getServer() != null) {
                var server = mc.getServer();
                server.execute(() -> { server.getPlayerManager().setCheatsAllowed(true); server.getPlayerManager().getPlayerList().forEach(server.getPlayerManager()::sendCommandTree); });
            }
            if (t == 120) {
                try { Builder.open(Schem.folder().resolve(debugBuild)); Builder.mode = Builder.COMMANDS; } catch (Exception e) { PocketPhone.LOG.warn("DEBUGBUILD", e); }
                PocketPhone.LOG.info("DEBUGBUILD open {} blocks={}", debugBuild, Builder.total);
            }
            if (t == 260) PocketPhone.LOG.info("DEBUGBUILD built done={} of {}", Builder.done, Builder.total);
            if (t == 300) { PhoneScreen ps = new PhoneScreen(PhoneScreen.App.HOME); mc.setScreen(ps); ps.debugOpen(Apps.BUILDER); PocketPhone.LOG.info("DEBUGBUILD app"); }
        }
        String debugWeb = System.getProperty("pocketphone.debugWeb");
        if (debugWeb != null && mc.player != null) {
            // Developer test only: open a page in the Browser app, then full screen.
            int t = ++debugTicks;
            if (t == 150) { BrowserApp.debugUrl = debugWeb; PhoneScreen ps = new PhoneScreen(PhoneScreen.App.HOME); mc.setScreen(ps); ps.debugOpen(Apps.BROWSER); }
            if (t % 100 == 0) PocketPhone.LOG.info("DEBUGWEB t={} installed={} ready={}", t, WebView.installed(), WebView.ready());
            if (t == 1400) { PocketPhone.LOG.info("DEBUGWEB full"); Apps.BROWSER.fullScreen(); }
        }
        String debugCos = System.getProperty("pocketphone.debugCos");
        if (debugCos != null && mc.player != null) {
            // Developer preview only: wear cosmetics, show the app, then look at yourself from the front.
            if (++debugTicks == 200) {
                Cosmetics.Look l = Cosmetics.Look.decode(debugCos);
                Settings st = Settings.get();
                st.cosPhone = l.phone(); st.cosHat = l.hat(); st.cosBack = l.back(); st.cosAura = l.aura(); st.cosKill = l.kill();
                st.cosPet = l.pet(); st.cosTrail = l.trail(); st.cosCape = l.cape(); st.cosSticker = l.sticker();
                PhoneScreen ps = new PhoneScreen(PhoneScreen.App.COSMETICS);
                mc.setScreen(ps);
                if (mc.getServer() != null) {
                    java.util.UUID id = mc.player.getUuid();
                    mc.getServer().execute(() -> {
                        var sp = mc.getServer().getPlayerManager().getPlayer(id);
                        if (sp == null) return;
                        sp.getAbilities().allowFlying = true;
                        sp.getAbilities().flying = true;
                        sp.sendAbilitiesUpdate();
                        sp.requestTeleport(sp.getX(), sp.getY() + 3, sp.getZ());
                    });
                }
            }
            if (debugTicks == 400) {
                mc.setScreen(null);
                mc.options.setPerspective(System.getProperty("pocketphone.debugCosBack") != null ? net.minecraft.client.option.Perspective.THIRD_PERSON_BACK : net.minecraft.client.option.Perspective.THIRD_PERSON_FRONT);
            }
            if (debugTicks == 430 && System.getProperty("pocketphone.debugEmote") != null) Emotes.start(Integer.getInteger("pocketphone.debugEmote"));
            if (debugTicks > 420 && debugTicks < 640 && Boolean.getBoolean("pocketphone.debugWalk")) {
                // walk in a slow circle so following pets and trails can be seen
                if (debugWalk == null) debugWalk = new double[]{mc.player.getX(), mc.player.getY(), mc.player.getZ()};
                double a = (debugTicks - 420) * 0.035;
                double nx = debugWalk[0] + Math.sin(a) * 5, nz = debugWalk[2] - Math.cos(a) * 5 + 5;
                float yaw = (float) Math.toDegrees(Math.atan2(-(nx - mc.player.getX()), nz - mc.player.getZ()));
                mc.player.setPosition(nx, debugWalk[1], nz);
                mc.player.setYaw(yaw); mc.player.setHeadYaw(yaw); mc.player.setBodyYaw(yaw);
                mc.player.setPitch(15);
            }
            if (debugTicks == 520) Cosmetics.preview(Cosmetics.KILLS.get(Settings.get().cosKill).id());
        }
        if (DEBUG_CALL && mc.player != null && ++debugTicks == 200) {
            // Developer preview only (-Dpocketphone.debugCall=true): a fake call with yourself.
            ClientPhone.Call c = new ClientPhone.Call();
            c.state = "ACTIVE"; c.peer = mc.player.getUuid(); c.name = mc.player.getName().getString();
            c.startedLocal = System.currentTimeMillis();
            if (Boolean.getBoolean("pocketphone.debugGroup")) {
                c.others.put(java.util.UUID.fromString("069a79f4-44e9-4726-a5be-fca90e38aaf5"), "Notch");
                c.others.put(java.util.UUID.fromString("853c80ef-3c37-49fd-aa49-938b674adae6"), "jeb_");
            }
            ClientPhone.call = c;
            mc.setScreen(new PhoneScreen(PhoneScreen.App.CALL));
            if (Boolean.getBoolean("pocketphone.debugHold") && mc.getServer() != null) {
                java.util.UUID id = mc.player.getUuid();
                String item = System.getProperty("pocketphone.debugItem", "torch");
                mc.getServer().execute(() -> {
                    var sp = mc.getServer().getPlayerManager().getPlayer(id);
                    if (sp == null) return;
                    sp.setStackInHand(net.minecraft.util.Hand.OFF_HAND, new net.minecraft.item.ItemStack(net.minecraft.item.Items.TORCH));
                    sp.getAbilities().allowFlying = true;
                    sp.getAbilities().flying = true;
                    sp.sendAbilitiesUpdate();
                    sp.requestTeleport(sp.getX(), sp.getY() + 3, sp.getZ());
                    if (item.contains("chest")) sp.equipStack(net.minecraft.entity.EquipmentSlot.CHEST, new net.minecraft.item.ItemStack(net.minecraft.item.Items.IRON_CHESTPLATE));
                });
            }
        }
        if (DEBUG_CALL && Boolean.getBoolean("pocketphone.debugHold") && debugTicks == 300) {
            mc.setScreen(null);
            mc.options.setPerspective(net.minecraft.client.option.Perspective.THIRD_PERSON_FRONT);
        }
        ClientPhone.tick(mc);
        ReplayBuffer.tick(mc);
        ClipClient.tick();
        VoiceCall.tick();
        ScreenShare.tick(mc);
        DebugDuo.tick(mc);
        IntroPlayer.tick(mc);
        Visuals.tick(mc);
        Toys.tick(mc);
        Companion.tick(mc);
        PreJoin.tick(mc);
        ClockApp.tick();
        ServerApp.tick(mc);
        Builder.tick(mc);
        PhoneHold.tick(mc);
        Cosmetics.tick(mc);
        Suggestions.tick(mc);
        Places.tick(mc);
        Badges.tick(mc);
        MusicApp.tick(mc);
        RingtoneApp.tick(mc);
        Stories.tick(mc);
        MapExtras.tick(mc);
        MapStore.tick(mc);

        ClientPhone.Call call = ClientPhone.call;
        if (call != null && "INCOMING".equals(call.state)) {
            if (ringTicks++ % 30 == 0) ClientPhone.ring();
        } else {
            ringTicks = 0;
        }
        ClientPhone.toasts.removeIf(t -> System.currentTimeMillis() - t.shownAt() > 5000);

        if (captureTicks > 0 && --captureTicks == 0) {
            Compat.capture(full -> {
                byte[] png = null;
                try (full) {
                    png = PhotoUtil.encodeForUpload(full);
                } catch (Exception e) {
                    PocketPhone.LOG.warn("Photo capture failed", e);
                }
                byte[] result = png;
                mc.execute(() -> {
                    captureTicks = -1;
                    mc.options.hudHidden = hudWasHidden;
                    if (perspectiveAfterCapture != null) mc.options.setPerspective(perspectiveAfterCapture);
                    Compat.sound(SoundEvents.BLOCK_NOTE_BLOCK_HAT.value(), 2.0f, Settings.get().volume);
                    PhoneScreen screen = new PhoneScreen(PhoneScreen.App.POST);
                    mc.setScreen(screen);
                    screen.setCapturedPhoto(result);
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
