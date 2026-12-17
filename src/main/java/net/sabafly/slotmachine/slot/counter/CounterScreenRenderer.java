// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 ikafly144
package net.sabafly.slotmachine.slot.counter;

import net.sabafly.slotmachine.packet.MapCanvas;
import net.sabafly.slotmachine.packet.RenderScratch;
import net.sabafly.slotmachine.slot.SlotMachineEngine;
import net.sabafly.slotmachine.slot.SlotMachineRenderer;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;

/**
 * 128x128 map screen renderer for Prize Counter (景品交換所) and Exchange Booth (換金所) machines.
 * Designed as physical parlor/TUC teller windows rather than touchscreen UI panels.
 */
public class CounterScreenRenderer implements SlotMachineRenderer {

    public static final long AMBIENT_STEP_TICKS = 30L;

    private static final Font PLAQUE_FONT = new Font(Font.SANS_SERIF, Font.BOLD, 9);

    private final CounterMachineEngine.CounterKind kind;

    public CounterScreenRenderer(CounterMachineEngine.CounterKind kind) {
        this.kind = kind;
    }

    @Override
    public byte[] render(SlotMachineEngine engine, long tick, int lastClickX, int lastClickY) {
        RenderScratch scratch = RenderScratch.current();
        renderToCanvas(engine, tick, scratch.canvas());
        return scratch.canvas().toMapBytes();
    }

    @Override
    public byte[] renderInto(SlotMachineEngine engine, long tick, int lastClickX, int lastClickY, RenderScratch scratch) {
        renderToCanvas(engine, tick, scratch.canvas());
        return scratch.canvas().toMapBytes(scratch.mapBytes());
    }

    private void renderToCanvas(SlotMachineEngine engine, long tick, MapCanvas canvas) {
        boolean flash = (engine instanceof CounterMachineEngine ce) && ce.getClickFlashTicks() > 0;
        canvas.beginFrame();
        Graphics2D g = canvas.getGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_OFF);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);

        if (kind == CounterMachineEngine.CounterKind.PRIZE_COUNTER) {
            drawPrizeCounterWindow(g, tick, flash);
        } else {
            drawExchangeBoothWindow(g, tick, flash);
        }
    }

    private void drawPrizeCounterWindow(Graphics2D g, long tick, boolean flash) {
        // 1. Warm walnut wooden surround & subtle grain
        g.setColor(new Color(0x4E, 0x32, 0x1E));
        g.fillRect(0, 0, 128, 128);
        g.setColor(new Color(0x41, 0x28, 0x17));
        for (int y = 2; y < 128; y += 6) {
            g.drawLine(0, y, 127, y);
        }
        // Subtle outer architectural molding
        g.setColor(new Color(0x69, 0x45, 0x2B));
        g.drawRect(0, 0, 127, 127);
        g.setColor(new Color(0x33, 0x1F, 0x12));
        g.drawRect(1, 1, 125, 125);

        // 2. Upper wooden header cornice & brass trim
        g.setPaint(new GradientPaint(0, 2, new Color(0x5E, 0x3C, 0x24), 0, 23, new Color(0x3E, 0x26, 0x16)));
        g.fillRect(2, 2, 124, 21);
        g.setColor(new Color(0xC8, 0x9B, 0x3C));
        g.drawLine(2, 23, 125, 23);

        // Brass engraved nameplate plaque
        g.setPaint(new GradientPaint(18, 5, new Color(0xDF, 0xB4, 0x58), 18, 20, new Color(0x9E, 0x73, 0x26)));
        g.fillRect(18, 5, 92, 15);
        g.setColor(new Color(0xF5, 0xDE, 0x9B));
        g.drawLine(18, 5, 109, 5);
        g.drawLine(18, 5, 18, 19);
        g.setColor(new Color(0x59, 0x3D, 0x12));
        g.drawLine(18, 19, 109, 19);
        g.drawLine(109, 5, 109, 19);
        // Corner brass rivets
        g.setColor(new Color(0x4A, 0x30, 0x10));
        g.fillRect(20, 7, 2, 2);
        g.fillRect(106, 7, 2, 2);
        g.fillRect(20, 16, 2, 2);
        g.fillRect(106, 16, 2, 2);
        drawEngravedCentered(g, "PRIZE COUNTER", PLAQUE_FONT, new Color(0x2B, 0x1A, 0x0A), new Color(0xF8, 0xE6, 0xB0), 64, 16);

        // 3. Recessed glass showcase window frame
        g.setColor(new Color(0x36, 0x21, 0x13));
        g.fillRect(8, 25, 112, 60);
        g.setColor(new Color(0x78, 0x50, 0x33));
        g.drawRect(8, 25, 111, 59);

        // Showcase warm dark wood interior
        g.setPaint(new GradientPaint(0, 27, new Color(0x2D, 0x1D, 0x14), 0, 83, new Color(0x1C, 0x12, 0x0D)));
        g.fillRect(10, 27, 108, 56);

        // Soft interior ambient glow on click
        if (flash) {
            g.setColor(new Color(255, 224, 150, 55));
            g.fillRect(10, 27, 108, 56);
        }

        // Subtle <= 1Hz recessed ceiling downlights (small bounded region to minimize map bandwidth)
        boolean warmPeak = ((tick / AMBIENT_STEP_TICKS) % 2L) == 0L;
        Color haloColor = flash
                ? new Color(255, 232, 168, 110)
                : (warmPeak ? new Color(255, 215, 135, 72) : new Color(255, 200, 115, 36));
        Color bulbColor = flash
                ? new Color(0xFF, 0xFA, 0xDC)
                : (warmPeak ? new Color(0xFE, 0xE5, 0xA3) : new Color(0xC9, 0x94, 0x45));
        int[] lampCenters = {34, 64, 94};
        for (int lx : lampCenters) {
            g.setColor(haloColor);
            g.fillPolygon(
                    new int[]{lx - 4, lx + 4, lx + 9, lx - 9},
                    new int[]{30, 30, 38, 38},
                    4
            );
            g.setColor(new Color(0x22, 0x16, 0x0E));
            g.fillRect(lx - 5, 27, 10, 3);
            g.setColor(bulbColor);
            g.fillRect(lx - 3, 28, 6, 2);
        }

        // Interior wooden display shelves
        drawShelf(g, 11, 51, 106);
        drawShelf(g, 11, 70, 106);

        // Static decorative prize silhouettes on upper shelf (gift boxes & gold stack)
        // Left gift box
        g.setColor(new Color(0x9E, 0x2A, 0x2B));
        g.fillRect(19, 41, 11, 10);
        g.setColor(new Color(0xE0, 0xB8, 0x52));
        g.fillRect(24, 41, 2, 10);
        g.fillRect(19, 45, 11, 2);
        // Center boxed prize
        g.setColor(new Color(0x3B, 0x59, 0x78));
        g.fillRect(57, 42, 14, 9);
        g.setColor(new Color(0xD4, 0xAF, 0x37));
        g.drawRect(57, 42, 13, 8);
        // Right stacked prize boxes
        g.setColor(new Color(0x2F, 0x6F, 0x4E));
        g.fillRect(96, 43, 12, 8);
        g.setColor(new Color(0xD8, 0xC3, 0x8A));
        g.fillRect(98, 39, 8, 4);

        // Subtle diagonal glass reflections
        g.setColor(new Color(235, 245, 255, 28));
        g.drawLine(16, 81, 46, 29);
        g.drawLine(22, 81, 52, 29);
        g.drawLine(82, 81, 112, 29);

        // 4. Physical wooden counter tabletop ledge
        g.setPaint(new GradientPaint(0, 85, new Color(0x9C, 0x68, 0x3B), 0, 96, new Color(0x6E, 0x44, 0x23)));
        g.fillRect(2, 85, 124, 12);
        g.setColor(new Color(0xC2, 0x8D, 0x5B));
        g.drawLine(2, 85, 125, 85);
        g.setColor(new Color(0x2A, 0x17, 0x0C));
        g.fillRect(2, 97, 124, 2);

        // Velvet handover tray on the counter ledge
        g.setColor(new Color(0x3B, 0x23, 0x14));
        g.fillRect(36, 87, 56, 8);
        g.setColor(flash ? new Color(0xDC, 0x4C, 0x46) : new Color(0x88, 0x1E, 0x22));
        g.fillRect(38, 88, 52, 6);
        g.setColor(flash ? new Color(0xFE, 0xE2, 0x9B) : new Color(0xC8, 0x9B, 0x3C));
        g.drawRect(36, 87, 55, 7);

        // Small brass service bell on right side of counter ledge
        g.setColor(new Color(0x2B, 0x1A, 0x0E));
        g.fillRect(102, 88, 12, 3);
        g.setColor(flash ? new Color(0xFF, 0xF3, 0xB0) : new Color(0xD4, 0xA7, 0x4A));
        g.fillArc(103, 82, 10, 10, 0, 180);
        g.setColor(new Color(0xF8, 0xE6, 0xB0));
        g.fillRect(107, 81, 2, 2);

        // 5. Under-counter wood wainscoting front panels (replaces old GUI button)
        g.setColor(new Color(0x47, 0x2D, 0x1B));
        g.fillRect(2, 99, 124, 27);
        drawWoodPanel(g, 8, 103, 52, 19);
        drawWoodPanel(g, 68, 103, 52, 19);
    }

    private void drawExchangeBoothWindow(Graphics2D g, long tick, boolean flash) {
        // 1. Matte dark slate / architectural concrete wall with subtle tile seams
        g.setColor(new Color(0x2E, 0x35, 0x3D));
        g.fillRect(0, 0, 128, 128);
        g.setColor(new Color(0x24, 0x2A, 0x31));
        for (int y = 24; y < 128; y += 20) {
            g.drawLine(0, y, 127, y);
        }
        g.drawLine(64, 24, 64, 127);
        g.setColor(new Color(0x3E, 0x47, 0x52));
        g.drawRect(0, 0, 127, 127);

        // 2. Upper dark awning / fascia & TUC-style enamel sign plate
        g.setPaint(new GradientPaint(0, 1, new Color(0x1E, 0x2B, 0x27), 0, 22, new Color(0x13, 0x1C, 0x19)));
        g.fillRect(1, 1, 126, 21);
        g.setColor(new Color(0x52, 0x60, 0x6D));
        g.drawLine(1, 22, 126, 22);

        // Deep green enamel sign
        g.setPaint(new GradientPaint(18, 4, new Color(0x11, 0x5E, 0x3D), 18, 19, new Color(0x0B, 0x3D, 0x28)));
        g.fillRect(18, 4, 92, 15);
        g.setColor(new Color(0xCF, 0xE8, 0xDC));
        g.drawRect(19, 5, 89, 12);
        drawEngravedCentered(g, "EXCHANGE", PLAQUE_FONT, new Color(0x07, 0x22, 0x16), new Color(0xEA, 0xF7, 0xF1), 64, 15);

        // 3. Brushed aluminum security teller window frame
        g.setColor(new Color(0x4B, 0x55, 0x63));
        g.fillRect(10, 25, 108, 54);
        g.setColor(new Color(0x7B, 0x87, 0x94));
        g.drawRect(10, 25, 107, 53);
        g.setColor(new Color(0x1F, 0x29, 0x33));
        g.drawRect(12, 27, 103, 49);

        // Smoked / tinted security glass interior
        g.setPaint(new GradientPaint(0, 28, new Color(0x14, 0x26, 0x24), 0, 75, new Color(0x0C, 0x18, 0x17)));
        g.fillRect(13, 28, 101, 47);

        // Subtle venetian blinds behind the smoked glass
        g.setColor(new Color(0x1C, 0x33, 0x30));
        for (int y = 30; y <= 62; y += 4) {
            g.drawLine(14, y, 112, y);
        }

        // Subtle <= 1Hz interior lamp warmth + tiny side OPEN indicator (compact dirty region)
        boolean lampPeak = ((tick / AMBIENT_STEP_TICKS) % 2L) == 0L;
        if (flash) {
            g.setColor(new Color(210, 250, 232, 65));
            g.fillRect(13, 28, 101, 47);
        } else {
            // Subtle warm interior light leaking between upper-right blind slats
            g.setColor(lampPeak ? new Color(220, 245, 225, 48) : new Color(220, 245, 225, 22));
            g.fillRect(82, 31, 26, 2);
            g.fillRect(84, 35, 22, 2);
        }

        // Small physical "OPEN" status lamp housing on right frame
        g.setColor(new Color(0x1A, 0x20, 0x26));
        g.fillRect(120, 29, 6, 10);
        g.setColor(new Color(0x52, 0x60, 0x6D));
        g.drawRect(120, 29, 5, 9);
        Color statusLed = flash
                ? new Color(0xA7, 0xF3, 0xD0)
                : (lampPeak ? new Color(0x34, 0xD3, 0x99) : new Color(0x05, 0x96, 0x69));
        g.setColor(statusLed);
        g.fillRect(122, 32, 2, 4);

        // Circular stainless intercom speak-through grille in center of glass
        g.setColor(new Color(0x6B, 0x72, 0x80));
        g.fillOval(55, 42, 18, 18);
        g.setColor(new Color(0x9C, 0xA3, 0xAF));
        g.drawOval(55, 42, 18, 18);
        g.setColor(new Color(0x1F, 0x29, 0x37));
        g.fillOval(58, 45, 12, 12);
        // Grille holes
        g.setColor(new Color(0x4B, 0x55, 0x63));
        g.fillRect(63, 47, 2, 2);
        g.fillRect(63, 50, 2, 2);
        g.fillRect(63, 53, 2, 2);
        g.fillRect(60, 50, 2, 2);
        g.fillRect(66, 50, 2, 2);

        // Diagonal glass reflection lines
        g.setColor(new Color(209, 250, 229, 28));
        g.drawLine(18, 73, 46, 30);
        g.drawLine(24, 73, 52, 30);
        g.drawLine(82, 73, 110, 30);

        // 4. Recessed pass-through cash opening & brushed stainless tray
        g.setColor(new Color(0x0B, 0x11, 0x16));
        g.fillRect(24, 78, 80, 15);
        g.setColor(new Color(0x52, 0x60, 0x6D));
        g.drawRect(24, 78, 79, 14);
        // Stainless dish
        g.setPaint(new GradientPaint(28, 86, flash ? new Color(0xE5, 0xE7, 0xEB) : new Color(0x9C, 0xA3, 0xAF),
                28, 93, new Color(0x4B, 0x55, 0x63)));
        g.fillRoundRect(28, 86, 72, 7, 4, 4);
        g.setColor(flash ? Color.WHITE : new Color(0xD1, 0xD5, 0xDB));
        g.drawLine(32, 87, 95, 87);

        // Slate counter shelf ledge
        g.setPaint(new GradientPaint(0, 94, new Color(0x52, 0x5D, 0x69), 0, 101, new Color(0x32, 0x3A, 0x42)));
        g.fillRect(2, 94, 124, 8);
        g.setColor(new Color(0x7B, 0x87, 0x94));
        g.drawLine(2, 94, 125, 94);
        g.setColor(new Color(0x14, 0x19, 0x1F));
        g.fillRect(2, 102, 124, 2);

        // 5. Lower booth architectural front paneling (replaces old GUI button)
        g.setColor(new Color(0x23, 0x29, 0x31));
        g.fillRect(2, 104, 124, 22);
        drawSlatePanel(g, 8, 107, 52, 16);
        drawSlatePanel(g, 68, 107, 52, 16);
    }

    private static void drawShelf(Graphics2D g, int x, int y, int width) {
        g.setColor(new Color(0x6E, 0x47, 0x2B));
        g.fillRect(x, y, width, 3);
        g.setColor(new Color(0x8F, 0x61, 0x3E));
        g.drawLine(x, y, x + width - 1, y);
        g.setColor(new Color(0x14, 0x0C, 0x08));
        g.drawLine(x, y + 3, x + width - 1, y + 3);
    }

    private static void drawWoodPanel(Graphics2D g, int x, int y, int w, int h) {
        g.setColor(new Color(0x3B, 0x24, 0x15));
        g.fillRect(x, y, w, h);
        g.setColor(new Color(0x2A, 0x18, 0x0D));
        g.drawRect(x, y, w - 1, h - 1);
        g.setColor(new Color(0x5E, 0x3B, 0x23));
        g.drawLine(x + 1, y + h - 1, x + w - 1, y + h - 1);
        g.drawLine(x + w - 1, y + 1, x + w - 1, y + h - 1);
    }

    private static void drawSlatePanel(Graphics2D g, int x, int y, int w, int h) {
        g.setColor(new Color(0x1B, 0x21, 0x28));
        g.fillRect(x, y, w, h);
        g.setColor(new Color(0x11, 0x16, 0x1B));
        g.drawRect(x, y, w - 1, h - 1);
        g.setColor(new Color(0x37, 0x41, 0x4D));
        g.drawLine(x + 1, y + h - 1, x + w - 1, y + h - 1);
        g.drawLine(x + w - 1, y + 1, x + w - 1, y + h - 1);
    }

    private static void drawEngravedCentered(Graphics2D g, String text, Font font, Color shadow, Color color, int cx, int baselineY) {
        g.setFont(font);
        g.setStroke(new BasicStroke(1f));
        FontMetrics fm = g.getFontMetrics();
        int x = cx - fm.stringWidth(text) / 2;
        g.setColor(shadow);
        g.drawString(text, x + 1, baselineY + 1);
        g.setColor(color);
        g.drawString(text, x, baselineY);
    }
}
