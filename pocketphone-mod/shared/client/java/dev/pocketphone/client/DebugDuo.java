package dev.pocketphone.client;

import dev.pocketphone.PocketPhone;
import net.minecraft.client.MinecraftClient;

import java.util.List;

/**
 * Developer test only (-Dpocketphone.duo=host or guest): two game windows on one LAN world run through the
 * features that need two players and write what each one sees to the log ("DUO ...").
 */
final class DebugDuo {
    private DebugDuo() {}

    static final String ROLE = System.getProperty("pocketphone.duo");
    private static int t, step, mark;

    static void tick(MinecraftClient mc) {
        if (ROLE == null || mc.player == null) return;
        t++;
        boolean host = ROLE.equals("host");
        if (host && t == 60 && mc.getServer() != null) {
            mc.getServer().setOnlineMode(false);
            boolean ok = ((net.minecraft.server.integrated.IntegratedServer) mc.getServer()).openToLan(net.minecraft.world.GameMode.CREATIVE, true, 25599);
            log("lan " + ok);
        }
        if (t % 100 == 0) report();
        if (host) hostStep(mc); else guestStep(mc);
    }

    private static ClientPhone.Friend other() {
        return ClientPhone.friends.isEmpty() ? null : ClientPhone.friends.get(0);
    }

    private static void hostStep(MinecraftClient mc) {
        if (step == 0 && mc.getNetworkHandler() != null && mc.getNetworkHandler().getPlayerList().size() >= 2 && ClientPhone.synced) {
            if (mark == 0) mark = t;
            if (t - mark > 100) { ClientPhone.send("friend_add", "Tester2"); step = 1; log("sent friend request"); }
        }
        if (step == 1 && other() != null && other().online) { step = 2; mark = t; log("friends with " + other().name); }
        if (step == 2 && t - mark == 40) {
            ClientPhone.send("msg", other().uuid + "|hello from host");
            Groups.Group g = Groups.create("Squad", true, "SQD", Groups.COLORS[1], List.of(other().name));
            Groups.send(g, "group hi");
            Trades.post("Diamonds", "Iron");
            Emotes.start(2);
            Places.share(Places.addHere("Base", "home"), other().name);
            log("sent text, group, trade, emote");
        }
        if (step == 2 && t - mark == 200) { ClientPhone.send("call", other().uuid.toString()); step = 3; log("calling"); }
        if (step == 3 && ClientPhone.call != null && "ACTIVE".equals(ClientPhone.call.state)) {
            step = 4; mark = t;
            ScreenShare.sharing = true;
            mc.setScreen(new PhoneScreen(PhoneScreen.App.CALL));
            log("call active, sharing screen");
        }
        if (step == 4 && t - mark == 700) { ClientPhone.send("call_end", ""); step = 5; log("hung up"); }
    }

    private static void guestStep(MinecraftClient mc) {
        if (!ClientPhone.requests.isEmpty()) {
            ClientPhone.send("friend_accept", ClientPhone.requests.get(0).uuid().toString());
            log("accepted friend request");
        }
        ClientPhone.Call c = ClientPhone.call;
        if (c != null && "INCOMING".equals(c.state) && step == 0) {
            step = 1;
            ClientPhone.send("call_accept", "");
            mc.setScreen(new PhoneScreen(PhoneScreen.App.CALL));
            log("answered call");
        }
    }

    private static void report() {
        ClientPhone.Friend f = other();
        ClientPhone.Call c = ClientPhone.call;
        StringBuilder b = new StringBuilder();
        b.append("friends=").append(ClientPhone.friends.size()).append(" reqs=").append(ClientPhone.requests.size());
        if (f != null) b.append(" msgs=").append(f.msgs.size()).append(f.msgs.isEmpty() ? "" : " last='" + f.msgs.get(f.msgs.size() - 1).text() + "'");
        Groups.ensure();
        b.append(" groups=").append(Groups.groups.size());
        if (!Groups.groups.isEmpty()) b.append(" gmsgs=").append(Groups.groups.get(0).msgs.size());
        b.append(" trades=").append(Trades.offers.size());
        Places.ensure(); b.append(" places=").append(Places.places.size());
        if (f != null) b.append(" emote=").append(Emotes.playing(f.uuid)).append(" knows=").append(Cosmetics.knows(f.uuid));
        b.append(" call=").append(c == null ? "-" : c.state);
        b.append(" voice='").append(VoiceCall.text()).append("' connected=").append(BuiltinVoice.connected());
        b.append(" sharing=").append(ScreenShare.sharing).append(" seeing=").append(ScreenShare.anyShowing() != null);
        if (f != null) b.append(" theyTalk=").append(BuiltinVoice.talking(f.uuid));
        log(b.toString());
    }

    private static void log(String s) {
        PocketPhone.LOG.info("DUO {} {}", ROLE, s);
    }
}
