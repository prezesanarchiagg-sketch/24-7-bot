package dev.pocketphone.client;

import dev.pocketphone.PocketPhone;
import dev.pocketphone.compat.Compat;
import dev.pocketphone.compat.VersionScreen;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ingame.InventoryScreen;
import net.minecraft.client.network.OtherClientPlayerEntity;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.option.Perspective;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.text.OrderedText;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;
import org.lwjgl.glfw.GLFW;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.SimpleDateFormat;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

/**
 * The open phone. It floats where you put it (drag the top bar), doesn't pause the game or hide the world,
 * and your movement keys keep working while you aren't typing. Everything is drawn in a fixed local size
 * (PhoneLayout.PW x PH) and then scaled, so the phone looks the same at any size.
 */
public class PhoneScreen extends VersionScreen {
    public enum App { HOME, MESSAGES, CHAT, FRIENDS, PROFILE, CALLS, CALL, CAMERA, POST, FEED, TIKI, TIKI_CLIPS, TIKI_EDIT, TIKI_ME, MAP, SETTINGS, COSMETICS, EXTRA }

    private static int PW = PhoneLayout.PW, PH = PhoneLayout.PH;
    static int sx = 5, sy = 5, sw = PW - 10, sh = PH - 10, top = sy + 14, bottom = sy + sh - 10;

    /** Phone, tablet or laptop: sizes come from {@link PhoneLayout#apply}. */
    private static final Integer DEBUG_DEVICE = Integer.getInteger("pocketphone.debugDevice"); // developer test only

    static void applyDevice() {
        PhoneLayout.apply(DEBUG_DEVICE != null ? DEBUG_DEVICE : Settings.get().device);
        PW = PhoneLayout.PW; PH = PhoneLayout.PH;
        sx = PhoneLayout.SX; sy = PhoneLayout.SY; sw = PhoneLayout.SW; sh = PhoneLayout.SH;
        top = sy + 14; bottom = sy + sh - 10;
    }

    static { applyDevice(); }
    private static final int BLUE = 0xFF0A84FF, GREEN = 0xFF34C759, RED = 0xFFFF3B30, PINK = 0xFFFF2D55, AMBER = 0xFFFFB300;
    private int BG, CARD, TEXT, SUB, LINE, BUBBLE, HEADER;

    private static App lastApp = App.HOME;
    private static MiniApp lastMini;
    private MiniApp mini;
    private boolean miniDragging;
    private static int homePage;
    final Ui ui = new Ui();
    private static UUID lastChat;

    private record Btn(int x, int y, int w, int h, Runnable action) {}

    private App app;
    private UUID chatWith, profileOf;
    private ClipClient.Draft editing;
    private int tikiIndex;
    private final Set<Long> viewed = new HashSet<>();
    private final List<Btn> buttons = new ArrayList<>();
    private double scroll;
    /** Smooth scrolling: the wheel moves the goal, scroll glides after it. */
    private double scrollGoal, scrollSeen;
    private long lastFrame;
    /** Direction of the last app switch (1 = deeper, -1 = back home) and when the home page changed. */
    private int appDir = 1, pageDir;
    private long pageAt;
    /** The button last pressed, for a short press flash. */
    private Btn pressed;
    private long pressedAt;
    private int maxScroll;
    private UUID confirmRemove;
    private boolean confirmReset;
    private Perspective perspectiveBeforeCamera;
    private boolean selfie;
    private long lastCallSeen = System.currentTimeMillis();

    // Text input (our own, so it scales with the phone)
    private String typing;
    private final Map<String, String> fields = new HashMap<>();

    // Placement and animation
    private float s = 1, ox, oy;
    private final long openedAt = System.currentTimeMillis();
    private long closingAt = -1, appAt;
    private boolean dragging;
    private float dragDX, dragDY;

    private byte[] captured;
    private Identifier capturedTex;
    private int capturedW, capturedH;

    public PhoneScreen(App app) {
        super(Text.literal("Phone"));
        this.chatWith = lastChat;
        if (app != null) this.app = app;
        else if (ClientPhone.call != null) this.app = App.CALL;
        else this.app = switch (lastApp) { case CAMERA, POST, CALL, TIKI_EDIT -> App.HOME; default -> lastApp; };
        if (this.app == App.CHAT && (chatWith == null || ClientPhone.friend(chatWith) == null)) this.app = App.MESSAGES;
        if (this.app == App.PROFILE) this.app = App.FRIENDS;
        if (this.app == App.EXTRA) {
            mini = lastMini;
            if (mini == null) this.app = App.HOME;
        }
        ClientPhone.lastActivity = System.currentTimeMillis();
    }

    public void setCapturedPhoto(byte[] png) {
        captured = png;
        if (png == null) return;
        try {
            NativeImage img = NativeImage.read(new ByteArrayInputStream(png));
            capturedW = img.getWidth();
            capturedH = img.getHeight();
            capturedTex = PocketPhone.id("captured");
            client().getTextureManager().registerTexture(capturedTex, Compat.texture(img));
        } catch (IOException e) {
            captured = null;
        }
    }

    private net.minecraft.client.MinecraftClient client() { return net.minecraft.client.MinecraftClient.getInstance(); }

    @Override public boolean shouldPause() { return false; }

    @Override
    protected void init() {
        enterApp(app);
        appAt = 0;
    }

    /** Home page change: icons glide in from the side, each column a little later. */
    private int homeSlide(int col) {
        if (!Settings.get().animations || pageDir == 0) return 0;
        float t = Gfx.ease((System.currentTimeMillis() - pageAt - col * 18) / 240f);
        return (int) ((1 - t) * 40 * pageDir);
    }

    // ------------------------------------------------------------------ app switching

    private void setHomePage(int p) {
        if (p == homePage) return;
        pageDir = p > homePage ? 1 : -1;
        pageAt = System.currentTimeMillis();
        homePage = p;
    }

    private void open(App next) {
        appDir = next == App.HOME ? -1 : 1;
        enterApp(next);
        appAt = System.currentTimeMillis();
    }

    private void enterApp(App next) {
        if (app == App.CAMERA && next != App.CAMERA && perspectiveBeforeCamera != null) {
            client().options.setPerspective(perspectiveBeforeCamera);
            perspectiveBeforeCamera = null;
        }
        if (next == App.CAMERA && perspectiveBeforeCamera == null) {
            perspectiveBeforeCamera = client().options.getPerspective();
            selfie = false;
            client().options.setPerspective(Perspective.FIRST_PERSON);
        }
        if (next == App.TIKI && Settings.get().handle.isBlank()) next = App.TIKI_ME;
        if (next == App.TIKI && ClipClient.canShare()) ClipClient.action("list", 0);
        if (next == App.PROFILE && profileOf != null) ClientPhone.send("profile", profileOf.toString());
        if (app != next) scroll = 0;
        if (app == App.EXTRA && mini != null && next != App.EXTRA) mini.closed();
        app = next;
        typing = null;
        confirmRemove = null;
        confirmReset = false;
        click();
    }

    private void click() {
        if (Settings.get().keyClicks && appAt != 0) Compat.sound(net.minecraft.sound.SoundEvents.UI_BUTTON_CLICK.value(), 1.6f, 0.25f * Settings.get().volume);
    }

    @Override
    public void close() {
        if (Settings.get().animations && closingAt < 0) {
            closingAt = System.currentTimeMillis();
            typing = null;
        } else if (closingAt < 0 || !Settings.get().animations) {
            client().setScreen(null);
        }
    }

    @Override
    public void removed() {
        if (perspectiveBeforeCamera != null && !PocketPhoneClient.capturing()) client().options.setPerspective(perspectiveBeforeCamera);
        lastApp = app;
        lastMini = mini;
        if (mini != null) mini.closed();
        lastChat = chatWith;
        if (capturedTex != null) client().getTextureManager().destroyTexture(capturedTex);
        ClientPhone.lastActivity = System.currentTimeMillis();
    }

    // ------------------------------------------------------------------ rendering

    @Override
    public void renderBackground(DrawContext ctx, int mouseX, int mouseY, float delta) {
        // No blur or dark overlay: the world stays visible next to the phone.
    }

    private void theme() {
        boolean d = Settings.get().darkMode;
        BG = d ? 0xFF000000 : 0xFFF2F2F7;
        CARD = d ? 0xFF1C1C1E : 0xFFFFFFFF;
        TEXT = d ? 0xFFFFFFFF : 0xFF1C1C1E;
        SUB = 0xFF8E8E93;
        LINE = d ? 0xFF38383A : 0xFFD1D1D6;
        BUBBLE = d ? 0xFF3A3A3C : 0xFFE5E5EA;
        HEADER = d ? 0xFF111113 : 0xFFF9F9FB;
    }

    @Override
    public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
        Settings st = Settings.get();
        applyDevice();
        ui.x = sx; ui.y = sy; ui.w = sw; ui.h = sh; ui.top = top; ui.bottom = bottom;
        theme();
        long now = System.currentTimeMillis();
        if (app == App.CALL && ClientPhone.call == null && lastCallSeen + 2500 < now) open(App.HOME);
        if (ClientPhone.call != null) lastCallSeen = now;
        if (ClientPhone.call != null && "INCOMING".equals(ClientPhone.call.state) && app != App.CALL) open(App.CALL);

        // Where the phone goes, and the open/close animation
        s = PhoneLayout.openScale(width, height);
        float[] c = PhoneLayout.centre(width, height, s);
        float t = st.animations ? Gfx.ease((now - openedAt) / 230f) : 1;
        if (closingAt >= 0) {
            t = st.animations ? 1 - Gfx.ease((now - closingAt) / 180f) : 0;
            if (t <= 0) { client().setScreen(null); return; }
        }
        float shake = st.animations && ClientPhone.call != null && "INCOMING".equals(ClientPhone.call.state) && now % 1000 < 450
                ? (float) Math.sin(now / 18.0) * 2.5f : 0;
        ox = c[0] - PW * s / 2 + shake;
        oy = c[1] - PH * s / 2 + (1 - t) * (height - c[1] + PH * s / 2 + 10);
        float rot = (1 - t) * 12 * (c[0] > width / 2f ? 1 : -1);

        buttons.clear();
        Compat.push(ctx);
        Compat.translate(ctx, ox, oy);
        Compat.scale(ctx, s, s);
        if (rot != 0) {
            Compat.translate(ctx, PW / 2f, PH / 2f);
            Compat.rotate(ctx, rot);
            Compat.translate(ctx, -PW / 2f, -PH / 2f);
        }
        // Body
        PhoneSkin.draw(ctx, st.cosPhone, PW, PH, dragging ? BLUE : 0, 0xFF);
        int[] wp = Theme.wallpaper();
        switch (app) {
            case HOME -> ctx.fillGradient(sx, sy, sx + sw, sy + sh, wp[0], wp[1]);
            case CAMERA -> {}
            case CALL -> ctx.fillGradient(sx, sy, sx + sw, sy + sh, 0xFF1F2A33, 0xFF0B0F12);
            case TIKI, TIKI_EDIT -> ctx.fill(sx, sy, sx + sw, sy + sh, 0xFF000000);
            case EXTRA -> ctx.fill(sx, sy, sx + sw, sy + sh, mini != null && mini.dark() ? 0xFF000000 : BG);
            default -> ctx.fill(sx, sy, sx + sw, sy + sh, BG);
        }

        int lx = (int) ((mouseX - ox) / s), ly = (int) ((mouseY - oy) / s);
        clip(ctx, sx, sy, sx + sw, sy + sh);
        glideScroll(now, st.animations);
        // Switching apps: the new one slides in a little and fades up
        float slide = st.animations && appAt > 0 && app != App.CAMERA ? 1 - Gfx.ease((now - appAt) / 220f) : 0;
        if (slide > 0) {
            Compat.push(ctx);
            Compat.translate(ctx, slide * 22 * appDir, 0);
        }
        switch (app) {
            case HOME -> drawHome(ctx);
            case MESSAGES -> drawMessages(ctx);
            case CHAT -> drawChat(ctx);
            case FRIENDS -> drawFriends(ctx);
            case PROFILE -> drawProfile(ctx);
            case CALLS -> drawCalls(ctx);
            case CALL -> drawCall(ctx);
            case CAMERA -> drawCamera(ctx);
            case POST -> drawPost(ctx);
            case FEED -> drawFeed(ctx);
            case TIKI -> drawTiki(ctx);
            case TIKI_CLIPS -> drawTikiClips(ctx);
            case TIKI_EDIT -> drawTikiEdit(ctx);
            case TIKI_ME -> drawTikiMe(ctx);
            case MAP -> drawMap(ctx);
            case SETTINGS -> drawSettings(ctx, lx, ly);
            case COSMETICS -> drawCosmetics(ctx);
            case EXTRA -> {
                ui.ctx = ctx;
                if (mini != null) mini.draw(ui);
            }
        }
        if (slide > 0) {
            Compat.pop(ctx);
            int base = app == App.HOME ? wp[0] : (app == App.CALL || app == App.TIKI ? 0xFF000000 : BG);
            ctx.fill(sx, sy, sx + sw, sy + sh, Gfx.alpha(base, slide * 0.85f));
        } else if (st.animations) {
            drawTouch(ctx, lx, ly, now);
        }
        drawStatusBar(ctx);
        ctx.disableScissor();

        boolean dark = app == App.HOME || app == App.CAMERA || app == App.CALL || app == App.TIKI || app == App.TIKI_EDIT || (app == App.EXTRA && mini != null && mini.dark()) || st.darkMode;
        ctx.fill(sx + sw / 2 - 18, sy + sh - 5, sx + sw / 2 + 18, sy + sh - 3, dark ? 0xFFFFFFFF : 0xFF1C1C1E);
        if (app != App.HOME) buttons.add(new Btn(sx + sw / 2 - 24, sy + sh - 9, 48, 9, () -> open(App.HOME)));
        Compat.pop(ctx);

        // Hint under the phone
        String key = PocketPhoneClient.openKey.getBoundKeyLocalizedText().getString();
        String hint = typing != null ? "Enter to send · Esc to stop typing" : "WASD walk · drag top bar to move · " + key + "/Esc close";
        float hy = oy + PH * s + 3;
        if (hy + 6 > height) hy = oy - 8;
        Gfx.text(ctx, hint, ox + PW * s / 2, hy, 0xFFDDDDDD, 0.6f, true, true);
    }

    /** Scroll glides after the wheel instead of jumping 14 pixels at a time. */
    private void glideScroll(long now, boolean animate) {
        float dt = lastFrame == 0 ? 0.016f : Math.min(0.1f, (now - lastFrame) / 1000f);
        lastFrame = now;
        if (scroll != scrollSeen) scrollGoal = scroll; // something else set it (new app, new tab...)
        scrollGoal = Math.max(0, Math.min(maxScroll, scrollGoal));
        if (!animate || Math.abs(scrollGoal - scroll) < 0.3) scroll = scrollGoal;
        else scroll += (scrollGoal - scroll) * (1 - Math.exp(-dt * 16));
        scrollSeen = scroll;
    }

    /** A soft highlight under the mouse and a quick flash on the button you pressed. */
    private void drawTouch(DrawContext ctx, int lx, int ly, long now) {
        boolean darkBg = app == App.HOME || app == App.CALL || app == App.TIKI || app == App.TIKI_EDIT || app == App.CAMERA
                || (app == App.EXTRA && mini != null && mini.dark()) || Settings.get().darkMode;
        int tint = darkBg ? 0xFFFFFF : 0x000000;
        if (pressed != null && now - pressedAt < 220) {
            float a = 1 - (now - pressedAt) / 220f;
            Gfx.roundRect(ctx, pressed.x(), pressed.y(), pressed.x() + pressed.w(), pressed.y() + pressed.h(), Math.min(7, Math.min(pressed.w(), pressed.h()) / 2),
                    ((int) (a * 0x30) << 24) | tint);
        }
        if (lx < sx || ly < sy || lx >= sx + sw || ly >= sy + sh) return;
        for (int i = buttons.size() - 1; i >= 0; i--) {
            Btn b = buttons.get(i);
            if (b.action() == null || !Gfx.inside(lx, ly, b.x(), b.y(), b.w(), b.h())) continue;
            if (b.w() * b.h() > sw * sh / 3) return; // huge invisible areas: no highlight
            Gfx.roundRect(ctx, b.x(), b.y(), b.x() + b.w(), b.y() + b.h(), Math.min(7, Math.min(b.w(), b.h()) / 2), (darkBg ? 0x16000000 : 0x0D000000) | tint);
            return;
        }
    }

    private void clip(DrawContext ctx, int x1, int y1, int x2, int y2) {
        Compat.scissor(ctx, x1, y1, x2, y2, ox, oy, s);
    }

    private static final Map<UUID, OtherClientPlayerEntity> fakes = new HashMap<>();
    private static Object fakesWorld;

    /** A stand-in copy of a player (skin from the tab list), so video works at any distance. */
    private OtherClientPlayerEntity fake(UUID uuid) {
        var mc = client();
        if (mc.world == null || mc.getNetworkHandler() == null) return null;
        if (fakesWorld != mc.world) { fakes.clear(); fakesWorld = mc.world; }
        return fakes.computeIfAbsent(uuid, u -> {
            PlayerListEntry e = mc.getNetworkHandler().getPlayerListEntry(u);
            return e == null ? null : new dev.pocketphone.compat.FakePlayer(mc.world, e.getProfile());
        });
    }

    /**
     * Video call picture, vlog style: the player's skin from the chest up, looking into the camera,
     * with their arm reaching out to hold the phone, and a little handheld wobble.
     */
    private void vlog(DrawContext ctx, UUID who, int x1, int y1, int x2, int y2, boolean talking, UUID seed) {
        long now = System.currentTimeMillis();
        double t = now / 1000.0 + (seed.getLeastSignificantBits() & 0xFF);
        boolean anim = Settings.get().animations;
        int w = x2 - x1, h = y2 - y1;
        // Background: a sky that matches where they are
        ClientPhone.Waypoint wp = ClientPhone.waypoints.get(who);
        String dim = who.equals(ClientPhone.me) ? ClientPhone.dimension() : wp != null ? wp.dim : "";
        int skyTop = 0xFF6FA8FF, skyBottom = 0xFFB9DCFF, ground = 0xFF5DA03A;
        if (dim.contains("nether")) { skyTop = 0xFF3A0A0A; skyBottom = 0xFF8A2A14; ground = 0xFF5A1A1A; }
        else if (dim.contains("end")) { skyTop = 0xFF0E0A1A; skyBottom = 0xFF2A2140; ground = 0xFFDCD9A0; }
        // What's behind them, from the explored map; plain sky and grass if we don't know where they are.
        int res = w < 60 ? 2 : 1;
        Identifier behind = Settings.get().callScenery ? BehindView.render(who, Math.max(8, w * res * 2 / 2), Math.max(8, h * res)) : null;
        if (behind != null) {
            Compat.texture(ctx, behind, x1, y1, w, h, BehindView.width(who), BehindView.height(who));
        } else {
            ctx.fillGradient(x1, y1, x2, y2 - h / 4, skyTop, skyBottom);
            ctx.fill(x1, y2 - h / 4, x2, y2, ground);
            ctx.fill(x1, y2 - h / 4, x2, y2 - h / 4 + 1, 0x30000000);
        }

        float bobX = anim ? (float) (Math.sin(t * 1.3) * 1.2 + Math.sin(t * 3.1) * 0.4) : 0;
        float bobY = anim ? (float) (Math.cos(t * 1.7) * 1.0) : 0;
        int cxp = x1 + w / 2;
        OtherClientPlayerEntity e = fake(who);
        if (e == null) {
            int hs = Math.min(w, h) / 2;
            Gfx.head(ctx, who, cxp - hs / 2, y1 + h / 4, hs);
            return;
        }
        // Waist-up framing, head near the top of the picture.
        float unit = h * 0.6f;               // pixels per block (phone-local)
        float yOff = 0.33f;
        float centreH = 0.9f + yOff;          // block height that lands in the middle of the box
        int ex1 = Math.round(x1 + bobX), ey1 = Math.round(y1 + bobY);
        float lookX = anim ? (float) (Math.sin(t * 0.6) * w * 0.10) : 0;
        float lookY = anim ? (float) (Math.sin(t * 0.9) * h * 0.03) : 0;
        float eyeY = y1 + h / 2f - (1.62f - centreH) * unit;
        entity(ctx, ex1, ey1, ex1 + w, ey1 + h, unit, yOff, cxp + lookX, eyeY + lookY, e, x1, y1, x2, y2);

        // Their right arm reaches towards the camera (bottom-left), holding the phone that films them.
        Identifier skin = Compat.skinTexture(who);
        boolean slim = Compat.slimArms(who);
        float shoulderY = y1 + h / 2f - (1.38f - centreH) * unit + bobY;
        float shoulderX = cxp - 0.37f * unit + bobX;
        float tipX = x1 - w * 0.02f, tipY = y2 - h * 0.06f;
        float dx = tipX - shoulderX, dy = tipY - shoulderY;
        int len = Math.round((float) Math.sqrt(dx * dx + dy * dy));
        int aw = slim ? 3 : 4;
        int w1 = Math.round(unit * 0.27f), w2 = Math.round(unit * 0.42f);
        clip(ctx, x1, y1, x2, y2);
        Compat.push(ctx);
        Compat.translate(ctx, shoulderX, shoulderY);
        Compat.rotate(ctx, (float) Math.toDegrees(Math.atan2(-dx, dy)));
        int half = len / 2;
        // upper arm (narrow, further away) then forearm and hand (wider, closer to the camera)
        Compat.skinPart(ctx, skin, -w1 / 2, -2, w1, half + 2, 44, 20, aw, 6);
        Compat.skinPart(ctx, skin, -w1 / 2, -2, w1, half + 2, 44, 36, aw, 6);
        Compat.skinPart(ctx, skin, -w2 / 2, half, w2, len - half, 44, 26, aw, 6);
        Compat.skinPart(ctx, skin, -w2 / 2, half, w2, len - half, 44, 42, aw, 6);
        ctx.fillGradient(-w2 / 2, half, w2 / 2, len, 0x00000000, 0x40000000);
        // the phone itself, peeking in at the edge of the shot
        Gfx.roundRect(ctx, -w2 / 2 - 3, len - 14, w2 / 2 + 3, len + 30, 3, 0xFF1C1C1E);
        ctx.fill(-w2 / 2 - 1, len - 12, w2 / 2 + 1, len - 11, 0xFF3A3A3C);
        Compat.pop(ctx);
        ctx.disableScissor();

        if (talking) {
            ctx.fill(x1, y1, x2, y1 + 1, GREEN); ctx.fill(x1, y2 - 1, x2, y2, GREEN);
            ctx.fill(x1, y1, x1 + 1, y2, GREEN); ctx.fill(x2 - 1, y1, x2, y2, GREEN);
        }
    }

    /** Draws a living entity at phone-local coordinates, outside the phone's scaling. */
    private void entity(DrawContext ctx, int x1, int y1, int x2, int y2, float unit, float yOff, float lookX, float lookY,
                        LivingEntity e, int cx1, int cy1, int cx2, int cy2) {
        Compat.pop(ctx);
        int X1 = Math.round(ox + x1 * s), Y1 = Math.round(oy + y1 * s), X2 = Math.round(ox + x2 * s), Y2 = Math.round(oy + y2 * s);
        int CX1 = Math.round(ox + cx1 * s), CY1 = Math.round(oy + cy1 * s), CX2 = Math.round(ox + cx2 * s), CY2 = Math.round(oy + cy2 * s);
        ctx.enableScissor(CX1, CY1, CX2, CY2);
        InventoryScreen.drawEntity(ctx, X1, Y1, X2, Y2, Math.max(4, Math.round(unit * s)), yOff, ox + lookX * s, oy + lookY * s, e);
        ctx.disableScissor();
        Compat.afterEntity(ctx);
        Compat.push(ctx);
        Compat.translate(ctx, ox, oy);
        Compat.scale(ctx, s, s);
    }

    private void drawStatusBar(DrawContext ctx) {
        boolean dark = app == App.HOME || app == App.CAMERA || app == App.CALL || app == App.TIKI || app == App.TIKI_EDIT || (app == App.EXTRA && mini != null && mini.dark()) || Settings.get().darkMode;
        int c = dark ? 0xFFFFFFFF : TEXT;
        if (app == App.CAMERA || app == App.TIKI || app == App.TIKI_EDIT) ctx.fill(sx, sy, sx + sw, sy + 13, 0xAA000000);
        else if (app != App.HOME && app != App.CALL) ctx.fill(sx, sy, sx + sw, sy + 13, BG);
        small(ctx, LocalDateTime.now().format(DateTimeFormatter.ofPattern(Settings.get().clock24 ? "HH:mm" : "h:mm")), sx + 8, sy + 4, c, 0.75f);
        ctx.fill(sx + sw / 2 - 14, sy + 2, sx + sw / 2 + 14, sy + 9, 0xFF000000);
        if (ReplayBuffer.recording()) Gfx.fillCircle(ctx, sx + sw / 2 + 10, sy + 5, 2, 0xFFFF3B30);
        if (Settings.get().doNotDisturb) small(ctx, "☾", sx + 34, sy + 3, c, 0.75f);
        int bx = sx + sw - 22;
        boolean signal = ClientPhone.serverHasPhone();
        for (int i = 0; i < 4; i++) {
            int bh = 2 + i;
            ctx.fill(bx - 14 + i * 3, sy + 9 - bh, bx - 12 + i * 3, sy + 9, signal ? c : (c & 0x40FFFFFF));
        }
        ctx.fill(bx, sy + 4, bx + 13, sy + 9, c);
        ctx.fill(bx + 1, sy + 5, bx + 12, sy + 8, 0xFF000000);
        ctx.fill(bx + 1, sy + 5, bx + 10, sy + 8, c);
        ctx.fill(bx + 13, sy + 5, bx + 14, sy + 8, c);
        // Drag handle: the whole status bar
        buttons.add(0, new Btn(sx, sy, sw, 12, null));
    }

    private void header(DrawContext ctx, String title, App back) {
        if (back != null) {
            ctx.drawText(textRenderer, "‹", sx + 5, top + 1, BLUE, false);
            buttons.add(new Btn(sx, top - 2, 18, 14, () -> open(back)));
        }
        ctx.drawText(textRenderer, Text.literal(title).formatted(Formatting.BOLD), back != null ? sx + 14 : sx + 6, top + 1, TEXT, false);
    }

    // ------------------------------------------------------------------ mini apps

    void debugOpen(MiniApp m) { openMini(m); }
    void debugCos(int tab, int sc) { open(App.COSMETICS); cosTab = tab; scroll = sc; scrollGoal = sc; }
    void debugOpenHome(int page) { homePage = page; open(App.HOME); }

    void openMini(MiniApp m) {
        if (mini != null && mini != m && app == App.EXTRA) mini.closed();
        mini = m;
        open(App.EXTRA);
        m.opened(ui);
    }

    /** Drawing kit for apps in their own files ({@link MiniApp}). Coordinates are phone pixels. */
    public final class Ui {
        public DrawContext ctx;
        public int x = sx, y = sy, w = sw, h = sh, top = PhoneScreen.top, bottom = PhoneScreen.bottom;
        public static final int BLUE = PhoneScreen.BLUE, GREEN = PhoneScreen.GREEN, RED = PhoneScreen.RED, PINK = PhoneScreen.PINK, AMBER = PhoneScreen.AMBER;

        public int bg() { return BG; }
        public int card() { return CARD; }
        public int text() { return TEXT; }
        public int sub() { return SUB; }
        public int line() { return LINE; }
        public int bubble() { return BUBBLE; }

        public void header(String title) { PhoneScreen.this.header(ctx, title, App.HOME); }
        public void header(String title, Runnable back) {
            ctx.drawText(textRenderer, "‹", sx + 5, PhoneScreen.top + 1, PhoneScreen.BLUE, false);
            buttons.add(new Btn(sx, PhoneScreen.top - 2, 18, 14, back));
            ctx.drawText(textRenderer, Text.literal(title).formatted(Formatting.BOLD), sx + 14, PhoneScreen.top + 1, TEXT, false);
        }
        public void text(String s, int x, int y, int color, float scale) { small(ctx, s, x, y, color, scale); }
        public void center(String s, int x, int y, int color, float scale) { small(ctx, s, x, y, color, scale, true); }
        public void big(String s, float x, float y, int color, float scale, boolean centered) { Gfx.text(ctx, s, x, y, color, scale, centered, true); }
        public void fill(int x1, int y1, int x2, int y2, int color) { ctx.fill(x1, y1, x2, y2, color); }
        public void gradient(int x1, int y1, int x2, int y2, int top, int bottom) { ctx.fillGradient(x1, y1, x2, y2, top, bottom); }
        public void round(int x1, int y1, int x2, int y2, int r, int color) { Gfx.roundRect(ctx, x1, y1, x2, y2, r, color); }
        public void circle(int cx, int cy, int r, int color) { Gfx.fillCircle(ctx, cx, cy, r, color); }
        public void head(java.util.UUID id, int x, int y, int size) { Gfx.head(ctx, id, x, y, size); }
        public void image(net.minecraft.util.Identifier id, int x, int y, int w, int h, int texW, int texH) { Compat.texture(ctx, id, x, y, w, h, texW, texH); }
        public void pill(int x, int y, int w, String label, int color, Runnable action) { PhoneScreen.this.pill(ctx, x, y, w, label, color, action); }
        public void button(int x, int y, int w, int h, Runnable action) { buttons.add(new Btn(x, y, w, h, action)); }
        public void input(String name, int x, int y, int w, String placeholder) { drawInput(ctx, "m:" + name, x, y, w, placeholder); }
        public String value(String name) { return fields.getOrDefault("m:" + name, ""); }
        public void setValue(String name, String v) { fields.put("m:" + name, v); }
        public void type(String name) { startTyping("m:" + name); }
        public boolean typing() { return typing != null; }
        public void stopTyping() { typing = null; }
        public void row(java.util.UUID id, String name, String sub, int y) { PhoneScreen.this.row(ctx, id, name, sub, y); }
        public int rowButton(int y, int slot, String glyph, int color, Runnable action) { return PhoneScreen.this.rowButton(ctx, y, slot, glyph, color, action); }
        public int section(String title, int y) { return PhoneScreen.this.section(ctx, title, y); }
        public void clip(int x1, int y1, int x2, int y2) { PhoneScreen.this.clip(ctx, x1, y1, x2, y2); }
        public void unclip() { ctx.disableScissor(); }
        public int scroll() { return (int) scroll; }
        public void maxScroll(int m) { maxScroll = Math.max(0, m); scroll = Math.min(scroll, maxScroll); }
        public void resetScroll() { scroll = 0; }
        public String trim(String s, int width) { return PhoneScreen.this.trim(s, width); }
        public int width(String s) { return textRenderer.getWidth(s); }
        public void home() { open(App.HOME); }
        public void openChat(java.util.UUID id) { PhoneScreen.this.openChat(id); }
        public void openCall() { open(App.CALL); }
        public void openMap() { open(App.MAP); }
        public void openMini(MiniApp m) { PhoneScreen.this.openMini(m); }
        public void tabs(String[] names, int selected, int y, int color, java.util.function.IntConsumer pick) {
            int tw = (sw - 8) / names.length;
            for (int i = 0; i < names.length; i++) {
                int x = sx + 4 + i * tw;
                boolean on = selected == i;
                Gfx.roundRect(ctx, x, y, x + tw - 2, y + 12, 6, on ? color : BUBBLE);
                small(ctx, trim(names[i], (int) ((tw - 6) / 0.7f)), x + tw / 2 - 1, y + 3, on ? 0xFFFFFFFF : TEXT, 0.7f, true);
                int t = i;
                buttons.add(new Btn(x, y, tw - 2, 12, () -> { pick.accept(t); scroll = 0; }));
            }
        }
        public void toggle(int x, int y, boolean on, Runnable action) { PhoneScreen.this.toggle(ctx, x, y, on, action); }
    }

    // ------------------------------------------------------------------ COSMETICS

    private int cosTab, cosPrevY, cosPrevH;
    private float cosYaw = 20;
    private boolean cosDragging;
    private double cosLastX;
    private long cosSpinAt;
    private static dev.pocketphone.compat.FakePlayer cosModel;
    private static Object cosWorld;

    private void drawCosmetics(DrawContext ctx) {
        header(ctx, "Cosmetics", App.HOME);
        Settings st = Settings.get();
        var mc = client();
        // 3D preview of you, spinning (drag to turn)
        cosPrevY = top + 13;
        cosPrevH = 92;
        int pTop = cosPrevY, pBot = cosPrevY + cosPrevH;
        ctx.fillGradient(sx, pTop, sx + sw, pBot, 0xFF1A1033, 0xFF3A1F6E);
        for (int i = 0; i < 18; i++) {
            int gx = sx + (int) ((i * 37 + 11) % sw), gy = pTop + (int) ((i * 53 + 7) % cosPrevH);
            if (Math.sin(System.currentTimeMillis() / 400.0 + i) > 0.3) ctx.fill(gx, gy, gx + 1, gy + 1, 0xAAFFFFFF);
        }
        ctx.fill(sx, pBot - 14, sx + sw, pBot, 0x33000000);
        if (!cosDragging && System.currentTimeMillis() - cosSpinAt > 2500) cosYaw += 0.8f;
        if (mc.world != null && mc.player != null) {
            if (cosWorld != mc.world || cosModel == null) {
                PlayerListEntry e = mc.getNetworkHandler() == null ? null : mc.getNetworkHandler().getPlayerListEntry(mc.player.getUuid());
                cosModel = e == null ? null : new dev.pocketphone.compat.FakePlayer(mc.world, e.getProfile());
                cosWorld = mc.world;
            }
            if (cosModel != null) {
                cosModel.age = mc.player.age;
                cosModel.setPosition(mc.player.getX(), mc.player.getY() + 4000, mc.player.getZ()); // far from the camera, so no name tag
                cosModel.setStackInHand(net.minecraft.util.Hand.MAIN_HAND, mc.player.getMainHandStack().copy());
                cosModel.setStackInHand(net.minecraft.util.Hand.OFF_HAND, mc.player.getOffHandStack().copy());
                cosModel.getDataTracker().set(dev.pocketphone.compat.FakePlayer.PARTS, (byte) (cosTab == 1 ? 0xFF : 0x7F));
                Compat.pop(ctx);
                int X1 = Math.round(ox + sx * s), Y1 = Math.round(oy + pTop * s), X2 = Math.round(ox + (sx + sw) * s), Y2 = Math.round(oy + pBot * s);
                Compat.drawEntitySpin(ctx, X1, Y1, X2, Y2, 25 * s, 0.05f, cosYaw, cosModel);
                Compat.afterEntity(ctx);
                Compat.push(ctx);
                Compat.translate(ctx, ox, oy);
                Compat.scale(ctx, s, s);
            }
        }
        small(ctx, "Drag to spin", sx + sw / 2, pBot - 10, 0xCCFFFFFF, 0.6f, true);

        // Tabs
        String[] tabs = {"Wear", "Phone", "Pets", "Effects", "Emotes"};
        int ty = pBot + 3, tw = (sw - 8) / tabs.length;
        for (int i = 0; i < tabs.length; i++) {
            int x = sx + 4 + i * tw;
            boolean on = cosTab == i;
            Gfx.roundRect(ctx, x, ty, x + tw - 2, ty + 12, 6, on ? 0xFFE040FB : BUBBLE);
            small(ctx, tabs[i], x + tw / 2 - 1, ty + 3, on ? 0xFFFFFFFF : TEXT, 0.62f, true);
            int t = i;
            buttons.add(new Btn(x, ty, tw - 2, 12, () -> { cosTab = t; scroll = 0; }));
        }

        // Items
        int listTop = ty + 15;
        clip(ctx, sx, listTop, sx + sw, bottom);
        int y = listTop - (int) scroll;
        int start = y;
        switch (cosTab) {
            case 0 -> {
                y = cosSection(ctx, y, "HEAD");
                y = cosGrid(ctx, y, Thumbs.Kind.HAT, Cosmetics.HATS, st.cosHat, i -> st.cosHat = i);
                y = cosSection(ctx, y, "BACK");
                y = cosGrid(ctx, y, Thumbs.Kind.BACK, Cosmetics.BACKS, st.cosBack, i -> st.cosBack = i);
                y = cosSection(ctx, y, "CAPE");
                y = cosGrid(ctx, y, Thumbs.Kind.CAPE, Cosmetics.CAPES, st.cosCape, i -> st.cosCape = i);
            }
            case 1 -> {
                y = cosSection(ctx, y, "PHONE DESIGN (others see it in your hand)");
                y = cosGrid(ctx, y, Thumbs.Kind.PHONE, Cosmetics.PHONES, st.cosPhone, i -> st.cosPhone = i);
                y = cosSection(ctx, y, "STICKER ON THE BACK");
                y = cosGrid(ctx, y, Thumbs.Kind.STICKER, Cosmetics.STICKERS, st.cosSticker, i -> st.cosSticker = i);
            }
            case 2 -> {
                y = cosSection(ctx, y, "A PET THAT FLOATS NEXT TO YOU");
                y = cosGrid(ctx, y, Thumbs.Kind.PET, Cosmetics.PETS, st.cosPet, i -> st.cosPet = i);
            }
            case 3 -> {
                y = cosSection(ctx, y, "AURA AROUND YOU");
                y = cosGrid(ctx, y, Thumbs.Kind.AURA, Cosmetics.AURAS, st.cosAura, i -> st.cosAura = i);
                y = cosSection(ctx, y, "TRAIL WHEN YOU WALK");
                y = cosGrid(ctx, y, Thumbs.Kind.TOKEN, Cosmetics.TRAILS, st.cosTrail, i -> st.cosTrail = i);
                y = cosSection(ctx, y, "WHEN YOU KILL SOMETHING");
                y = cosGrid(ctx, y, Thumbs.Kind.TOKEN, Cosmetics.KILLS, st.cosKill, i -> st.cosKill = i);
                if (st.cosKill > 0) {
                    String k = Cosmetics.KILLS.get(st.cosKill).id();
                    pill(ctx, sx + 6, y + 2, sw - 12, "▶ Try kill effect", 0xFFE040FB, () -> Cosmetics.preview(k));
                    y += 20;
                }
            }
            default -> {
                String ek = PocketPhoneClient.emoteKey.getBoundKeyLocalizedText().getString();
                y = cosSection(ctx, y, "TAP TO DO ONE · IN GAME HOLD " + ek.toUpperCase(Locale.ROOT));
                int cols = 2, cw = (sw - 10) / cols;
                for (int i = 0; i < Emotes.ALL.size(); i++) {
                    Emotes.Emote e = Emotes.ALL.get(i);
                    int x = sx + 4 + (i % cols) * (cw + 2), yy = y + (i / cols) * 22;
                    Gfx.roundRect(ctx, x, yy, x + cw, yy + 20, 6, CARD);
                    Gfx.fillCircle(ctx, x + 10, yy + 10, 7, 0xFFE040FB);
                    small(ctx, e.glyph(), x + 10, yy + 6, 0xFFFFFFFF, 0.8f, true);
                    small(ctx, e.name(), x + 21, yy + 7, TEXT, 0.75f);
                    int idx = i;
                    buttons.add(new Btn(x, yy, cw, 20, () -> Emotes.start(idx)));
                }
                y += ((Emotes.ALL.size() + 1) / 2) * 22 + 2;
            }
        }
        y += 2;
        small(ctx, Cosmetics.serverMode() ? "Everyone on this server with Pocket Phone sees these."
                : "Friends see these. Others with Pocket Phone see them", sx + sw / 2, y, SUB, 0.55f, true);
        if (!Cosmetics.serverMode()) small(ctx, "once you take your phone out.", sx + sw / 2, y + 7, SUB, 0.55f, true);
        y += 18;
        ctx.disableScissor();
        maxScroll = Math.max(0, y - start - (bottom - listTop));
    }

    private int cosSection(DrawContext ctx, int y, String title) {
        small(ctx, title, sx + 6, y + 2, SUB, 0.6f);
        return y + 10;
    }

    private int cosGrid(DrawContext ctx, int y, Thumbs.Kind kind, List<Cosmetics.Item> items, int selected, java.util.function.IntConsumer pick) {
        int cols = 2, cw = (sw - 10) / cols, ch = 36, ts = 32;
        for (int i = 0; i < items.size(); i++) {
            Cosmetics.Item it = items.get(i);
            int x = sx + 4 + (i % cols) * (cw + 2), yy = y + (i / cols) * (ch + 2);
            boolean on = i == selected;
            Gfx.roundRect(ctx, x, yy, x + cw, yy + ch, 7, on ? 0xFFE040FB : LINE);
            Gfx.roundRect(ctx, x + 1, yy + 1, x + cw - 1, yy + ch - 1, 6, CARD);
            int c = it.color();
            if (it.id().equals("neon") || it.id().equals("rainbow"))
                c = 0xFF000000 | java.awt.Color.HSBtoRGB((System.currentTimeMillis() % 3000) / 3000f, 0.85f, 1f);
            boolean locked = !it.unlocked();
            // a little stage behind the 3D preview, tinted with the item's colour
            int bx = x + 2, by = yy + 2;
            ctx.fillGradient(bx + 1, by + 1, bx + ts - 1, by + ts - 1, Gfx.alpha(c, 0.10f), Gfx.alpha(c, 0.32f));
            boolean visible = yy + ch > top && yy < bottom;
            boolean shown = visible && Thumbs.draw(ctx, kind, it.id(), i, c, bx, by, ts, on);
            if (!shown && it.id().equals("none")) {
                Gfx.fillCircle(ctx, bx + ts / 2, by + ts / 2, 7, LINE);
                small(ctx, "∅", bx + ts / 2, by + ts / 2 - 3, SUB, 0.8f, true);
            }
            if (locked) {
                Gfx.roundRect(ctx, bx, by, bx + ts, by + ts, 5, 0x99000000);
                small(ctx, "🔒", bx + ts / 2, by + ts / 2 - 3, 0xFFFFFFFF, 0.8f, true);
            }
            int tx = x + ts + 5, tw = cw - ts - 8;
            small(ctx, trim(it.name(), (int) (tw / 0.68f)), tx, yy + 7, locked ? SUB : TEXT, 0.68f);
            small(ctx, trim(it.desc(), (int) (tw / 0.5f)), tx, yy + 17, SUB, 0.5f);
            if (on) small(ctx, "✔ wearing", tx, yy + 26, 0xFFE040FB, 0.5f);
            int idx = i;
            buttons.add(new Btn(x, yy, cw, ch, () -> {
                if (locked) {
                    Badges.Badge b = Badges.byCode(it.badge());
                    ClientPhone.toast("system", "🔒 " + it.name(), b == null ? "Locked" : "Earn the " + b.name() + " badge: " + b.how());
                    return;
                }
                pick.accept(idx);
                Cosmetics.changed();
            }));
        }
        return y + ((items.size() + cols - 1) / cols) * (ch + 2) + 2;
    }

    // ------------------------------------------------------------------ HOME

    /** The Minecraft item shown on each app's icon. */
    private static final java.util.Map<String, net.minecraft.item.Item> ICON_ITEMS = java.util.Map.ofEntries(
            java.util.Map.entry("Messages", net.minecraft.item.Items.WRITABLE_BOOK),
            java.util.Map.entry("Calculator", net.minecraft.item.Items.COMPARATOR),
            java.util.Map.entry("Clock", net.minecraft.item.Items.CLOCK),
            java.util.Map.entry("Compass", net.minecraft.item.Items.COMPASS),
            java.util.Map.entry("Dice", net.minecraft.item.Items.BONE),
            java.util.Map.entry("XP", net.minecraft.item.Items.EXPERIENCE_BOTTLE),
            java.util.Map.entry("To-do", net.minecraft.item.Items.PAPER),
            java.util.Map.entry("Server", net.minecraft.item.Items.COMMAND_BLOCK),
            java.util.Map.entry("Stacks", net.minecraft.item.Items.CHEST),
            java.util.Map.entry("Phone", net.minecraft.item.Items.BELL),
            java.util.Map.entry("Friends", net.minecraft.item.Items.PLAYER_HEAD),
            java.util.Map.entry("Camera", net.minecraft.item.Items.SPYGLASS),
            java.util.Map.entry("Photos", net.minecraft.item.Items.PAINTING),
            java.util.Map.entry("Tikitakis", net.minecraft.item.Items.MUSIC_DISC_CAT),
            java.util.Map.entry("Map", net.minecraft.item.Items.FILLED_MAP),
            java.util.Map.entry("Settings", net.minecraft.item.Items.COMPARATOR),
            java.util.Map.entry("Cosmetics", net.minecraft.item.Items.GOLDEN_HELMET),
            java.util.Map.entry("Browser", net.minecraft.item.Items.COMPASS),
            java.util.Map.entry("Intros", net.minecraft.item.Items.FIREWORK_ROCKET),
            java.util.Map.entry("Builder", net.minecraft.item.Items.BRICKS),
            java.util.Map.entry("Visuals", net.minecraft.item.Items.GLOW_INK_SAC),
            java.util.Map.entry("Toys", net.minecraft.item.Items.TNT),
            java.util.Map.entry("Swarm", net.minecraft.item.Items.ARMOR_STAND),
            java.util.Map.entry("Stories", net.minecraft.item.Items.CLOCK),
            java.util.Map.entry("Trade", net.minecraft.item.Items.EMERALD),
            java.util.Map.entry("Groups", net.minecraft.item.Items.WHITE_BANNER),
            java.util.Map.entry("Nether", net.minecraft.item.Items.CRYING_OBSIDIAN),
            java.util.Map.entry("Weather", net.minecraft.item.Items.SUNFLOWER),
            java.util.Map.entry("Notes", net.minecraft.item.Items.PAPER),
            java.util.Map.entry("Music", net.minecraft.item.Items.JUKEBOX),
            java.util.Map.entry("Homes", net.minecraft.item.Items.RED_BED),
            java.util.Map.entry("Deaths", net.minecraft.item.Items.SKELETON_SKULL),
            java.util.Map.entry("Games", net.minecraft.item.Items.TARGET),
            java.util.Map.entry("Ringtones", net.minecraft.item.Items.NOTE_BLOCK),
            java.util.Map.entry("Themes", net.minecraft.item.Items.BRUSH),
            java.util.Map.entry("Stats", net.minecraft.item.Items.EXPERIENCE_BOTTLE));
    private static final java.util.Map<String, net.minecraft.item.ItemStack> ICON_STACKS = new java.util.HashMap<>();

    /** A glossy app icon: soft shadow, colour gradient, shine on top, and a 3D Minecraft item in the middle. */
    void appIcon(DrawContext ctx, int x, int y, int size, int color, String label, String glyph) {
        int light = Mesh.tone(color, 1.22f), dark = Mesh.tone(color, 0.7f);
        Gfx.roundRect(ctx, x, y + 1, x + size, y + size + 1, 7, 0x40000000);              // shadow
        Gfx.roundRect(ctx, x, y, x + size, y + size, 7, Mesh.mix(light, dark, 0.5f));
        ctx.fillGradient(x + 3, y + 1, x + size - 3, y + size - 1, light, dark);
        ctx.fillGradient(x + 1, y + 3, x + 3, y + size - 3, Mesh.mix(light, dark, 0.1f), Mesh.mix(light, dark, 0.9f));
        ctx.fillGradient(x + size - 3, y + 3, x + size - 1, y + size - 3, Mesh.mix(light, dark, 0.1f), Mesh.mix(light, dark, 0.9f));
        ctx.fill(x + 4, y + 1, x + size - 4, y + 2, 0x60FFFFFF);                         // top edge shine
        ctx.fillGradient(x + 3, y + 2, x + size - 3, y + size / 2, 0x30FFFFFF, 0x06FFFFFF); // gloss
        net.minecraft.item.Item item = ICON_ITEMS.get(label);
        if (item == null) {
            Gfx.text(ctx, glyph, x + size / 2f, y + size / 2f - 6, 0xFFFFFFFF, 1.4f, true, true);
            return;
        }
        net.minecraft.item.ItemStack st = ICON_STACKS.computeIfAbsent(label, k -> new net.minecraft.item.ItemStack(item));
        float sc = size * 0.72f / 16f;
        Compat.push(ctx);
        Compat.translate(ctx, x + size / 2f - 8 * sc, y + size / 2f - 8 * sc + 0.5f);
        Compat.scale(ctx, sc, sc);
        ctx.drawItem(st, 0, 0);
        Compat.pop(ctx);
    }

    private void drawHome(DrawContext ctx) {
        LocalDateTime now = LocalDateTime.now();
        Gfx.text(ctx, now.format(DateTimeFormatter.ofPattern(Settings.get().clock24 ? "HH:mm" : "h:mm")), sx + sw / 2f, top + 4, 0xFFFFFFFF, 2.4f, true, true);
        small(ctx, now.format(DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale.ENGLISH)), sx + sw / 2, top + 28, 0xFFE8E8FF, 0.75f, true);

        record Icon(String label, String glyph, int color, App app, int badge, MiniApp mini) {}
        List<Icon> icons = new ArrayList<>(List.of(
                new Icon("Messages", "✉", GREEN, App.MESSAGES, ClientPhone.totalUnread(), null),
                new Icon("Phone", "☎", 0xFF30B050, App.CALLS, ClientPhone.call != null ? 1 : 0, null),
                new Icon("Friends", "☺", 0xFFFF9500, App.FRIENDS, ClientPhone.requests.size(), null),
                new Icon("Camera", "◉", 0xFF5E5E66, App.CAMERA, 0, null),
                new Icon("Photos", "❀", 0xFFAF52DE, App.FEED, 0, null),
                new Icon("Tikitakis", "♪", 0xFF111111, App.TIKI, 0, null),
                new Icon("Map", "⌖", AMBER, App.MAP, ClientPhone.waypoints.size(), null),
                new Icon("Settings", "⚙", 0xFF8E8E93, App.SETTINGS, 0, null),
                new Icon("Cosmetics", "✦", 0xFFE040FB, App.COSMETICS, 0, null)));
        for (Apps.Entry e : Apps.ALL) icons.add(new Icon(e.label(), e.glyph(), Theme.iconColor(e.label(), e.color()), App.EXTRA, e.badge().getAsInt(), e.app()));
        // bigger screens (tablet, laptop) fit more icons per page
        int size = 26, y0 = top + 42;
        int cols = Math.max(4, Math.min(10, (sw - 8) / 36)), rows = Math.max(3, Math.min(6, (bottom - 48 - y0) / (size + 20)));
        int perPage = cols * rows, pages = (icons.size() + perPage - 1) / perPage;
        homePage = Math.max(0, Math.min(pages - 1, homePage));
        int gap = (sw - cols * size) / (cols + 1);
        for (int i = homePage * perPage; i < Math.min(icons.size(), (homePage + 1) * perPage); i++) {
            Icon ic = icons.get(i);
            int k = i - homePage * perPage;
            int x = sx + gap + (k % cols) * (size + gap) + homeSlide(k % cols), y = y0 + (k / cols) * (size + 20);
            appIcon(ctx, x, y, size, App.EXTRA == ic.app() ? ic.color() : Theme.iconColor(ic.label(), ic.color()), ic.label(), ic.glyph());
            small(ctx, ic.label(), x + size / 2, y + size + 3, 0xFFFFFFFF, 0.62f, true);
            if (ic.badge() > 0) {
                Gfx.fillCircle(ctx, x + size - 1, y + 1, 6, RED);
                small(ctx, ic.badge() > 9 ? "9+" : Integer.toString(ic.badge()), x + size - 1, y - 2, 0xFFFFFFFF, 0.7f, true);
            }
            App target = ic.app();
            MiniApp m = ic.mini();
            buttons.add(new Btn(x - 2, y - 2, size + 4, size + 14, () -> { if (m != null) openMini(m); else open(target); }));
        }
        // page dots (scroll or click to switch)
        int dy = y0 + rows * (size + 20) - 2;
        for (int p = 0; p < pages; p++) {
            int dx = sx + sw / 2 + (p - (pages - 1) / 2f > 0 ? 1 : -1) * 0 + (int) ((p - (pages - 1) / 2f) * 9);
            Gfx.fillCircle(ctx, dx, dy, 2, p == homePage ? 0xFFFFFFFF : 0x66FFFFFF);
            int pp = p;
            buttons.add(new Btn(dx - 4, dy - 4, 8, 8, () -> setHomePage(pp)));
        }
        if (pages > 1) {
            if (homePage > 0) { small(ctx, "‹", sx + 4, dy - 4, 0xFFFFFFFF, 1f); buttons.add(new Btn(sx, dy - 8, 14, 14, () -> setHomePage(homePage - 1))); }
            if (homePage < pages - 1) { small(ctx, "›", sx + sw - 8, dy - 4, 0xFFFFFFFF, 1f); buttons.add(new Btn(sx + sw - 14, dy - 8, 14, 14, () -> setHomePage(homePage + 1))); }
        }

        int cy = bottom - 40;
        Gfx.roundRect(ctx, sx + 6, cy, sx + sw - 6, cy + 32, 8, 0x66FFFFFF);
        long online = ClientPhone.friends.stream().filter(f -> f.online).count();
        small(ctx, ClientPhone.synced ? ClientPhone.friends.size() + " friends · " + online + " online" : "Join a world to use the phone", sx + sw / 2, cy + 5, 0xFFFFFFFF, 0.7f, true);
        small(ctx, ClipClient.feed.size() + (ClipClient.serverMode() ? " Tikitakis clips on this server" : " Tikitakis clips from friends"), sx + sw / 2, cy + 14, 0xFFF0F0F0, 0.65f, true);
        String clipKey = PocketPhoneClient.clipKey.getBoundKeyLocalizedText().getString();
        small(ctx, ReplayBuffer.recording() ? "● " + clipKey + " saves the last " + Settings.get().clipSeconds + "s" : "Clip recording is off", sx + sw / 2, cy + 23, 0xFFFFE0E0, 0.65f, true);
    }

    // ------------------------------------------------------------------ MESSAGES

    private void drawMessages(DrawContext ctx) {
        header(ctx, "Messages", App.HOME);
        List<ClientPhone.Friend> list = new ArrayList<>(ClientPhone.friends);
        list.sort((a, b) -> Long.compare(b.lastTime(), a.lastTime()));
        int rowH = 26;
        if (list.isEmpty()) emptyState(ctx, "No conversations yet", "Add friends to start texting", "Open Friends", () -> open(App.FRIENDS));
        clip(ctx, sx, top + 14, sx + sw, bottom);
        int y = top + 16 - (int) scroll;
        for (ClientPhone.Friend f : list) {
            if (y + rowH > top + 14 && y < bottom) {
                Gfx.head(ctx, f.uuid, sx + 6, y + 4, 16);
                if (f.online) Gfx.fillCircle(ctx, sx + 21, y + 19, 2, GREEN);
                int unread = ClientPhone.unread(f);
                ctx.drawText(textRenderer, Text.literal(f.name).formatted(unread > 0 ? Formatting.BOLD : Formatting.RESET), sx + 27, y + 3, TEXT, false);
                String last = f.msgs.isEmpty() ? "Say hi!" : (f.msgs.get(f.msgs.size() - 1).mine() ? "You: " : "") + f.msgs.get(f.msgs.size() - 1).text();
                small(ctx, trim(last, (int) ((sw - 40) / 0.7f)), sx + 27, y + 14, SUB, 0.7f);
                if (!f.msgs.isEmpty()) {
                    String tt = ago(f.lastTime());
                    small(ctx, tt, sx + sw - 6 - (int) (textRenderer.getWidth(tt) * 0.65f), y + 4, SUB, 0.65f);
                }
                if (unread > 0) Gfx.fillCircle(ctx, sx + sw - 8, y + 17, 3, BLUE);
                ctx.fill(sx + 27, y + rowH - 1, sx + sw, y + rowH, LINE);
                UUID id = f.uuid;
                buttons.add(new Btn(sx, Math.max(y, top + 14), sw, rowH, () -> openChat(id)));
            }
            y += rowH;
        }
        ctx.disableScissor();
        maxScroll = Math.max(0, list.size() * rowH - (bottom - top - 16));
    }

    private void openChat(UUID id) {
        chatWith = id;
        open(App.CHAT);
    }

    private void openProfile(UUID id) {
        profileOf = id;
        open(App.PROFILE);
    }

    // ------------------------------------------------------------------ CHAT

    private void drawChat(DrawContext ctx) {
        ClientPhone.Friend f = ClientPhone.friend(chatWith);
        if (f == null) { open(App.MESSAGES); return; }
        ClientPhone.markRead(f);

        int listTop = top + 26, listBottom = bottom - 20;
        int maxW = (int) (sw * 0.72f);
        float ts = 0.8f;
        List<List<OrderedText>> wrapped = new ArrayList<>();
        int[] heights = new int[f.msgs.size()];
        int total = 0;
        for (int i = 0; i < f.msgs.size(); i++) {
            List<OrderedText> lines = textRenderer.wrapLines(Text.literal(f.msgs.get(i).text()), (int) ((maxW - 8) / ts));
            wrapped.add(lines);
            heights[i] = (int) (lines.size() * 9 * ts) + 7;
            total += heights[i] + 3;
        }
        maxScroll = Math.max(0, total - (listBottom - listTop));
        scroll = Math.min(scroll, maxScroll);

        clip(ctx, sx, listTop, sx + sw, listBottom);
        int y = listBottom + (int) scroll;
        for (int i = f.msgs.size() - 1; i >= 0; i--) {
            ClientPhone.Msg m = f.msgs.get(i);
            int h = heights[i];
            y -= h + 3;
            if (y > listBottom || y + h < listTop) continue;
            int w = 0;
            for (OrderedText line : wrapped.get(i)) w = Math.max(w, textRenderer.getWidth(line));
            int bw = (int) (w * ts) + 10;
            int bx = m.mine() ? sx + sw - 5 - bw : sx + 5;
            Gfx.roundRect(ctx, bx, y, bx + bw, y + h, 6, m.mine() ? BLUE : BUBBLE);
            int ly = y + 4;
            for (OrderedText line : wrapped.get(i)) {
                Gfx.text(ctx, line, bx + 5, ly, m.mine() ? 0xFFFFFFFF : TEXT, ts);
                ly += (int) (9 * ts);
            }
        }
        if (f.msgs.isEmpty()) small(ctx, "Send " + f.name + " a message!", sx + sw / 2, listBottom - 20, SUB, 0.7f, true);
        ctx.disableScissor();

        ctx.fill(sx, top - 1, sx + sw, listTop, HEADER);
        ctx.fill(sx, listTop - 1, sx + sw, listTop, LINE);
        ctx.drawText(textRenderer, "‹", sx + 5, top + 6, BLUE, false);
        buttons.add(new Btn(sx, top, 16, 24, () -> open(App.MESSAGES)));
        Gfx.head(ctx, f.uuid, sx + sw / 2 - 5, top, 10);
        small(ctx, f.name + (f.online ? " ●" : " (offline)") + " ›", sx + sw / 2, top + 13, f.online ? 0xFF30A14E : SUB, 0.7f, true);
        UUID id = f.uuid;
        buttons.add(new Btn(sx + 30, top, sw - 60, 24, () -> openProfile(id)));
        ctx.drawText(textRenderer, "☎", sx + sw - 14, top + 5, BLUE, false);
        buttons.add(new Btn(sx + sw - 18, top, 18, 22, () -> { ClientPhone.send("call", id.toString()); open(App.CALL); }));

        ctx.fill(sx, listBottom, sx + sw, bottom, BG);
        drawInput(ctx, "chat", sx + 4, bottom - 17, sw - 26, f.online ? "Message" : "Offline — can't deliver");
        boolean empty = fields.getOrDefault("chat", "").isBlank();
        Gfx.fillCircle(ctx, sx + sw - 11, bottom - 10, 7, empty ? 0xFFB0B0B8 : BLUE);
        ctx.drawCenteredTextWithShadow(textRenderer, "↑", sx + sw - 11, bottom - 14, 0xFFFFFFFF);
        buttons.add(new Btn(sx + sw - 20, bottom - 19, 18, 18, () -> submit("chat")));
    }

    // ------------------------------------------------------------------ FRIENDS

    private void drawFriends(DrawContext ctx) {
        header(ctx, "Friends", App.HOME);
        drawInput(ctx, "friend", sx + 4, top + 16, sw - 26, "Add by name…");
        Gfx.fillCircle(ctx, sx + sw - 11, top + 23, 7, BLUE);
        ctx.drawCenteredTextWithShadow(textRenderer, "+", sx + sw - 11, top + 19, 0xFFFFFFFF);
        buttons.add(new Btn(sx + sw - 20, top + 14, 18, 18, () -> submit("friend")));

        int listTop = top + 36;
        clip(ctx, sx, listTop, sx + sw, bottom);
        int y = listTop + 2 - (int) scroll;
        int start = y;
        if (!ClientPhone.requests.isEmpty()) {
            y = section(ctx, "REQUESTS", y);
            for (ClientPhone.Person p : ClientPhone.requests) {
                row(ctx, p.uuid(), p.name(), "wants to be friends", y);
                UUID id = p.uuid();
                rowButton(ctx, y, 1, "✖", RED, () -> ClientPhone.send("friend_deny", id.toString()));
                y = rowButton(ctx, y, 0, "✔", GREEN, () -> ClientPhone.send("friend_accept", id.toString()));
            }
        }
        if (!ClientPhone.outgoing.isEmpty()) {
            y = section(ctx, "SENT", y);
            for (ClientPhone.Person p : ClientPhone.outgoing) { row(ctx, p.uuid(), p.name(), "Waiting…", y); y += 22; }
        }
        if (!ClientPhone.waitingAdds.isEmpty()) {
            y = section(ctx, "SENDS WHEN THEY JOIN", y);
            for (String w : ClientPhone.waitingAdds) {
                row(ctx, UUID.nameUUIDFromBytes(("OfflinePlayer:" + w).getBytes(java.nio.charset.StandardCharsets.UTF_8)), w, "Offline · request goes out when they're online", y);
                rowButton(ctx, y, 0, "✕", RED, () -> { ClientPhone.waitingAdds.remove(w); });
                y += 22;
            }
        }
        Suggestions.askFriends();
        List<Suggestions.Suggestion> sugg = Suggestions.list();
        if (!sugg.isEmpty()) {
            y = section(ctx, "PEOPLE YOU MAY KNOW", y);
            for (Suggestions.Suggestion sg : sugg) {
                row(ctx, sg.id(), sg.name(), sg.reason(), y);
                UUID id = sg.id();
                String n = sg.name();
                rowButton(ctx, y, 1, "✖", 0xFFC7C7CC, () -> Suggestions.dismiss(id));
                y = rowButton(ctx, y, 0, "+", BLUE, () -> ClientPhone.send("friend_add", n));
            }
        }
        y = section(ctx, "FRIENDS (" + ClientPhone.friends.size() + ")", y);
        if (ClientPhone.friends.isEmpty()) {
            small(ctx, "Type an online player's name", sx + sw / 2, y + 4, SUB, 0.7f, true);
            small(ctx, "above and press + to add them.", sx + sw / 2, y + 12, SUB, 0.7f, true);
            y += 24;
        }
        for (ClientPhone.Friend f : sortedFriends()) {
            row(ctx, f.uuid, f.name, f.online ? "Online · tap for profile" : "Offline", y);
            UUID id = f.uuid;
            if (y + 20 > listTop && y < bottom) buttons.add(new Btn(sx + 3, y, sw - 60, 21, () -> openProfile(id)));
            boolean confirming = id.equals(confirmRemove);
            rowButton(ctx, y, 0, confirming ? "?" : "✖", confirming ? RED : 0xFFC7C7CC, () -> {
                if (id.equals(confirmRemove)) { ClientPhone.send("friend_remove", id.toString()); confirmRemove = null; }
                else confirmRemove = id;
            });
            rowButton(ctx, y, 1, "☎", 0xFF30B050, () -> { ClientPhone.send("call", id.toString()); open(App.CALL); });
            y = rowButton(ctx, y, 2, "✉", BLUE, () -> openChat(id));
        }
        ctx.disableScissor();
        if (confirmRemove != null) small(ctx, "Click ? again to remove friend", sx + sw / 2, bottom - 8, RED, 0.65f, true);
        maxScroll = Math.max(0, y - start - (bottom - listTop) + 4);
    }

    private List<ClientPhone.Friend> sortedFriends() {
        List<ClientPhone.Friend> list = new ArrayList<>(ClientPhone.friends);
        list.sort(Comparator.comparing((ClientPhone.Friend f) -> !f.online).thenComparing(f -> f.name.toLowerCase(Locale.ROOT)));
        return list;
    }

    private int section(DrawContext ctx, String title, int y) {
        small(ctx, title, sx + 6, y + 4, SUB, 0.65f);
        return y + 12;
    }

    private void row(DrawContext ctx, UUID uuid, String name, String sub, int y) {
        ctx.fill(sx + 3, y, sx + sw - 3, y + 21, CARD);
        Gfx.head(ctx, uuid, sx + 6, y + 3, 14);
        ctx.drawText(textRenderer, trim(name, sw - 80), sx + 24, y + (sub == null ? 7 : 2), TEXT, false);
        if (sub != null) small(ctx, trim(sub, (int) ((sw - 80) / 0.65f)), sx + 24, y + 12, sub.startsWith("Online") ? 0xFF30A14E : SUB, 0.65f);
    }

    private int rowButton(DrawContext ctx, int y, int slot, String glyph, int color, Runnable action) {
        int cx = sx + sw - 12 - slot * 17, cy = y + 10;
        Gfx.fillCircle(ctx, cx, cy, 7, color);
        ctx.drawCenteredTextWithShadow(textRenderer, glyph, cx, cy - 4, 0xFFFFFFFF);
        if (y + 20 > top + 30 && y < bottom) buttons.add(new Btn(cx - 8, cy - 8, 16, 16, action));
        return y + 22;
    }

    // ------------------------------------------------------------------ PROFILE

    private void drawProfile(DrawContext ctx) {
        ClientPhone.Friend f = ClientPhone.friend(profileOf);
        if (f == null) { open(App.FRIENDS); return; }
        header(ctx, "Profile", App.FRIENDS);
        int cx = sx + sw / 2;
        Gfx.head(ctx, f.uuid, cx - 18, top + 16, 36);
        small(ctx, f.name, cx, top + 56, TEXT, 1f, true);
        small(ctx, f.online ? "● Online" : "Offline", cx, top + 67, f.online ? 0xFF30A14E : SUB, 0.7f, true);
        Map<String, String> p = f.profile;
        int y = top + 80;
        if (p.containsKey("status")) { small(ctx, "“" + p.get("status") + "”", cx, y, TEXT, 0.75f, true); y += 10; }
        if (p.containsKey("bdg")) {
            String codes = p.get("bdg");
            int n = 0;
            for (char c : codes.toCharArray()) if (Badges.byCode(c) != null) n++;
            int bx = cx - n * 6;
            for (char c : codes.toCharArray()) {
                Badges.Badge b = Badges.byCode(c);
                if (b == null) continue;
                Gfx.fillCircle(ctx, bx + 5, y + 5, 5, b.color());
                Gfx.text(ctx, b.glyph(), bx + 5, y + 2, 0xFFFFFFFF, 0.6f, true, false);
                bx += 12;
            }
            if (n > 0) y += 13;
        }
        if (p.containsKey("bio")) {
            for (OrderedText line : textRenderer.wrapLines(Text.literal(p.get("bio")), (int) ((sw - 12) / 0.7f))) {
                Gfx.text(ctx, line, sx + 8, y, SUB, 0.7f);
                y += 7;
            }
        }
        y += 4;
        ctx.fill(sx + 4, y, sx + sw - 4, y + 66, CARD);
        String online = p.containsKey("online") ? durationLong(Long.parseLong(p.get("online").replaceAll("[^0-9]", "0")) * 1000) : null;
        String[][] rows = {
                {"Server", p.get("server")},
                {"Playing for", online},
                {"Coordinates", p.get("pos")},
                {"Dimension", p.containsKey("dim") ? p.get("dim").replace('_', ' ') : null},
                {"Tikitakis", p.containsKey("tiki") ? "@" + p.get("tiki") : null}};
        int ry = y + 4;
        for (String[] r : rows) {
            small(ctx, r[0], sx + 9, ry, SUB, 0.7f);
            String v = r[1] == null ? (f.profileTime == 0 ? "…" : "hidden") : r[1];
            small(ctx, trim(v, (int) ((sw - 70) / 0.7f)), sx + sw - 9 - (int) (textRenderer.getWidth(trim(v, (int) ((sw - 70) / 0.7f))) * 0.7f), ry, TEXT, 0.7f);
            ry += 12;
        }
        y += 70;
        if (!f.online) small(ctx, "Profiles update when they're online.", cx, y, SUB, 0.65f, true);
        else if (f.profileTime > 0) small(ctx, "Updated " + ago(f.profileTime) + (ago(f.profileTime).equals("now") ? "" : " ago"), cx, y, SUB, 0.65f, true);
        y += 12;
        UUID id = f.uuid;
        int bw = (sw - 16) / 3;
        pill(ctx, sx + 4, y, bw, "Message", BLUE, () -> openChat(id));
        pill(ctx, sx + 8 + bw, y, bw, "Call", 0xFF30B050, () -> { ClientPhone.send("call", id.toString()); open(App.CALL); });
        pill(ctx, sx + 12 + bw * 2, y, bw, "Refresh", 0xFF8E8E93, () -> ClientPhone.send("profile", id.toString()));
        y += 20;
        boolean tracking = ClientPhone.waypoints.containsKey(id);
        pill(ctx, sx + 4, y, sw - 8, tracking ? "Stop showing location" : "⌖ Show their location", tracking ? RED : AMBER,
                () -> ClientPhone.send(tracking ? "unlocate" : "locate", id.toString()));
    }

    // ------------------------------------------------------------------ MAP

    private static int mapTab;
    private boolean mapDragging;
    private double mapLastX, mapLastY;
    private int mapVx, mapVy, mapVw, mapVh;

    private void mapTabs(DrawContext ctx) {
        ctx.drawText(textRenderer, "‹", sx + 5, top + 1, BLUE, false);
        buttons.add(new Btn(sx, top - 2, 18, 14, () -> open(App.HOME)));
        String[] tabs = {"3D map", "Friends"};
        int tw = (sw - 20) / 2;
        for (int i = 0; i < 2; i++) {
            int x = sx + 18 + i * tw;
            boolean on = mapTab == i;
            Gfx.roundRect(ctx, x, top - 1, x + tw - 2, top + 11, 6, on ? BLUE : BUBBLE);
            small(ctx, tabs[i], x + tw / 2 - 1, top + 2, on ? 0xFFFFFFFF : TEXT, 0.72f, true);
            int t = i;
            buttons.add(new Btn(x, top - 1, tw - 2, 12, () -> { mapTab = t; scroll = 0; }));
        }
    }

    private void drawMap(DrawContext ctx) {
        if (mapTab == 0) { drawMap3D(ctx); return; }
        mapTabs(ctx);
        PlayerEntity me = client().player;
        int y = top + 16;
        ctx.fill(sx + 3, y, sx + sw - 3, y + 34, CARD);
        if (me != null) {
            Gfx.head(ctx, me.getUuid(), sx + 6, y + 4, 14);
            small(ctx, "You", sx + 24, y + 4, TEXT, 0.8f);
            small(ctx, (int) Math.floor(me.getX()) + " " + (int) Math.floor(me.getY()) + " " + (int) Math.floor(me.getZ()) + " · " + ClientPhone.dimension().replace('_', ' '), sx + 24, y + 14, SUB, 0.65f);
        }
        boolean sharing = Settings.get().shareLocation;
        small(ctx, "Share my location", sx + 8, y + 25, TEXT, 0.65f);
        toggle(ctx, sx + sw - 26, y + 22, sharing, () -> { Settings.get().shareLocation = !sharing; Settings.get().save(); });
        y += 38;
        String ak = PocketPhoneClient.alertKey.getBoundKeyLocalizedText().getString();
        pill(ctx, sx + 4, y, sw - 8, "⚠ Send alert to friends (" + ak + ")", RED, ClientPhone::sendAlert);
        y += 20;
        y = section(ctx, "FRIENDS ON THE MAP", y);
        clip(ctx, sx, y, sx + sw, bottom);
        int listTop = y;
        y -= (int) scroll;
        int start = y;
        if (ClientPhone.friends.isEmpty()) { small(ctx, "Add friends to find them here.", sx + sw / 2, y + 6, SUB, 0.7f, true); y += 20; }
        for (ClientPhone.Friend f : sortedFriends()) {
            ClientPhone.Waypoint w = ClientPhone.waypoints.get(f.uuid);
            String sub;
            if (w == null) sub = f.online ? "Online" : "Offline";
            else if (w.updated == 0) sub = "Waiting for location…";
            else if (me != null && !w.dim.isEmpty() && !w.dim.equals(ClientPhone.dimension())) sub = "In the " + w.dim.replace('_', ' ');
            else if (me != null) {
                double dx = w.x - me.getX(), dz = w.z - me.getZ();
                sub = (int) Math.sqrt(dx * dx + dz * dz) + "m away · " + (int) w.x + " " + (int) w.y + " " + (int) w.z;
            } else sub = "";
            row(ctx, f.uuid, f.name, sub, y);
            UUID id = f.uuid;
            if (w != null) y = rowButton(ctx, y, 0, "✖", RED, () -> ClientPhone.send("unlocate", id.toString()));
            else y = rowButton(ctx, y, 0, "⌖", f.online ? AMBER : 0xFFC7C7CC, () -> ClientPhone.send("locate", id.toString()));
        }
        ctx.disableScissor();
        maxScroll = Math.max(0, y - start - (bottom - listTop));
        small(ctx, "Markers show on your screen while tracking.", sx + sw / 2, bottom - 7, SUB, 0.6f, true);
    }

    private void drawMap3D(DrawContext ctx) {
        String dim = ClientPhone.dimension();
        int vx = sx, vy = top + 13, vw = sw, vh = bottom - 24 - vy;
        mapVx = vx; mapVy = vy; mapVw = vw; mapVh = vh;
        int res = Math.max(1, Math.min(3, Math.round(s * 1.5f)));
        MapRender.update(vw * res, vh * res, dim);
        Compat.texture(ctx, MapRender.TEX, vx, vy, vw, vh, MapRender.width(), MapRender.height());
        float fx = vw / (float) MapRender.width(), fy = vh / (float) MapRender.height();
        clip(ctx, vx, vy, vx + vw, vy + vh);
        MapExtras.mapShown();
        // claimed areas
        for (MapExtras.Claim c : MapExtras.claims()) {
            if (!c.dim.equals(dim)) continue;
            int[][] corners = {{c.x1, c.z1}, {c.x2 + 1, c.z1}, {c.x2 + 1, c.z2 + 1}, {c.x1, c.z2 + 1}};
            float[][] pp = new float[4][];
            for (int i = 0; i < 4; i++) { float[] p = MapRender.project(corners[i][0], MapRender.centerY, corners[i][1]); pp[i] = new float[]{vx + p[0] * fx, vy + p[1] * fy}; }
            for (int i = 0; i < 4; i++) line(ctx, pp[i][0], pp[i][1], pp[(i + 1) % 4][0], pp[(i + 1) % 4][1], c.color, 1);
            float lx = (pp[0][0] + pp[2][0]) / 2, ly = (pp[0][1] + pp[2][1]) / 2;
            String label = "⚑ " + c.name + (c.owner.isEmpty() ? "" : " (" + c.owner + ")");
            ctx.fill((int) lx - (int) (textRenderer.getWidth(label) * 0.27f) - 2, (int) ly - 2, (int) lx + (int) (textRenderer.getWidth(label) * 0.27f) + 2, (int) ly + 6, 0x99000000);
            small(ctx, label, (int) lx, (int) ly, c.color, 0.55f, true);
        }
        // drawings
        for (MapExtras.Stroke st : MapExtras.strokes()) {
            if (!st.dim.equals(dim)) continue;
            float[] prev = null;
            for (int[] pt : st.pts) {
                float[] p = MapRender.project(pt[0] + 0.5, MapRender.centerY, pt[1] + 0.5);
                float[] q = {vx + p[0] * fx, vy + p[1] * fy};
                if (prev != null) line(ctx, prev[0], prev[1], q[0], q[1], st.color, 2);
                prev = q;
            }
        }
        if (mapClaimStart != null && mapClaimEnd != null) {
            float[] a = MapRender.project(mapClaimStart[0], MapRender.centerY, mapClaimStart[1]), b = MapRender.project(mapClaimEnd[0], MapRender.centerY, mapClaimEnd[1]);
            float[] c2 = MapRender.project(mapClaimEnd[0], MapRender.centerY, mapClaimStart[1]), d2 = MapRender.project(mapClaimStart[0], MapRender.centerY, mapClaimEnd[1]);
            float[][] pp = {a, c2, b, d2};
            for (int i = 0; i < 4; i++) line(ctx, vx + pp[i][0] * fx, vy + pp[i][1] * fy, vx + pp[(i + 1) % 4][0] * fx, vy + pp[(i + 1) % 4][1] * fy, MapExtras.COLORS[mapColor], 1);
        }
        // saved places
        for (Places.Place pl : Places.places) {
            if (!pl.dim.equals(dim) || !pl.show) continue;
            float[] p = MapRender.project(pl.x + 0.5, pl.y, pl.z + 0.5);
            int px = vx + (int) (p[0] * fx), py = vy + (int) (p[1] * fy);
            Gfx.fillCircle(ctx, px, py, 3, pl.color);
            small(ctx, pl.name, px, py + 4, 0xFFFFFFFF, 0.5f, true);
        }
        // Friends shown live (not tracked)
        for (MapExtras.Live l : MapExtras.live.values()) {
            if (ClientPhone.waypoints.containsKey(l.id()) || (!l.dim().isEmpty() && !l.dim().equals(dim))) continue;
            float[] p = MapRender.project(l.x(), l.y(), l.z());
            int px = vx + (int) (p[0] * fx), py = vy + (int) (p[1] * fy);
            Gfx.fillCircle(ctx, px, py, 6, 0xFF34C759);
            Gfx.head(ctx, l.id(), px - 4, py - 4, 8);
            small(ctx, l.name(), px, py + 7, 0xFFFFFFFF, 0.55f, true);
        }
        // Friends sharing their location
        PlayerEntity me = client().player;
        for (ClientPhone.Waypoint w : ClientPhone.waypoints.values()) {
            if (w.updated == 0 || (!w.dim.isEmpty() && !w.dim.equals(dim))) continue;
            float[] p = MapRender.project(w.x, w.y, w.z);
            int px = vx + (int) (p[0] * fx), py = vy + (int) (p[1] * fy);
            Gfx.fillCircle(ctx, px, py, 6, w.alert ? RED : AMBER);
            Gfx.head(ctx, w.uuid, px - 4, py - 4, 8);
            small(ctx, w.name, px, py + 7, 0xFFFFFFFF, 0.55f, true);
        }
        if (me != null) {
            float[] p = MapRender.project(me.getX(), me.getY(), me.getZ());
            int px = vx + (int) (p[0] * fx), py = vy + (int) (p[1] * fy);
            Gfx.fillCircle(ctx, px, py, 6, 0xFFFFFFFF);
            Gfx.head(ctx, me.getUuid(), px - 4, py - 4, 8);
            small(ctx, "You", px, py + 7, 0xFFFFFFFF, 0.55f, true);
        }
        ctx.disableScissor();

        // Controls on the right
        int cx = vx + vw - 11;
        roundIcon(ctx, cx, vy + 12, 7, 0xAA000000, "+", () -> zoomMap(1));
        roundIcon(ctx, cx, vy + 29, 7, 0xAA000000, "-", () -> zoomMap(-1));
        roundIcon(ctx, cx, vy + 46, 7, 0xAA000000, "⟲", () -> MapRender.rot = (MapRender.rot + 1) & 3);
        roundIcon(ctx, cx, vy + 63, 7, MapRender.follow ? BLUE : 0xAA000000, "◎", () -> MapRender.follow = true);
        // Tools on the left: draw, claim, colour, undo
        int tx = vx + 10;
        roundIcon(ctx, tx, vy + 20, 7, mapTool == 1 ? MapExtras.COLORS[mapColor] : 0xAA000000, "✎", () -> { mapTool = mapTool == 1 ? 0 : 1; });
        roundIcon(ctx, tx, vy + 37, 7, mapTool == 2 ? MapExtras.COLORS[mapColor] : 0xAA000000, "▭", () -> { mapTool = mapTool == 2 ? 0 : 2; mapClaimStart = mapClaimEnd = null; });
        if (mapTool != 0) {
            Gfx.fillCircle(ctx, tx, vy + 54, 7, 0xAA000000);
            Gfx.fillCircle(ctx, tx, vy + 54, 4, MapExtras.COLORS[mapColor]);
            buttons.add(new Btn(tx - 7, vy + 47, 14, 14, () -> mapColor = (mapColor + 1) % MapExtras.COLORS.length));
            roundIcon(ctx, tx, vy + 71, 7, 0xAA000000, "↶", () -> {
                if (mapTool == 1) { List<MapExtras.Stroke> l = MapExtras.strokes(); for (int i = l.size() - 1; i >= 0; i--) if (l.get(i).dim.equals(dim)) { l.remove(i); break; } }
                else { List<MapExtras.Claim> l = MapExtras.claims(); for (int i = l.size() - 1; i >= 0; i--) if (l.get(i).dim.equals(dim) && l.get(i).owner.equals(client().getSession().getUsername())) { l.remove(i); break; } }
                MapExtras.save();
            });
            String hint = mapTool == 1 ? "Drag to draw on the map" : "Drag a box to claim an area";
            ctx.fill(vx, vy + vh - 10, vx + vw, vy + vh, 0x99000000);
            small(ctx, hint, vx + vw / 2, vy + vh - 8, 0xFFFFFFFF, 0.6f, true);
        }
        // Info
        int chunks = MapStore.count(dim);
        String info = chunks + " chunks explored · " + dim.replace("the_", "").replace('_', ' ');
        ctx.fill(vx, vy, vx + (int) (textRenderer.getWidth(info) * 0.6f) + 8, vy + 9, 0x99000000);
        small(ctx, info, vx + 4, vy + 2, 0xFFFFFFFF, 0.6f);
        if (!Settings.get().recordMap) small(ctx, "Recording is off (Settings)", vx + 4, vy + 11, AMBER, 0.6f);

        mapTabs(ctx);
        // Bottom bar
        int by = bottom - 22;
        ctx.fill(sx, by, sx + sw, bottom, BG);
        boolean shared = MapStore.serverShares();
        small(ctx, shared ? (Settings.get().shareMap ? "● Shared with everyone on this server" : "Sharing your map is off") : "Server has no Pocket Phone: share by file",
                sx + sw / 2, by + 2, shared ? 0xFF30A14E : SUB, 0.58f, true);
        int bw = (sw - 12) / 2;
        pill(ctx, sx + 4, by + 9, bw, "Export map", 0xFF5E5CE6, this::exportMap);
        pill(ctx, sx + 8 + bw, by + 9, bw, "Paste map", BLUE, this::pasteMap);
    }

    private int mapTool, mapColor;
    private boolean mapDrawing;
    private int[] mapClaimStart, mapClaimEnd;
    private MapExtras.Stroke mapStroke;

    /** Map pixel under the mouse (phone coordinates) as world x/z. */
    private int[] mapWorld(double lx, double ly) {
        double px = (lx - mapVx) * MapRender.width() / (double) mapVw, py = (ly - mapVy) * MapRender.height() / (double) mapVh;
        double[] w = MapRender.unproject(px, py);
        return new int[]{(int) Math.floor(w[0]), (int) Math.floor(w[1])};
    }

    private void mapToolDown(double lx, double ly) {
        int[] w = mapWorld(lx, ly);
        if (mapTool == 1) {
            mapStroke = new MapExtras.Stroke();
            mapStroke.dim = ClientPhone.dimension();
            mapStroke.color = MapExtras.COLORS[mapColor];
            mapStroke.pts.add(w);
            MapExtras.strokes().add(mapStroke);
        } else { mapClaimStart = w; mapClaimEnd = w; }
    }

    private void mapToolDrag(double lx, double ly) {
        int[] w = mapWorld(lx, ly);
        if (mapTool == 1 && mapStroke != null) {
            int[] last = mapStroke.pts.get(mapStroke.pts.size() - 1);
            if (Math.abs(last[0] - w[0]) + Math.abs(last[1] - w[1]) >= 2 && mapStroke.pts.size() < 400) mapStroke.pts.add(w);
        } else if (mapTool == 2 && mapClaimStart != null) mapClaimEnd = w;
    }

    private void mapToolUp() {
        if (mapTool == 1 && mapStroke != null) { if (mapStroke.pts.size() < 2) MapExtras.strokes().remove(mapStroke); mapStroke = null; MapExtras.save(); }
        if (mapTool == 2 && mapClaimStart != null && mapClaimEnd != null) {
            if (Math.abs(mapClaimStart[0] - mapClaimEnd[0]) >= 3 && Math.abs(mapClaimStart[1] - mapClaimEnd[1]) >= 3) {
                MapExtras.Claim c = MapExtras.claim("Area " + (MapExtras.claims().size() + 1), mapClaimStart[0], mapClaimStart[1], mapClaimEnd[0], mapClaimEnd[1], ClientPhone.dimension(), MapExtras.COLORS[mapColor]);
                int n = MapExtras.share(c);
                ClientPhone.toast("location", "Area claimed", c.x1 + " " + c.z1 + " → " + c.x2 + " " + c.z2 + (n > 0 ? " · sent to " + n + " friends" : ""));
            }
            mapClaimStart = mapClaimEnd = null;
        }
    }

    /** A thick-ish line between two phone points. */
    private static void line(DrawContext ctx, float x1, float y1, float x2, float y2, int color, int t) {
        int steps = (int) Math.max(1, Math.max(Math.abs(x2 - x1), Math.abs(y2 - y1)));
        if (steps > 2000) return;
        for (int i = 0; i <= steps; i++) {
            int x = Math.round(x1 + (x2 - x1) * i / steps), y = Math.round(y1 + (y2 - y1) * i / steps);
            ctx.fill(x, y, x + t, y + t, color);
        }
    }

    private void zoomMap(int dir) {
        int i = 0;
        for (int j = 0; j < MapRender.ZOOMS.length; j++) if (MapRender.ZOOMS[j] == MapRender.zoom) i = j;
        i = Math.max(0, Math.min(MapRender.ZOOMS.length - 1, i + dir));
        MapRender.zoom = MapRender.ZOOMS[i];
    }

    private void exportMap() {
        try {
            Path f = MapStore.export();
            ClientPhone.toast("info", "Map exported", "Send " + f.getFileName() + " to friends. They drag it onto Minecraft to paste it in.");
            net.minecraft.util.Util.getOperatingSystem().open(f.getParent().toFile());
        } catch (Exception e) {
            ClientPhone.toast("error", "Map", "Couldn't export the map.");
        }
    }

    /** Pastes in map files from the import folder (or tells you where to put them). */
    private void pasteMap() {
        Path in = MapStore.exportDir().resolve("paste-here");
        try {
            Files.createDirectories(in);
            List<Path> files;
            try (var list = Files.list(in)) { files = list.filter(f -> f.toString().endsWith(".ppmap")).toList(); }
            if (files.isEmpty()) {
                ClientPhone.toast("info", "Paste a map", "Drag a .ppmap file onto Minecraft, or put it in this folder and press Paste again.");
                net.minecraft.util.Util.getOperatingSystem().open(in.toFile());
                return;
            }
            importMaps(files);
            Path done = in.resolve("pasted");
            Files.createDirectories(done);
            for (Path f : files) Files.move(f, done.resolve(f.getFileName()), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        } catch (Exception e) {
            ClientPhone.toast("error", "Map", "Couldn't paste the map.");
        }
    }

    private void importMaps(List<Path> files) {
        int added = 0, bad = 0;
        for (Path f : files) {
            if (!f.toString().endsWith(".ppmap")) continue;
            try { added += MapStore.importFile(f); } catch (Exception e) { bad++; }
        }
        if (bad > 0 && added == 0) ClientPhone.toast("error", "Map", "That isn't a Pocket Phone map file.");
        else ClientPhone.toast("location", "Map pasted", added + " new chunks added" + (MapStore.serverShares() ? " and shared with the server." : "."));
        app = App.MAP;
        mapTab = 0;
    }

    @Override
    protected void onFiles(List<Path> paths) {
        // schematics go to the Builder app's folder
        List<Path> rest = new ArrayList<>();
        int n = 0;
        for (Path p : paths) {
            if (Schem.isSchematic(p) && !p.getFileName().toString().endsWith(".ppmap")) {
                try { java.nio.file.Files.copy(p, Schem.folder().resolve(p.getFileName().toString()), java.nio.file.StandardCopyOption.REPLACE_EXISTING); n++; }
                catch (Exception e) { ClientPhone.toast("error", "Builder", "Couldn't copy " + p.getFileName()); }
            } else rest.add(p);
        }
        if (n > 0) { ClientPhone.toast("info", "Builder", n + (n == 1 ? " schematic" : " schematics") + " added. Open the Builder app."); openMini(Apps.BUILDER); }
        if (!rest.isEmpty()) importMaps(rest);
    }

    // ------------------------------------------------------------------ CALLS

    private void drawCalls(DrawContext ctx) {
        header(ctx, "Phone", App.HOME);
        int listTop = top + 16;
        clip(ctx, sx, listTop, sx + sw, bottom);
        int y = listTop - (int) scroll;
        int start = y;
        if (ClientPhone.friends.isEmpty()) emptyState(ctx, "No contacts", "Add friends so you can call them", "Open Friends", () -> open(App.FRIENDS));
        if (ClientPhone.call != null) {
            pill(ctx, sx + 4, y + 2, sw - 8, "Return to call with " + ClientPhone.call.name, 0xFF30B050, () -> open(App.CALL));
            y += 22;
        }
        for (ClientPhone.Friend f : sortedFriends()) {
            row(ctx, f.uuid, f.name, f.online ? "Online" : "Offline", y);
            UUID id = f.uuid;
            rowButton(ctx, y, 1, "✉", BLUE, () -> openChat(id));
            y = rowButton(ctx, y, 0, "☎", f.online ? 0xFF30B050 : 0xFFC7C7CC, () -> { ClientPhone.send("call", id.toString()); open(App.CALL); });
        }
        ctx.disableScissor();
        maxScroll = Math.max(0, y - start - (bottom - listTop));
    }

    // ------------------------------------------------------------------ CALL

    private void drawCall(DrawContext ctx) {
        ClientPhone.Call call = ClientPhone.call;
        if (call == null) { small(ctx, "Call ended", sx + sw / 2, sy + sh / 2, 0xFFFFFFFF, 1f, true); return; }
        int cx = sx + sw / 2;
        PlayerEntity peer = client().world == null ? null : client().world.getPlayerByUuid(call.peer);
        if ("ACTIVE".equals(call.state)) {
            int vTop = sy + 13, vBottom = bottom - 30;
            UUID sharer = ScreenShare.anyShowing();
            boolean peerTalking = VoiceCall.talking(call.peer);
            if (sharer != null) {
                // Someone is sharing their screen: show it big, people in a strip under it
                int shH = Math.min(vBottom - vTop - 30, sw * 9 / 16 + 10);
                ScreenShare.draw(ctx, sharer, sx, vTop + 22, sw, shH);
                String who = sharer.equals(call.peer) ? call.name : call.others.getOrDefault(sharer, "?");
                small(ctx, "▣ " + who + "'s screen", sx + 4, vTop + 24, 0xFFFFFFFF, 0.55f, false);
                List<UUID> ppl = new ArrayList<>(call.members().keySet());
                if (ClientPhone.me != null) ppl.add(ClientPhone.me);
                int stripY = vTop + 24 + shH, hsz = Math.min(18, vBottom - stripY - 2);
                for (int i = 0; i < ppl.size() && hsz > 6; i++) {
                    int hx = sx + sw / 2 - ppl.size() * (hsz + 4) / 2 + i * (hsz + 4);
                    if (VoiceCall.talking(ppl.get(i))) Gfx.roundRect(ctx, hx - 1, stripY - 1, hx + hsz + 1, stripY + hsz + 1, 3, GREEN);
                    Gfx.head(ctx, ppl.get(i), hx, stripY, hsz);
                }
            } else if (call.others.isEmpty()) {
                vlog(ctx, call.peer, sx, vTop, sx + sw, vBottom, peerTalking, call.peer);
                // Your own selfie camera in the corner
                int bw = sw / 3, bh = (int) (bw * 1.35f);
                int bx = sx + sw - bw - 5, by = vBottom - bh - 4;
                Gfx.roundRect(ctx, bx - 1, by - 1, bx + bw + 1, by + bh + 1, 4, ClientPhone.me != null && VoiceCall.talking(ClientPhone.me) ? GREEN : 0xFFFFFFFF);
                if (ClientPhone.me != null) vlog(ctx, ClientPhone.me, bx, by, bx + bw, by + bh, false, ClientPhone.me);
            } else {
                // Group call: everyone in a 2×2 grid
                List<Map.Entry<UUID, String>> ppl = new ArrayList<>(call.members().entrySet());
                if (ClientPhone.me != null) ppl.add(Map.entry(ClientPhone.me, "You"));
                int gy = vTop + 22, gh = vBottom - gy, cw = sw / 2, ch = gh / 2;
                for (int i = 0; i < ppl.size(); i++) {
                    int x1 = sx + (i % 2) * cw, y1 = gy + (i / 2) * ch;
                    UUID u = ppl.get(i).getKey();
                    boolean t = VoiceCall.talking(u);
                    vlog(ctx, u, x1 + 1, y1 + 1, x1 + cw - 1, y1 + ch - 1, t, u);
                    if (t) {
                        ctx.fill(x1, y1, x1 + cw, y1 + 1, GREEN); ctx.fill(x1, y1 + ch - 1, x1 + cw, y1 + ch, GREEN);
                        ctx.fill(x1, y1, x1 + 1, y1 + ch, GREEN); ctx.fill(x1 + cw - 1, y1, x1 + cw, y1 + ch, GREEN);
                    }
                    ctx.fill(x1 + 1, y1 + ch - 10, x1 + cw - 1, y1 + ch - 1, 0x88000000);
                    small(ctx, ppl.get(i).getValue(), x1 + cw / 2, y1 + ch - 9, 0xFFFFFFFF, 0.55f, true);
                }
            }
            ctx.fill(sx, top - 1, sx + sw, top + 22, 0x66000000);
            small(ctx, call.title(), cx, top + 2, 0xFFFFFFFF, 0.9f, true);
            small(ctx, duration(System.currentTimeMillis() - call.startedLocal) + (call.inviting.isEmpty() ? "" : " · calling " + call.inviting.size() + "…"),
                    cx, top + 12, 0xFFD0D0D0, 0.7f, true);
            String voice = VoiceCall.text();
            boolean on = voice.startsWith("Voice on");
            ctx.fill(sx, vBottom, sx + sw, bottom, 0xFF0B0F12);
            small(ctx, (on ? "🎤 " : "") + voice + (on && peerTalking && call.others.isEmpty() ? " · talking" : "") + (ScreenShare.sharing ? " · sharing" : ""),
                    cx, vBottom + 3, on ? GREEN : 0xFFB0B0B8, 0.6f, true);
            int by2 = bottom - 13;
            boolean builtin = BuiltinVoice.active(call.peer);
            roundIcon(ctx, cx - 44, by2, 9, 0x66FFFFFF, "✉", () -> openChat(call.peer));
            roundIcon(ctx, cx, by2, 9, RED, "☎", () -> { ScreenShare.sharing = false; ClientPhone.send("call_end", ""); });
            roundIcon(ctx, cx + 22, by2, 9, call.size() + call.inviting.size() + 1 < ClientPhone.MAX_CALL ? 0x66FFFFFF : 0x33FFFFFF, "+", () -> callPicker = !callPicker);
            if (builtin) {
                roundIcon(ctx, cx - 22, by2, 9, BuiltinVoice.muted ? RED : 0x66FFFFFF, BuiltinVoice.muted ? "🔇" : "🎤", () -> BuiltinVoice.muted = !BuiltinVoice.muted);
                roundIcon(ctx, cx + 44, by2, 9, ScreenShare.sharing ? GREEN : 0x66FFFFFF, "▣", ScreenShare::toggle);
            } else {
                roundIcon(ctx, cx + 44, by2, 9, 0x66FFFFFF, "⌖", () -> ClientPhone.send("locate", call.peer.toString()));
            }
            if (callPicker) drawCallPicker(ctx, call);
            return;
        }
        int hs = Math.min(sw - 50, 56);
        float pulse = Settings.get().animations ? (float) (0.5 + 0.5 * Math.sin(System.currentTimeMillis() / 250.0)) : 0;
        Gfx.fillCircle(ctx, cx, top + 24 + hs / 2, hs / 2 + 4 + (int) (pulse * 5), Gfx.alpha(0xFF30B050, 0.25f + 0.2f * pulse));
        Gfx.head(ctx, call.peer, cx - hs / 2, top + 24, hs);
        small(ctx, call.name, cx, top + 34 + hs, 0xFFFFFFFF, 1.2f, true);
        String dots = ".".repeat((int) (System.currentTimeMillis() / 400 % 4));
        if ("INCOMING".equals(call.state)) {
            small(ctx, "Video call" + dots, cx, top + 48 + hs, 0xFFB0B0B8, 0.75f, true);
            roundIcon(ctx, cx - 30, bottom - 26, 13, RED, "✖", () -> ClientPhone.send("call_decline", ""));
            roundIcon(ctx, cx + 30, bottom - 26, 13, GREEN, "☎", () -> ClientPhone.send("call_accept", ""));
            small(ctx, "Decline", cx - 30, bottom - 10, 0xFFFFFFFF, 0.6f, true);
            small(ctx, "Accept", cx + 30, bottom - 10, 0xFFFFFFFF, 0.6f, true);
        } else {
            small(ctx, "Calling" + dots, cx, top + 48 + hs, 0xFFB0B0B8, 0.75f, true);
            roundIcon(ctx, cx, bottom - 26, 13, RED, "☎", () -> ClientPhone.send("call_end", ""));
        }
    }

    private boolean callPicker;

    /** "Add person" sheet in a call: online friends who aren't in it yet. */
    private void drawCallPicker(DrawContext ctx, ClientPhone.Call call) {
        List<ClientPhone.Friend> can = new ArrayList<>();
        for (ClientPhone.Friend f : sortedFriends()) if (f.online && !call.has(f.uuid) && !call.inviting.containsKey(f.uuid)) can.add(f);
        int rows = Math.max(1, Math.min(5, can.size()));
        int h = 26 + rows * 18, y0 = bottom - 30 - h;
        Gfx.roundRect(ctx, sx + 6, y0, sx + sw - 6, bottom - 32, 6, 0xF0202024);
        small(ctx, "Add to call (" + (call.size() + 1) + "/" + ClientPhone.MAX_CALL + ")", sx + sw / 2, y0 + 5, 0xFFFFFFFF, 0.7f, true);
        buttons.add(new Btn(sx + 6, y0, sw - 12, h, () -> {}));
        if (can.isEmpty()) { small(ctx, "No other friends online", sx + sw / 2, y0 + 20, 0xFFB0B0B8, 0.6f, true); return; }
        for (int i = 0; i < rows; i++) {
            ClientPhone.Friend f = can.get(i);
            int ry = y0 + 18 + i * 18;
            Gfx.head(ctx, f.uuid, sx + 12, ry + 2, 12);
            small(ctx, f.name, sx + 28, ry + 5, 0xFFFFFFFF, 0.65f, false);
            UUID id = f.uuid;
            pill(ctx, sx + sw - 40, ry + 2, 30, "Add", 0xFF30B050, () -> { ClientPhone.send("call_add", id.toString()); callPicker = false; });
        }
    }

    private void roundIcon(DrawContext ctx, int cx, int cy, int r, int color, String glyph, Runnable action) {
        Gfx.fillCircle(ctx, cx, cy, r, color);
        ctx.drawCenteredTextWithShadow(textRenderer, glyph, cx, cy - 4, 0xFFFFFFFF);
        buttons.add(new Btn(cx - r, cy - r, r * 2, r * 2, action));
    }

    // ------------------------------------------------------------------ CAMERA

    private void drawCamera(DrawContext ctx) {
        int barTop = bottom - 38;
        ctx.fill(sx, barTop, sx + sw, sy + sh, 0xCC000000);
        int vh = barTop - (sy + 13);
        for (int i = 1; i < 3; i++) {
            ctx.fill(sx + sw * i / 3, sy + 13, sx + sw * i / 3 + 1, barTop, 0x40FFFFFF);
            ctx.fill(sx, sy + 13 + vh * i / 3, sx + sw, sy + 14 + vh * i / 3, 0x40FFFFFF);
        }
        small(ctx, selfie ? "SELFIE" : "PHOTO", sx + sw / 2, barTop + 2, 0xFFFFCC00, 0.6f, true);
        int cy = barTop + 20;
        Gfx.fillCircle(ctx, sx + sw / 2, cy, 11, 0xFFFFFFFF);
        Gfx.fillCircle(ctx, sx + sw / 2, cy, 9, 0xFF000000);
        Gfx.fillCircle(ctx, sx + sw / 2, cy, 8, 0xFFFFFFFF);
        buttons.add(new Btn(sx + sw / 2 - 12, cy - 12, 24, 24, this::takePhoto));
        Gfx.fillCircle(ctx, sx + sw - 20, cy, 8, 0x66FFFFFF);
        ctx.drawCenteredTextWithShadow(textRenderer, "⟲", sx + sw - 20, cy - 4, 0xFFFFFFFF);
        buttons.add(new Btn(sx + sw - 29, cy - 9, 18, 18, () -> {
            selfie = !selfie;
            client().options.setPerspective(selfie ? Perspective.THIRD_PERSON_FRONT : Perspective.FIRST_PERSON);
        }));
        Gfx.roundRect(ctx, sx + 12, cy - 8, sx + 28, cy + 8, 3, 0xFF8E8E93);
        ctx.drawCenteredTextWithShadow(textRenderer, "❀", sx + 20, cy - 4, 0xFFFFFFFF);
        buttons.add(new Btn(sx + 10, cy - 10, 20, 20, () -> open(App.FEED)));
    }

    private void takePhoto() {
        Perspective restore = perspectiveBeforeCamera;
        perspectiveBeforeCamera = null;
        lastApp = App.POST;
        PocketPhoneClient.capturePhoto(restore);
        client().setScreen(null);
    }

    // ------------------------------------------------------------------ POST (new photo)

    private void drawPost(DrawContext ctx) {
        header(ctx, "New photo", App.CAMERA);
        if (captured == null || capturedTex == null) { small(ctx, "Couldn't take the photo.", sx + sw / 2, top + 40, RED, 0.75f, true); return; }
        int iw = sw - 8, ih = Math.min((int) (iw * (capturedH / (float) capturedW)), bottom - top - 70);
        Compat.texture(ctx, capturedTex, sx + 4, top + 16, iw, ih, capturedW, capturedH);
        drawInput(ctx, "caption", sx + 4, bottom - 40, sw - 8, "Write a caption…");
        int by = bottom - 20, bw = (sw - 16) / 3;
        pill(ctx, sx + 4, by, bw, "Retake", 0xFF8E8E93, () -> open(App.CAMERA));
        pill(ctx, sx + 8 + bw, by, bw, "Export", 0xFF5E5CE6, this::saveCaptured);
        pill(ctx, sx + 12 + bw * 2, by, bw, "Keep", BLUE, () -> submit("caption"));
    }

    private void saveCaptured() {
        if (captured == null) return;
        try {
            Path dir = client().runDirectory.toPath().resolve("screenshots");
            Files.createDirectories(dir);
            Path file = dir.resolve("phone_" + new SimpleDateFormat("yyyy-MM-dd_HH.mm.ss").format(new Date()) + ".png");
            Files.write(file, captured);
            ClientPhone.toast("info", "Saved", "Saved to screenshots/" + file.getFileName());
        } catch (IOException e) {
            ClientPhone.toast("error", "Photos", "Couldn't save the photo.");
        }
    }

    // ------------------------------------------------------------------ FEED (gallery)

    private void drawFeed(DrawContext ctx) {
        header(ctx, "Photos", App.HOME);
        Gfx.fillCircle(ctx, sx + sw - 11, top + 4, 6, BLUE);
        ctx.drawCenteredTextWithShadow(textRenderer, "+", sx + sw - 11, top, 0xFFFFFFFF);
        buttons.add(new Btn(sx + sw - 19, top - 3, 16, 15, () -> open(App.CAMERA)));
        int listTop = top + 14;
        clip(ctx, sx, listTop, sx + sw, bottom);
        int y = listTop + 2 - (int) scroll;
        int start = y;
        if (ClientPhone.posts.isEmpty()) emptyState(ctx, "No photos yet", "Take one with the Camera!", "Open Camera", () -> open(App.CAMERA));
        for (ClientPhone.Post p : ClientPhone.posts) {
            int iw = sw - 8;
            ClientPhone.PhotoTex tex = y < bottom + 200 && y > listTop - 400 ? ClientPhone.photo(p.id) : null;
            int ih = tex != null ? (int) (iw * (tex.h() / (float) tex.w())) : (int) (iw * 9 / 16f);
            List<OrderedText> cap = p.caption.isEmpty() ? List.of() : textRenderer.wrapLines(Text.literal(p.caption), (int) ((iw - 4) / 0.75f));
            int cardH = 18 + ih + 16 + cap.size() * 7;
            if (y + cardH > listTop && y < bottom) {
                ctx.fill(sx + 2, y, sx + sw - 2, y + cardH, CARD);
                Gfx.head(ctx, p.author, sx + 6, y + 4, 10);
                ctx.drawText(textRenderer, trim(p.name, sw - 60), sx + 19, y + 5, TEXT, false);
                String tt = ago(p.time);
                small(ctx, tt, sx + sw - 6 - (int) (textRenderer.getWidth(tt) * 0.65f), y + 6, SUB, 0.65f);
                int iy = y + 18;
                if (tex != null) Compat.texture(ctx, tex.id(), sx + 4, iy, iw, ih, tex.w(), tex.h());
                else ctx.fill(sx + 4, iy, sx + 4 + iw, iy + ih, BUBBLE);
                int ay = iy + ih + 4;
                long id = p.id;
                ctx.drawText(textRenderer, p.liked ? "❤" : "♡", sx + 6, ay, p.liked ? RED : TEXT, false);
                small(ctx, p.liked ? "Favorite" : "Add to favorites", sx + 17, ay + 2, TEXT, 0.7f);
                if (ay > listTop && ay < bottom) buttons.add(new Btn(sx + 3, ay - 2, 70, 12, () -> ClientPhone.send("like", Long.toString(id))));
                small(ctx, "Delete", sx + sw - 30, ay + 2, RED, 0.7f);
                if (ay > listTop && ay < bottom) buttons.add(new Btn(sx + sw - 32, ay - 2, 28, 12, () -> ClientPhone.send("post_delete", Long.toString(id))));
                int cy = ay + 12;
                for (OrderedText line : cap) { Gfx.text(ctx, line, sx + 6, cy, TEXT, 0.75f); cy += 7; }
            }
            y += cardH + 4;
        }
        ctx.disableScissor();
        maxScroll = Math.max(0, y - start - (bottom - listTop));
    }

    // ------------------------------------------------------------------ TIKITAKIS

    private void tikiTabs(DrawContext ctx, int active) {
        String[] tabs = {"For you", "My clips", "Account"};
        App[] apps = {App.TIKI, App.TIKI_CLIPS, App.TIKI_ME};
        int tw = sw / 3;
        boolean dark = app == App.TIKI;
        for (int i = 0; i < 3; i++) {
            int x = sx + i * tw;
            int col = i == active ? (dark ? 0xFFFFFFFF : TEXT) : SUB;
            small(ctx, tabs[i], x + tw / 2, top + 2, col, 0.75f, true);
            if (i == active) ctx.fill(x + tw / 2 - 10, top + 11, x + tw / 2 + 10, top + 12, PINK);
            App target = apps[i];
            buttons.add(new Btn(x, top - 2, tw, 15, () -> open(target)));
        }
    }

    private void drawTiki(DrawContext ctx) {
        tikiTabs(ctx, 0);
        int vy = top + 16, vh = bottom - 44 - vy;
        if (!ClipClient.canShare()) {
            small(ctx, "Sharing is off on this server", sx + sw / 2, vy + 30, 0xFFFFFFFF, 0.85f, true);
            int y = vy + 44;
            for (OrderedText line : textRenderer.wrapLines(Text.literal("To watch other players' clips, the server needs Pocket Phone installed. Your own clips are still saved on your phone."), (int) ((sw - 16) / 0.7f))) {
                Gfx.text(ctx, line, sx + 8, y, 0xFFB0B0B8, 0.7f);
                y += 8;
            }
            pill(ctx, sx + 20, y + 8, sw - 40, "My clips", PINK, () -> open(App.TIKI_CLIPS));
            return;
        }
        List<ClipClient.FeedClip> feed = ClipClient.feed;
        if (tikiFollowing) feed = feed.stream().filter(fc -> TikiSocial.follows(fc.author) || fc.author.equals(ClientPhone.me)).toList();
        // For you / Following switch
        String[] modes = {"For you", "Following"};
        for (int i = 0; i < 2; i++) {
            int mx0 = sx + sw / 2 - 40 + i * 41;
            boolean on = (i == 1) == tikiFollowing;
            Gfx.roundRect(ctx, mx0, vy - 1, mx0 + 39, vy + 9, 5, on ? 0xCCFFFFFF : 0x44FFFFFF);
            small(ctx, modes[i], mx0 + 20, vy + 1, on ? 0xFF000000 : 0xFFFFFFFF, 0.6f, true);
            boolean f = i == 1;
            buttons.add(new Btn(mx0, vy - 1, 39, 10, () -> { tikiFollowing = f; tikiIndex = 0; tikiComments = false; }));
        }
        vy += 11; vh -= 11;
        if (feed.isEmpty() && tikiFollowing) {
            small(ctx, "Nobody followed yet", sx + sw / 2, vy + 40, 0xFFFFFFFF, 0.9f, true);
            small(ctx, "Tap + under someone's picture to follow", sx + sw / 2, vy + 54, 0xFFB0B0B8, 0.62f, true);
            return;
        }
        if (feed.isEmpty()) {
            small(ctx, !ClipClient.feedLoaded ? "Loading…" : ClipClient.serverMode() ? "No clips yet" : "No clips from friends yet", sx + sw / 2, vy + 40, 0xFFFFFFFF, 0.9f, true);
            String k = PocketPhoneClient.clipKey.getBoundKeyLocalizedText().getString();
            small(ctx, "Press " + k + " in game to save the last " + Settings.get().clipSeconds + "s,", sx + sw / 2, vy + 54, 0xFFB0B0B8, 0.65f, true);
            small(ctx, "then post it from My clips.", sx + sw / 2, vy + 62, 0xFFB0B0B8, 0.65f, true);
            return;
        }
        tikiIndex = Math.max(0, Math.min(feed.size() - 1, tikiIndex));
        ClipClient.FeedClip c = feed.get(tikiIndex);
        if (viewed.add(c.id)) ClipClient.action("view", c.id);
        ClipClient.Video v = ClipClient.feedVideo(c.id);
        if (v != null) {
            v.draw(ctx, sx, vy, sw, vh, true);
            ctx.fill(sx, vy + vh, sx + (int) (sw * v.progress()), vy + vh + 1, PINK);
        } else {
            small(ctx, "Loading clip…", sx + sw / 2, vy + vh / 2 - 3, 0xFFB0B0B8, 0.75f, true);
        }
        if (!c.text.isEmpty()) overlayText(ctx, c.text, vy + vh - 16);
        long cid = c.url != null ? c.postId : c.id;
        if (tikiComments) { drawTikiComments(ctx, c, cid, vy, vh); return; }
        // Right-side actions
        int ax = sx + sw - 14, ay = vy + vh - 104;
        Gfx.head(ctx, c.author, ax - 7, ay, 14);
        if (!c.author.equals(ClientPhone.me)) {
            boolean fol = TikiSocial.follows(c.author);
            Gfx.fillCircle(ctx, ax, ay + 15, 4, fol ? 0xFF8E8E93 : PINK);
            small(ctx, fol ? "✔" : "+", ax, ay + 12, 0xFFFFFFFF, 0.6f, true);
            UUID fa = c.author;
            buttons.add(new Btn(ax - 6, ay + 9, 12, 12, () -> TikiSocial.toggleFollow(fa)));
        }
        ay += 22;
        int nc = TikiSocial.of(c.author, cid).size();
        ctx.drawCenteredTextWithShadow(textRenderer, "✉", ax, ay, 0xFFFFFFFF);
        small(ctx, Integer.toString(nc), ax, ay + 10, 0xFFFFFFFF, 0.6f, true);
        buttons.add(new Btn(ax - 9, ay - 2, 18, 18, () -> { tikiComments = true; scroll = 0; }));
        ay += 22;
        if (c.url != null && !c.author.equals(ClientPhone.me)) {
            ctx.drawCenteredTextWithShadow(textRenderer, "↻", ax, ay, 0xFFFFFFFF);
            small(ctx, "Share", ax, ay + 10, 0xFFFFFFFF, 0.5f, true);
            long pid = c.postId;
            buttons.add(new Btn(ax - 9, ay - 2, 18, 18, () -> {
                int n = WebClips.repost(pid);
                ClientPhone.toast("tiki", "Reposted", n == 0 ? "No other friends online" : "Shared with " + n + (n == 1 ? " friend" : " friends"));
            }));
        }
        ay += 22;
        ctx.drawCenteredTextWithShadow(textRenderer, c.liked ? "❤" : "♡", ax, ay, c.liked ? PINK : 0xFFFFFFFF);
        small(ctx, Integer.toString(c.likes), ax, ay + 10, 0xFFFFFFFF, 0.6f, true);
        buttons.add(new Btn(ax - 9, ay - 2, 18, 18, () -> ClipClient.action("like", c.id)));
        ay += 22;
        if (c.url == null) {
            ctx.drawCenteredTextWithShadow(textRenderer, "◉", ax, ay, 0xFFFFFFFF);
            small(ctx, Integer.toString(c.views), ax, ay + 10, 0xFFFFFFFF, 0.6f, true);
        }
        if (ClientPhone.me != null && c.author.equals(ClientPhone.me)) {
            ay += 22;
            ctx.drawCenteredTextWithShadow(textRenderer, "✖", ax, ay, RED);
            buttons.add(new Btn(ax - 9, ay - 2, 18, 14, () -> ClipClient.action("delete", c.id)));
        }
        // Info
        int iy = bottom - 40;
        ctx.drawText(textRenderer, Text.literal("@" + c.handle).formatted(Formatting.BOLD), sx + 5, iy, 0xFFFFFFFF, false);
        small(ctx, ago(c.time), sx + 8 + textRenderer.getWidth("@" + c.handle), iy + 2, 0xFFB0B0B8, 0.6f);
        if (!c.title.isEmpty()) small(ctx, trim(c.title, (int) ((sw - 10) / 0.75f)), sx + 5, iy + 11, 0xFFE0E0E0, 0.75f);
        small(ctx, (tikiIndex + 1) + "/" + feed.size() + " · scroll for more", sx + 5, iy + 22, 0xFF8E8E93, 0.6f);
        roundIcon(ctx, sx + sw - 32, bottom - 10, 6, 0x55FFFFFF, "▲", () -> tikiIndex--);
        roundIcon(ctx, sx + sw - 14, bottom - 10, 6, 0x55FFFFFF, "▼", () -> tikiIndex++);
    }

    private boolean tikiFollowing, tikiComments;

    private void drawTikiComments(DrawContext ctx, ClipClient.FeedClip c, long cid, int vy, int vh) {
        int py = vy + vh / 3;
        Gfx.roundRect(ctx, sx, py, sx + sw, bottom, 8, 0xF01C1C1E);
        List<TikiSocial.Comment> list = TikiSocial.of(c.author, cid);
        small(ctx, list.size() + " comments", sx + sw / 2, py + 4, 0xFFFFFFFF, 0.75f, true);
        small(ctx, "✖", sx + sw - 10, py + 3, 0xFFFFFFFF, 0.8f);
        buttons.add(new Btn(sx + sw - 16, py, 16, 14, () -> tikiComments = false));
        int listTop = py + 15, listBottom = bottom - 20;
        clip(ctx, sx, listTop, sx + sw, listBottom);
        int y = listTop - (int) scroll, start = y;
        for (TikiSocial.Comment cm : list) {
            small(ctx, cm.name + "  " + ago(cm.time), sx + 6, y, 0xFF8E8E93, 0.6f);
            y += 7;
            for (OrderedText line : textRenderer.wrapLines(Text.literal(cm.text), (int) ((sw - 12) / 0.72f))) {
                Gfx.text(ctx, line, sx + 6, y, 0xFFFFFFFF, 0.72f);
                y += 8;
            }
            y += 4;
        }
        if (list.isEmpty()) small(ctx, "Be the first to comment", sx + sw / 2, listTop + 20, 0xFF8E8E93, 0.7f, true);
        ctx.disableScissor();
        maxScroll = Math.max(0, y - start - (listBottom - listTop));
        tikiCommentTarget = c.author;
        tikiCommentId = cid;
        drawInput(ctx, "tikicomment", sx + 4, bottom - 17, sw - 8, "Add a comment…");
    }

    private UUID tikiCommentTarget;
    private long tikiCommentId;

    private void overlayText(DrawContext ctx, String text, int y) {
        int tw = (int) (textRenderer.getWidth(text) * 0.8f);
        tw = Math.min(tw, sw - 10);
        ctx.fill(sx + sw / 2 - tw / 2 - 3, y - 2, sx + sw / 2 + tw / 2 + 3, y + 9, 0xAA000000);
        small(ctx, trim(text, (int) ((sw - 10) / 0.8f)), sx + sw / 2, y, 0xFFFFFFFF, 0.8f, true);
    }

    private void drawTikiClips(DrawContext ctx) {
        tikiTabs(ctx, 1);
        int y = top + 18;
        String k = PocketPhoneClient.clipKey.getBoundKeyLocalizedText().getString();
        ctx.fill(sx + 3, y, sx + sw - 3, y + 22, CARD);
        if (ReplayBuffer.recording()) {
            Gfx.fillCircle(ctx, sx + 10, y + 11, 3, RED);
            small(ctx, "Recording. Press " + k + " to save", sx + 17, y + 4, TEXT, 0.7f);
            small(ctx, String.format(Locale.ROOT, "the last %ds (%.0fs ready)", Settings.get().clipSeconds, ReplayBuffer.seconds()), sx + 17, y + 13, SUB, 0.65f);
        } else {
            small(ctx, "Clip recording is off.", sx + 8, y + 4, TEXT, 0.7f);
            small(ctx, "Turn it on in Settings › Tikitakis", sx + 8, y + 13, SUB, 0.65f);
        }
        y += 26;
        float up = ClipClient.uploadProgress();
        if (up >= 0) {
            ctx.fill(sx + 4, y, sx + sw - 4, y + 3, BUBBLE);
            ctx.fill(sx + 4, y, sx + 4 + (int) ((sw - 8) * up), y + 3, PINK);
            small(ctx, "Uploading " + (int) (up * 100) + "%", sx + sw / 2, y + 5, SUB, 0.6f, true);
            y += 14;
        }
        clip(ctx, sx, y, sx + sw, bottom);
        int listTop = y;
        y -= (int) scroll;
        int start = y;
        if (ClipClient.drafts.isEmpty()) { small(ctx, "No clips saved yet.", sx + sw / 2, y + 10, SUB, 0.75f, true); y += 24; }
        for (ClipClient.Draft d : ClipClient.drafts) {
            ctx.fill(sx + 3, y, sx + sw - 3, y + 24, CARD);
            Gfx.roundRect(ctx, sx + 6, y + 3, sx + 30, y + 21, 3, 0xFF000000);
            small(ctx, "▶", sx + 18, y + 9, 0xFFFFFFFF, 0.7f, true);
            ctx.drawText(textRenderer, trim(d.title.isEmpty() ? "Untitled clip" : d.title, sw - 50), sx + 34, y + 3, TEXT, false);
            small(ctx, String.format(Locale.ROOT, "%.0fs · %s%s", d.seconds, new SimpleDateFormat("d MMM HH:mm", Locale.ENGLISH).format(new Date(d.id)), d.posted ? " · posted" : ""), sx + 34, y + 14, d.posted ? PINK : SUB, 0.65f);
            ClipClient.Draft dd = d;
            if (y + 24 > listTop && y < bottom) buttons.add(new Btn(sx + 3, y, sw - 6, 24, () -> { editing = dd; fields.put("title", dd.title); fields.put("cliptext", dd.text); open(App.TIKI_EDIT); }));
            y += 27;
        }
        ctx.disableScissor();
        maxScroll = Math.max(0, y - start - (bottom - listTop));
    }

    private void drawTikiEdit(DrawContext ctx) {
        if (editing == null || !ClipClient.drafts.contains(editing)) { open(App.TIKI_CLIPS); return; }
        ctx.drawText(textRenderer, "‹", sx + 5, top + 1, 0xFFFFFFFF, false);
        buttons.add(new Btn(sx, top - 2, 18, 14, () -> { commitClipFields(); open(App.TIKI_CLIPS); }));
        small(ctx, "Edit clip", sx + sw / 2, top + 2, 0xFFFFFFFF, 0.85f, true);
        int vy = top + 16, vh = 84;
        ClipClient.Video v = ClipClient.draftVideo(editing);
        if (v != null) v.draw(ctx, sx, vy, sw, vh, true);
        else small(ctx, "Loading…", sx + sw / 2, vy + vh / 2 - 3, 0xFFB0B0B8, 0.75f, true);
        String text = fields.getOrDefault("cliptext", editing.text);
        if (!text.isEmpty()) overlayText(ctx, text, vy + vh - 14);
        int y = vy + vh + 6;
        small(ctx, "TITLE", sx + 6, y, 0xFF8E8E93, 0.6f);
        drawInput(ctx, "title", sx + 4, y + 7, sw - 8, "Give it a title");
        y += 26;
        small(ctx, "TEXT ON VIDEO", sx + 6, y, 0xFF8E8E93, 0.6f);
        drawInput(ctx, "cliptext", sx + 4, y + 7, sw - 8, "Add text");
        y += 28;
        boolean can = ClipClient.canShare();
        pill(ctx, sx + 4, y, sw - 8, editing.posted ? "Post again" : "Post to Tikitakis", can ? PINK : 0xFF555555, () -> {
            commitClipFields();
            ClipClient.upload(editing);
            open(App.TIKI_CLIPS);
        });
        if (!ClipClient.serverMode()) {
            small(ctx, "Sent to your friends · uploads to litterbox.catbox.moe", sx + sw / 2, y + 18, 0xFFB0B0B8, 0.55f, true);
            small(ctx, "(public link, deleted after 3 days)", sx + sw / 2, y + 24, 0xFFB0B0B8, 0.55f, true);
        }
        y += 30;
        pill(ctx, sx + 4, y, sw - 8, "Delete clip", 0xFF3A3A3C, () -> { ClipClient.deleteDraft(editing); open(App.TIKI_CLIPS); });
    }

    private void commitClipFields() {
        if (editing == null) return;
        editing.title = clean(fields.getOrDefault("title", editing.title), 80);
        editing.text = clean(fields.getOrDefault("cliptext", editing.text), 120);
        ClipClient.saveDrafts();
    }

    private void drawTikiMe(DrawContext ctx) {
        Settings st = Settings.get();
        tikiTabs(ctx, 2);
        int cx = sx + sw / 2, y = top + 20;
        if (client().player != null) Gfx.head(ctx, client().player.getUuid(), cx - 16, y, 32);
        y += 38;
        if (st.handle.isBlank()) {
            small(ctx, "Create your Tikitakis account", cx, y, TEXT, 0.85f, true);
            y += 14;
        } else {
            ctx.drawCenteredTextWithShadow(textRenderer, "@" + st.handle, cx, y, PINK);
            y += 12;
            int posted = 0, likes = 0;
            for (ClipClient.FeedClip c : ClipClient.feed) if (c.author.equals(ClientPhone.me)) { posted++; likes += c.likes; }
            small(ctx, posted + " clips · " + likes + " likes", cx, y, SUB, 0.7f, true);
            y += 12;
        }
        small(ctx, "USERNAME", sx + 6, y, SUB, 0.6f);
        drawInput(ctx, "handle", sx + 4, y + 7, sw - 8, "@yourname");
        y += 26;
        small(ctx, "BIO", sx + 6, y, SUB, 0.6f);
        drawInput(ctx, "tikibio", sx + 4, y + 7, sw - 8, "Say something about you");
        y += 28;
        pill(ctx, sx + 4, y, sw - 8, st.handle.isBlank() ? "Create account" : "Save", PINK, () -> { submit("handle"); submit("tikibio"); });
        if (!st.tikiBio.isBlank()) {
            y += 24;
            for (OrderedText line : textRenderer.wrapLines(Text.literal(st.tikiBio), (int) ((sw - 12) / 0.7f))) { Gfx.text(ctx, line, sx + 8, y, SUB, 0.7f); y += 8; }
        }
    }

    // ------------------------------------------------------------------ SETTINGS

    private record Row(String kind, String label, String value, Runnable a, Runnable b) {}

    private List<Row> settingsRows() {
        Settings st = Settings.get();
        List<Row> r = new ArrayList<>();
        Runnable save = st::save;
        r.add(new Row("head", "PHONE", null, null, null));
        r.add(toggleRow("Side phone on screen", st.sidePhone, () -> st.sidePhone = !st.sidePhone));
        r.add(new Row("step", "Phone size", Math.round(st.scale * 100) + "%", () -> { st.scale -= 0.1f; save.run(); }, () -> { st.scale += 0.1f; save.run(); }));
        r.add(new Row("step", "Side phone size", Math.round(st.sideSize * 100) + "%", () -> { st.sideSize -= 0.05f; save.run(); }, () -> { st.sideSize += 0.05f; save.run(); }));
        String pos = st.anchorX < 0 ? "Right" : Math.abs(st.anchorX) < 0.01f && Math.abs(st.anchorY - 0.5f) < 0.01f ? "Left"
                : Math.abs(st.anchorX - 0.5f) < 0.01f && Math.abs(st.anchorY - 0.5f) < 0.01f ? "Middle" : "Custom";
        r.add(new Row("cycle", "Position", pos, () -> {
            switch (pos) {
                case "Right" -> { st.anchorX = 0; st.anchorY = 0.5f; }
                case "Left" -> { st.anchorX = 0.5f; st.anchorY = 0.5f; }
                default -> { st.anchorX = -1; st.anchorY = 0.5f; }
            }
            save.run();
        }, null));
        r.add(new Row("info", "Tip: drag the top bar to move it", null, null, null));
        r.add(toggleRow("Auto-hide when idle", st.autoHide, () -> st.autoHide = !st.autoHide));
        r.add(new Row("step", "Hide after", st.autoHideSeconds + "s", () -> { st.autoHideSeconds -= st.autoHideSeconds > 10 ? 5 : 1; save.run(); }, () -> { st.autoHideSeconds += st.autoHideSeconds >= 10 ? 5 : 1; save.run(); }));
        r.add(toggleRow("Animations", st.animations, () -> st.animations = !st.animations));
        r.add(toggleRow("Phone bobs when walking", st.walkBob, () -> st.walkBob = !st.walkBob));
        r.add(toggleRow("Pets follow you around", st.petFollow, () -> st.petFollow = !st.petFollow));
        r.add(toggleRow("Glowing trail ribbon", st.trailRibbon, () -> st.trailRibbon = !st.trailRibbon));
        r.add(toggleRow("Dark mode", st.darkMode, () -> st.darkMode = !st.darkMode));
        r.add(new Row("cycle", "Wallpaper", Settings.WALLPAPER_NAMES[st.wallpaper], () -> { st.wallpaper++; save.run(); }, null));
        r.add(toggleRow("24-hour clock", st.clock24, () -> st.clock24 = !st.clock24));

        r.add(new Row("head", "SOUND", null, null, null));
        r.add(new Row("step", "Volume", Math.round(st.volume * 100) + "%", () -> { st.volume -= 0.1f; save.run(); ClientPhone.notifySound(1.2f); }, () -> { st.volume += 0.1f; save.run(); ClientPhone.notifySound(1.2f); }));
        r.add(new Row("cycle", "Ringtone", Settings.SOUND_NAMES.get(st.ringtone), () -> { st.ringtone++; save.run(); Compat.sound(Settings.SOUNDS.get(st.ringtone).value(), 1f, st.volume); }, null));
        r.add(new Row("cycle", "Custom ringtone", st.useCustomTune ? "On" : "Make one", () -> openMini(Apps.RINGTONE), null));
        r.add(new Row("cycle", "Notification sound", Settings.SOUND_NAMES.get(st.notifySound), () -> { st.notifySound++; save.run(); ClientPhone.notifySound(1.2f); }, null));
        r.add(toggleRow("Click sounds", st.keyClicks, () -> st.keyClicks = !st.keyClicks));
        r.add(toggleRow("Do not disturb", st.doNotDisturb, () -> st.doNotDisturb = !st.doNotDisturb));
        r.add(new Row("info", "Alerts from friends still ring in do not disturb", null, null, null));
        r.add(toggleRow("Show scenery behind people in calls", st.callScenery, () -> st.callScenery = !st.callScenery));
        r.add(toggleRow("Voice in calls", st.callVoice, () -> st.callVoice = !st.callVoice));
        r.add(new Row("info", VoiceCall.installed() ? "Uses Simple Voice Chat when the server has it" : "Built-in voice: talks straight to your friend", null, null, null));
        r.add(new Row("info", "Built-in voice connects you directly, so your friend's game can see your IP", null, null, null));
        r.add(new Row("info", "Use headphones so your friend doesn't hear an echo", null, null, null));

        r.add(new Row("head", "NOTIFICATIONS", null, null, null));
        for (String[] ch : Settings.CHANNELS) {
            Settings.Channel c = st.channel(ch[0]);
            r.add(new Row("channel", ch[1], (c.popup ? "1" : "0") + (c.sound ? "1" : "0"),
                    () -> { c.popup = !c.popup; save.run(); }, () -> { c.sound = !c.sound; save.run(); }));
        }

        r.add(new Row("head", "PROFILE & PRIVACY", null, null, null));
        r.add(new Row("text", "Status", st.status, () -> startTyping("status"), null));
        r.add(new Row("cycle", "Quick status", "pick", () -> {
            int i = STATUS_PRESETS.indexOf(st.status);
            st.status = STATUS_PRESETS.get((i + 1) % STATUS_PRESETS.size());
            fields.remove("status");
            save.run();
        }, null));
        r.add(new Row("text", "Bio", st.bio, () -> startTyping("bio"), null));
        r.add(new Row("info", "Alert key: " + PocketPhoneClient.alertKey.getBoundKeyLocalizedText().getString() + " sends your coords to online friends", null, null, null));
        r.add(toggleRow("Share location", st.shareLocation, () -> st.shareLocation = !st.shareLocation));
        r.add(toggleRow("Show the phone in your hand to others", st.phoneInHand, () -> st.phoneInHand = !st.phoneInHand));
        r.add(toggleRow("Let friends see who your friends are", st.shareFriendList, () -> st.shareFriendList = !st.shareFriendList));
        r.add(toggleRow("Show other players' cosmetics", st.showCosmetics, () -> st.showCosmetics = !st.showCosmetics));
        r.add(toggleRow("Show coordinates", st.shareCoords, () -> st.shareCoords = !st.shareCoords));
        r.add(toggleRow("Show playtime", st.sharePlaytime, () -> st.sharePlaytime = !st.sharePlaytime));
        r.add(toggleRow("Show server", st.shareServer, () -> st.shareServer = !st.shareServer));

        r.add(new Row("head", "DEVICE", null, null, null));
        r.add(new Row("step", "Device", PhoneLayout.DEVICES[st.device],
                () -> { st.device = (st.device + 2) % 3; save.run(); applyDevice(); },
                () -> { st.device = (st.device + 1) % 3; save.run(); applyDevice(); }));
        r.add(new Row("head", "JOIN INTRO", null, null, null));
        r.add(toggleRow("Play an intro when I join", st.introOn, () -> st.introOn = !st.introOn));
        r.add(new Row("step", "Intro", st.introPick < 0 ? "Random" : Intro.ALL.get(st.introPick).name,
                () -> { st.introPick = st.introPick <= -1 ? Intro.ALL.size() - 1 : st.introPick - 1; save.run(); },
                () -> { st.introPick = st.introPick >= Intro.ALL.size() - 1 ? -1 : st.introPick + 1; save.run(); }));
        if (st.introPick >= 0) r.add(new Row("info", Intro.ALL.get(st.introPick).about, null, null, null));
        r.add(new Row("step", "Intro volume", Math.round(st.introVolume * 100) + "%", () -> { st.introVolume -= 0.1f; save.run(); }, () -> { st.introVolume += 0.1f; save.run(); }));
        r.add(new Row("cycle", "Watch it now", "▶", () -> {
            int pick = st.introPick < 0 ? IntroPlayer.R.nextInt(Intro.ALL.size()) : st.introPick;
            client().setScreen(null);
            IntroPlayer.play(pick);
        }, null));

        r.add(new Row("head", "MAP", null, null, null));
        r.add(toggleRow("Record the map as I explore", st.recordMap, () -> st.recordMap = !st.recordMap));
        r.add(toggleRow("Share my map with the server", st.shareMap, () -> st.shareMap = !st.shareMap));
        r.add(new Row("info", "Shared maps need Pocket Phone on the server", null, null, null));

        r.add(new Row("head", "TIKITAKIS", null, null, null));
        r.add(toggleRow("Record clips (" + PocketPhoneClient.clipKey.getBoundKeyLocalizedText().getString() + " saves)", st.recordClips, () -> { st.recordClips = !st.recordClips; ReplayBuffer.clear(); }));
        r.add(toggleRow("Sounds in clips", st.clipSounds, () -> st.clipSounds = !st.clipSounds));
        r.add(new Row("step", "Clip length", st.clipSeconds + "s", () -> { st.clipSeconds -= 5; save.run(); }, () -> { st.clipSeconds += 5; save.run(); }));
        r.add(new Row("step", "Frame rate", st.clipFps + " fps", () -> { st.clipFps -= 5; save.run(); }, () -> { st.clipFps += 5; save.run(); }));
        r.add(new Row("cycle", "Quality", Settings.QUALITY_NAMES[st.clipQuality], () -> { st.clipQuality++; save.run(); }, null));

        r.add(new Row("head", "ABOUT", null, null, null));
        r.add(new Row("info", "Pocket Phone 1.14.0", null, null, null));
        r.add(new Row("action", confirmReset ? "Click again to reset everything" : "Reset all settings", null, () -> {
            if (confirmReset) { Settings.reset(); confirmReset = false; ClientPhone.toast("info", "Settings", "Everything is back to default."); }
            else confirmReset = true;
        }, null));
        return r;
    }

    static final List<String> STATUS_PRESETS = List.of("Playing", "⛏ Mining", "⚒ Building", "⚑ Exploring", "⚔ PvP", "♒ Fishing",
            "✿ Farming", "☕ AFK", "⛔ Busy, text me", "♪ Chilling", "☾ Going to sleep soon");

    private Row toggleRow(String label, boolean on, Runnable flip) {
        return new Row("toggle", label, on ? "on" : "off", () -> { flip.run(); Settings.get().save(); }, null);
    }

    private void drawSettings(DrawContext ctx, int mx, int my) {
        header(ctx, "Settings", App.HOME);
        int listTop = top + 14;
        clip(ctx, sx, listTop, sx + sw, bottom);
        int y = listTop - (int) scroll;
        int start = y;
        for (Row r : settingsRows()) {
            boolean visible = y + 18 > listTop && y < bottom;
            switch (r.kind()) {
                case "head" -> { small(ctx, r.label(), sx + 6, y + 8, SUB, 0.65f); y += 17; continue; }
                case "info" -> { small(ctx, r.label(), sx + 8, y + 3, SUB, 0.62f); y += 11; continue; }
                default -> {}
            }
            ctx.fill(sx + 3, y, sx + sw - 3, y + 17, CARD);
            ctx.fill(sx + 8, y + 16, sx + sw - 3, y + 17, LINE);
            small(ctx, trim(r.label(), (int) ((sw - 60) / 0.72f)), sx + 8, y + 5, r.kind().equals("action") ? RED : TEXT, 0.72f);
            int rx = sx + sw - 8;
            switch (r.kind()) {
                case "toggle" -> {
                    toggle(ctx, rx - 18, y + 3, "on".equals(r.value()), null);
                    if (visible) buttons.add(new Btn(sx + 3, y, sw - 6, 17, r.a()));
                }
                case "step" -> {
                    String v = r.value();
                    int vw = (int) (textRenderer.getWidth(v) * 0.72f);
                    small(ctx, "‹", rx - vw - 18, y + 4, BLUE, 0.9f);
                    small(ctx, v, rx - 8 - vw, y + 5, TEXT, 0.72f);
                    small(ctx, "›", rx - 4, y + 4, BLUE, 0.9f);
                    if (visible) {
                        buttons.add(new Btn(rx - vw - 24, y, 14, 17, r.a()));
                        buttons.add(new Btn(rx - 8, y, 12, 17, r.b()));
                    }
                }
                case "cycle" -> {
                    String v = r.value() + " ›";
                    small(ctx, v, rx - (int) (textRenderer.getWidth(v) * 0.72f), y + 5, BLUE, 0.72f);
                    if (visible) buttons.add(new Btn(sx + 3, y, sw - 6, 17, r.a()));
                }
                case "channel" -> {
                    boolean pop = r.value().charAt(0) == '1', snd = r.value().charAt(1) == '1';
                    small(ctx, "Pop-up", rx - 72, y + 5, pop ? BLUE : SUB, 0.62f);
                    small(ctx, "Sound", rx - 26, y + 5, snd ? BLUE : SUB, 0.62f);
                    Gfx.fillCircle(ctx, rx - 76, y + 8, 2, pop ? BLUE : LINE);
                    Gfx.fillCircle(ctx, rx - 30, y + 8, 2, snd ? BLUE : LINE);
                    if (visible) {
                        buttons.add(new Btn(rx - 80, y, 40, 17, r.a()));
                        buttons.add(new Btn(rx - 34, y, 34, 17, r.b()));
                    }
                }
                case "text" -> {
                    if (r.label().toLowerCase(Locale.ROOT).equals(typing)) {
                        y += 17;
                        drawInput(ctx, typing, sx + 4, y + 1, sw - 8, r.label());
                        y += 18;
                        continue;
                    }
                    String v = r.value().isBlank() ? "Add ›" : trim(r.value(), (int) (60 / 0.72f)) + " ›";
                    small(ctx, v, rx - (int) (textRenderer.getWidth(v) * 0.72f), y + 5, r.value().isBlank() ? BLUE : SUB, 0.72f);
                    if (visible) buttons.add(new Btn(sx + 3, y, sw - 6, 17, r.a()));
                }
                case "action" -> { if (visible) buttons.add(new Btn(sx + 3, y, sw - 6, 17, r.a())); }
                default -> {}
            }
            y += 17;
        }
        ctx.disableScissor();
        maxScroll = Math.max(0, y - start - (bottom - listTop) + 4);
    }

    private void toggle(DrawContext ctx, int x, int y, boolean on, Runnable action) {
        Gfx.roundRect(ctx, x, y, x + 18, y + 10, 5, on ? GREEN : LINE);
        Gfx.fillCircle(ctx, on ? x + 13 : x + 5, y + 5, 4, 0xFFFFFFFF);
        if (action != null) buttons.add(new Btn(x - 2, y - 2, 22, 14, action));
    }

    // ------------------------------------------------------------------ shared drawing

    private void emptyState(DrawContext ctx, String title, String sub, String button, Runnable action) {
        int y = top + 50;
        small(ctx, title, sx + sw / 2, y, TEXT, 0.9f, true);
        small(ctx, sub, sx + sw / 2, y + 12, SUB, 0.65f, true);
        pill(ctx, sx + (sw - 70) / 2, y + 24, 70, button, BLUE, action);
    }

    private void pill(DrawContext ctx, int x, int y, int w, String label, int color, Runnable action) {
        Gfx.roundRect(ctx, x, y, x + w, y + 16, 8, color);
        small(ctx, trim(label, (int) ((w - 6) / 0.75f)), x + w / 2, y + 5, 0xFFFFFFFF, 0.75f, true);
        buttons.add(new Btn(x, y, w, 16, action));
    }

    private void drawInput(DrawContext ctx, String target, int x, int y, int w, String placeholder) {
        boolean active = target.equals(typing);
        String value = fields.getOrDefault(target, initial(target));
        boolean dark = app == App.TIKI_EDIT;
        Gfx.roundRect(ctx, x, y, x + w, y + 15, 7, active ? BLUE : (dark ? 0xFF3A3A3C : LINE));
        Gfx.roundRect(ctx, x + 1, y + 1, x + w - 1, y + 14, 6, dark ? 0xFF1C1C1E : CARD);
        float ts = 0.8f;
        int maxW = (int) ((w - 12) / ts);
        String shown = value;
        while (textRenderer.getWidth(shown) > maxW && !shown.isEmpty()) shown = shown.substring(1);
        if (value.isEmpty() && !active) small(ctx, placeholder, x + 6, y + 4, SUB, ts);
        else small(ctx, shown, x + 6, y + 4, dark ? 0xFFFFFFFF : TEXT, ts);
        if (active && (System.currentTimeMillis() / 500) % 2 == 0) {
            int cx = x + 6 + (int) (textRenderer.getWidth(shown) * ts);
            ctx.fill(cx, y + 3, cx + 1, y + 12, BLUE);
        }
        buttons.add(new Btn(x, y, w, 15, () -> startTyping(target)));
    }

    private String initial(String target) {
        Settings st = Settings.get();
        return switch (target) {
            case "status" -> st.status;
            case "bio" -> st.bio;
            case "handle" -> st.handle;
            case "tikibio" -> st.tikiBio;
            case "title" -> editing != null ? editing.title : "";
            case "cliptext" -> editing != null ? editing.text : "";
            default -> "";
        };
    }

    private void startTyping(String target) {
        fields.putIfAbsent(target, initial(target));
        typing = target;
        KeyBinding.unpressAll();
    }

    private void small(DrawContext ctx, String s, int x, int y, int color, float scale) {
        Gfx.text(ctx, s, x, y, color, scale, false, false);
    }

    private void small(DrawContext ctx, String s, int x, int y, int color, float scale, boolean centered) {
        Gfx.text(ctx, s, x, y, color, scale, centered, false);
    }

    private String trim(String s, int width) {
        if (textRenderer.getWidth(s) <= width) return s;
        return textRenderer.trimToWidth(s, Math.max(0, width - textRenderer.getWidth("…"))) + "…";
    }

    private static String clean(String s, int max) {
        s = s.strip().replace('§', ' ');
        return s.length() > max ? s.substring(0, max) : s;
    }

    static String duration(long ms) {
        long sec = Math.max(0, ms / 1000);
        return String.format("%02d:%02d", sec / 60, sec % 60);
    }

    static String durationLong(long ms) {
        long m = Math.max(0, ms / 60000);
        return m < 60 ? m + " min" : (m / 60) + "h " + (m % 60) + "m";
    }

    static String ago(long time) {
        long sec = Math.max(0, (System.currentTimeMillis() - time) / 1000);
        if (sec < 60) return "now";
        if (sec < 3600) return sec / 60 + "m";
        if (sec < 86400) return sec / 3600 + "h";
        return sec / 86400 + "d";
    }

    // ------------------------------------------------------------------ input

    private void submit(String target) {
        String text = fields.getOrDefault(target, "").strip();
        Settings st = Settings.get();
        switch (target) {
            case "chat" -> {
                if (text.isEmpty() || chatWith == null) return;
                ClientPhone.send("msg", chatWith.toString(), text);
                fields.put("chat", "");
                scroll = 0;
                return; // keep typing
            }
            case "friend" -> {
                if (text.isEmpty()) { startTyping("friend"); return; }
                ClientPhone.send("friend_add", text);
                fields.put("friend", "");
            }
            case "caption" -> {
                if (captured == null) return;
                if (ClientPhone.uploadPhoto(captured, text)) { captured = null; fields.put("caption", ""); open(App.FEED); }
                else ClientPhone.toast("error", "Photos", "Couldn't save the photo.");
            }
            case "status" -> { st.status = clean(text, 40); st.save(); fields.remove(target); }
            case "bio" -> { st.bio = clean(text, 60); st.save(); fields.remove(target); }
            case "handle" -> {
                String h = text.replace("@", "").replaceAll("[^A-Za-z0-9_.]", "");
                if (h.isEmpty()) { ClientPhone.toast("error", "Tikitakis", "Pick a username (letters, numbers, _ and .)."); return; }
                st.handle = h.length() > 20 ? h.substring(0, 20) : h;
                st.save();
                fields.put(target, st.handle);
            }
            case "tikibio" -> { st.tikiBio = clean(text, 100); st.save(); }
            case "tikicomment" -> {
                if (!text.isBlank() && tikiCommentTarget != null) TikiSocial.comment(tikiCommentTarget, tikiCommentId, text);
                fields.put("tikicomment", "");
                return; // keep typing
            }
            case "title", "cliptext" -> commitClipFields();
            default -> {
                if (target.startsWith("m:") && mini != null && mini.submit(ui, target.substring(2), text)) return;
            }
        }
        typing = null;
    }

    @Override
    protected boolean onMouseDown(double mouseX, double mouseY, int button) {
        if (closingAt >= 0 || System.currentTimeMillis() - openedAt < 120) return true;
        double lx = (mouseX - ox) / s, ly = (mouseY - oy) / s;
        boolean onPhone = lx >= 0 && ly >= 0 && lx < PW && ly < PH;
        if (button == 0) {
            for (int i = buttons.size() - 1; i >= 0; i--) {
                Btn b = buttons.get(i);
                if (b.action() == null) continue;
                if (Gfx.inside(lx, ly, b.x(), b.y(), b.w(), b.h())) {
                    boolean keepTyping = typing != null && "chat".equals(typing);
                    if (typing != null && !keepTyping) submitQuiet();
                    if (Settings.get().keyClicks) Compat.sound(net.minecraft.sound.SoundEvents.UI_BUTTON_CLICK.value(), 1.6f, 0.25f * Settings.get().volume);
                    pressed = b;
                    pressedAt = System.currentTimeMillis();
                    b.action().run();
                    ClientPhone.lastActivity = System.currentTimeMillis();
                    return true;
                }
            }
            if (app == App.EXTRA && mini != null && lx >= sx && ly >= top && lx < sx + sw && ly < sy + sh && mini.mouseDown(ui, lx, ly)) {
                miniDragging = true;
                return true;
            }
            if (app == App.COSMETICS && Gfx.inside(lx, ly, sx, cosPrevY, sw, cosPrevH)) {
                cosDragging = true;
                cosLastX = mouseX;
                return true;
            }
            if (app == App.MAP && mapTab == 0 && mapTool != 0 && Gfx.inside(lx + 0, ly, mapVx + 20, mapVy + 10, mapVw - 40, mapVh - 20)) {
                mapToolDown(lx, ly);
                mapDrawing = true;
                return true;
            }
            if (app == App.MAP && mapTab == 0 && Gfx.inside(lx, ly, mapVx, mapVy, mapVw, mapVh)) {
                mapDragging = true;
                mapLastX = mouseX;
                mapLastY = mouseY;
                return true;
            }
            boolean inScreen = lx >= sx && ly >= sy + 12 && lx < sx + sw && ly < sy + sh;
            if (onPhone && !inScreen) {
                dragging = true;
                float[] c = PhoneLayout.centre(width, height, s);
                dragDX = (float) (mouseX - c[0]);
                dragDY = (float) (mouseY - c[1]);
                return true;
            }
        }
        if (typing != null) submitQuiet();
        return onPhone;
    }

    /** Leaving a text box: save what was typed where that makes sense. */
    private void submitQuiet() {
        String t = typing;
        if (t == null) return;
        switch (t) {
            case "status", "bio", "tikibio", "title", "cliptext" -> submit(t);
            default -> typing = null;
        }
    }

    @Override
    protected void onMouseDrag(double mouseX, double mouseY, int button) {
        if (miniDragging && mini != null) {
            mini.mouseDrag(ui, (mouseX - ox) / s, (mouseY - oy) / s);
            return;
        }
        if (mapDrawing) { mapToolDrag((mouseX - ox) / s, (mouseY - oy) / s); return; }
        if (cosDragging) {
            cosYaw += (float) (mouseX - cosLastX) * 1.6f;
            cosLastX = mouseX;
            cosSpinAt = System.currentTimeMillis();
            return;
        }
        if (mapDragging) {
            double per = MapRender.width() / (double) mapVw / s; // image pixels per screen pixel
            MapRender.pan((mouseX - mapLastX) * per, (mouseY - mapLastY) * per);
            mapLastX = mouseX;
            mapLastY = mouseY;
            return;
        }
        if (!dragging) return;
        Settings st = Settings.get();
        st.anchorX = Math.max(0, Math.min(1, (float) ((mouseX - dragDX) / width)));
        st.anchorY = Math.max(0, Math.min(1, (float) ((mouseY - dragDY) / height)));
    }

    @Override
    protected void onMouseUp(double mouseX, double mouseY, int button) {
        if (mapDrawing) { mapDrawing = false; mapToolUp(); }
        mapDragging = false;
        cosDragging = false;
        if (miniDragging && mini != null) mini.mouseUp(ui);
        miniDragging = false;
        if (dragging) {
            dragging = false;
            Settings.get().save();
        }
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double vertical) {
        double lx = (mouseX - ox) / s, ly = (mouseY - oy) / s;
        if (lx < 0 || ly < 0 || lx >= PW || ly >= PH) return false;
        if (app == App.TIKI) {
            tikiIndex += vertical < 0 ? 1 : -1;
            return true;
        }
        if (app == App.HOME) {
            setHomePage(homePage + (vertical < 0 ? 1 : -1));
            return true;
        }
        if (app == App.EXTRA && mini != null && mini.wheel(ui, vertical)) return true;
        if (app == App.MAP && mapTab == 0) {
            zoomMap(vertical > 0 ? 1 : -1);
            return true;
        }
        scrollGoal = Math.max(0, Math.min(maxScroll, scrollGoal + (app == App.CHAT ? vertical : -vertical) * 18));
        if (!Settings.get().animations) scroll = scrollGoal;
        scrollSeen = scroll;
        return true;
    }

    @Override
    protected boolean onKeyDown(int key, int scancode, int modifiers) {
        boolean ctrl = (modifiers & (GLFW.GLFW_MOD_CONTROL | GLFW.GLFW_MOD_SUPER)) != 0;
        if (typing != null) {
            String v = fields.getOrDefault(typing, "");
            switch (key) {
                case GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER -> submit(typing);
                case GLFW.GLFW_KEY_ESCAPE -> submitQuiet();
                case GLFW.GLFW_KEY_BACKSPACE -> {
                    if (!v.isEmpty()) {
                        if (ctrl) { String tr = v.stripTrailing(); int i = tr.lastIndexOf(' '); v = i < 0 ? "" : tr.substring(0, i + 1); }
                        else v = v.substring(0, v.offsetByCodePoints(v.length(), -1));
                        fields.put(typing, v);
                    }
                }
                case GLFW.GLFW_KEY_V -> { if (ctrl) onChar(client().keyboard.getClipboard()); }
                default -> {}
            }
            return true;
        }
        if (app == App.EXTRA && mini != null && mini.capturesKeys()) {
            if (key == GLFW.GLFW_KEY_ESCAPE) mini.releaseKeys();
            else mini.rawKey(key, scancode, modifiers, true);
            return true;
        }
        if (key == GLFW.GLFW_KEY_ESCAPE || Compat.matches(PocketPhoneClient.openKey, key, scancode)) { close(); return true; }
        if (app == App.EXTRA && mini != null && mini.key(ui, key)) return true;
        String primary = switch (app) {
            case CHAT -> "chat";
            case FRIENDS -> "friend";
            case POST -> "caption";
            case TIKI_EDIT -> "title";
            default -> null;
        };
        if (primary != null && (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER || Compat.matches(client().options.chatKey, key, scancode))) {
            startTyping(primary);
            return true;
        }
        if (app == App.CAMERA && (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_SPACE)) { takePhoto(); return true; }
        if (app == App.TIKI && (key == GLFW.GLFW_KEY_UP || key == GLFW.GLFW_KEY_DOWN)) { tikiIndex += key == GLFW.GLFW_KEY_DOWN ? 1 : -1; return true; }
        if (Compat.matches(PocketPhoneClient.clipKey, key, scancode)) { ClipClient.saveLastSeconds(); return true; }
        if (Compat.matches(PocketPhoneClient.alertKey, key, scancode)) { ClientPhone.sendAlert(); return true; }
        // Let held keys (walk, jump, sneak, sprint) reach the game while the phone is out.
        KeyBinding.setKeyPressed(Compat.keyOf(key, scancode), true);
        return true;
    }

    @Override
    protected void onKeyUp(int key, int scancode) {
        if (app == App.EXTRA && mini != null && mini.capturesKeys()) { mini.rawKey(key, scancode, 0, false); return; }
        KeyBinding.setKeyPressed(Compat.keyOf(key, scancode), false);
    }

    @Override
    protected boolean onChar(String chars) {
        if (typing == null && app == App.EXTRA && mini != null && mini.capturesKeys() && chars != null) { mini.typed(chars); return true; }
        if (typing == null || chars == null) return false;
        StringBuilder b = new StringBuilder(fields.getOrDefault(typing, ""));
        int max = switch (typing) { case "status", "handle" -> 40; case "bio", "title" -> 80; default -> 256; };
        for (char c : chars.toCharArray()) if (c >= 32 && c != 127 && c != '§' && b.length() < max) b.append(c);
        fields.put(typing, b.toString());
        return true;
    }
}
