package dev.pocketphone.client;

import dev.pocketphone.PocketPhone;
import net.fabricmc.loader.api.FabricLoader;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.security.SecureRandom;
import java.util.UUID;

/**
 * Real voice for phone calls through Simple Voice Chat, if it's installed.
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
        if (!ready()) { status = missingText(); return; }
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
        if (!ready()) { status = missingText(); return; }
        try {
            UUID group = UUID.fromString(id);
            sendToServer.invoke(null, joinGroup.newInstance(group, password));
            callGroup = group;
            status = "Voice on";
        } catch (Throwable t) {
            status = "Voice failed to connect";
            PocketPhone.LOG.warn("Pocket Phone: couldn't join voice group", t);
        }
    }

    public static void tick() {
        ClientPhone.Call call = ClientPhone.call;
        boolean active = call != null && "ACTIVE".equals(call.state) && call.peer.equals(callPeer);
        if (!active) {
            if (callGroup != null || pendingName != null) leave();
            return;
        }
        if (pendingName != null) {
            try {
                Object g = currentGroup();
                if (g != null && pendingName.equals(groupName.invoke(g))) {
                    callGroup = (UUID) groupId.invoke(g);
                    ClientPhone.sendVoiceInvite(call, callGroup + " " + pendingPassword);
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
        status = "";
    }

    private static String missingText() {
        if (!Settings.get().callVoice) return "Voice is off in Settings";
        if (!installed()) return "No voice: install Simple Voice Chat";
        return "No voice: Simple Voice Chat isn't connected";
    }
}
