package dev.pocketphone.client;

import dev.pocketphone.PocketPhone;
import dev.pocketphone.client.voice.VoiceLink;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.DataLine;
import javax.sound.sampled.SourceDataLine;
import javax.sound.sampled.TargetDataLine;
import java.util.UUID;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.TimeUnit;

/**
 * Pocket Phone's own voice chat, no other mod needed. The two phones swap a short "offer"
 * (encryption key plus internet address) in a phone whisper, then talk straight to each other over UDP,
 * encrypted end to end. Mic is read with Java Sound at 16 kHz and squeezed with ADPCM.
 */
public final class BuiltinVoice {
    private BuiltinVoice() {}

    private static final AudioFormat FORMAT = new AudioFormat(VoiceLink.RATE, 16, 1, true, false);
    private static final long CONNECT_TIMEOUT = 15_000;

    private static volatile Session session;
    public static volatile boolean muted;

    private static final class Session {
        final UUID peer;
        final String peerName;
        final long started = System.currentTimeMillis();
        volatile VoiceLink link;
        volatile String theirOffer;
        volatile boolean accepted, closed, failed, micMissing;
        volatile boolean talking;
        final BlockingQueue<short[]> play = new ArrayBlockingQueue<>(12);
        TargetDataLine mic;
        SourceDataLine speaker;

        Session(UUID peer, String peerName) {
            this.peer = peer;
            this.peerName = peerName;
        }
    }

    public static boolean active(UUID peer) {
        Session s = session;
        return s != null && s.peer.equals(peer);
    }

    /** Starts our side: makes an offer and whispers it to the friend. Safe to call again. */
    public static void start(UUID peer, String name) {
        if (!Settings.get().callVoice) return;
        Session s = session;
        if (s != null && s.peer.equals(peer)) return;
        stop();
        Session n = new Session(peer, name);
        session = n;
        Thread t = new Thread(() -> run(n), "Pocket Phone voice");
        t.setDaemon(true);
        t.start();
    }

    /** The friend sent their offer. */
    public static void onOffer(UUID peer, String name, String offer) {
        ClientPhone.Call call = ClientPhone.call;
        if (call == null || !call.peer.equals(peer) || !"ACTIVE".equals(call.state) || !Settings.get().callVoice) return;
        start(peer, name);
        Session s = session;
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
            String offer = s.link.makeOffer();
            if (s.closed) return;
            MinecraftClientRun.run(() -> ClientPhone.whisperTo(s.peerName, "[Phone*vc] " + offer));
            tryAccept(s);
        } catch (Throwable e) {
            s.failed = true;
            PocketPhone.LOG.warn("Pocket Phone: couldn't start voice", e);
            return;
        }
        Thread speaker = new Thread(() -> playLoop(s), "Pocket Phone speaker");
        speaker.setDaemon(true);
        speaker.start();
        micLoop(s);
    }

    private static void micLoop(Session s) {
        try {
            DataLine.Info info = new DataLine.Info(TargetDataLine.class, FORMAT);
            s.mic = (TargetDataLine) AudioSystem.getLine(info);
            s.mic.open(FORMAT, VoiceLink.FRAME * 2 * 4);
            s.mic.start();
        } catch (Throwable e) {
            s.micMissing = true;
            PocketPhone.LOG.warn("Pocket Phone: no microphone, you can still hear your friend", e);
            return;
        }
        byte[] buf = new byte[VoiceLink.FRAME * 2];
        short[] pcm = new short[VoiceLink.FRAME];
        int hang = 0;
        double noise = 200;
        while (!s.closed) {
            int got = 0;
            while (got < buf.length && !s.closed) {
                int r = s.mic.read(buf, got, buf.length - got);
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
            s.talking = hang > 0 && !muted;
            if (s.talking && s.accepted && s.link.connected()) s.link.sendAudio(pcm.clone());
        }
    }

    private static void playLoop(Session s) {
        try {
            DataLine.Info info = new DataLine.Info(SourceDataLine.class, FORMAT);
            s.speaker = (SourceDataLine) AudioSystem.getLine(info);
            s.speaker.open(FORMAT, VoiceLink.FRAME * 2 * 8);
            s.speaker.start();
        } catch (Throwable e) {
            PocketPhone.LOG.warn("Pocket Phone: no speaker for voice", e);
            return;
        }
        byte[] buf = new byte[VoiceLink.FRAME * 2];
        while (!s.closed) {
            short[] pcm;
            try {
                pcm = s.play.poll(200, TimeUnit.MILLISECONDS);
            } catch (InterruptedException e) {
                return;
            }
            if (pcm == null) continue;
            float vol = Math.max(0f, Math.min(2f, Settings.get().volume * 1.5f));
            int n = Math.min(pcm.length, VoiceLink.FRAME);
            for (int i = 0; i < n; i++) {
                int v = Math.max(-32768, Math.min(32767, Math.round(pcm[i] * vol)));
                buf[2 * i] = (byte) v;
                buf[2 * i + 1] = (byte) (v >> 8);
            }
            s.speaker.write(buf, 0, n * 2);
        }
    }

    public static void stop() {
        Session s = session;
        session = null;
        if (s == null) return;
        s.closed = true;
        try { if (s.link != null) s.link.close(); } catch (Throwable ignored) {}
        try { if (s.mic != null) { s.mic.stop(); s.mic.close(); } } catch (Throwable ignored) {}
        try { if (s.speaker != null) { s.speaker.stop(); s.speaker.close(); } } catch (Throwable ignored) {}
    }

    /** Called every client tick: hang up voice when the call ends. */
    public static void tick() {
        Session s = session;
        if (s == null) return;
        ClientPhone.Call call = ClientPhone.call;
        if (call == null || !call.peer.equals(s.peer) || !"ACTIVE".equals(call.state) || !Settings.get().callVoice) stop();
    }

    public static boolean talking(UUID who) {
        Session s = session;
        if (s == null) return false;
        if (who.equals(ClientPhone.me)) return s.talking;
        return who.equals(s.peer) && s.link != null && s.link.peerTalking();
    }

    public static boolean connected() {
        Session s = session;
        return s != null && s.link != null && s.link.connected();
    }

    /** Text for the call screen, or empty when built-in voice isn't running. */
    public static String status() {
        Session s = session;
        if (s == null) return "";
        if (s.failed) return "Voice couldn't start";
        boolean up = s.link != null && s.link.connected();
        if (up) return s.micMissing ? "Voice on (no mic found)" : muted ? "Voice on · muted" : "Voice on";
        if (System.currentTimeMillis() - s.started > CONNECT_TIMEOUT) return "Voice couldn't connect";
        return "Connecting voice…";
    }

    /** Runs on the game thread. */
    private static final class MinecraftClientRun {
        static void run(Runnable r) {
            net.minecraft.client.MinecraftClient.getInstance().execute(r);
        }
    }
}
