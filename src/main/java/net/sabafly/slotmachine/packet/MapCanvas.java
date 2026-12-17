// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 ikafly144
package net.sabafly.slotmachine.packet;

import org.bukkit.map.MapFont;
import org.bukkit.map.MinecraftFont;

import java.awt.*;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.util.Arrays;

public class MapCanvas {
    public static final int SIZE = 128;

    private static final AffineTransform IDENTITY_TRANSFORM = new AffineTransform();
    private static final Stroke DEFAULT_STROKE = new BasicStroke(1f);

    private final BufferedImage buffer;
    private final int[] pixels;
    private final Graphics2D graphics;
    private final Font defaultFont;
    private final Color defaultColor;
    private final Color defaultBackground;
    private final RenderingHints defaultHints;
    private boolean graphicsDirty = false;

    public MapCanvas() {
        this.buffer = new BufferedImage(SIZE, SIZE, BufferedImage.TYPE_INT_ARGB);
        this.pixels = ((DataBufferInt) this.buffer.getRaster().getDataBuffer()).getData();
        this.graphics = this.buffer.createGraphics();
        this.defaultFont = this.graphics.getFont();
        this.defaultColor = this.graphics.getColor();
        this.defaultBackground = this.graphics.getBackground();
        this.defaultHints = (RenderingHints) this.graphics.getRenderingHints().clone();
    }

    /**
     * Clears the pixel buffer and resets the reusable {@link Graphics2D} state to defaults.
     */
    public void beginFrame() {
        Arrays.fill(pixels, 0);
        resetGraphics();
    }

    /**
     * Resets clip, transform, composite, stroke, font, color, background, and rendering hints
     * on the reusable {@link Graphics2D} context so state never bleeds across frames or draw calls.
     */
    public void resetGraphics() {
        graphics.setClip(null);
        graphics.setTransform(IDENTITY_TRANSFORM);
        graphics.setComposite(AlphaComposite.SrcOver);
        graphics.setStroke(DEFAULT_STROKE);
        graphics.setFont(defaultFont);
        graphics.setColor(defaultColor);
        graphics.setBackground(defaultBackground);
        graphics.setRenderingHints(defaultHints);
        graphicsDirty = false;
    }

    /**
     * Returns the reusable {@link Graphics2D} context for direct Java2D drawing onto this canvas.
     * Call {@link #resetGraphics()} (or {@link #beginFrame()}) between frames to prevent state bleed.
     */
    public Graphics2D getGraphics() {
        graphicsDirty = true;
        return graphics;
    }

    public BufferedImage getBuffer() {
        return buffer;
    }

    public void clear() {
        Arrays.fill(pixels, 0);
    }

    public void drawImage(BufferedImage image, int x, int y) {
        if (image == null) return;
        ensureCleanGraphics();
        graphics.drawImage(image, x, y, null);
    }

    public void drawRect(int x, int y, int width, int height, Color color) {
        ensureCleanGraphics();
        graphics.setColor(color);
        graphics.drawRect(x, y, width, height);
    }

    public void fillRect(int x, int y, int width, int height, Color color) {
        if (width <= 0 || height <= 0) return;
        ensureCleanGraphics();
        graphics.setColor(color);
        graphics.fillRect(x, y, width, height);
    }

    public void setPixel(int x, int y, Color color) {
        if (x >= 0 && x < SIZE && y >= 0 && y < SIZE) {
            pixels[y * SIZE + x] = color.getRGB();
        }
    }

    public void drawText(int x, int y, String text, Color color) {
        if (text == null || text.isEmpty()) return;
        int cursorX = x;
        int cursorY = y;
        int rgb = color.getRGB();
        MinecraftFont font = MinecraftFont.Font;

        for (int i = 0; i < text.length(); i++) {
            char ch = text.charAt(i);
            if (ch == '\n') {
                cursorX = x;
                cursorY += font.getHeight() + 1;
                continue;
            }
            MapFont.CharacterSprite sprite = font.getChar(ch);
            if (sprite == null) {
                cursorX += 4;
                continue;
            }
            for (int r = 0; r < sprite.getHeight(); r++) {
                int py = cursorY + r;
                if (py < 0 || py >= SIZE) {
                    continue;
                }
                int rowOffset = py * SIZE;
                for (int c = 0; c < sprite.getWidth(); c++) {
                    if (sprite.get(r, c)) {
                        int px = cursorX + c;
                        if (px >= 0 && px < SIZE) {
                            pixels[rowOffset + px] = rgb;
                        }
                    }
                }
            }
            cursorX += sprite.getWidth() + 1;
        }
    }

    public byte[] toMapBytes() {
        return MapColorConverter.toMapBytes(buffer);
    }

    public byte[] toMapBytes(byte[] dest) {
        return MapColorConverter.toMapBytes(buffer, dest);
    }

    private void ensureCleanGraphics() {
        if (graphicsDirty) {
            resetGraphics();
        }
    }
}
