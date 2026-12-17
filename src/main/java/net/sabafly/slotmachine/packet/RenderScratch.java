// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 ikafly144
package net.sabafly.slotmachine.packet;

import java.awt.AlphaComposite;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.util.Arrays;

/**
 * Per-thread reusable scratch buffers for zero-allocation map rendering on async render threads.
 * Each thread receives its own isolated instance via {@link #current()}, preserving Paper/Folia thread safety.
 */
public final class RenderScratch {
    public static final int ILLUSION_REEL_WIDTH = 31 * 3 + 2;
    public static final int ILLUSION_REEL_HEIGHT = 14 * 3 + 2;

    private static final ThreadLocal<RenderScratch> THREAD_LOCAL = ThreadLocal.withInitial(RenderScratch::new);

    private final MapCanvas canvas = new MapCanvas();
    private final byte[] mapBytes = new byte[MapCanvas.SIZE * MapCanvas.SIZE];
    private final BufferedImage illusionReelBuffer =
            new BufferedImage(ILLUSION_REEL_WIDTH, ILLUSION_REEL_HEIGHT, BufferedImage.TYPE_INT_ARGB);
    private final int[] illusionReelPixels =
            ((DataBufferInt) illusionReelBuffer.getRaster().getDataBuffer()).getData();
    private final Graphics2D illusionReelGraphics = illusionReelBuffer.createGraphics();

    public RenderScratch() {
    }

    public static RenderScratch current() {
        return THREAD_LOCAL.get();
    }

    public MapCanvas canvas() {
        return canvas;
    }

    public byte[] mapBytes() {
        return mapBytes;
    }

    public BufferedImage illusionReelBuffer() {
        return illusionReelBuffer;
    }

    public Graphics2D beginIllusionReels() {
        Arrays.fill(illusionReelPixels, 0);
        illusionReelGraphics.setClip(null);
        illusionReelGraphics.setComposite(AlphaComposite.SrcOver);
        return illusionReelGraphics;
    }
}
