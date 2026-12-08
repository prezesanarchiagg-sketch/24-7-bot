package dev.pocketphone.client;

import java.util.Locale;
import java.util.Map;

/** Your own phone look: custom wallpaper colours and icon colours, shareable as a code. */
public final class Theme {
    public static int iconColor(String label, int def) {
        Integer c = Settings.get().iconColors.get(label);
        return c == null ? def : c;
    }

    public static int[] wallpaper() {
        Settings st = Settings.get();
        if (st.customWall) return new int[]{st.wallTop, st.wallBottom};
        return Settings.WALLPAPERS[st.wallpaper];
    }

    /** "PT" + top + bottom + label=colour;... (hex). */
    public static String code() {
        Settings st = Settings.get();
        StringBuilder b = new StringBuilder("PT").append(hex(st.wallTop)).append('.').append(hex(st.wallBottom));
        for (Map.Entry<String, Integer> e : st.iconColors.entrySet()) b.append(';').append(e.getKey().replace(';', ' ').replace('=', ' ')).append('=').append(hex(e.getValue()));
        return b.toString();
    }

    public static boolean load(String code) {
        code = code.trim();
        if (!code.startsWith("PT")) return false;
        try {
            String[] parts = code.substring(2).split(";");
            String[] w = parts[0].split("\\.");
            Settings st = Settings.get();
            st.wallTop = (int) Long.parseLong(w[0], 16);
            st.wallBottom = (int) Long.parseLong(w[1], 16);
            st.customWall = true;
            st.iconColors.clear();
            for (int i = 1; i < parts.length; i++) {
                int eq = parts[i].indexOf('=');
                if (eq > 0) st.iconColors.put(parts[i].substring(0, eq), (int) Long.parseLong(parts[i].substring(eq + 1), 16));
            }
            st.save();
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    static String hex(int c) { return Integer.toHexString(c).toUpperCase(Locale.ROOT); }

    private Theme() {}
}
