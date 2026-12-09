package dev.pocketphone.client;

/** Where the phone sits and how big it is. Shared by the side phone and the open phone. */
public final class PhoneLayout {
    private PhoneLayout() {}

    /** The side phone always has this size. */
    public static final int SIDE_W = 156, SIDE_H = 300;
    /** The open device (phone, tablet or laptop) is drawn in this local size, then scaled. */
    public static int PW = 156, PH = 300;
    /** Where its screen is inside it. */
    public static int SX = 5, SY = 5, SW = 146, SH = 290;
    /** 0 phone, 1 tablet, 2 laptop. */
    public static int device;
    public static final String[] DEVICES = {"Phone", "Tablet", "Laptop"};

    public static void apply(int d) {
        device = Math.max(0, Math.min(2, d));
        switch (device) {
            case 1 -> { PW = 300; PH = 410; SX = 12; SY = 12; SW = 276; SH = 386; }
            case 2 -> { PW = 440; PH = 300; SX = 14; SY = 12; SW = 412; SH = 238; }
            default -> { PW = 156; PH = 300; SX = 5; SY = 5; SW = 146; SH = 290; }
        }
    }

    public static float openScale(int sw, int sh) {
        float fit = Math.min(1f, Math.min((sh - 16f) / PH, (sw - 16f) / PW));
        return Math.max(0.2f, Settings.get().scale * fit);
    }

    public static float sideScale(int sw, int sh) { return sideCentreScale(sw, sh); }

    /** The phone's centre on screen for a given scale, kept fully on screen. */
    public static float[] centre(int sw, int sh, float s) { return centre(sw, sh, s, PW, PH); }

    public static float sideCentreScale(int sw, int sh) {
        float fit = Math.min(1f, Math.min((sh - 16f) / SIDE_H, (sw - 16f) / SIDE_W));
        return Math.max(0.2f, Settings.get().scale * fit) * Settings.get().sideSize;
    }

    public static float[] centre(int sw, int sh, float s, int pw, int ph) {
        Settings st = Settings.get();
        float w = pw * s, h = ph * s;
        float cx = st.anchorX < 0 ? sw - w / 2 - 12 : st.anchorX * sw;
        float cy = st.anchorY * sh;
        cx = w + 8 >= sw ? sw / 2f : Math.max(w / 2 + 4, Math.min(sw - w / 2 - 4, cx));
        cy = h + 8 >= sh ? sh / 2f : Math.max(h / 2 + 4, Math.min(sh - h / 2 - 4, cy));
        return new float[]{cx, cy};
    }
}
