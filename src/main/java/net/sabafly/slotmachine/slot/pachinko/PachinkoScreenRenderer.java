package net.sabafly.slotmachine.slot.pachinko;

import net.sabafly.slotmachine.packet.MapCanvas;
import net.sabafly.slotmachine.slot.SlotMachineEngine;
import net.sabafly.slotmachine.slot.SlotMachineRenderer;
import org.jetbrains.annotations.Nullable;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.geom.Arc2D;
import java.awt.geom.Area;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.util.List;

public class PachinkoScreenRenderer implements SlotMachineRenderer {

    private static final Color BG_FRAME = new Color(0x0F, 0x17, 0x2A);
    private static final Color ARCH_COLOR = new Color(0xE0, 0xB3, 0x3A);
    private static final Color WALL_COLOR = new Color(0x94, 0xA3, 0xB8, 170);
    private static final Color NAIL_OUTER = new Color(0xD4, 0xAF, 0x37, 185);
    private static final Color NAIL_INNER = new Color(0xFF, 0xFA, 0xD0, 220);

    private static final Color HESO_FILL = new Color(0xE1, 0x1D, 0x48, 170);
    private static final Color DENCHU_CLOSED = new Color(0x33, 0x41, 0x55, 160);
    private static final Color DENCHU_OPEN = new Color(0x38, 0xBD, 0xF8, 220);
    private static final Color ATTACKER_CLOSED = new Color(0x3F, 0x3F, 0x46, 160);
    private static final Color ATTACKER_OPEN = new Color(0xF5, 0x9E, 0x0B, 230);

    private static final Color BALL_SHADOW = new Color(0x33, 0x41, 0x55);
    private static final Color BALL_BODY = new Color(0xE2, 0xE8, 0xF0);
    private static final Color BALL_SHINE = Color.WHITE;
    private static final Color GOLD_TEXT = new Color(0xFF, 0xE0, 0x42);
    private static final Color DEBUG_TEXT = new Color(0xFF, 0x00, 0xFF);

    private static final Font DIGIT_FONT = new Font(Font.SANS_SERIF, Font.BOLD, 20);
    private static final Font BANNER_FONT = new Font(Font.SANS_SERIF, Font.BOLD, 9);
    private static final Font SMALL_FONT = new Font(Font.MONOSPACED, Font.BOLD, 8);
    private static final Font TINY_FONT = new Font(Font.SANS_SERIF, Font.BOLD, 7);

    // 8x5 pixel-art tropical fish facing left (1 = body, 2 = stripe/fin, 3 = eye)
    private static final int[][] FISH_SPRITE = {
            {0, 0, 1, 2, 1, 0, 0, 2},
            {0, 1, 3, 2, 1, 1, 2, 1},
            {1, 1, 1, 2, 1, 1, 1, 2},
            {0, 1, 1, 2, 1, 1, 2, 1},
            {0, 0, 1, 2, 1, 0, 0, 2}
    };

    private static final Shape PLAYFIELD_CLIP = buildPlayfieldClip();
    private static final BufferedImage STATIC_OVERLAY = buildStaticOverlay();

    public enum ButtonAction {
        PUSH_BUTTON(34, 58, 44, 22),
        SHOOT_TOGGLE(4, 105, 30, 19),
        POWER_1(38, 105, 10, 12),
        POWER_2(48, 105, 10, 12),
        POWER_3(58, 105, 10, 12),
        POWER_4(68, 105, 10, 12),
        POWER_5(78, 105, 10, 12),
        LEND_COINS(111, 8, 14, 16),
        WITHDRAW_MEDAL(111, 28, 14, 16),
        CASHOUT(111, 48, 14, 16);

        final int x;
        final int y;
        final int width;
        final int height;

        ButtonAction(int x, int y, int width, int height) {
            this.x = x;
            this.y = y;
            this.width = width;
            this.height = height;
        }

        public boolean contains(int px, int py) {
            return px >= x && px < x + width && py >= y && py < y + height;
        }
    }

    public static @Nullable ButtonAction hitTest(int px, int py) {
        for (ButtonAction action : ButtonAction.values()) {
            if (action.contains(px, py)) {
                return action;
            }
        }
        return null;
    }

    private static Shape buildPlayfieldClip() {
        double d = PachinkoBoard.ARCH_RADIUS * 2.0;
        Area arch = new Area(new Arc2D.Double(
                PachinkoBoard.ARCH_CENTER_X - PachinkoBoard.ARCH_RADIUS,
                PachinkoBoard.ARCH_CENTER_Y - PachinkoBoard.ARCH_RADIUS,
                d, d, 0, 180, Arc2D.CHORD
        ));
        Area lower = new Area(new Rectangle2D.Double(
                PachinkoBoard.FIELD_LEFT,
                PachinkoBoard.ARCH_CENTER_Y,
                PachinkoBoard.FIELD_RIGHT - PachinkoBoard.FIELD_LEFT,
                PachinkoBoard.FIELD_BOTTOM - PachinkoBoard.ARCH_CENTER_Y
        ));
        arch.add(lower);
        return arch;
    }

    private static BufferedImage buildStaticOverlay() {
        BufferedImage img = new BufferedImage(128, 128, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_OFF);

        // Cabinet bezel outside playfield
        Area frameArea = new Area(new Rectangle2D.Double(0, 0, 128, 128));
        frameArea.subtract(new Area(PLAYFIELD_CLIP));
        g.setColor(BG_FRAME);
        g.fill(frameArea);

        // Circular upper arch border & vertical sides
        g.setColor(ARCH_COLOR);
        g.setStroke(new BasicStroke(2f));
        double d = PachinkoBoard.ARCH_RADIUS * 2.0;
        g.draw(new Arc2D.Double(
                PachinkoBoard.ARCH_CENTER_X - PachinkoBoard.ARCH_RADIUS,
                PachinkoBoard.ARCH_CENTER_Y - PachinkoBoard.ARCH_RADIUS,
                d, d, 0, 180, Arc2D.OPEN
        ));
        g.drawLine(PachinkoBoard.FIELD_LEFT, (int) PachinkoBoard.ARCH_CENTER_Y,
                PachinkoBoard.FIELD_LEFT, PachinkoBoard.FIELD_BOTTOM);
        g.drawLine(PachinkoBoard.FIELD_RIGHT, (int) PachinkoBoard.ARCH_CENTER_Y,
                PachinkoBoard.FIELD_RIGHT, PachinkoBoard.FIELD_BOTTOM);

        // Shooter inner guide rail (subtle translucent glass rail)
        g.setColor(WALL_COLOR);
        g.setStroke(new BasicStroke(1f));
        g.drawLine((int) PachinkoBoard.SHOOTER_WALL_X, (int) PachinkoBoard.SHOOTER_WALL_TOP_Y,
                (int) PachinkoBoard.SHOOTER_WALL_X, PachinkoBoard.FIELD_BOTTOM - 3);

        // Out pocket strip at bottom of playfield
        g.setColor(new Color(0x0B, 0x11, 0x20));
        g.fillRect(PachinkoBoard.FIELD_LEFT + 1, PachinkoBoard.FIELD_BOTTOM - 2,
                PachinkoBoard.FIELD_RIGHT - PachinkoBoard.FIELD_LEFT - 2, 2);

        // Right-side control buttons: LEND / WITHDRAW / CASHOUT
        drawButton(g, ButtonAction.LEND_COINS, new Color(0xCA, 0x8A, 0x04), "LND");
        drawButton(g, ButtonAction.WITHDRAW_MEDAL, new Color(0x02, 0x84, 0xC7), "WDR");
        drawButton(g, ButtonAction.CASHOUT, new Color(0xDC, 0x26, 0x26), "OUT");

        // Bottom panel divider
        g.setColor(new Color(0x33, 0x41, 0x55));
        g.fillRect(0, 102, 128, 2);

        g.dispose();
        return img;
    }

    private static void drawButton(Graphics2D g, ButtonAction b, Color bg, String label) {
        g.setColor(bg);
        g.fillRect(b.x, b.y, b.width, b.height);
        g.setColor(Color.WHITE);
        g.drawRect(b.x, b.y, b.width - 1, b.height - 1);
        g.setFont(TINY_FONT);
        g.drawString(label, b.x + 1, b.y + 11);
    }

    @Override
    public byte[] render(SlotMachineEngine engine, long tick, int lastClickX, int lastClickY) {
        if (!(engine instanceof PachinkoEngine pachinko)) {
            throw new IllegalArgumentException("Expected PachinkoEngine, got: " + engine.getClass().getName());
        }
        return renderPachinko(pachinko, tick, lastClickX, lastClickY);
    }

    public byte[] renderPachinko(PachinkoEngine engine, long tick, int lastClickX, int lastClickY) {
        PachinkoEngine.RenderSnapshot snap = engine.getRenderSnapshot();
        PachinkoState st = snap.state();

        BufferedImage frame = new BufferedImage(128, 128, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = frame.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_OFF);

        // 1. Full-screen Ocean / Marine LCD behind the glass
        Shape prevClip = g.getClip();
        g.setClip(PLAYFIELD_CLIP);
        drawOceanLcd(g, st, tick);
        g.setClip(prevClip);

        // 2. Cabinet bezel, arch border, shooter rail, static right buttons
        g.drawImage(STATIC_OVERLAY, 0, 0, null);

        // 3. Subtle brass nails & pockets over the LCD
        drawNailsAndPockets(g, snap);

        // 4. Front-glass silver pachinko balls (pass directly over LCD & pockets)
        for (PachinkoBall ball : snap.balls()) {
            int bx = (int) Math.round(ball.x);
            int by = (int) Math.round(ball.y);
            g.setColor(BALL_SHADOW);
            g.fillRect(bx - 1, by - 1, 3, 3);
            g.setColor(BALL_BODY);
            g.fillOval(bx - 1, by - 1, 3, 3);
            g.setColor(BALL_SHINE);
            g.fillRect(bx - 1, by - 1, 1, 1);
        }

        // 5. Right-side mode/ST badge & bottom control bar
        drawSideStatus(g, st, tick);
        drawBottomControls(g, st, tick);

        g.dispose();

        MapCanvas canvas = new MapCanvas();
        canvas.drawImage(frame, 0, 0);

        if (engine.isDebug()) {
            String debugText = "t:" + tick
                    + "\nmode:" + st.mode + " st:" + st.stRemaining
                    + "\nph:" + st.phase + " p:" + st.pseudoStep + "/" + st.pseudoTarget
                    + "\nres:" + st.hesoReserves.size() + "/" + st.denchuReserves.size()
                    + "\nballs:" + snap.balls().size()
                    + "\nc:" + st.coin + " tr:" + st.tray + " po:" + st.payOut;
            canvas.drawText(0, 0, debugText, DEBUG_TEXT);
            if (lastClickX >= 0 && lastClickY >= 0) {
                canvas.drawRect(lastClickX, lastClickY, 1, 1, DEBUG_TEXT);
            }
        }

        return canvas.toMapBytes();
    }

    private void drawOceanLcd(Graphics2D g, PachinkoState st, long tick) {
        int left = PachinkoBoard.FIELD_LEFT;
        int top = PachinkoBoard.FIELD_TOP;
        int w = PachinkoBoard.FIELD_RIGHT - left;
        int h = PachinkoBoard.FIELD_BOTTOM - top;

        // Dynamic ocean gradient based on mode / staging heat
        Color topColor;
        Color bottomColor;
        boolean isJackpot = st.phase == PachinkoState.Phase.JACKPOT_INTRO
                || st.phase == PachinkoState.Phase.JACKPOT_ROUND
                || st.phase == PachinkoState.Phase.JACKPOT_END;

        if (isJackpot) {
            float hue = ((tick * 12) % 360) / 360f;
            topColor = Color.getHSBColor(hue, 0.85f, 0.72f);
            bottomColor = new Color(0x9A, 0x34, 0x12);
        } else if (st.phase == PachinkoState.Phase.SP_REACH || st.phase == PachinkoState.Phase.PUSH_CHANCE) {
            topColor = new Color(0x7F, 0x1D, 0x1D);
            bottomColor = new Color(0xD9, 0x77, 0x06);
        } else if (st.pseudoStep >= 3) {
            topColor = new Color(0x99, 0x1B, 0x1B);
            bottomColor = new Color(0xEA, 0x58, 0x0C);
        } else if (st.pseudoStep == 2) {
            topColor = new Color(0x58, 0x1C, 0x87);
            bottomColor = new Color(0xC2, 0x41, 0x0C);
        } else if (st.mode == PachinkoState.Mode.ST) {
            topColor = new Color(0x06, 0x4E, 0x3B);
            bottomColor = new Color(0x08, 0x91, 0xB2);
        } else {
            topColor = new Color(0x06, 0x23, 0x4F);
            bottomColor = new Color(0x0E, 0x74, 0x90);
        }

        g.setPaint(new GradientPaint(left, top, topColor, left, top + h, bottomColor));
        g.fillRect(left, top, w, h);

        // Shimmering underwater light rays
        g.setColor(new Color(255, 255, 255, 22));
        for (int i = 0; i < 4; i++) {
            int rx = left + 12 + i * 24 + (int) ((tick / 3 + i * 7) % 10) - 5;
            int[] px = {rx, rx + 8, rx + 20, rx + 10};
            int[] py = {top, top, top + 64, top + 64};
            g.fillPolygon(px, py, 4);
        }

        // Seafloor sand & coral silhouettes
        g.setColor(new Color(0x0F, 0x17, 0x2A, 130));
        g.fillRect(left, 91, w, 10);
        g.setColor(new Color(0xF4, 0x3F, 0x5E, 110));
        g.fillOval(16, 86, 8, 8);
        g.fillOval(21, 83, 6, 9);
        g.setColor(new Color(0x10, 0xB9, 0x81, 110));
        g.fillRect(80, 82, 3, 12);
        g.fillRect(85, 85, 3, 9);
        g.fillRect(76, 86, 2, 8);

        // Ambient rising bubbles
        g.setColor(new Color(224, 242, 254, 120));
        for (int i = 0; i < 9; i++) {
            int bx = left + 10 + ((i * 19 + 7) % (w - 16));
            int by = top + h - 6 - (int) ((tick * (1 + (i % 2)) + i * 13) % (h - 10));
            int r = (i % 3 == 0) ? 3 : 2;
            g.drawOval(bx, by, r, r);
        }

        // Top header badge
        drawOceanHeader(g, st, tick);

        // 3 large Ocean digit tiles
        drawOceanDigits(g, st, tick);

        // Phase-specific rich staging overlays
        switch (st.phase) {
            case PSEUDO_NEXT -> drawPseudoNextBanner(g, st, tick);
            case REACH_PREVIEW -> {
                if (st.previewType == PachinkoStaging.PreviewType.FISH_SCHOOL) {
                    drawFishSchoolOverlay(g, st.phaseTicks);
                } else {
                    drawBubbleSurgeOverlay(g, st.phaseTicks);
                }
            }
            case SP_REACH -> drawSpReachOverlay(g, tick);
            case PUSH_CHANCE -> drawPushChanceOverlay(g, tick);
            case JACKPOT_INTRO, JACKPOT_ROUND, JACKPOT_END -> drawJackpotOverlay(g, st, tick);
            default -> {
            }
        }

        // Pearl reserve row at bottom of LCD (above Heso)
        drawPearlReserves(g, st, tick);

        // Reveal flash when PUSH button is pressed
        if (st.pushFlashTicks > 0) {
            int alpha = Math.min(200, st.pushFlashTicks * 26);
            g.setColor(new Color(255, 250, 200, alpha));
            g.fillRect(left, top, w, h);
        }
    }

    private void drawOceanHeader(Graphics2D g, PachinkoState st, long tick) {
        g.setFont(TINY_FONT);
        String text;
        Color fg;
        if (st.phase == PachinkoState.Phase.JACKPOT_INTRO
                || st.phase == PachinkoState.Phase.JACKPOT_ROUND
                || st.phase == PachinkoState.Phase.JACKPOT_END) {
            text = (st.jackpotTotalRounds >= PachinkoSpec.BIG_ROUNDS ? "BIG 10R" : "BONUS 4R");
            fg = GOLD_TEXT;
        } else if (st.phase == PachinkoState.Phase.PUSH_CHANCE) {
            text = "PUSH CHANCE!";
            fg = ((tick / 2) % 2 == 0) ? GOLD_TEXT : Color.WHITE;
        } else if (st.phase == PachinkoState.Phase.SP_REACH) {
            text = "MARINE SP!";
            fg = new Color(0xFD, 0xE0, 0x47);
        } else if (st.phase == PachinkoState.Phase.REACH_PREVIEW) {
            text = st.previewType == PachinkoStaging.PreviewType.FISH_SCHOOL ? "FISH!!" : "REACH!";
            fg = new Color(0xFB, 0x92, 0x3C);
        } else if (st.phase == PachinkoState.Phase.PSEUDO_NEXT) {
            text = "NEXT x" + st.pseudoStep;
            fg = GOLD_TEXT;
        } else if (st.mode == PachinkoState.Mode.ST) {
            text = "ST:" + st.stRemaining + " >>";
            fg = new Color(0x67, 0xE8, 0xF9);
        } else {
            text = "OCEAN MARINE";
            fg = new Color(0xBA, 0xE6, 0xFD);
        }
        g.setColor(new Color(0, 0, 0, 140));
        g.fillRoundRect(24, 11, 64, 11, 4, 4);
        g.setColor(fg);
        g.drawString(text, 28, 19);
    }

    private void drawOceanDigits(Graphics2D g, PachinkoState st, long tick) {
        int tileW = 24;
        int tileH = 27;
        int gap = 4;
        int startX = 16;
        int y = 26;

        boolean highlightCenter = st.phase == PachinkoState.Phase.SP_REACH
                || st.phase == PachinkoState.Phase.PUSH_CHANCE;
        boolean jackpot = st.phase == PachinkoState.Phase.JACKPOT_INTRO
                || st.phase == PachinkoState.Phase.JACKPOT_ROUND
                || st.phase == PachinkoState.Phase.JACKPOT_END;

        for (int i = 0; i < 3; i++) {
            int d = Math.max(1, Math.min(9, st.displayDigits[i]));
            int x = startX + i * (tileW + gap);
            int yOffset = (highlightCenter && i == 1 && (tick % 4) < 2) ? -1 : 0;

            Color bg;
            Color border;
            if (d == 7 || jackpot) {
                bg = new Color(0xB4, 0x53, 0x09);
                border = GOLD_TEXT;
            } else if (d % 2 == 1) {
                bg = new Color(0xBE, 0x12, 0x3C); // Odd = red/coral
                border = new Color(0xFD, 0xBA, 0x74);
            } else {
                bg = new Color(0x03, 0x69, 0xA1); // Even = ocean blue
                border = new Color(0x7D, 0xD3, 0xFC);
            }

            // Tile body
            g.setColor(new Color(0, 0, 0, 110));
            g.fillRoundRect(x + 1, y + yOffset + 1, tileW, tileH, 5, 5);
            g.setColor(bg);
            g.fillRoundRect(x, y + yOffset, tileW, tileH, 5, 5);
            g.setColor(border);
            g.drawRoundRect(x, y + yOffset, tileW, tileH, 5, 5);

            // Inner decorative wave line
            g.setColor(new Color(255, 255, 255, 55));
            g.drawLine(x + 3, y + yOffset + 4, x + tileW - 3, y + yOffset + 4);

            // Bold digit with drop shadow
            g.setFont(DIGIT_FONT);
            String s = String.valueOf(d);
            g.setColor(new Color(0, 0, 0, 170));
            g.drawString(s, x + 7, y + yOffset + 22);
            g.setColor(d == 7 ? GOLD_TEXT : Color.WHITE);
            g.drawString(s, x + 6, y + yOffset + 21);
        }
    }

    private void drawPseudoNextBanner(Graphics2D g, PachinkoState st, long tick) {
        Color bg = ((tick / 2) % 2 == 0) ? new Color(0xEA, 0x58, 0x0C, 220) : new Color(0xB9, 0x1C, 0x1C, 220);
        g.setColor(bg);
        g.fillRoundRect(20, 56, 72, 16, 6, 6);
        g.setColor(GOLD_TEXT);
        g.drawRoundRect(20, 56, 72, 16, 6, 6);
        g.setFont(BANNER_FONT);
        g.drawString("NEXT x" + st.pseudoStep + "!", 33, 67);
    }

    private void drawBubbleSurgeOverlay(Graphics2D g, int phaseTicks) {
        for (int i = 0; i < 16; i++) {
            int bx = 14 + ((i * 17 + phaseTicks * 2) % 82);
            int by = 82 - ((phaseTicks * 3 + i * 9) % 72);
            int r = 4 + (i % 4) * 2;
            g.setColor(new Color(186, 230, 253, 175));
            g.fillOval(bx, by, r, r);
            g.setColor(Color.WHITE);
            g.drawOval(bx, by, r, r);
        }
    }

    private void drawFishSchoolOverlay(Graphics2D g, int phaseTicks) {
        // School of 7 tropical fish swimming right-to-left across the full LCD
        int baseX = 104 - (phaseTicks * 4);
        int[][] offsets = {
                {0, 26}, {12, 34}, {6, 44}, {20, 29},
                {24, 42}, {15, 53}, {32, 36}
        };
        Color[] bodies = {
                new Color(0xFB, 0x92, 0x3C),
                new Color(0xFA, 0xCC, 0x15),
                new Color(0x38, 0xBD, 0xF8),
                new Color(0xF4, 0x3F, 0x5E)
        };
        for (int i = 0; i < offsets.length; i++) {
            int fx = baseX + offsets[i][0];
            int fy = offsets[i][1] + ((phaseTicks + i) % 3) - 1;
            drawFishSprite(g, fx, fy, bodies[i % bodies.length]);
        }
    }

    private void drawFishSprite(Graphics2D g, int x, int y, Color body) {
        for (int row = 0; row < FISH_SPRITE.length; row++) {
            for (int col = 0; col < FISH_SPRITE[row].length; col++) {
                int pixel = FISH_SPRITE[row][col];
                if (pixel == 0) continue;
                if (pixel == 1) {
                    g.setColor(body);
                } else if (pixel == 2) {
                    g.setColor(Color.WHITE);
                } else {
                    g.setColor(Color.BLACK);
                }
                g.fillRect(x + col, y + row, 1, 1);
            }
        }
    }

    private void drawSpReachOverlay(Graphics2D g, long tick) {
        // Glowing golden wave frame & SP REACH label
        Color pulse = ((tick / 3) % 2 == 0) ? GOLD_TEXT : new Color(0xF9, 0x73, 0x16);
        g.setColor(pulse);
        g.drawRoundRect(14, 24, 84, 31, 6, 6);

        g.setColor(new Color(0x7F, 0x1D, 0x1D, 215));
        g.fillRoundRect(24, 58, 64, 14, 5, 5);
        g.setColor(pulse);
        g.drawRoundRect(24, 58, 64, 14, 5, 5);
        g.setFont(BANNER_FONT);
        g.drawString("SP REACH!", 31, 68);
    }

    private void drawPushChanceOverlay(Graphics2D g, long tick) {
        ButtonAction b = ButtonAction.PUSH_BUTTON;
        boolean flash = (tick / 3) % 2 == 0;

        // Expanding ripple ring around PUSH button
        int expand = (int) (tick % 6);
        g.setColor(new Color(255, 224, 66, Math.max(40, 200 - expand * 30)));
        g.drawRoundRect(b.x - expand, b.y - expand, b.width + expand * 2, b.height + expand * 2, 8, 8);

        // Main interactive PUSH! button
        g.setColor(flash ? new Color(0xEF, 0x44, 0x44) : new Color(0xDC, 0x26, 0x26));
        g.fillRoundRect(b.x, b.y, b.width, b.height, 7, 7);
        g.setColor(flash ? GOLD_TEXT : Color.WHITE);
        g.setStroke(new BasicStroke(1.5f));
        g.drawRoundRect(b.x, b.y, b.width, b.height, 7, 7);
        g.setStroke(new BasicStroke(1f));

        g.setFont(BANNER_FONT);
        g.setColor(Color.WHITE);
        g.drawString("PUSH!", b.x + 8, b.y + 14);
    }

    private void drawJackpotOverlay(Graphics2D g, PachinkoState st, long tick) {
        g.setColor(new Color(0, 0, 0, 175));
        g.fillRoundRect(16, 56, 80, 18, 5, 5);
        g.setColor(GOLD_TEXT);
        g.drawRoundRect(16, 56, 80, 18, 5, 5);
        g.setFont(TINY_FONT);
        g.setColor(GOLD_TEXT);
        String line = "R:" + st.jackpotCurrentRound + "/" + st.jackpotTotalRounds
                + " +" + st.jackpotTotalPayout;
        g.drawString(line, 21, 65);
        g.setColor(((tick / 4) % 2 == 0) ? Color.WHITE : new Color(0xFB, 0x92, 0x3C));
        g.drawString("RIGHT SHOOT >>", 22, 72);
    }

    private void drawPearlReserves(Graphics2D g, PachinkoState st, long tick) {
        // 4 Heso pearls on left (x: 17..41, y: 76), 4 Denchu pearls on right (x: 68..92, y: 76)
        drawPearlGroup(g, st.hesoReserves, 17, 76, tick);
        drawPearlGroup(g, st.denchuReserves, 68, 76, tick);
    }

    private void drawPearlGroup(Graphics2D g, List<PachinkoStaging.ReserveEntry> list, int startX, int y, long tick) {
        for (int i = 0; i < PachinkoSpec.MAX_RESERVES; i++) {
            int px = startX + i * 6;
            if (i < list.size()) {
                PachinkoStaging.ReserveColor c = list.get(i).color();
                Color fill = reserveColorToAwt(c, tick);
                if (c.isHot()) {
                    g.setColor(new Color(255, 255, 180, 160));
                    g.fillOval(px - 1, y - 1, 7, 7);
                }
                g.setColor(fill);
                g.fillOval(px, y, 5, 5);
                g.setColor(Color.WHITE);
                g.fillRect(px + 1, y + 1, 1, 1);
            } else {
                g.setColor(new Color(15, 23, 42, 160));
                g.fillOval(px, y, 5, 5);
                g.setColor(new Color(100, 116, 139, 130));
                g.drawOval(px, y, 4, 4);
            }
        }
    }

    private static Color reserveColorToAwt(PachinkoStaging.ReserveColor color, long tick) {
        return switch (color) {
            case WHITE -> new Color(0xF1, 0xF5, 0xF9);
            case BLUE -> new Color(0x38, 0xBD, 0xF8);
            case GREEN -> new Color(0x4A, 0xDE, 0x80);
            case RED -> new Color(0xEF, 0x44, 0x44);
            case RAINBOW -> Color.getHSBColor(((tick * 18) % 360) / 360f, 0.9f, 1.0f);
        };
    }

    private void drawNailsAndPockets(Graphics2D g, PachinkoEngine.RenderSnapshot snap) {
        // Subtle brass nails over the LCD glass
        for (PachinkoBoard.Nail nail : PachinkoBoard.nails()) {
            int nx = (int) Math.round(nail.x());
            int ny = (int) Math.round(nail.y());
            g.setColor(NAIL_OUTER);
            g.fillOval(nx - 1, ny - 1, 3, 3);
            g.setColor(NAIL_INNER);
            g.fillRect(nx, ny, 1, 1);
        }

        // Heso pocket (always open, ruby-framed)
        drawPocket(g, PachinkoBoard.HESO_POCKET, HESO_FILL, true);
        // Denchu & Attacker pockets
        drawPocket(g, PachinkoBoard.DENCHU_POCKET, snap.denchuOpen() ? DENCHU_OPEN : DENCHU_CLOSED, snap.denchuOpen());
        drawPocket(g, PachinkoBoard.ATTACKER_POCKET, snap.attackerOpen() ? ATTACKER_OPEN : ATTACKER_CLOSED, snap.attackerOpen());
    }

    private void drawPocket(Graphics2D g, PachinkoBoard.PocketRect rect, Color fill, boolean highlight) {
        g.setColor(fill);
        g.fillRect((int) rect.x(), (int) rect.y(), (int) rect.width(), (int) rect.height());
        g.setColor(highlight ? Color.WHITE : WALL_COLOR);
        g.drawRect((int) rect.x(), (int) rect.y(), (int) rect.width(), (int) rect.height());
    }

    private void drawSideStatus(Graphics2D g, PachinkoState st, long tick) {
        int x = 111;
        int y = 68;
        boolean needRight = st.mode == PachinkoState.Mode.ST
                || st.phase == PachinkoState.Phase.JACKPOT_INTRO
                || st.phase == PachinkoState.Phase.JACKPOT_ROUND;
        g.setColor(needRight && (tick / 6) % 2 == 0 ? new Color(0xEF, 0x44, 0x44) : new Color(0x1E, 0x29, 0x3B));
        g.fillRect(x, y, 14, 30);
        g.setColor(WALL_COLOR);
        g.drawRect(x, y, 14, 30);

        g.setFont(TINY_FONT);
        g.setColor(needRight ? GOLD_TEXT : Color.LIGHT_GRAY);
        g.drawString(needRight ? ">>" : "<<", x + 2, y + 11);
        g.setColor(Color.WHITE);
        g.drawString("P" + st.handlePower, x + 2, y + 24);
    }

    private void drawBottomControls(Graphics2D g, PachinkoState st, long tick) {
        ButtonAction shoot = ButtonAction.SHOOT_TOGGLE;
        g.setColor(st.shooting ? new Color(0x16, 0xA3, 0x4A) : new Color(0x33, 0x41, 0x55));
        g.fillRect(shoot.x, shoot.y, shoot.width, shoot.height);
        g.setColor(st.shooting && (tick / 5) % 2 == 0 ? GOLD_TEXT : Color.WHITE);
        g.drawRect(shoot.x, shoot.y, shoot.width - 1, shoot.height - 1);
        g.setFont(SMALL_FONT);
        g.setColor(Color.WHITE);
        g.drawString(st.shooting ? "ON" : "OFF", shoot.x + 6, shoot.y + 13);

        ButtonAction[] powers = {
                ButtonAction.POWER_1, ButtonAction.POWER_2, ButtonAction.POWER_3,
                ButtonAction.POWER_4, ButtonAction.POWER_5
        };
        for (int i = 0; i < powers.length; i++) {
            int level = i + 1;
            ButtonAction b = powers[i];
            boolean selected = level <= st.handlePower;
            Color fill;
            if (!selected) {
                fill = new Color(0x1E, 0x29, 0x3B);
            } else if (level <= 2) {
                fill = new Color(0x25, 0x63, 0xEB);
            } else if (level == 3) {
                fill = new Color(0xD9, 0x77, 0x06);
            } else {
                fill = new Color(0xDC, 0x26, 0x26);
            }
            g.setColor(fill);
            g.fillRect(b.x, b.y, b.width - 1, b.height);
            g.setColor(level == st.handlePower ? GOLD_TEXT : WALL_COLOR);
            g.drawRect(b.x, b.y, b.width - 1, b.height - 1);
            g.setFont(TINY_FONT);
            g.setColor(Color.WHITE);
            g.drawString(String.valueOf(level), b.x + 3, b.y + 9);
        }

        g.setFont(TINY_FONT);
        g.setColor(GOLD_TEXT);
        g.drawString("B:" + st.coin + " T:" + st.tray, 38, 125);
        g.setColor(new Color(0x94, 0xA3, 0xB8));
        g.drawString(st.handlePower >= 4 ? "RIGHT" : "LEFT", 92, 114);
    }
}
