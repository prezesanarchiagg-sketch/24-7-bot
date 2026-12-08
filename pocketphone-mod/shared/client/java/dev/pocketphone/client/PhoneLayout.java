package dev.pocketphone.client;

/** Where the phone sits and how big it is. Shared by the side phone and the open phone. */
public final class PhoneLayout {
    private PhoneLayout() {}

    /** The phone is drawn in this fixed local size, then scaled. */
    public static final int PW = 156, PH = 300;

    public static float openScale(int sw, int sh) {
        float fit = Math.min(1f, Math.min((sh - 16f) / PH, (sw - 16f) / PW));
        return Math.max(0.2f, Settings.get().scale * fit);
    }

    public static float sideScale(int sw, int sh) {
        return openScale(sw, sh) * Settings.get().sideSize;
    }

    /** The phone's centre on screen for a given scale, kept fully on screen. */
    public static float[] centre(int sw, int sh, float s) {
        Settings st = Settings.get();
        float w = PW * s, h = PH * s;
        float cx = st.anchorX < 0 ? sw - w / 2 - 12 : st.anchorX * sw;
        float cy = st.anchorY * sh;
        cx = w + 8 >= sw ? sw / 2f : Math.max(w / 2 + 4, Math.min(sw - w / 2 - 4, cx));
        cy = h + 8 >= sh ? sh / 2f : Math.max(h / 2 + 4, Math.min(sh - h / 2 - 4, cy));
        return new float[]{cx, cy};
    }
}
