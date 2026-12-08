package dev.pocketphone.client;

import dev.pocketphone.PocketPhone;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.ingame.InventoryScreen;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.option.Perspective;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.client.util.InputUtil;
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
 * The phone itself. It sits on the right side of the screen and does not pause the game or cover the world,
 * and while you are not typing, your movement keys still work.
 */
public class PhoneScreen extends Screen {
    public enum App { HOME, MESSAGES, CHAT, FRIENDS, CALLS, CALL, CAMERA, POST, FEED }

    // Light theme colours
    private static final int BG = 0xFFF2F2F7, CARD = 0xFFFFFFFF, TEXT = 0xFF1C1C1E, SUB = 0xFF8E8E93,
            BLUE = 0xFF0A84FF, GREEN = 0xFF34C759, RED = 0xFFFF3B30, BUBBLE = 0xFFE5E5EA, LINE = 0xFFD1D1D6;

    private static App lastApp = App.HOME;
    private static UUID lastChat;

    private record Btn(int x, int y, int w, int h, Runnable action) {}

    private App app;
    private UUID chatWith;
    private final List<Btn> buttons = new ArrayList<>();
    private TextFieldWidget input;
    private double scroll;
    private int maxScroll;
    private Perspective perspectiveBeforeCamera;
    private boolean selfie;
    private UUID confirmRemove;

    private byte[] captured;
    private Identifier capturedTex;
    private int capturedW, capturedH;

    // Geometry
    private int px, py, pw, ph, sx, sy, sw, sh, top, bottom;

    public PhoneScreen(App app) {
        super(Text.literal("Phone"));
        this.chatWith = lastChat;
        if (app != null) this.app = app;
        else if (ClientPhone.call != null) this.app = App.CALL;
        else this.app = lastApp == App.CAMERA || lastApp == App.POST || lastApp == App.CALL ? App.HOME : lastApp;
        if (this.app == App.CHAT && (chatWith == null || ClientPhone.friend(chatWith) == null)) this.app = App.MESSAGES;
    }

    public void setCapturedPhoto(byte[] png) {
        captured = png;
        if (png == null) return;
        try {
            NativeImage img = NativeImage.read(new ByteArrayInputStream(png));
            capturedW = img.getWidth();
            capturedH = img.getHeight();
            capturedTex = PocketPhone.id("captured");
            MinecraftClient.getInstance().getTextureManager().registerTexture(capturedTex, new NativeImageBackedTexture(img));
        } catch (IOException e) {
            captured = null;
        }
    }

    @Override
    public boolean shouldPause() { return false; }

    @Override
    protected void init() {
        ph = Math.min(height - 16, 300);
        pw = Math.max(120, (int) (ph * 0.54));
        px = width - pw - 14;
        py = (height - ph) / 2;
        sx = px + 5; sy = py + 5; sw = pw - 10; sh = ph - 10;
        top = sy + 14;
        bottom = sy + sh - 10;

        String keep = input == null ? "" : input.getText();
        input = new TextFieldWidget(textRenderer, sx + 4, bottom - 16, sw - 28, 14, Text.literal(""));
        input.setMaxLength(256);
        input.setText(keep);
        addDrawableChild(input);
        enterApp(app, true);
    }

    // ------------------------------------------------------------------ app switching

    private void open(App next) { enterApp(next, false); }

    private void enterApp(App next, boolean initial) {
        if (app == App.CAMERA && next != App.CAMERA && perspectiveBeforeCamera != null) {
            client.options.setPerspective(perspectiveBeforeCamera);
            perspectiveBeforeCamera = null;
        }
        if (next == App.CAMERA && perspectiveBeforeCamera == null) {
            perspectiveBeforeCamera = client.options.getPerspective();
            selfie = false;
            client.options.setPerspective(Perspective.FIRST_PERSON);
        }
        if (!initial || app != next) {
            scroll = 0;
            if (next != App.POST || !initial) input.setText("");
        }
        app = next;
        confirmRemove = null;
        input.setFocused(false);
        setFocused(null);
        switch (app) {
            case CHAT -> { input.setVisible(true); input.setPosition(sx + 4, bottom - 17); input.setWidth(sw - 26);
                input.setPlaceholder(Text.literal("Message").formatted(Formatting.GRAY)); }
            case FRIENDS -> { input.setVisible(true); input.setPosition(sx + 4, top + 18); input.setWidth(sw - 26);
                input.setPlaceholder(Text.literal("Add by name…").formatted(Formatting.GRAY)); }
            case POST -> { input.setVisible(true); input.setPosition(sx + 4, bottom - 40); input.setWidth(sw - 8);
                input.setPlaceholder(Text.literal("Write a caption…").formatted(Formatting.GRAY)); }
            default -> input.setVisible(false);
        }
    }

    @Override
    public void removed() {
        if (perspectiveBeforeCamera != null && !PocketPhoneClient.capturing()) {
            client.options.setPerspective(perspectiveBeforeCamera);
        }
        lastApp = app;
        lastChat = chatWith;
        if (capturedTex != null) client.getTextureManager().destroyTexture(capturedTex);
    }

    // ------------------------------------------------------------------ rendering

    @Override
    public void renderBackground(DrawContext ctx, int mouseX, int mouseY, float delta) {
        // No blur or dark overlay: the world stays visible next to the phone.
    }

    @Override
    public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
        if (app == App.CALL && ClientPhone.call == null && lastCallSeen + 2500 < System.currentTimeMillis()) open(App.HOME);
        if (ClientPhone.call != null) lastCallSeen = System.currentTimeMillis();
        if (ClientPhone.call != null && "INCOMING".equals(ClientPhone.call.state) && app != App.CALL) open(App.CALL);

        buttons.clear();
        // Body
        Gfx.roundRect(ctx, px - 1, py - 1, px + pw + 1, py + ph + 1, 14, 0xFF3A3A40);
        Gfx.roundRect(ctx, px, py, px + pw, py + ph, 13, 0xFF0E0E10);
        // Screen
        switch (app) {
            case HOME -> ctx.fillGradient(sx, sy, sx + sw, sy + sh, 0xFF2B3A78, 0xFFB0508A);
            case CAMERA -> {}
            case CALL -> ctx.fillGradient(sx, sy, sx + sw, sy + sh, 0xFF1F2A33, 0xFF0B0F12);
            default -> ctx.fill(sx, sy, sx + sw, sy + sh, BG);
        }

        ctx.enableScissor(sx, sy, sx + sw, sy + sh);
        switch (app) {
            case HOME -> drawHome(ctx);
            case MESSAGES -> drawMessages(ctx, mouseX, mouseY);
            case CHAT -> drawChat(ctx);
            case FRIENDS -> drawFriends(ctx);
            case CALLS -> drawCalls(ctx);
            case CALL -> drawCall(ctx, mouseX, mouseY);
            case CAMERA -> drawCamera(ctx);
            case POST -> drawPost(ctx);
            case FEED -> drawFeed(ctx);
        }
        drawStatusBar(ctx);
        ctx.disableScissor();

        // Home bar
        boolean dark = app == App.HOME || app == App.CAMERA || app == App.CALL;
        ctx.fill(sx + sw / 2 - 18, sy + sh - 5, sx + sw / 2 + 18, sy + sh - 3, dark ? 0xFFFFFFFF : 0xFF1C1C1E);
        if (app != App.HOME) buttons.add(new Btn(sx + sw / 2 - 24, sy + sh - 9, 48, 9, () -> open(App.HOME)));

        super.render(ctx, mouseX, mouseY, delta);

        // Hint under the phone
        String key = PocketPhoneClient.openKey.getBoundKeyLocalizedText().getString();
        String hint = input.isVisible() && input.isFocused() ? "Enter to send · Esc to stop typing" : "WASD to walk · " + key + " or Esc to put away";
        ctx.getMatrices().push();
        ctx.getMatrices().translate(px + pw / 2f, py + ph + 3, 0);
        ctx.getMatrices().scale(0.6f, 0.6f, 1);
        ctx.drawCenteredTextWithShadow(textRenderer, hint, 0, 0, 0xFFDDDDDD);
        ctx.getMatrices().pop();
    }

    private long lastCallSeen = System.currentTimeMillis();

    private void drawStatusBar(DrawContext ctx) {
        boolean dark = app == App.HOME || app == App.CAMERA || app == App.CALL;
        int c = dark ? 0xFFFFFFFF : TEXT;
        if (app == App.CAMERA) ctx.fill(sx, sy, sx + sw, sy + 13, 0xAA000000);
        else if (!dark) ctx.fill(sx, sy, sx + sw, sy + 13, BG);
        small(ctx, LocalDateTime.now().format(DateTimeFormatter.ofPattern("HH:mm")), sx + 8, sy + 4, c, 0.75f);
        ctx.fill(sx + sw / 2 - 14, sy + 2, sx + sw / 2 + 14, sy + 9, 0xFF000000); // camera notch
        // signal + battery
        int bx = sx + sw - 22;
        boolean signal = ClientPhone.serverHasPhone();
        for (int i = 0; i < 4; i++) {
            int bh = 2 + i;
            ctx.fill(bx - 14 + i * 3, sy + 9 - bh, bx - 12 + i * 3, sy + 9, signal ? c : (c & 0x40FFFFFF));
        }
        ctx.fill(bx, sy + 4, bx + 13, sy + 9, c);
        ctx.fill(bx + 1, sy + 5, bx + 12, sy + 8, dark ? 0xFF000000 : BG);
        ctx.fill(bx + 1, sy + 5, bx + 10, sy + 8, c);
        ctx.fill(bx + 13, sy + 5, bx + 14, sy + 8, c);
    }

    private void header(DrawContext ctx, String title, App back) {
        if (back != null) {
            ctx.drawText(textRenderer, "‹", sx + 5, top + 1, BLUE, false);
            buttons.add(new Btn(sx, top - 2, 18, 14, () -> open(back)));
        }
        ctx.drawText(textRenderer, Text.literal(title).formatted(Formatting.BOLD), back != null ? sx + 14 : sx + 6, top + 1, TEXT, false);
    }

    // ------------------------------------------------------------------ HOME

    private void drawHome(DrawContext ctx) {
        LocalDateTime now = LocalDateTime.now();
        ctx.getMatrices().push();
        ctx.getMatrices().translate(sx + sw / 2f, top + 6, 0);
        ctx.getMatrices().scale(2.2f, 2.2f, 1);
        ctx.drawCenteredTextWithShadow(textRenderer, now.format(DateTimeFormatter.ofPattern("HH:mm")), 0, 0, 0xFFFFFFFF);
        ctx.getMatrices().pop();
        small(ctx, now.format(DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale.ENGLISH)), sx + sw / 2, top + 28, 0xFFE8E8FF, 0.75f, true);

        record Icon(String label, String glyph, int color, App app, int badge) {}
        List<Icon> icons = List.of(
                new Icon("Messages", "✉", GREEN, App.MESSAGES, ClientPhone.totalUnread()),
                new Icon("Phone", "☎", 0xFF30B050, App.CALLS, 0),
                new Icon("Friends", "☺", 0xFFFF9500, App.FRIENDS, ClientPhone.requests.size()),
                new Icon("Camera", "◉", 0xFF5E5E66, App.CAMERA, 0),
                new Icon("Photos", "❀", 0xFFAF52DE, App.FEED, 0));
        int cols = 3, gap = 8;
        int size = Math.min(30, (sw - gap * (cols + 1)) / cols);
        int gridW = cols * size + (cols - 1) * (gap + 4);
        int x0 = sx + (sw - gridW) / 2, y0 = top + 46;
        for (int i = 0; i < icons.size(); i++) {
            Icon ic = icons.get(i);
            int x = x0 + (i % cols) * (size + gap + 4), y = y0 + (i / cols) * (size + 20);
            Gfx.roundRect(ctx, x, y, x + size, y + size, 7, ic.color());
            ctx.getMatrices().push();
            ctx.getMatrices().translate(x + size / 2f, y + size / 2f - 6, 0);
            ctx.getMatrices().scale(1.5f, 1.5f, 1);
            ctx.drawCenteredTextWithShadow(textRenderer, ic.glyph(), 0, 0, 0xFFFFFFFF);
            ctx.getMatrices().pop();
            small(ctx, ic.label(), x + size / 2, y + size + 3, 0xFFFFFFFF, 0.7f, true);
            if (ic.badge() > 0) {
                Gfx.fillCircle(ctx, x + size - 1, y + 1, 6, RED);
                small(ctx, ic.badge() > 9 ? "9+" : Integer.toString(ic.badge()), x + size - 1, y - 2, 0xFFFFFFFF, 0.7f, true);
            }
            App target = ic.app();
            buttons.add(new Btn(x, y, size, size + 10, () -> open(target)));
        }

        // Dock-style status card
        int cy = bottom - 34;
        Gfx.roundRect(ctx, sx + 6, cy, sx + sw - 6, cy + 26, 8, 0x66FFFFFF);
        long online = ClientPhone.friends.stream().filter(f -> f.online).count();
        String l1 = ClientPhone.synced ? ClientPhone.friends.size() + " friends · " + online + " online" : "No service";
        String l2 = ClientPhone.synced ? ClientPhone.posts.size() + " photos in the feed" : "Server needs Pocket Phone";
        small(ctx, l1, sx + sw / 2, cy + 5, 0xFFFFFFFF, 0.7f, true);
        small(ctx, l2, sx + sw / 2, cy + 15, 0xFFF0F0F0, 0.7f, true);
    }

    // ------------------------------------------------------------------ MESSAGES

    private void drawMessages(DrawContext ctx, int mouseX, int mouseY) {
        header(ctx, "Messages", App.HOME);
        List<ClientPhone.Friend> list = new ArrayList<>(ClientPhone.friends);
        list.sort((a, b) -> Long.compare(b.lastTime(), a.lastTime()));
        int y = top + 16 - (int) scroll;
        int rowH = 26;
        if (list.isEmpty()) {
            emptyState(ctx, "No conversations yet", "Add friends to start texting", "Open Friends", () -> open(App.FRIENDS));
        }
        for (ClientPhone.Friend f : list) {
            if (y + rowH > top + 14 && y < bottom) {
                Gfx.head(ctx, f.uuid, sx + 6, y + 4, 16);
                if (f.online) Gfx.fillCircle(ctx, sx + 21, y + 19, 2, GREEN);
                int unread = ClientPhone.unread(f);
                ctx.drawText(textRenderer, Text.literal(f.name).formatted(unread > 0 ? Formatting.BOLD : Formatting.RESET), sx + 27, y + 3, TEXT, false);
                String last = f.msgs.isEmpty() ? "Say hi! 👋" : (f.msgs.get(f.msgs.size() - 1).mine() ? "You: " : "") + f.msgs.get(f.msgs.size() - 1).text();
                small(ctx, trim(last, (int) ((sw - 40) / 0.7f)), sx + 27, y + 14, SUB, 0.7f);
                if (!f.msgs.isEmpty()) {
                    String t = ago(f.lastTime());
                    small(ctx, t, sx + sw - 6 - (int) (textRenderer.getWidth(t) * 0.65f), y + 4, SUB, 0.65f);
                }
                if (unread > 0) Gfx.fillCircle(ctx, sx + sw - 8, y + 17, 3, BLUE);
                ctx.fill(sx + 27, y + rowH - 1, sx + sw, y + rowH, LINE);
                UUID id = f.uuid;
                buttons.add(new Btn(sx, Math.max(y, top + 14), sw, rowH, () -> openChat(id)));
            }
            y += rowH;
        }
        maxScroll = Math.max(0, list.size() * rowH - (bottom - top - 16));
    }

    private void openChat(UUID id) {
        chatWith = id;
        open(App.CHAT);
    }

    // ------------------------------------------------------------------ CHAT

    private void drawChat(DrawContext ctx) {
        ClientPhone.Friend f = ClientPhone.friend(chatWith);
        if (f == null) { open(App.MESSAGES); return; }
        ClientPhone.markRead(f);

        int listTop = top + 26, listBottom = bottom - 20;
        int maxW = (int) (sw * 0.72f);
        float s = 0.8f;
        // Lay out bubbles bottom-up
        List<int[]> heights = new ArrayList<>();
        List<List<OrderedText>> wrapped = new ArrayList<>();
        int total = 0;
        for (ClientPhone.Msg m : f.msgs) {
            List<OrderedText> lines = textRenderer.wrapLines(Text.literal(m.text()), (int) ((maxW - 8) / s));
            wrapped.add(lines);
            int h = (int) (lines.size() * 9 * s) + 7;
            heights.add(new int[]{h});
            total += h + 3;
        }
        int view = listBottom - listTop;
        maxScroll = Math.max(0, total - view);
        scroll = Math.min(scroll, maxScroll);

        ctx.enableScissor(sx, listTop, sx + sw, listBottom);
        int y = listBottom + (int) scroll;
        for (int i = f.msgs.size() - 1; i >= 0; i--) {
            ClientPhone.Msg m = f.msgs.get(i);
            int h = heights.get(i)[0];
            y -= h + 3;
            if (y > listBottom || y + h < listTop) continue;
            int w = 0;
            for (OrderedText line : wrapped.get(i)) w = Math.max(w, textRenderer.getWidth(line));
            int bw = (int) (w * s) + 10;
            int bx = m.mine() ? sx + sw - 5 - bw : sx + 5;
            Gfx.roundRect(ctx, bx, y, bx + bw, y + h, 6, m.mine() ? BLUE : BUBBLE);
            int ly = y + 4;
            for (OrderedText line : wrapped.get(i)) {
                ctx.getMatrices().push();
                ctx.getMatrices().translate(bx + 5, ly, 0);
                ctx.getMatrices().scale(s, s, 1);
                ctx.drawText(textRenderer, line, 0, 0, m.mine() ? 0xFFFFFFFF : TEXT, false);
                ctx.getMatrices().pop();
                ly += (int) (9 * s);
            }
        }
        if (f.msgs.isEmpty()) small(ctx, "Send " + f.name + " a message!", sx + sw / 2, listBottom - 20, SUB, 0.7f, true);
        ctx.disableScissor();

        // Header with head, name and call button
        ctx.fill(sx, top - 1, sx + sw, listTop, 0xFFF9F9FB);
        ctx.fill(sx, listTop - 1, sx + sw, listTop, LINE);
        ctx.drawText(textRenderer, "‹", sx + 5, top + 6, BLUE, false);
        buttons.add(new Btn(sx, top, 16, 24, () -> open(App.MESSAGES)));
        Gfx.head(ctx, f.uuid, sx + sw / 2 - 5, top, 10);
        small(ctx, f.name + (f.online ? " ●" : ""), sx + sw / 2, top + 13, f.online ? 0xFF248A3D : TEXT, 0.7f, true);
        ctx.drawText(textRenderer, "☎", sx + sw - 14, top + 5, BLUE, false);
        UUID id = f.uuid;
        buttons.add(new Btn(sx + sw - 18, top, 18, 22, () -> { ClientPhone.send("call", id.toString()); open(App.CALL); }));

        // Send button
        ctx.fill(sx, listBottom, sx + sw, bottom, BG);
        Gfx.fillCircle(ctx, sx + sw - 11, bottom - 10, 7, input.getText().isBlank() ? 0xFFB0B0B8 : BLUE);
        ctx.drawCenteredTextWithShadow(textRenderer, "↑", sx + sw - 11, bottom - 14, 0xFFFFFFFF);
        buttons.add(new Btn(sx + sw - 20, bottom - 19, 18, 18, this::submit));
    }

    // ------------------------------------------------------------------ FRIENDS

    private void drawFriends(DrawContext ctx) {
        header(ctx, "Friends", App.HOME);
        Gfx.fillCircle(ctx, sx + sw - 11, top + 25, 7, BLUE);
        ctx.drawCenteredTextWithShadow(textRenderer, "+", sx + sw - 11, top + 21, 0xFFFFFFFF);
        buttons.add(new Btn(sx + sw - 20, top + 16, 18, 18, this::submit));

        int listTop = top + 38;
        ctx.enableScissor(sx, listTop, sx + sw, bottom);
        int y = listTop + 2 - (int) scroll;
        int start = y;
        if (!ClientPhone.requests.isEmpty()) {
            y = section(ctx, "REQUESTS", y);
            for (ClientPhone.Person p : ClientPhone.requests) {
                row(ctx, p.uuid(), p.name(), null, y);
                UUID id = p.uuid();
                y = rowButton(ctx, y, 0, "✔", GREEN, () -> ClientPhone.send("friend_accept", id.toString()));
                rowButton(ctx, y - 22, 1, "✖", RED, () -> ClientPhone.send("friend_deny", id.toString()));
            }
        }
        if (!ClientPhone.outgoing.isEmpty()) {
            y = section(ctx, "SENT", y);
            for (ClientPhone.Person p : ClientPhone.outgoing) {
                row(ctx, p.uuid(), p.name(), "Waiting…", y);
                y += 22;
            }
        }
        y = section(ctx, "FRIENDS (" + ClientPhone.friends.size() + ")", y);
        if (ClientPhone.friends.isEmpty()) {
            small(ctx, "Type a player's name above", sx + sw / 2, y + 4, SUB, 0.7f, true);
            small(ctx, "and press + to add them.", sx + sw / 2, y + 12, SUB, 0.7f, true);
            y += 24;
        }
        List<ClientPhone.Friend> list = new ArrayList<>(ClientPhone.friends);
        list.sort(Comparator.comparing((ClientPhone.Friend f) -> !f.online).thenComparing(f -> f.name.toLowerCase(Locale.ROOT)));
        for (ClientPhone.Friend f : list) {
            row(ctx, f.uuid, f.name, f.online ? "Online" : "Offline", y);
            UUID id = f.uuid;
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

    private int section(DrawContext ctx, String title, int y) {
        small(ctx, title, sx + 6, y + 4, SUB, 0.65f);
        return y + 12;
    }

    private void row(DrawContext ctx, UUID uuid, String name, String sub, int y) {
        ctx.fill(sx + 3, y, sx + sw - 3, y + 21, CARD);
        Gfx.head(ctx, uuid, sx + 6, y + 3, 14);
        ctx.drawText(textRenderer, trim(name, sw - 80), sx + 24, y + (sub == null ? 7 : 2), TEXT, false);
        if (sub != null) small(ctx, sub, sx + 24, y + 12, "Online".equals(sub) ? 0xFF248A3D : SUB, 0.65f);
    }

    /** Draws a small round button at slot {@code slot} from the right of a row and returns the next row's y. */
    private int rowButton(DrawContext ctx, int y, int slot, String glyph, int color, Runnable action) {
        int cx = sx + sw - 12 - slot * 17, cy = y + 10;
        Gfx.fillCircle(ctx, cx, cy, 7, color);
        ctx.drawCenteredTextWithShadow(textRenderer, glyph, cx, cy - 4, 0xFFFFFFFF);
        if (y + 20 > top + 38 && y < bottom) buttons.add(new Btn(cx - 8, cy - 8, 16, 16, action));
        return y + 22;
    }

    // ------------------------------------------------------------------ CALLS (dialer)

    private void drawCalls(DrawContext ctx) {
        header(ctx, "Phone", App.HOME);
        int listTop = top + 16;
        ctx.enableScissor(sx, listTop, sx + sw, bottom);
        int y = listTop - (int) scroll;
        int start = y;
        List<ClientPhone.Friend> list = new ArrayList<>(ClientPhone.friends);
        list.sort(Comparator.comparing((ClientPhone.Friend f) -> !f.online).thenComparing(f -> f.name.toLowerCase(Locale.ROOT)));
        if (list.isEmpty()) {
            emptyState(ctx, "No contacts", "Add friends so you can call them", "Open Friends", () -> open(App.FRIENDS));
        }
        for (ClientPhone.Friend f : list) {
            row(ctx, f.uuid, f.name, f.online ? "Online" : "Offline", y);
            UUID id = f.uuid;
            rowButton(ctx, y, 1, "✉", BLUE, () -> openChat(id));
            y = rowButton(ctx, y, 0, "☎", f.online ? 0xFF30B050 : 0xFFC7C7CC, () -> { ClientPhone.send("call", id.toString()); open(App.CALL); });
        }
        ctx.disableScissor();
        maxScroll = Math.max(0, y - start - (bottom - listTop));
    }

    // ------------------------------------------------------------------ CALL

    private void drawCall(DrawContext ctx, int mouseX, int mouseY) {
        ClientPhone.Call call = ClientPhone.call;
        if (call == null) {
            small(ctx, "Call ended", sx + sw / 2, sy + sh / 2, 0xFFFFFFFF, 1f, true);
            return;
        }
        int cx = sx + sw / 2;
        PlayerEntity peer = client.world == null ? null : client.world.getPlayerByUuid(call.peer);

        if ("ACTIVE".equals(call.state)) {
            // "Video": the friend's live player model if they are loaded nearby, otherwise their face.
            int vTop = top + 2, vBottom = bottom - 40;
            if (peer != null) {
                int size = (vBottom - vTop) / 3;
                InventoryScreen.drawEntity(ctx, sx, vTop, sx + sw, vBottom, size, 0.0625f, cx, vTop + (vBottom - vTop) / 3f, peer);
            } else {
                int s = Math.min(sw - 40, 64);
                Gfx.head(ctx, call.peer, cx - s / 2, vTop + 20, s);
                small(ctx, "Video paused — too far away", cx, vTop + 26 + s, 0xFFB0B0B8, 0.65f, true);
            }
            // Self view
            int bw = sw / 3, bh = (int) (bw * 1.4f);
            int bx = sx + sw - bw - 5, by = vBottom - bh - 2;
            Gfx.roundRect(ctx, bx - 1, by - 1, bx + bw + 1, by + bh + 1, 4, 0xFFFFFFFF);
            ctx.fillGradient(bx, by, bx + bw, by + bh, 0xFF5B8BD0, 0xFF6FB36F);
            InventoryScreen.drawEntity(ctx, bx, by, bx + bw, by + bh, bh / 3, 0.0625f, bx + bw / 2f, by + bh / 3f, client.player);

            ctx.fill(sx, top - 1, sx + sw, top + 22, 0x66000000);
            small(ctx, call.name, cx, top + 2, 0xFFFFFFFF, 0.9f, true);
            small(ctx, duration(System.currentTimeMillis() - call.startedLocal), cx, top + 12, 0xFFD0D0D0, 0.7f, true);

            int by2 = bottom - 20;
            roundIcon(ctx, cx - 28, by2, 11, 0x66FFFFFF, "✉", () -> openChat(call.peer));
            roundIcon(ctx, cx, by2, 11, RED, "☎", () -> ClientPhone.send("call_end", ""));
            roundIcon(ctx, cx + 28, by2, 11, 0x66FFFFFF, "◉", () -> open(App.CAMERA));
            return;
        }

        int s = Math.min(sw - 50, 56);
        Gfx.head(ctx, call.peer, cx - s / 2, top + 24, s);
        small(ctx, call.name, cx, top + 32 + s, 0xFFFFFFFF, 1.2f, true);
        String dots = ".".repeat((int) (System.currentTimeMillis() / 400 % 4));
        if ("INCOMING".equals(call.state)) {
            small(ctx, "Video call" + dots, cx, top + 46 + s, 0xFFB0B0B8, 0.75f, true);
            roundIcon(ctx, cx - 30, bottom - 26, 13, RED, "✖", () -> ClientPhone.send("call_decline", ""));
            roundIcon(ctx, cx + 30, bottom - 26, 13, GREEN, "☎", () -> ClientPhone.send("call_accept", ""));
            small(ctx, "Decline", cx - 30, bottom - 10, 0xFFFFFFFF, 0.6f, true);
            small(ctx, "Accept", cx + 30, bottom - 10, 0xFFFFFFFF, 0.6f, true);
        } else {
            small(ctx, "Calling" + dots, cx, top + 46 + s, 0xFFB0B0B8, 0.75f, true);
            roundIcon(ctx, cx, bottom - 26, 13, RED, "☎", () -> ClientPhone.send("call_end", ""));
        }
    }

    private void roundIcon(DrawContext ctx, int cx, int cy, int r, int color, String glyph, Runnable action) {
        Gfx.fillCircle(ctx, cx, cy, r, color);
        ctx.drawCenteredTextWithShadow(textRenderer, glyph, cx, cy - 4, 0xFFFFFFFF);
        buttons.add(new Btn(cx - r, cy - r, r * 2, r * 2, action));
    }

    // ------------------------------------------------------------------ CAMERA

    private void drawCamera(DrawContext ctx) {
        // The screen area is left see-through: the world behind it is the viewfinder.
        int barTop = bottom - 38;
        ctx.fill(sx, barTop, sx + sw, sy + sh, 0xCC000000);
        // grid lines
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
        // flip camera
        Gfx.fillCircle(ctx, sx + sw - 20, cy, 8, 0x66FFFFFF);
        ctx.drawCenteredTextWithShadow(textRenderer, "⟲", sx + sw - 20, cy - 4, 0xFFFFFFFF);
        buttons.add(new Btn(sx + sw - 29, cy - 9, 18, 18, () -> {
            selfie = !selfie;
            client.options.setPerspective(selfie ? Perspective.THIRD_PERSON_FRONT : Perspective.FIRST_PERSON);
        }));
        // gallery shortcut
        Gfx.roundRect(ctx, sx + 12, cy - 8, sx + 28, cy + 8, 3, 0xFF8E8E93);
        ctx.drawCenteredTextWithShadow(textRenderer, "❀", sx + 20, cy - 4, 0xFFFFFFFF);
        buttons.add(new Btn(sx + 10, cy - 10, 20, 20, () -> open(App.FEED)));
    }

    private void takePhoto() {
        Perspective restore = perspectiveBeforeCamera;
        perspectiveBeforeCamera = null;
        lastApp = App.POST;
        PocketPhoneClient.capturePhoto(restore);
        close();
    }

    // ------------------------------------------------------------------ POST

    private void drawPost(DrawContext ctx) {
        header(ctx, "New photo", App.CAMERA);
        if (captured == null || capturedTex == null) {
            small(ctx, "Couldn't take the photo.", sx + sw / 2, top + 40, RED, 0.75f, true);
            return;
        }
        int iw = sw - 8, ih = Math.min((int) (iw * (capturedH / (float) capturedW)), bottom - top - 70);
        int ix = sx + 4, iy = top + 16;
        ctx.drawTexture(capturedTex, ix, iy, iw, ih, 0, 0, capturedW, capturedH, capturedW, capturedH);

        int by = bottom - 20;
        int bw = (sw - 16) / 3;
        pill(ctx, sx + 4, by, bw, "Retake", 0xFF8E8E93, () -> open(App.CAMERA));
        pill(ctx, sx + 8 + bw, by, bw, "Save", 0xFF5E5CE6, this::saveCaptured);
        pill(ctx, sx + 12 + bw * 2, by, bw, "Post", BLUE, this::submit);
    }

    private void pill(DrawContext ctx, int x, int y, int w, String label, int color, Runnable action) {
        Gfx.roundRect(ctx, x, y, x + w, y + 16, 8, color);
        small(ctx, label, x + w / 2, y + 5, 0xFFFFFFFF, 0.75f, true);
        buttons.add(new Btn(x, y, w, 16, action));
    }

    private void saveCaptured() {
        if (captured == null) return;
        try {
            Path dir = client.runDirectory.toPath().resolve("screenshots");
            Files.createDirectories(dir);
            Path file = dir.resolve("phone_" + new SimpleDateFormat("yyyy-MM-dd_HH.mm.ss").format(new Date()) + ".png");
            Files.write(file, captured);
            ClientPhone.onNotice(new dev.pocketphone.net.Payloads.Notice("info", "Saved", "Saved to screenshots/" + file.getFileName()));
        } catch (IOException e) {
            ClientPhone.onNotice(new dev.pocketphone.net.Payloads.Notice("error", "Photos", "Couldn't save the photo."));
        }
    }

    // ------------------------------------------------------------------ FEED

    private void drawFeed(DrawContext ctx) {
        header(ctx, "Photos", App.HOME);
        Gfx.fillCircle(ctx, sx + sw - 11, top + 4, 6, BLUE);
        ctx.drawCenteredTextWithShadow(textRenderer, "+", sx + sw - 11, top, 0xFFFFFFFF);
        buttons.add(new Btn(sx + sw - 19, top - 3, 16, 15, () -> open(App.CAMERA)));

        int listTop = top + 14;
        ctx.enableScissor(sx, listTop, sx + sw, bottom);
        int y = listTop + 2 - (int) scroll;
        int start = y;
        if (ClientPhone.posts.isEmpty()) {
            emptyState(ctx, "No photos yet", "Take one with the Camera and post it!", "Open Camera", () -> open(App.CAMERA));
        }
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
                String t = ago(p.time);
                small(ctx, t, sx + sw - 6 - (int) (textRenderer.getWidth(t) * 0.65f), y + 6, SUB, 0.65f);
                int iy = y + 18;
                if (tex != null) ctx.drawTexture(tex.id(), sx + 4, iy, iw, ih, 0, 0, tex.w(), tex.h(), tex.w(), tex.h());
                else { ctx.fill(sx + 4, iy, sx + 4 + iw, iy + ih, 0xFFDADADF); small(ctx, "Loading…", sx + sw / 2, iy + ih / 2 - 3, SUB, 0.7f, true); }
                int ay = iy + ih + 4;
                long id = p.id;
                ctx.drawText(textRenderer, p.liked ? "❤" : "♡", sx + 6, ay, p.liked ? RED : TEXT, false);
                small(ctx, p.likes + (p.likes == 1 ? " like" : " likes"), sx + 17, ay + 2, TEXT, 0.7f);
                if (ay > listTop && ay < bottom) buttons.add(new Btn(sx + 3, ay - 2, 40, 12, () -> ClientPhone.send("like", Long.toString(id))));
                if (p.mine) {
                    small(ctx, "Delete", sx + sw - 30, ay + 2, RED, 0.7f);
                    if (ay > listTop && ay < bottom) buttons.add(new Btn(sx + sw - 32, ay - 2, 28, 12, () -> ClientPhone.send("post_delete", Long.toString(id))));
                }
                int cy = ay + 12;
                for (OrderedText line : cap) {
                    ctx.getMatrices().push();
                    ctx.getMatrices().translate(sx + 6, cy, 0);
                    ctx.getMatrices().scale(0.75f, 0.75f, 1);
                    ctx.drawText(textRenderer, line, 0, 0, TEXT, false);
                    ctx.getMatrices().pop();
                    cy += 7;
                }
            }
            y += cardH + 4;
        }
        ctx.disableScissor();
        maxScroll = Math.max(0, y - start - (bottom - listTop));
    }

    // ------------------------------------------------------------------ shared drawing

    private void emptyState(DrawContext ctx, String title, String sub, String button, Runnable action) {
        int y = top + 50;
        small(ctx, title, sx + sw / 2, y, TEXT, 0.9f, true);
        small(ctx, sub, sx + sw / 2, y + 12, SUB, 0.65f, true);
        int bw = 70;
        pill(ctx, sx + (sw - bw) / 2, y + 24, bw, button, BLUE, action);
    }

    private void small(DrawContext ctx, String s, int x, int y, int color, float scale) {
        small(ctx, s, x, y, color, scale, false);
    }

    private void small(DrawContext ctx, String s, int x, int y, int color, float scale, boolean centered) {
        ctx.getMatrices().push();
        ctx.getMatrices().translate(x, y, 0);
        ctx.getMatrices().scale(scale, scale, 1);
        int dx = centered ? -textRenderer.getWidth(s) / 2 : 0;
        ctx.drawText(textRenderer, s, dx, 0, color, false);
        ctx.getMatrices().pop();
    }

    private String trim(String s, int width) {
        if (textRenderer.getWidth(s) <= width) return s;
        return textRenderer.trimToWidth(s, width - textRenderer.getWidth("…")) + "…";
    }

    static String duration(long ms) {
        long s = Math.max(0, ms / 1000);
        return String.format("%02d:%02d", s / 60, s % 60);
    }

    static String ago(long time) {
        long s = Math.max(0, (System.currentTimeMillis() - time) / 1000);
        if (s < 60) return "now";
        if (s < 3600) return s / 60 + "m";
        if (s < 86400) return s / 3600 + "h";
        return s / 86400 + "d";
    }

    // ------------------------------------------------------------------ input

    private void submit() {
        String text = input.getText().strip();
        switch (app) {
            case CHAT -> {
                if (text.isEmpty() || chatWith == null) return;
                ClientPhone.send("msg", chatWith.toString(), text);
                input.setText("");
                scroll = 0;
            }
            case FRIENDS -> {
                if (text.isEmpty()) { input.setFocused(true); setFocused(input); return; }
                ClientPhone.send("friend_add", text);
                input.setText("");
            }
            case POST -> {
                if (captured == null) return;
                if (ClientPhone.uploadPhoto(captured, text)) {
                    captured = null;
                    open(App.FEED);
                } else if (ClientPhone.serverHasPhone()) {
                    ClientPhone.onNotice(new dev.pocketphone.net.Payloads.Notice("error", "Photos", "That photo is too big to upload."));
                }
            }
            default -> {}
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0) {
            for (int i = buttons.size() - 1; i >= 0; i--) {
                Btn b = buttons.get(i);
                if (Gfx.inside(mouseX, mouseY, b.x(), b.y(), b.w(), b.h())) {
                    client.getSoundManager().play(net.minecraft.client.sound.PositionedSoundInstance.master(
                            net.minecraft.sound.SoundEvents.UI_BUTTON_CLICK.value(), 1.6f, 0.3f));
                    if (input.isFocused() && !Gfx.inside(mouseX, mouseY, input.getX(), input.getY(), input.getWidth(), input.getHeight())
                            && app != App.CHAT) {
                        input.setFocused(false);
                    }
                    b.action().run();
                    return true;
                }
            }
        }
        boolean handled = super.mouseClicked(mouseX, mouseY, button);
        if (input.isVisible() && !input.isMouseOver(mouseX, mouseY)) {
            input.setFocused(false);
            setFocused(null);
        } else if (input.isVisible() && input.isFocused()) {
            KeyBinding.unpressAll();
        }
        return handled;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double vertical) {
        if (!Gfx.inside(mouseX, mouseY, px, py, pw, ph)) return false;
        scroll = Math.max(0, Math.min(maxScroll, scroll + (app == App.CHAT ? vertical : -vertical) * 14));
        return true;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        boolean typing = input.isVisible() && input.isFocused();
        if (typing) {
            if (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER) { submit(); return true; }
            if (keyCode == GLFW.GLFW_KEY_ESCAPE) { input.setFocused(false); setFocused(null); return true; }
            return super.keyPressed(keyCode, scanCode, modifiers);
        }
        if (keyCode == GLFW.GLFW_KEY_ESCAPE || PocketPhoneClient.openKey.matchesKey(keyCode, scanCode)) {
            close();
            return true;
        }
        if (input.isVisible() && (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER
                || client.options.chatKey.matchesKey(keyCode, scanCode))) {
            KeyBinding.unpressAll();
            setFocused(input);
            input.setFocused(true);
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_ENTER && app == App.CAMERA) { takePhoto(); return true; }
        // Let held keys (walk, jump, sneak, sprint) reach the game while the phone is out.
        KeyBinding.setKeyPressed(InputUtil.fromKeyCode(keyCode, scanCode), true);
        return true;
    }

    @Override
    public boolean keyReleased(int keyCode, int scanCode, int modifiers) {
        KeyBinding.setKeyPressed(InputUtil.fromKeyCode(keyCode, scanCode), false);
        return super.keyReleased(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean charTyped(char chr, int modifiers) {
        if (input.isVisible() && input.isFocused()) return input.charTyped(chr, modifiers);
        return false;
    }
}
