// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 ikafly144
package net.sabafly.slotmachine.packet;

import org.bukkit.map.MapFont;
import org.bukkit.map.MinecraftFont;

import java.awt.*;
import java.awt.image.BufferedImage;

public class MapCanvas {
    public static final int SIZE = 128;

    private final BufferedImage buffer;

    public MapCanvas() {
        this.buffer = new BufferedImage(SIZE, SIZE, BufferedImage.TYPE_INT_ARGB);
    }

    public void clear() {
        Graphics2D g = buffer.createGraphics();
        g.setComposite(AlphaComposite.Clear);
        g.fillRect(0, 0, SIZE, SIZE);
        g.dispose();
    }

    public void drawImage(BufferedImage image, int x, int y) {
        if (image == null) return;
        Graphics2D g = buffer.createGraphics();
        g.drawImage(image, x, y, null);
        g.dispose();
    }

    public void drawRect(int x, int y, int width, int height, Color color) {
        Graphics2D g = buffer.createGraphics();
        g.setColor(color);
        g.drawRect(x, y, width, height);
        g.dispose();
    }

    public void fillRect(int x, int y, int width, int height, Color color) {
        if (width <= 0 || height <= 0) return;
        Graphics2D g = buffer.createGraphics();
        g.setColor(color);
        g.fillRect(x, y, width, height);
        g.dispose();
    }

    public void setPixel(int x, int y, Color color) {
        if (x >= 0 && x < SIZE && y >= 0 && y < SIZE) {
            buffer.setRGB(x, y, color.getRGB());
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
                for (int c = 0; c < sprite.getWidth(); c++) {
                    if (sprite.get(r, c)) {
                        int px = cursorX + c;
                        int py = cursorY + r;
                        if (px >= 0 && px < SIZE && py >= 0 && py < SIZE) {
                            buffer.setRGB(px, py, rgb);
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
}
