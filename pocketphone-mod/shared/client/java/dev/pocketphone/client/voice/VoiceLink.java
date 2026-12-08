package dev.pocketphone.client.voice;

import javax.crypto.Cipher;
import javax.crypto.KeyAgreement;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.io.IOException;
import java.net.*;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.security.spec.X509EncodedKeySpec;
import java.util.*;
import java.util.function.Consumer;

/**
 * A direct, encrypted voice connection between two players, with no server or mod in between.
 * <ul>
 *   <li>Each side finds its public address with STUN and makes an X25519 key.</li>
 *   <li>The two sides swap "offers" (key + addresses) through phone whispers.</li>
 *   <li>Both then send UDP packets to each other at once, which opens a path through most home routers.</li>
 *   <li>Audio is IMA ADPCM, 16 kHz mono, in 20 ms frames, sealed with AES-256-GCM.</li>
 * </ul>
 * The key exchange means the server (which sees the whispers) can't listen in.
 * Pure Java, no Minecraft classes, so it can be tested on its own.
 */
public final class VoiceLink implements AutoCloseable {
    public static final int RATE = 16000, FRAME = 320;
    private static final byte HELLO = 1, AUDIO = 2, BYE = 3, VIDEO = 4;
    private static final String[][] STUN = {{"stun.l.google.com", "19302"}, {"stun.cloudflare.com", "3478"}, {"stun1.l.google.com", "19302"}};

    private final DatagramSocket socket;
    private final KeyPair keys;
    private final byte[] myPub;
    private InetSocketAddress publicAddr, lanAddr;

    private volatile SecretKeySpec key;
    private byte[] myPrefix, peerPrefix;
    private final List<InetSocketAddress> candidates = new ArrayList<>();
    private volatile InetSocketAddress peer;
    private long sendCounter, lastPeerCounter = -1;
    private volatile boolean closed;
    private volatile long lastHeard, lastAudio;
    private final Consumer<short[]> onAudio;
    /** Pieces of a shared screen from the friend. */
    public volatile Consumer<byte[]> onVideo;
    private Thread receiver, puncher;

    public VoiceLink(Consumer<short[]> onAudio) throws IOException, GeneralSecurityException {
        this.onAudio = onAudio;
        socket = new DatagramSocket(new InetSocketAddress(0));
        KeyPairGenerator g = KeyPairGenerator.getInstance("X25519");
        keys = g.generateKeyPair();
        myPub = keys.getPublic().getEncoded();
    }

    /** Finds our addresses (blocks for up to a few seconds) and returns the offer to send to the friend. */
    public String makeOffer() {
        publicAddr = stun();
        lanAddr = lanAddress();
        return Base64.getEncoder().encodeToString(myPub) + " " + addr(publicAddr) + " " + addr(lanAddr);
    }

    private static String addr(InetSocketAddress a) {
        return a == null ? "-" : a.getAddress().getHostAddress() + ":" + a.getPort();
    }

    /** Takes the friend's offer, works out the shared key and starts connecting. */
    public void acceptOffer(String offer) throws GeneralSecurityException {
        String[] p = offer.trim().split("\\s+");
        if (p.length < 1) throw new GeneralSecurityException("empty offer");
        byte[] peerPub = Base64.getDecoder().decode(p[0]);
        PublicKey pk = KeyFactory.getInstance("X25519").generatePublic(new X509EncodedKeySpec(peerPub));
        KeyAgreement ka = KeyAgreement.getInstance("X25519");
        ka.init(keys.getPrivate());
        ka.doPhase(pk, true);
        byte[] secret = ka.generateSecret();
        boolean meFirst = Arrays.compare(myPub, peerPub) < 0;
        MessageDigest sha = MessageDigest.getInstance("SHA-256");
        sha.update("pocketphone-voice-1".getBytes(StandardCharsets.UTF_8));
        sha.update(secret);
        sha.update(meFirst ? myPub : peerPub);
        sha.update(meFirst ? peerPub : myPub);
        key = new SecretKeySpec(sha.digest(), "AES");
        myPrefix = prefix(myPub);
        peerPrefix = prefix(peerPub);
        for (int i = 1; i < p.length; i++) {
            InetSocketAddress a = parse(p[i]);
            if (a != null && !candidates.contains(a)) candidates.add(a);
        }
        startThreads();
    }

    private static byte[] prefix(byte[] pub) throws GeneralSecurityException {
        return Arrays.copyOf(MessageDigest.getInstance("SHA-256").digest(pub), 4);
    }

    private static InetSocketAddress parse(String s) {
        int i = s.lastIndexOf(':');
        if (i <= 0) return null;
        try {
            InetAddress ip = InetAddress.getByName(s.substring(0, i)); // numeric only: no DNS lookups for names
            if (!s.substring(0, i).matches("[0-9.]+")) return null;
            int port = Integer.parseInt(s.substring(i + 1));
            return port > 0 && port < 65536 ? new InetSocketAddress(ip, port) : null;
        } catch (Exception e) {
            return null;
        }
    }

    private void startThreads() {
        receiver = new Thread(this::receiveLoop, "PocketPhone voice in");
        receiver.setDaemon(true);
        receiver.start();
        puncher = new Thread(() -> {
            while (!closed) {
                try {
                    InetSocketAddress p = peer;
                    if (p != null) send(HELLO, new byte[0], p);
                    else for (InetSocketAddress c : candidates) send(HELLO, new byte[0], c);
                    Thread.sleep(p == null ? 150 : 1500);
                } catch (Exception e) {
                    if (closed) return;
                }
            }
        }, "PocketPhone voice connect");
        puncher.setDaemon(true);
        puncher.start();
    }

    public boolean connected() {
        return peer != null && System.currentTimeMillis() - lastHeard < 6000;
    }

    /** True while the friend's voice is coming in. */
    public boolean peerTalking() {
        return System.currentTimeMillis() - lastAudio < 300;
    }

    public void sendAudio(short[] pcm) {
        InetSocketAddress p = peer;
        if (p == null || key == null) return;
        try {
            send(AUDIO, Adpcm.encode(pcm), p);
        } catch (Exception ignored) {
        }
    }

    /** Sends one piece of a shared-screen picture (keep it under ~1.2 kB). */
    public void sendVideo(byte[] chunk) {
        InetSocketAddress p = peer;
        if (p == null || key == null) return;
        try {
            send(VIDEO, chunk, p);
        } catch (Exception ignored) {
        }
    }

    private synchronized void send(byte type, byte[] payload, InetSocketAddress to) throws Exception {
        long n = ++sendCounter;
        byte[] nonce = ByteBuffer.allocate(12).put(myPrefix).putLong(n).array();
        Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(128, nonce));
        c.updateAAD(new byte[]{type});
        byte[] sealed = c.doFinal(payload);
        ByteBuffer b = ByteBuffer.allocate(1 + 8 + sealed.length).put(type).putLong(n).put(sealed);
        socket.send(new DatagramPacket(b.array(), b.position(), to));
    }

    private void receiveLoop() {
        byte[] buf = new byte[2048];
        while (!closed) {
            try {
                DatagramPacket pk = new DatagramPacket(buf, buf.length);
                socket.receive(pk);
                if (pk.getLength() < 1 + 8 + 16) continue;
                ByteBuffer b = ByteBuffer.wrap(pk.getData(), 0, pk.getLength());
                byte type = b.get();
                long n = b.getLong();
                byte[] sealed = new byte[b.remaining()];
                b.get(sealed);
                Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
                c.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(128, ByteBuffer.allocate(12).put(peerPrefix).putLong(n).array()));
                c.updateAAD(new byte[]{type});
                byte[] payload;
                try { payload = c.doFinal(sealed); } catch (GeneralSecurityException bad) { continue; } // not our friend
                if (n <= lastPeerCounter) continue; // old or repeated packet
                lastPeerCounter = n;
                lastHeard = System.currentTimeMillis();
                peer = (InetSocketAddress) pk.getSocketAddress();
                if (type == AUDIO) {
                    lastAudio = lastHeard;
                    onAudio.accept(Adpcm.decode(payload));
                } else if (type == VIDEO) {
                    Consumer<byte[]> v = onVideo;
                    if (v != null) v.accept(payload);
                } else if (type == BYE) {
                    lastHeard = 0;
                }
            } catch (SocketException e) {
                if (closed) return;
            } catch (Exception ignored) {
            }
        }
    }

    // ------------------------------------------------------------------ addresses

    /** Asks public STUN servers which address our socket appears as from the internet. */
    private InetSocketAddress stun() {
        for (String[] s : STUN) {
            try {
                InetAddress server = InetAddress.getByName(s[0]);
                byte[] tx = new byte[12];
                new SecureRandom().nextBytes(tx);
                ByteBuffer req = ByteBuffer.allocate(20).putShort((short) 1).putShort((short) 0).putInt(0x2112A442).put(tx);
                socket.setSoTimeout(1200);
                socket.send(new DatagramPacket(req.array(), 20, server, Integer.parseInt(s[1])));
                byte[] buf = new byte[512];
                DatagramPacket res = new DatagramPacket(buf, buf.length);
                socket.receive(res);
                ByteBuffer b = ByteBuffer.wrap(buf, 0, res.getLength());
                if (b.getShort() != 0x0101) continue;
                int len = b.getShort() & 0xFFFF;
                b.getInt();
                byte[] rtx = new byte[12];
                b.get(rtx);
                if (!Arrays.equals(tx, rtx)) continue;
                int end = Math.min(b.limit(), 20 + len);
                InetSocketAddress mapped = null;
                while (b.position() + 4 <= end) {
                    int type = b.getShort() & 0xFFFF, alen = b.getShort() & 0xFFFF;
                    int next = b.position() + ((alen + 3) & ~3);
                    if ((type == 0x0020 || type == 0x0001) && alen >= 8) {
                        b.get();
                        int family = b.get();
                        int port = b.getShort() & 0xFFFF;
                        byte[] ip = new byte[4];
                        b.get(ip);
                        if (family == 1) {
                            if (type == 0x0020) {
                                port ^= 0x2112;
                                byte[] cookie = {0x21, 0x12, (byte) 0xA4, 0x42};
                                for (int i = 0; i < 4; i++) ip[i] ^= cookie[i];
                            }
                            mapped = new InetSocketAddress(InetAddress.getByAddress(ip), port);
                            if (type == 0x0020) break;
                        }
                    }
                    if (next > end) break;
                    b.position(next);
                }
                if (mapped != null) return mapped;
            } catch (Exception ignored) {
            } finally {
                try { socket.setSoTimeout(0); } catch (SocketException ignored) {}
            }
        }
        return null;
    }

    /** Our address on the home network (for friends playing in the same house). */
    private InetSocketAddress lanAddress() {
        try (DatagramSocket probe = new DatagramSocket()) {
            probe.connect(InetAddress.getByName("192.0.2.1"), 9); // nothing is sent; this just picks the right network card
            InetAddress a = probe.getLocalAddress();
            if (a == null || a.isAnyLocalAddress() || a instanceof Inet6Address) a = InetAddress.getLoopbackAddress();
            return new InetSocketAddress(a, socket.getLocalPort());
        } catch (Exception e) {
            return new InetSocketAddress(InetAddress.getLoopbackAddress(), socket.getLocalPort());
        }
    }

    @Override
    public void close() {
        if (closed) return;
        InetSocketAddress p = peer;
        try { if (p != null && key != null) send(BYE, new byte[0], p); } catch (Exception ignored) {}
        closed = true;
        socket.close();
    }
}
