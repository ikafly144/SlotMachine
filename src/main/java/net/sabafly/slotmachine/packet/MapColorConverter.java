// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 ikafly144
package net.sabafly.slotmachine.packet;

import org.bukkit.map.MapPalette;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.util.Arrays;

public final class MapColorConverter {
    private static final int MAP_SIZE = 128;
    private static final int MAP_PIXELS = MAP_SIZE * MAP_SIZE;
    private static final int LUT_SIZE = 1 << 15; // 5-5-5 RGB
    private static final byte[] COLOR_LUT = new byte[LUT_SIZE];

    static {
        for (int r5 = 0; r5 < 32; r5++) {
            int r = (r5 << 3) | (r5 >> 2);
            for (int g5 = 0; g5 < 32; g5++) {
                int g = (g5 << 3) | (g5 >> 2);
                for (int b5 = 0; b5 < 32; b5++) {
                    int b = (b5 << 3) | (b5 >> 2);
                    int idx = (r5 << 10) | (g5 << 5) | b5;
                    @SuppressWarnings("removal")
                    byte matched = MapPalette.matchColor(new Color(r, g, b));
                    COLOR_LUT[idx] = matched;
                }
            }
        }
    }

    private MapColorConverter() {
    }

    public static byte matchColor(int argb) {
        int alpha = (argb >>> 24) & 0xFF;
        if (alpha < 128) {
            return 0;
        }
        int r5 = (argb >>> 19) & 0x1F;
        int g5 = (argb >>> 11) & 0x1F;
        int b5 = (argb >>> 3) & 0x1F;
        return COLOR_LUT[(r5 << 10) | (g5 << 5) | b5];
    }

    public static byte[] toMapBytes(BufferedImage image) {
        return toMapBytes(image, new byte[MAP_PIXELS]);
    }

    public static byte[] toMapBytes(BufferedImage image, byte[] dest) {
        if (dest == null || dest.length < MAP_PIXELS) {
            throw new IllegalArgumentException("Destination buffer must be at least " + MAP_PIXELS + " bytes");
        }
        int imgW = image.getWidth();
        int imgH = image.getHeight();
        int width = Math.min(MAP_SIZE, imgW);
        int height = Math.min(MAP_SIZE, imgH);

        if (image.getType() == BufferedImage.TYPE_INT_ARGB
                && image.getRaster().getDataBuffer() instanceof DataBufferInt dataBufferInt
                && dataBufferInt.getOffset() == 0) {
            int[] pixels = dataBufferInt.getData();
            if (imgW == MAP_SIZE && imgH == MAP_SIZE && pixels.length >= MAP_PIXELS) {
                for (int i = 0; i < MAP_PIXELS; i++) {
                    dest[i] = matchColor(pixels[i]);
                }
                return dest;
            }
            if (pixels.length >= imgW * height) {
                if (width < MAP_SIZE || height < MAP_SIZE) {
                    Arrays.fill(dest, 0, MAP_PIXELS, (byte) 0);
                }
                for (int y = 0; y < height; y++) {
                    int rowOffset = y * MAP_SIZE;
                    int srcOffset = y * imgW;
                    for (int x = 0; x < width; x++) {
                        dest[rowOffset + x] = matchColor(pixels[srcOffset + x]);
                    }
                }
                return dest;
            }
        }

        if (width < MAP_SIZE || height < MAP_SIZE) {
            Arrays.fill(dest, 0, MAP_PIXELS, (byte) 0);
        }
        int[] pixels = image.getRGB(0, 0, width, height, null, 0, width);
        for (int y = 0; y < height; y++) {
            int rowOffset = y * MAP_SIZE;
            int srcOffset = y * width;
            for (int x = 0; x < width; x++) {
                dest[rowOffset + x] = matchColor(pixels[srcOffset + x]);
            }
        }
        return dest;
    }
}
