package dev.pocketphone.client;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** Group chats and clans (name, tag, colour, shared waypoints, clan chat). */
public final class GroupsApp extends MiniApp {
    private static Groups.Group open;
    private static boolean visible;
    private int screen; // 0 list, 1 chat, 2 new, 3 members
    private boolean newClan;
    private int newColor;
    private final Set<String> picked = new LinkedHashSet<>();

    static boolean isOpen(Groups.Group g) { return visible && open == g && g != null; }

    @Override public void opened(PhoneScreen.Ui ui) { visible = true; Groups.ensure(); }
    @Override public void closed() { visible = false; }

    @Override
    public boolean submit(PhoneScreen.Ui ui, String name, String text) {
        if (name.equals("msg") && open != null) {
            Groups.send(open, text);
            ui.setValue("msg", "");
            ui.resetScroll();
            return true;
        }
        if (name.equals("gname")) { ui.type(newClan ? "gtag" : "gname"); return newClan; }
        return false;
    }

    @Override
    public void draw(PhoneScreen.Ui ui) {
        switch (screen) {
            case 1 -> { if (open == null || !Groups.groups.contains(open)) screen = 0; else { drawChat(ui); return; } }
            case 2 -> { drawNew(ui); return; }
            case 3 -> { if (open == null) screen = 0; else { drawMembers(ui); return; } }
            default -> {}
        }
        drawList(ui);
    }

    private void drawList(PhoneScreen.Ui ui) {
        ui.header("Groups");
        ui.pill(ui.x + ui.w - 52, ui.top - 1, 46, "+ New", 0xFF0A84FF, () -> {
            screen = 2; newClan = false; picked.clear(); ui.setValue("gname", ""); ui.setValue("gtag", ""); newColor = 0;
        });
        int listTop = ui.top + 16;
        if (Groups.groups.isEmpty()) {
            ui.center("No groups yet", ui.x + ui.w / 2, listTop + 40, ui.text(), 0.9f);
            ui.center("Make a group chat or start a clan", ui.x + ui.w / 2, listTop + 52, ui.sub(), 0.65f);
            ui.center("with your phone friends.", ui.x + ui.w / 2, listTop + 60, ui.sub(), 0.65f);
            return;
        }
        ui.clip(ui.x, listTop, ui.x + ui.w, ui.bottom);
        int y = listTop - ui.scroll(), start = y;
        for (Groups.Group g : new ArrayList<>(Groups.groups)) {
            ui.round(ui.x + 3, y, ui.x + ui.w - 3, y + 24, 5, ui.card());
            ui.circle(ui.x + 15, y + 12, 9, g.color);
            ui.center(g.clan ? (g.tag.isEmpty() ? "⚑" : g.tag.substring(0, Math.min(2, g.tag.length()))) : "☺", ui.x + 15, y + 8, 0xFFFFFFFF, 0.75f);
            ui.text(ui.trim((g.clan ? "[" + g.tag + "] " : "") + g.name, (int) ((ui.w - 60) / 0.8f)), ui.x + 28, y + 4, ui.text(), 0.8f);
            String last = g.msgs.isEmpty() ? g.members.size() + " members" : (g.msgs.get(g.msgs.size() - 1).from.isEmpty() ? "" : g.msgs.get(g.msgs.size() - 1).from + ": ") + g.msgs.get(g.msgs.size() - 1).text;
            ui.text(ui.trim(last, (int) ((ui.w - 60) / 0.62f)), ui.x + 28, y + 14, ui.sub(), 0.62f);
            if (g.unread > 0) {
                ui.circle(ui.x + ui.w - 14, y + 12, 6, 0xFFFF3B30);
                ui.center(g.unread > 9 ? "9+" : Integer.toString(g.unread), ui.x + ui.w - 14, y + 9, 0xFFFFFFFF, 0.65f);
            }
            if (y + 24 > listTop && y < ui.bottom) ui.button(ui.x + 3, y, ui.w - 6, 24, () -> { open = g; g.unread = 0; screen = 1; ui.resetScroll(); });
            y += 27;
        }
        ui.unclip();
        ui.maxScroll(y - start - (ui.bottom - listTop));
    }

    private void drawChat(PhoneScreen.Ui ui) {
        Groups.Group g = open;
        g.unread = 0;
        ui.header(ui.trim((g.clan ? "[" + g.tag + "] " : "") + g.name, 90), () -> { screen = 0; ui.stopTyping(); ui.resetScroll(); });
        ui.pill(ui.x + ui.w - 30, ui.top - 1, 26, "☰", 0xFF8E8E93, () -> { screen = 3; ui.resetScroll(); });
        int listTop = ui.top + 16, listBottom = ui.bottom - 20;
        ui.fill(ui.x, listTop - 1, ui.x + ui.w, listTop, g.color);
        // bottom-up list
        ui.clip(ui.x, listTop, ui.x + ui.w, listBottom);
        int maxW = (int) (ui.w * 0.72f);
        int y = listBottom + ui.scroll();
        int total = 0;
        String me = Groups.myName();
        for (int i = g.msgs.size() - 1; i >= 0; i--) {
            Groups.GMsg m = g.msgs.get(i);
            if (m.from.isEmpty()) { // system line
                y -= 11;
                ui.center(m.text, ui.x + ui.w / 2, y + 2, ui.sub(), 0.6f);
                total += 11;
                continue;
            }
            boolean mine = m.from.equalsIgnoreCase(me);
            List<String> lines = wrap(ui, m.text, (int) ((maxW - 10) / 0.75f));
            int bh = lines.size() * 8 + 6 + (mine ? 0 : 7);
            int bw = 0;
            for (String l : lines) bw = Math.max(bw, (int) (ui.width(l) * 0.75f));
            if (!mine) bw = Math.max(bw, (int) (ui.width(m.from) * 0.6f));
            bw += 10;
            y -= bh + 3;
            total += bh + 3;
            if (y + bh < listTop || y > listBottom) continue;
            int bx = mine ? ui.x + ui.w - 5 - bw : ui.x + 5;
            ui.round(bx, y, bx + bw, y + bh, 6, mine ? g.color : ui.bubble());
            int ty = y + 3;
            if (!mine) { ui.text(m.from, bx + 5, ty, nameColor(m.from), 0.6f); ty += 7; }
            for (String l : lines) { ui.text(l, bx + 5, ty, mine ? 0xFFFFFFFF : ui.text(), 0.75f); ty += 8; }
        }
        ui.unclip();
        ui.maxScroll(total - (listBottom - listTop) + 4);
        if (g.msgs.isEmpty()) ui.center("Say hi to the " + (g.clan ? "clan" : "group") + "!", ui.x + ui.w / 2, listTop + 40, ui.sub(), 0.7f);
        ui.input("msg", ui.x + 4, ui.bottom - 17, ui.w - 8, "Message (Enter to send)");
    }

    static int nameColor(String name) {
        int[] c = {0xFFFF9500, 0xFF34C759, 0xFF0A84FF, 0xFFAF52DE, 0xFFFF2D55, 0xFF00C7BE};
        return c[Math.floorMod(name.toLowerCase().hashCode(), c.length)];
    }

    static List<String> wrap(PhoneScreen.Ui ui, String text, int width) {
        List<String> out = new ArrayList<>();
        StringBuilder line = new StringBuilder();
        for (String word : text.split(" ")) {
            while (ui.width(word) > width && word.length() > 1) {
                int cut = word.length() - 1;
                while (cut > 1 && ui.width(word.substring(0, cut)) > width) cut--;
                if (line.length() > 0) { out.add(line.toString()); line.setLength(0); }
                out.add(word.substring(0, cut));
                word = word.substring(cut);
            }
            String next = line.length() == 0 ? word : line + " " + word;
            if (ui.width(next) > width && line.length() > 0) { out.add(line.toString()); line.setLength(0); line.append(word); }
            else { line.setLength(0); line.append(next); }
        }
        if (line.length() > 0 || out.isEmpty()) out.add(line.toString());
        return out;
    }

    private void drawNew(PhoneScreen.Ui ui) {
        ui.header(newClan ? "New clan" : "New group", () -> screen = 0);
        int x0 = ui.x + 5, w = ui.w - 10, y = ui.top + 16;
        ui.tabs(new String[]{"Group chat", "Clan"}, newClan ? 1 : 0, y, 0xFF0A84FF, i -> newClan = i == 1);
        y += 17;
        ui.input("gname", x0, y, newClan ? w - 40 : w, newClan ? "Clan name" : "Group name");
        if (newClan) ui.input("gtag", x0 + w - 36, y, 36, "TAG");
        y += 19;
        if (newClan) {
            ui.text("Colour", x0 + 2, y + 3, ui.sub(), 0.65f);
            for (int i = 0; i < Groups.COLORS.length; i++) {
                int cx = x0 + 36 + i * 13;
                if (i == newColor) ui.circle(cx, y + 6, 6, ui.text());
                ui.circle(cx, y + 6, 5, Groups.COLORS[i]);
                int k = i;
                ui.button(cx - 6, y, 12, 12, () -> newColor = k);
            }
            y += 15;
        }
        y = ui.section("ADD FRIENDS", y);
        int listBottom = ui.bottom - 20;
        ui.clip(ui.x, y, ui.x + ui.w, listBottom);
        int ry = y - ui.scroll(), start = ry;
        for (ClientPhone.Friend f : ClientPhone.friends) {
            boolean on = picked.contains(f.name);
            ui.row(f.uuid, f.name, f.online ? "Online" : "Offline (gets it when you message)", ry);
            String n = f.name;
            ry = ui.rowButton(ry, 0, on ? "✔" : "+", on ? 0xFF34C759 : 0xFF8E8E93, () -> { if (!picked.remove(n)) picked.add(n); });
        }
        if (ClientPhone.friends.isEmpty()) ui.center("Add friends in the Friends app first", ui.x + ui.w / 2, ry + 8, ui.sub(), 0.65f);
        ui.unclip();
        ui.maxScroll(ry - start - (listBottom - y));
        boolean ok = !picked.isEmpty() && (!newClan || !ui.value("gtag").isBlank());
        ui.pill(x0, ui.bottom - 17, w, ok ? "Create " + (newClan ? "clan" : "group") + " (" + (picked.size() + 1) + ")" : newClan ? "Pick friends and a TAG" : "Pick friends", ok ? 0xFF34C759 : 0xFF8E8E93, () -> {
            if (!ok) return;
            open = Groups.create(ui.value("gname"), newClan, ui.value("gtag"), Groups.COLORS[newColor], new ArrayList<>(picked));
            screen = 1;
            ui.stopTyping();
            ui.resetScroll();
        });
    }

    private void drawMembers(PhoneScreen.Ui ui) {
        Groups.Group g = open;
        ui.header("Members", () -> { screen = 1; ui.resetScroll(); });
        int y = ui.top + 16;
        ui.clip(ui.x, y, ui.x + ui.w, ui.bottom - 20);
        int ry = y - ui.scroll(), start = ry;
        for (String m : g.members) {
            ClientPhone.Friend f = ClientPhone.friends.stream().filter(fr -> fr.name.equalsIgnoreCase(m)).findFirst().orElse(null);
            ui.round(ui.x + 3, ry, ui.x + ui.w - 3, ry + 21, 4, ui.card());
            if (f != null) ui.head(f.uuid, ui.x + 6, ry + 3, 14);
            else ui.circle(ui.x + 13, ry + 10, 7, nameColor(m));
            ui.text(m + (m.equalsIgnoreCase(g.owner) ? "  ♛" : ""), ui.x + 24, ry + 3, ui.text(), 0.75f);
            boolean me = m.equalsIgnoreCase(Groups.myName());
            ui.text(me ? "You" : Groups.online(m) ? "Online" : "Offline", ui.x + 24, ry + 12, !me && Groups.online(m) ? 0xFF30A14E : ui.sub(), 0.6f);
            ry += 23;
        }
        if (g.clan) {
            ry = ui.section("CLAN WAYPOINTS", ry);
            boolean any = false;
            for (Places.Place p : Places.places) {
                if (!p.kind.equals("clan")) continue;
                any = true;
                ui.text("⚑ " + ui.trim(p.name, 90) + "  " + p.x + " " + p.y + " " + p.z, ui.x + 8, ry + 2, ui.text(), 0.65f);
                ry += 10;
            }
            if (!any) { ui.text("Share one from Homes → ➦", ui.x + 8, ry + 2, ui.sub(), 0.62f); ry += 10; }
            ry += 4;
        }
        ry = ui.section("ADD A FRIEND", ry);
        for (ClientPhone.Friend f : ClientPhone.friends) {
            if (g.members.stream().anyMatch(m -> m.equalsIgnoreCase(f.name))) continue;
            ui.row(f.uuid, f.name, f.online ? "Online" : "Offline", ry);
            String n = f.name;
            ry = ui.rowButton(ry, 0, "+", 0xFF34C759, () -> Groups.addMember(g, n));
        }
        ui.unclip();
        ui.maxScroll(ry - start - (ui.bottom - 20 - y));
        ui.pill(ui.x + 5, ui.bottom - 17, ui.w - 10, "Leave " + (g.clan ? "clan" : "group"), 0xFFFF3B30, () -> { Groups.leave(g); open = null; screen = 0; });
    }
}
