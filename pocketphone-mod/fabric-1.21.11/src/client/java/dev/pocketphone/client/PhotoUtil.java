package dev.pocketphone.client;

import dev.pocketphone.net.Payloads;
import net.minecraft.client.texture.NativeImage;

import java.io.IOException;

public final class PhotoUtil {
    private PhotoUtil() {}

    /** Shrinks a screenshot until its PNG fits in an upload. */
    public static byte[] encodeForUpload(NativeImage full) throws IOException {
        int max = Payloads.PhotoChunk.CHUNK_SIZE * Payloads.PhotoChunk.MAX_CHUNKS;
        for (int width : new int[]{384, 320, 256, 192, 128}) {
            try (NativeImage small = downscale(full, width)) {
                byte[] png = toPng(small);
                if (png.length <= max) return png;
            }
        }
        throw new IOException("Photo too large");
    }

    private static byte[] toPng(NativeImage img) throws IOException {
        java.nio.file.Path tmp = java.nio.file.Files.createTempFile("pocketphone", ".png");
        try {
            img.writeTo(tmp);
            return java.nio.file.Files.readAllBytes(tmp);
        } finally {
            java.nio.file.Files.deleteIfExists(tmp);
        }
    }

    /** Box-filter downscale (colors read as ARGB). */
    public static NativeImage downscale(NativeImage src, int targetW) {
        int sw = src.getWidth(), sh = src.getHeight();
        int tw = Math.min(targetW, sw);
        int th = Math.max(1, Math.round(sh * (tw / (float) sw)));
        NativeImage out = new NativeImage(tw, th, false);
        for (int y = 0; y < th; y++) {
            int y0 = y * sh / th, y1 = Math.max(y0 + 1, (y + 1) * sh / th);
            for (int x = 0; x < tw; x++) {
                int x0 = x * sw / tw, x1 = Math.max(x0 + 1, (x + 1) * sw / tw);
                long r = 0, g = 0, b = 0, n = 0;
                for (int yy = y0; yy < y1; yy++) {
                    for (int xx = x0; xx < x1; xx++) {
                        int c = src.getColorArgb(xx, yy);
                        b += c & 0xFF; g += (c >> 8) & 0xFF; r += (c >> 16) & 0xFF; n++;
                    }
                }
                out.setColorArgb(x, y, 0xFF000000 | (int) (r / n) << 16 | (int) (g / n) << 8 | (int) (b / n));
            }
        }
        return out;
    }
}
