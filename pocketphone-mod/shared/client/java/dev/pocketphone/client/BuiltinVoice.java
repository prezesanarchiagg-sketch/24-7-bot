package dev.pocketphone.client;

import dev.pocketphone.PocketPhone;
import dev.pocketphone.client.voice.VoiceLink;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.DataLine;
import javax.sound.sampled.SourceDataLine;
import javax.sound.sampled.TargetDataLine;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Pocket Phone's own voice chat, no other mod needed. Each pair of phones swaps a short "offer"
 * (encryption key plus internet address) in a phone whisper, then talks straight to each other over UDP,
 * encrypted end to end. In a group call every member has a link to every other member; one microphone feeds
 * all links and the speaker mixes everyone. Mic is read with Java Sound at 16 kHz and squeezed with ADPCM.
 */
public final class BuiltinVoice {
    private BuiltinVoice() {}

    private static final AudioFormat FORMAT = new AudioFormat(VoiceLink.RATE, 16, 1, true, false);
    private static final long CONNECT_TIMEOUT = 15_000;

    private static final Map<UUID, Session> sessions = new ConcurrentHashMap<>();
    public static volatile boolean muted;
    private static volatile boolean audioRunning, micMissing, meTalking;
    private static Thread micThread, speakerThread;

    static final class Session {
        final UUID peer;
        final String peerName;
        final long started = System.currentTimeMillis();
        volatile VoiceLink link;
        volatile String theirOffer;
        volatile boolean accepted, closed, failed;
        final BlockingQueue<short[]> play = new ArrayBlockingQueue<>(12);

        Session(UUID peer, String peerName) {
            this.peer = peer;
            this.peerName = peerName;
        }
    }

    public static boolean active(UUID peer) {
        return peer != null && sessions.containsKey(peer);
    }

    static Iterable<Session> all() { return sessions.values(); }

    /** Starts our side with one person: makes an offer and whispers it to them. Safe to call again. */
    public static void start(UUID peer, String name) {
        if (!Settings.get().callVoice || peer == null || sessions.containsKey(peer)) return;
        Session n = new Session(peer, name);
        sessions.put(peer, n);
        Thread t = new Thread(() -> run(n), "Pocket Phone voice");
        t.setDaemon(true);
        t.start();
        startAudio();
    }

    /** Someone in the call sent their offer. */
    public static void onOffer(UUID peer, String name, String offer) {
        ClientPhone.Call call = ClientPhone.call;
        if (call == null || !call.has(peer) || !"ACTIVE".equals(call.state) || !Settings.get().callVoice) return;
        start(peer, name);
        Session s = sessions.get(peer);
        if (s == null) return;
        s.theirOffer = offer.trim();
        tryAccept(s);
    }

    private static synchronized void tryAccept(Session s) {
        if (s.accepted || s.link == null || s.theirOffer == null || s.closed) return;
        try {
            s.link.acceptOffer(s.theirOffer);
            s.accepted = true;
        } catch (Throwable e) {
            s.failed = true;
            PocketPhone.LOG.warn("Pocket Phone: bad voice offer", e);
        }
    }

    private static void run(Session s) {
        try {
            s.link = new VoiceLink(pcm -> {
                if (!s.play.offer(pcm)) { s.play.poll(); s.play.offer(pcm); }
            });
            s.link.onVideo = chunk -> ScreenShare.onChunk(s.peer, chunk);
            String offer = s.link.makeOffer();
            if (s.closed) { s.link.close(); return; }
            net.minecraft.client.MinecraftClient.getInstance().execute(() -> ClientPhone.whisperTo(s.peerName, "[Phone*vc] " + offer));
            tryAccept(s);
        } catch (Throwable e) {
            s.failed = true;
            PocketPhone.LOG.warn("Pocket Phone: couldn't start voice", e);
        }
    }

    // ------------------------------------------------------------------ shared mic and speaker

    private static synchronized void startAudio() {
        if (audioRunning) return;
        audioRunning = true;
        micMissing = false;
        micThread = new Thread(BuiltinVoice::micLoop, "Pocket Phone mic");
        micThread.setDaemon(true);
        micThread.start();
        speakerThread = new Thread(BuiltinVoice::playLoop, "Pocket Phone speaker");
        speakerThread.setDaemon(true);
        speakerThread.start();
    }

    private static void micLoop() {
        TargetDataLine mic;
        try {
            DataLine.Info info = new DataLine.Info(TargetDataLine.class, FORMAT);
            mic = (TargetDataLine) AudioSystem.getLine(info);
            mic.open(FORMAT, VoiceLink.FRAME * 2 * 4);
            mic.start();
        } catch (Throwable e) {
            micMissing = true;
            PocketPhone.LOG.warn("Pocket Phone: no microphone, you can still hear your friends", e);
            return;
        }
        byte[] buf = new byte[VoiceLink.FRAME * 2];
        short[] pcm = new short[VoiceLink.FRAME];
        int hang = 0;
        double noise = 200;
        try {
            while (audioRunning) {
                int got = 0;
                while (got < buf.length && audioRunning) {
                    int r = mic.read(buf, got, buf.length - got);
                    if (r <= 0) break;
                    got += r;
                }
                if (got < buf.length) continue;
                double sum = 0;
                for (int i = 0; i < pcm.length; i++) {
                    pcm[i] = (short) ((buf[2 * i] & 0xFF) | (buf[2 * i + 1] << 8));
                    sum += (double) pcm[i] * pcm[i];
                }
                double rms = Math.sqrt(sum / pcm.length);
                // voice detection: louder than the room noise, keep sending for a moment after you stop
                if (rms < noise * 2) noise = noise * 0.995 + rms * 0.005;
                if (rms > Math.max(250, noise * 3)) hang = 20;
                else if (hang > 0) hang--;
                meTalking = hang > 0 && !muted;
                if (!meTalking) continue;
                for (Session s : sessions.values())
                    if (s.accepted && s.link != null && s.link.connected()) s.link.sendAudio(pcm.clone());
            }
        } finally {
            try { mic.stop(); mic.close(); } catch (Throwable ignored) {}
            meTalking = false;
        }
    }

    private static void playLoop() {
        SourceDataLine speaker;
        try {
            DataLine.Info info = new DataLine.Info(SourceDataLine.class, FORMAT);
            speaker = (SourceDataLine) AudioSystem.getLine(info);
            speaker.open(FORMAT, VoiceLink.FRAME * 2 * 8);
            speaker.start();
        } catch (Throwable e) {
            PocketPhone.LOG.warn("Pocket Phone: no speaker for voice", e);
            return;
        }
        byte[] buf = new byte[VoiceLink.FRAME * 2];
        int[] mix = new int[VoiceLink.FRAME];
        try {
            while (audioRunning) {
                java.util.Arrays.fill(mix, 0);
                boolean any = false;
                for (Session s : sessions.values()) {
                    short[] pcm = s.play.poll();
                    if (pcm == null) continue;
                    any = true;
                    for (int i = 0; i < Math.min(pcm.length, mix.length); i++) mix[i] += pcm[i];
                }
                if (!any) {
                    try { Thread.sleep(5); } catch (InterruptedException e) { return; }
                    continue;
                }
                float vol = Math.max(0f, Math.min(2f, Settings.get().volume * 1.5f));
                for (int i = 0; i < mix.length; i++) {
                    int v = Math.max(-32768, Math.min(32767, Math.round(mix[i] * vol)));
                    buf[2 * i] = (byte) v;
                    buf[2 * i + 1] = (byte) (v >> 8);
                }
                speaker.write(buf, 0, buf.length);
            }
        } finally {
            try { speaker.stop(); speaker.close(); } catch (Throwable ignored) {}
        }
    }

    // ------------------------------------------------------------------ stopping

    public static void stop(UUID peer) {
        Session s = sessions.remove(peer);
        if (s == null) return;
        s.closed = true;
        try { if (s.link != null) s.link.close(); } catch (Throwable ignored) {}
        if (sessions.isEmpty()) audioRunning = false;
    }

    public static void stop() {
        for (UUID id : new java.util.ArrayList<>(sessions.keySet())) stop(id);
        audioRunning = false;
    }

    /** Called every client tick: hang up voice with people who are no longer in the call. */
    public static void tick() {
        if (sessions.isEmpty()) return;
        ClientPhone.Call call = ClientPhone.call;
        boolean on = call != null && "ACTIVE".equals(call.state) && Settings.get().callVoice;
        for (UUID id : new java.util.ArrayList<>(sessions.keySet())) if (!on || !call.has(id)) stop(id);
    }

    public static boolean talking(UUID who) {
        if (who == null) return false;
        if (who.equals(ClientPhone.me)) return meTalking && !sessions.isEmpty();
        Session s = sessions.get(who);
        return s != null && s.link != null && s.link.peerTalking();
    }

    public static boolean connected() {
        for (Session s : sessions.values()) if (s.link != null && s.link.connected()) return true;
        return false;
    }

    /** Text for the call screen, or empty when built-in voice isn't running. */
    public static String status() {
        if (sessions.isEmpty()) return "";
        int up = 0, failed = 0, slow = 0;
        for (Session s : sessions.values()) {
            if (s.failed) failed++;
            else if (s.link != null && s.link.connected()) up++;
            else if (System.currentTimeMillis() - s.started > CONNECT_TIMEOUT) slow++;
        }
        int n = sessions.size();
        if (up > 0) {
            String base = micMissing ? "Voice on (no mic found)" : muted ? "Voice on · muted" : "Voice on";
            return n > 1 && up < n ? base + " · " + up + "/" + n + " connected" : base;
        }
        if (failed == n) return "Voice couldn't start";
        if (slow + failed == n) return "Voice couldn't connect";
        return "Connecting voice…";
    }
}
