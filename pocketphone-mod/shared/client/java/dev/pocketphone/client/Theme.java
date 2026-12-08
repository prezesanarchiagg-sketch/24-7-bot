package dev.pocketphone.client;

/** Custom icon colours from the theme editor. */
public final class Theme {
    public static int iconColor(String label, int def) {
        Integer c = Settings.get().iconColors.get(label);
        return c == null ? def : c;
    }

    private Theme() {}
}
