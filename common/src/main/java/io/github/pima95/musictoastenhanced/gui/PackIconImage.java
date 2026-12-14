// SPDX-License-Identifier: Apache-2.0
package io.github.pima95.musictoastenhanced.gui;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import javax.imageio.ImageIO;
import javax.imageio.stream.MemoryCacheImageInputStream;

/** Bounded, aspect-preserving nearest-neighbor thumbnail. No native decode of unbounded image data. */
public final class PackIconImage {
    public static final int SIDE = 32;
    private static final int MAX_BYTES = 4 * 1024 * 1024;
    private PackIconImage() {}

    public static int[] decode(byte[] bytes) throws IOException {
        if (bytes == null || bytes.length == 0 || bytes.length > MAX_BYTES)
            throw new IOException("Invalid pack icon size");
        try (var input = new MemoryCacheImageInputStream(new ByteArrayInputStream(bytes))) {
            var readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext()) throw new IOException("Unsupported pack icon");
            var reader = readers.next();
            try {
                reader.setInput(input, true, true);
                int width = reader.getWidth(0), height = reader.getHeight(0);
                if (width <= 0 || height <= 0 || width > 2048 || height > 2048)
                    throw new IOException("Icon dimensions exceed 2048 pixels");
                BufferedImage image = reader.read(0);
                if (image == null) throw new IOException("Invalid icon");
                double factor = SIDE / (double)Math.max(width, height);
                int w = Math.max(1, (int)Math.round(width * factor));
                int h = Math.max(1, (int)Math.round(height * factor));
                int ox = (SIDE - w) / 2, oy = (SIDE - h) / 2;
                int[] pixels = new int[SIDE * SIDE];
                for (int y = 0; y < h; y++) for (int x = 0; x < w; x++)
                    pixels[(oy + y) * SIDE + ox + x] = image.getRGB(
                            Math.min(width - 1, (int)((x + 0.5) * width / w)),
                            Math.min(height - 1, (int)((y + 0.5) * height / h)));
                return pixels;
            } finally { reader.dispose(); }
        }
    }
}
