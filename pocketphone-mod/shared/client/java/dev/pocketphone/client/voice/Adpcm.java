package dev.pocketphone.client.voice;

/**
 * IMA ADPCM: squeezes 16-bit audio to 4 bits per sample. Each 20 ms frame carries its own start
 * state, so a lost packet only loses that frame.
 */
public final class Adpcm {
    private Adpcm() {}

    private static final int[] STEPS = {
            7, 8, 9, 10, 11, 12, 13, 14, 16, 17, 19, 21, 23, 25, 28, 31, 34, 37, 41, 45, 50, 55, 60, 66, 73, 80, 88, 97,
            107, 118, 130, 143, 157, 173, 190, 209, 230, 253, 279, 307, 337, 371, 408, 449, 494, 544, 598, 658, 724,
            796, 876, 963, 1060, 1166, 1282, 1411, 1552, 1707, 1878, 2066, 2272, 2499, 2749, 3024, 3327, 3660, 4026,
            4428, 4871, 5358, 5894, 6484, 7132, 7845, 8630, 9493, 10442, 11487, 12635, 13899, 15289, 16818, 18500,
            20350, 22385, 24623, 27086, 29794, 32767};
    private static final int[] INDEX = {-1, -1, -1, -1, 2, 4, 6, 8, -1, -1, -1, -1, 2, 4, 6, 8};

    public static byte[] encode(short[] pcm) {
        int n = pcm.length;
        byte[] out = new byte[3 + (n + 1) / 2];
        int pred = pcm.length > 0 ? pcm[0] : 0;
        int index = 0;
        // pick a starting step size that suits this frame's loudness
        int peak = 0;
        for (short s : pcm) peak = Math.max(peak, Math.abs(s));
        while (index < 60 && STEPS[index] < peak / 16) index++;
        out[0] = (byte) pred;
        out[1] = (byte) (pred >> 8);
        out[2] = (byte) index;
        for (int i = 0; i < n; i++) {
            int step = STEPS[index];
            int diff = pcm[i] - pred;
            int code = 0;
            if (diff < 0) { code = 8; diff = -diff; }
            int delta = step >> 3;
            if (diff >= step) { code |= 4; diff -= step; delta += step; }
            if (diff >= step >> 1) { code |= 2; diff -= step >> 1; delta += step >> 1; }
            if (diff >= step >> 2) { code |= 1; delta += step >> 2; }
            pred += (code & 8) != 0 ? -delta : delta;
            pred = Math.max(-32768, Math.min(32767, pred));
            index = Math.max(0, Math.min(88, index + INDEX[code]));
            if ((i & 1) == 0) out[3 + i / 2] = (byte) code;
            else out[3 + i / 2] |= (byte) (code << 4);
        }
        return out;
    }

    public static short[] decode(byte[] in) {
        if (in.length < 3) return new short[0];
        int n = (in.length - 3) * 2;
        short[] pcm = new short[n];
        int pred = (short) ((in[0] & 0xFF) | (in[1] << 8));
        int index = Math.max(0, Math.min(88, in[2]));
        for (int i = 0; i < n; i++) {
            int b = in[3 + i / 2] & 0xFF;
            int code = (i & 1) == 0 ? b & 15 : b >> 4;
            int step = STEPS[index];
            int delta = step >> 3;
            if ((code & 4) != 0) delta += step;
            if ((code & 2) != 0) delta += step >> 1;
            if ((code & 1) != 0) delta += step >> 2;
            pred += (code & 8) != 0 ? -delta : delta;
            pred = Math.max(-32768, Math.min(32767, pred));
            index = Math.max(0, Math.min(88, index + INDEX[code]));
            pcm[i] = (short) pred;
        }
        return pcm;
    }
}
