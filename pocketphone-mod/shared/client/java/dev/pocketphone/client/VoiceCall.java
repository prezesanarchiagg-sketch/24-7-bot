package dev.pocketphone.client;

import dev.pocketphone.PocketPhone;
import net.fabricmc.loader.api.FabricLoader;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.security.SecureRandom;
import java.util.UUID;

/**
 * Voice for phone calls through Simple Voice Chat when it's installed (otherwise {@link BuiltinVoice} is used).
 * The caller's phone makes a private voice group with a random password and sends the group id
 * to the friend in a phone whisper; the friend's phone joins it. Both leave when the call ends.
 * Everything here is reflection, so Pocket Phone still works without Simple Voice Chat.
 */
public final class VoiceCall {
    private VoiceCall() {}

    private static boolean tried, ok;
    private static Method sendToServer, instance, getGroup, groupId, groupName, isTalking, isDisconnected;
    private static Constructor<?> createGroup, joinGroup, leaveGroup;
    private static Object typeNormal;

    /** What the call screen shows. */
    public static String status = "";
    private static String pendingName, pendingPassword;
    private static long pendingSince;
    private static UUID callGroup;
    private static UUID callPeer;
    /** The voice group and password of this call, so new people in a group call can be sent there too. */
    private static String groupInvite;

    public static boolean installed() {
        return FabricLoader.getInstance().isModLoaded("voicechat");
    }

    private static boolean init() {
        if (tried) return ok;
        tried = true;
        if (!installed()) return false;
        try {
            ClassLoader cl = VoiceCall.class.getClassLoader();
            Class<?> net = Class.forName("de.maxhenkel.voicechat.net.ClientServerNetManager", true, cl);
            Class<?> packet = Class.forName("de.maxhenkel.voicechat.net.Packet", true, cl);
            Class<?> type = Class.forName("de.maxhenkel.voicechat.api.Group$Type", true, cl);
            Class<?> group = Class.forName("de.maxhenkel.voicechat.api.Group", true, cl);
            Class<?> api = Class.forName("de.maxhenkel.voicechat.api.VoicechatClientApi", true, cl);
            sendToServer = net.getMethod("sendToServer", packet);
            createGroup = Class.forName("de.maxhenkel.voicechat.net.CreateGroupPacket", true, cl).getConstructor(String.class, String.class, type);
            joinGroup = Class.forName("de.maxhenkel.voicechat.net.JoinGroupPacket", true, cl).getConstructor(UUID.class, String.class);
            leaveGroup = Class.forName("de.maxhenkel.voicechat.net.LeaveGroupPacket", true, cl).getConstructor();
            typeNormal = type.getField("NORMAL").get(null);
            instance = Class.forName("de.maxhenkel.voicechat.plugins.impl.VoicechatClientApiImpl", true, cl).getMethod("instance");
            getGroup = api.getMethod("getGroup");
            groupId = group.getMethod("getId");
            groupName = group.getMethod("getName");
            isTalking = api.getMethod("isTalking", UUID.class);
            isDisconnected = api.getMethod("isDisconnected");
            ok = true;
        } catch (Throwable t) {
            PocketPhone.LOG.warn("Pocket Phone: couldn't hook into Simple Voice Chat, calls will have no voice", t);
        }
        return ok;
    }

    /** True when Simple Voice Chat is installed and connected on this server. */
    public static boolean ready() {
        if (!Settings.get().callVoice || !init()) return false;
        try {
            return !(boolean) isDisconnected.invoke(instance.invoke(null));
        } catch (Throwable t) {
            return false;
        }
    }

    private static Object currentGroup() throws Exception {
        return getGroup.invoke(instance.invoke(null));
    }

    public static boolean talking(UUID player) {
        if (BuiltinVoice.talking(player)) return true;
        if (!ok) return false;
        try {
            return (boolean) isTalking.invoke(instance.invoke(null), player);
        } catch (Throwable t) {
            return false;
        }
    }

    /** Caller side: the call was answered, so make the private group. */
    public static void host(UUID peer) {
        reset();
        callPeer = peer;
        if (!ready()) { ClientPhone.Call c = ClientPhone.call; if (c != null) BuiltinVoice.start(peer, c.name); return; }
        SecureRandom r = new SecureRandom();
        pendingName = "Phone call " + Integer.toHexString(0x1000 + r.nextInt(0xEFFF));
        pendingPassword = Long.toString(r.nextLong() & Long.MAX_VALUE, 36);
        pendingSince = System.currentTimeMillis();
        try {
            sendToServer.invoke(null, createGroup.newInstance(pendingName, pendingPassword, typeNormal));
            status = "Connecting voice…";
        } catch (Throwable t) {
            pendingName = null;
            status = "Voice failed to start";
            PocketPhone.LOG.warn("Pocket Phone: couldn't create voice group", t);
        }
    }

    /** Friend side: the caller sent us the group to join. */
    public static void join(UUID peer, String id, String password) {
        callPeer = peer;
        if (!ready()) { ClientPhone.Call c = ClientPhone.call; if (c != null) BuiltinVoice.start(peer, c.name); return; }
        try {
            UUID group = UUID.fromString(id);
            if (group.equals(callGroup)) return;
            sendToServer.invoke(null, joinGroup.newInstance(group, password));
            callGroup = group;
            groupInvite = id + " " + password;
            status = "Voice on";
        } catch (Throwable t) {
            status = "Voice failed to connect";
            PocketPhone.LOG.warn("Pocket Phone: couldn't join voice group", t);
        }
    }

    /** What the call screen should say about voice. */
    public static String text() {
        String b = BuiltinVoice.status();
        if (!b.isEmpty()) return b;
        if (!Settings.get().callVoice) return "Voice is off in Settings";
        return status.isEmpty() ? "Connecting voice…" : status;
    }

    public static void tick() {
        BuiltinVoice.tick();
        ClientPhone.Call call = ClientPhone.call;
        // No Simple Voice Chat? Use Pocket Phone's own voice instead.
        if (call != null && "ACTIVE".equals(call.state) && Settings.get().callVoice && !ready())
            for (java.util.Map.Entry<UUID, String> m : call.members().entrySet())
                if (!BuiltinVoice.active(m.getKey())) BuiltinVoice.start(m.getKey(), m.getValue());
        boolean active = call != null && "ACTIVE".equals(call.state) && (call.has(callPeer) || callGroup != null && !call.others.isEmpty());
        if (!active) {
            if (callGroup != null || pendingName != null) leave();
            return;
        }
        if (pendingName != null) {
            try {
                Object g = currentGroup();
                if (g != null && pendingName.equals(groupName.invoke(g))) {
                    callGroup = (UUID) groupId.invoke(g);
                    groupInvite = callGroup + " " + pendingPassword;
                    ClientPhone.sendVoiceInvite(call, groupInvite);
                    pendingName = null;
                    status = "Voice on";
                } else if (System.currentTimeMillis() - pendingSince > 8000) {
                    pendingName = null;
                    status = "Voice groups are off on this server";
                }
            } catch (Throwable t) {
                pendingName = null;
                status = "Voice failed to start";
            }
        }
    }

    /** Group call: someone new joined, send them to our Simple Voice Chat group if we have one. */
    public static void forward(String name) {
        ClientPhone.Call c = ClientPhone.call;
        if (c == null || groupInvite == null || callGroup == null) return;
        ClientPhone.whisperTo(name, "[Phone*voice] " + groupInvite);
    }

    private static void leave() {
        try {
            Object g = ok ? currentGroup() : null;
            if (g != null && callGroup != null && callGroup.equals(groupId.invoke(g))) sendToServer.invoke(null, leaveGroup.newInstance());
        } catch (Throwable ignored) {
        }
        reset();
    }

    private static void reset() {
        callGroup = null;
        pendingName = null;
        pendingPassword = null;
        callPeer = null;
        groupInvite = null;
        status = "";
    }

    private static String missingText() {
        if (!Settings.get().callVoice) return "Voice is off in Settings";
        if (!installed()) return "No voice: install Simple Voice Chat";
        return "No voice: Simple Voice Chat isn't connected";
    }
}
