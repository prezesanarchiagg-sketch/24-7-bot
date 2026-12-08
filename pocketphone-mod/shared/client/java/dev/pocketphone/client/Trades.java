package dev.pocketphone.client;

import net.minecraft.client.MinecraftClient;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Trade offers between friends ("I give 32 iron, I want 2 diamonds"). Offers are whispered to friends;
 * the swap itself happens in game. {@code [Phone*trade] id|give|want}, {@code [Phone*tradeok] id}, {@code [Phone*tradedel] id}.
 */
public final class Trades {
    public static final long LIFETIME = 3L * 3600_000;

    public static final class Offer {
        public long id;
        public UUID author;
        public String name = "", give = "", want = "";
        public long time;
        public boolean seen;
        public final List<String> takers = new ArrayList<>();
    }

    public static final List<Offer> offers = new ArrayList<>();

    public static void reset() { offers.clear(); }

    static void prune() { offers.removeIf(o -> System.currentTimeMillis() - o.time > LIFETIME); }

    public static int unseen() {
        prune();
        int n = 0;
        for (Offer o : offers) {
            if (!o.author.equals(ClientPhone.me) && !o.seen) n++;
            if (o.author.equals(ClientPhone.me)) n += o.takers.size() - (o.seen ? o.takers.size() : 0);
        }
        return n;
    }

    private static String clean(String s) {
        s = s.replace('|', '/').replace('§', ' ').strip();
        return s.length() > 50 ? s.substring(0, 50) : s;
    }

    public static Offer post(String give, String want) {
        Offer o = new Offer();
        o.id = System.currentTimeMillis();
        o.author = ClientPhone.me;
        MinecraftClient mc = MinecraftClient.getInstance();
        o.name = mc.player == null ? "Me" : mc.player.getName().getString();
        o.give = clean(give);
        o.want = clean(want);
        o.time = o.id;
        o.seen = true;
        offers.add(0, o);
        int sent = 0;
        for (ClientPhone.Friend f : ClientPhone.friends) if (f.online) { ClientPhone.whisperTo(f.name, "[Phone*trade] " + o.id + "|" + o.give + "|" + o.want); sent++; }
        ClientPhone.toast("system", "Trade posted", "Sent to " + sent + " friend" + (sent == 1 ? "" : "s") + " online");
        return o;
    }

    public static void accept(Offer o) {
        ClientPhone.whisperTo(o.name, "[Phone*tradeok] " + o.id);
        ClientPhone.toast("system", "Trade", "Told " + o.name + " you want it. Meet up to swap!");
    }

    public static void delete(Offer o) {
        offers.remove(o);
        if (o.author.equals(ClientPhone.me))
            for (ClientPhone.Friend f : ClientPhone.friends) if (f.online) ClientPhone.whisperTo(f.name, "[Phone*tradedel] " + o.id);
    }

    public static void onWhisper(UUID from, String name, String code, String text) {
        if (ClientPhone.friend(from) == null) return;
        switch (code) {
            case "trade" -> {
                String[] p = text.split("\\|", 3);
                if (p.length < 3) return;
                Offer o = new Offer();
                try { o.id = Long.parseLong(p[0].trim()); } catch (NumberFormatException e) { return; }
                for (Offer x : offers) if (x.id == o.id && from.equals(x.author)) return;
                o.author = from;
                o.name = name;
                o.give = clean(p[1]);
                o.want = clean(p[2]);
                o.time = System.currentTimeMillis();
                offers.add(0, o);
                ClientPhone.toast("system", "⇆ " + name + " is trading", o.give + " for " + o.want);
            }
            case "tradeok" -> {
                for (Offer o : offers) if (o.author.equals(ClientPhone.me) && Long.toString(o.id).equals(text.trim())) {
                    if (!o.takers.contains(name)) o.takers.add(name);
                    o.seen = false;
                    ClientPhone.toast("system", "⇆ " + name + " wants your trade", o.give + " for " + o.want);
                }
            }
            case "tradedel" -> offers.removeIf(o -> from.equals(o.author) && Long.toString(o.id).equals(text.trim()));
            default -> {}
        }
    }

    private Trades() {}
}
