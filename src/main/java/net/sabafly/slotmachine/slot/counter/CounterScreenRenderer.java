package net.sabafly.slotmachine.slot.counter;

import net.sabafly.slotmachine.packet.MapCanvas;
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
 */
public class CounterScreenRenderer implements SlotMachineRenderer {

    private static final Font TITLE_FONT = new Font(Font.SANS_SERIF, Font.BOLD, 12);
    private static final Font SUB_FONT = new Font(Font.SANS_SERIF, Font.BOLD, 9);
    private static final Font BTN_FONT = new Font(Font.SANS_SERIF, Font.BOLD, 10);

    private final CounterMachineEngine.CounterKind kind;

    public CounterScreenRenderer(CounterMachineEngine.CounterKind kind) {
        this.kind = kind;
    }

    @Override
    public byte[] render(SlotMachineEngine engine, long tick, int lastClickX, int lastClickY) {
        boolean flash = (engine instanceof CounterMachineEngine ce) && ce.getClickFlashTicks() > 0;
        BufferedImage frame = new BufferedImage(128, 128, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = frame.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_OFF);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);

        if (kind == CounterMachineEngine.CounterKind.PRIZE_COUNTER) {
            drawPrizeCounter(g, tick, flash);
        } else {
            drawExchangeBooth(g, tick, flash);
        }
        g.dispose();

        MapCanvas canvas = new MapCanvas();
        canvas.drawImage(frame, 0, 0);
        return canvas.toMapBytes();
    }

    private void drawPrizeCounter(Graphics2D g, long tick, boolean flash) {
        // Outer metallic cabinet frame
        g.setColor(new Color(0x18, 0x18, 0x26));
        g.fillRect(0, 0, 128, 128);

        // Luxury navy-to-indigo background panel
        g.setPaint(new GradientPaint(0, 8, new Color(0x1E, 0x1B, 0x4B), 0, 120, new Color(0x0F, 0x17, 0x2A)));
        g.fillRect(6, 6, 116, 116);

        // Gold cabinet border (static) + 1Hz LED side trims
        Color led = flash
                ? Color.WHITE
                : (((tick / 20) % 2 == 0) ? new Color(0xFB, 0xBF, 0x24) : new Color(0xD9, 0x77, 0x06));
        g.setColor(led);
        g.fillRect(2, 14, 3, 100);
        g.fillRect(123, 14, 3, 100);
        g.setColor(flash ? Color.WHITE : new Color(0xD9, 0x77, 0x06));
        g.drawRect(6, 6, 115, 115);

        // Top marquee header
        g.setPaint(new GradientPaint(10, 10, new Color(0x92, 0x40, 0x0E), 118, 28, new Color(0xF5, 0x9E, 0x0B)));
        g.fillRect(10, 10, 108, 20);
        g.setColor(new Color(0xFE, 0xF3, 0xC7));
        g.drawRect(10, 10, 107, 19);
        drawCentered(g, "PRIZE COUNTER", TITLE_FONT, Color.WHITE, 64, 24);

        // Showcase spotlight stage in the middle (backs the 3D floating items)
        g.setColor(new Color(0x17, 0x25, 0x54));
        g.fillRect(12, 34, 104, 54);
        g.setColor(new Color(0xFB, 0xBF, 0x24, 110));
        g.drawRect(12, 34, 103, 53);

        // Soft animated spotlight rings (quantized to 2Hz to save map bandwidth)
        long animStep = tick / 10L;
        int pulse = (int) ((animStep % 6) * 2);
        g.setColor(new Color(251, 191, 36, 45));
        g.fillOval(38 - pulse / 2, 42 - pulse / 2, 52 + pulse, 38 + pulse);
        g.setColor(new Color(254, 243, 199, 70));
        g.drawOval(44, 46, 40, 30);

        // Subtle gold sparkles (2Hz)
        for (int i = 0; i < 6; i++) {
            int sx = 18 + ((i * 19 + (int) (animStep * 5)) % 92);
            int sy = 38 + ((i * 13 + (int) (animStep * 3)) % 44);
            g.setColor((i % 2 == 0) ? new Color(0xFE, 0xF0, 0x8A) : Color.WHITE);
            g.fillRect(sx, sy, 2, 2);
        }

        // Bottom interactive touch button
        Color btnTop = flash ? new Color(0xFE, 0xF0, 0x8A) : new Color(0xF5, 0x9E, 0x0B);
        Color btnBot = flash ? new Color(0xF5, 0x9E, 0x0B) : new Color(0xB4, 0x53, 0x09);
        g.setPaint(new GradientPaint(14, 94, btnTop, 14, 116, btnBot));
        g.fillRoundRect(14, 94, 100, 22, 6, 6);
        g.setColor(Color.WHITE);
        g.setStroke(new BasicStroke(1.5f));
        g.drawRoundRect(14, 94, 100, 22, 6, 6);
        g.setStroke(new BasicStroke(1f));
        drawCentered(g, "TOUCH TO OPEN", BTN_FONT, Color.WHITE, 64, 109);
    }

    private void drawExchangeBooth(Graphics2D g, long tick, boolean flash) {
        // Outer dark slate TUC booth frame
        g.setColor(new Color(0x11, 0x18, 0x27));
        g.fillRect(0, 0, 128, 128);

        // Deep emerald-to-slate interior
        g.setPaint(new GradientPaint(0, 8, new Color(0x06, 0x4E, 0x3B), 0, 120, new Color(0x02, 0x2C, 0x22)));
        g.fillRect(6, 6, 116, 116);

        // Emerald cabinet border (static) + 1Hz LED side strips
        Color led = flash
                ? Color.WHITE
                : (((tick / 20) % 2 == 0) ? new Color(0x34, 0xD3, 0x99) : new Color(0x05, 0x96, 0x69));
        g.setColor(led);
        g.fillRect(2, 14, 3, 100);
        g.fillRect(123, 14, 3, 100);
        g.setColor(flash ? Color.WHITE : new Color(0x05, 0x96, 0x69));
        g.drawRect(6, 6, 115, 115);

        // Top sign header
        g.setPaint(new GradientPaint(10, 10, new Color(0x04, 0x78, 0x57), 118, 28, new Color(0x10, 0xB9, 0x81)));
        g.fillRect(10, 10, 108, 20);
        g.setColor(new Color(0xA7, 0xF3, 0xD0));
        g.drawRect(10, 10, 107, 19);
        drawCentered(g, "EXCHANGE", TITLE_FONT, Color.WHITE, 64, 24);

        // Teller window / tray glass motif
        g.setColor(new Color(0x06, 0x28, 0x22));
        g.fillRect(12, 34, 104, 54);
        g.setColor(new Color(0x34, 0xD3, 0x99, 130));
        g.drawRect(12, 34, 103, 53);

        // Subtle glass reflection diagonal lines
        g.setColor(new Color(167, 243, 208, 35));
        g.drawLine(18, 84, 52, 36);
        g.drawLine(26, 84, 60, 36);
        g.drawLine(76, 84, 110, 36);

        // Pass-through cash tray slot at bottom of window
        g.setColor(new Color(0x0F, 0x17, 0x2A));
        g.fillRect(34, 78, 60, 7);
        g.setColor(new Color(0x6E, 0xE7, 0xB7));
        g.drawRect(34, 78, 59, 6);

        // Label above slot
        drawCentered(g, "TUC CASHIER", SUB_FONT, new Color(0xA7, 0xF3, 0xD0), 64, 44);

        // Bottom interactive button
        Color btnTop = flash ? new Color(0xA7, 0xF3, 0xD0) : new Color(0x10, 0xB9, 0x81);
        Color btnBot = flash ? new Color(0x10, 0xB9, 0x81) : new Color(0x04, 0x78, 0x57);
        g.setPaint(new GradientPaint(14, 94, btnTop, 14, 116, btnBot));
        g.fillRoundRect(14, 94, 100, 22, 6, 6);
        g.setColor(Color.WHITE);
        g.setStroke(new BasicStroke(1.5f));
        g.drawRoundRect(14, 94, 100, 22, 6, 6);
        g.setStroke(new BasicStroke(1f));
        drawCentered(g, "CASH OUT", BTN_FONT, Color.WHITE, 64, 109);
    }

    private static void drawCentered(Graphics2D g, String text, Font font, Color color, int cx, int baselineY) {
        g.setFont(font);
        FontMetrics fm = g.getFontMetrics();
        int x = cx - fm.stringWidth(text) / 2;
        g.setColor(new Color(0, 0, 0, 150));
        g.drawString(text, x + 1, baselineY + 1);
        g.setColor(color);
        g.drawString(text, x, baselineY);
    }
}
