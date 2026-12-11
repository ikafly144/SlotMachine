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

/**
 * Full-height 128x128 (~55cm real-scale) Ocean/Marine pachinko map renderer.
 * Focuses purely on high-impact visual graphics (ocean backdrop, 3-row scrolling symbol reels,
 * fish school/bubble effects, pearl reserves, fine brass nails, and front-glass animated silver balls),
 * while crisp text HUD/callouts are rendered via floating TextDisplay overlays.
 */
public class PachinkoScreenRenderer implements SlotMachineRenderer {

    private static final Color BG_FRAME = new Color(0x0B, 0x13, 0x24);
    private static final Color ARCH_COLOR = new Color(0xE0, 0xB3, 0x3A);
    private static final Color WALL_COLOR = new Color(0x94, 0xA3, 0xB8, 155);
    private static final Color NAIL_OUTER = new Color(0xD4, 0xAF, 0x37, 190);
    private static final Color NAIL_INNER = new Color(0xFF, 0xFA, 0xD0, 230);

    private static final Color HESO_FILL = new Color(0xE1, 0x1D, 0x48, 180);
    private static final Color DENCHU_CLOSED = new Color(0x33, 0x41, 0x55, 150);
    private static final Color DENCHU_OPEN = new Color(0x38, 0xBD, 0xF8, 225);
    private static final Color ATTACKER_CLOSED = new Color(0x3F, 0x3F, 0x46, 150);
    private static final Color ATTACKER_OPEN = new Color(0xF5, 0x9E, 0x0B, 235);

    private static final Color BALL_SHADOW = new Color(0x1E, 0x29, 0x3B);
    private static final Color BALL_BODY = new Color(0xE2, 0xE8, 0xF0);
    private static final Color BALL_SHINE = Color.WHITE;
    private static final Color GOLD_COLOR = new Color(0xFF, 0xE0, 0x42);
    private static final Color DEBUG_TEXT = new Color(0xFF, 0x00, 0xFF);

    private static final Font DIGIT_FONT = new Font(Font.SANS_SERIF, Font.BOLD, 16);
    private static final Font TINY_FONT = new Font(Font.SANS_SERIF, Font.BOLD, 7);

    // 3-row x 3-column reel viewport
    private static final int REEL_VIEW_X = 16;
    private static final int REEL_VIEW_Y = 18;
    private static final int REEL_VIEW_W = 80;
    private static final int REEL_VIEW_H = 68;
    private static final int TILE_W = 24;
    private static final int TILE_H = 20;
    private static final int TILE_PITCH_Y = 22;
    private static final int COL_GAP_X = 4;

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
        PUSH_BUTTON(34, 62, 44, 24),
        LEND_COINS(112, 12, 14, 24),
        WITHDRAW_MEDAL(112, 42, 14, 24),
        CASHOUT(112, 72, 14, 24);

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
        double d = PachinkoBallAnimator.ARCH_RADIUS * 2.0;
        Area arch = new Area(new Arc2D.Double(
                PachinkoBallAnimator.ARCH_CENTER_X - PachinkoBallAnimator.ARCH_RADIUS,
                PachinkoBallAnimator.ARCH_CENTER_Y - PachinkoBallAnimator.ARCH_RADIUS,
                d, d, 0, 180, Arc2D.CHORD
        ));
        Area lower = new Area(new Rectangle2D.Double(
                PachinkoBallAnimator.FIELD_LEFT,
                PachinkoBallAnimator.ARCH_CENTER_Y,
                PachinkoBallAnimator.FIELD_RIGHT - PachinkoBallAnimator.FIELD_LEFT,
                PachinkoBallAnimator.FIELD_BOTTOM - PachinkoBallAnimator.ARCH_CENTER_Y
        ));
        arch.add(lower);
        return arch;
    }

    private static BufferedImage buildStaticOverlay() {
        BufferedImage img = new BufferedImage(128, 128, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_OFF);

        // Cabinet bezel outside full-height playfield
        Area frameArea = new Area(new Rectangle2D.Double(0, 0, 128, 128));
        frameArea.subtract(new Area(PLAYFIELD_CLIP));
        g.setColor(BG_FRAME);
        g.fill(frameArea);

        // Circular upper arch border & vertical sides
        g.setColor(ARCH_COLOR);
        g.setStroke(new BasicStroke(2f));
        double d = PachinkoBallAnimator.ARCH_RADIUS * 2.0;
        g.draw(new Arc2D.Double(
                PachinkoBallAnimator.ARCH_CENTER_X - PachinkoBallAnimator.ARCH_RADIUS,
                PachinkoBallAnimator.ARCH_CENTER_Y - PachinkoBallAnimator.ARCH_RADIUS,
                d, d, 0, 180, Arc2D.OPEN
        ));
        g.drawLine(PachinkoBallAnimator.FIELD_LEFT, (int) PachinkoBallAnimator.ARCH_CENTER_Y,
                PachinkoBallAnimator.FIELD_LEFT, PachinkoBallAnimator.FIELD_BOTTOM);
        g.drawLine(PachinkoBallAnimator.FIELD_RIGHT, (int) PachinkoBallAnimator.ARCH_CENTER_Y,
                PachinkoBallAnimator.FIELD_RIGHT, PachinkoBallAnimator.FIELD_BOTTOM);

        // Shooter inner guide rail
        g.setColor(WALL_COLOR);
        g.setStroke(new BasicStroke(1f));
        g.drawLine((int) PachinkoBallAnimator.SHOOTER_WALL_X, (int) PachinkoBallAnimator.SHOOTER_WALL_TOP_Y,
                (int) PachinkoBallAnimator.SHOOTER_WALL_X, PachinkoBallAnimator.FIELD_BOTTOM - 4);

        // Out pocket trough at bottom
        g.setColor(new Color(0x09, 0x0E, 0x1A));
        g.fillRect(PachinkoBallAnimator.FIELD_LEFT + 1, PachinkoBallAnimator.FIELD_BOTTOM - 3,
                PachinkoBallAnimator.FIELD_RIGHT - PachinkoBallAnimator.FIELD_LEFT - 2, 3);

        // Right-side slim action buttons: LND / WDR / OUT
        drawSideButton(g, ButtonAction.LEND_COINS, new Color(0xCA, 0x8A, 0x04), "LND");
        drawSideButton(g, ButtonAction.WITHDRAW_MEDAL, new Color(0x02, 0x84, 0xC7), "WDR");
        drawSideButton(g, ButtonAction.CASHOUT, new Color(0xDC, 0x26, 0x26), "OUT");

        g.dispose();
        return img;
    }

    private static void drawSideButton(Graphics2D g, ButtonAction b, Color bg, String label) {
        g.setColor(bg);
        g.fillRoundRect(b.x, b.y, b.width, b.height, 3, 3);
        g.setColor(Color.WHITE);
        g.drawRoundRect(b.x, b.y, b.width - 1, b.height - 1, 3, 3);
        g.setFont(TINY_FONT);
        g.drawString(label, b.x + 1, b.y + 15);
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

        // 2. Cabinet bezel, arch border, shooter rail, right-side utility buttons
        g.drawImage(STATIC_OVERLAY, 0, 0, null);

        // 3. Shoot lane indicator LEDs on lower-right side strip (visual only, text is in TextDisplay)
        drawLaneIndicatorLed(g, st, tick);

        // 4. Fine real-scale brass nails & pockets over the LCD
        drawNailsAndPockets(g, snap);

        // 5. Front-glass 2-3px silver pachinko balls passing directly over the LCD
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

        g.dispose();

        MapCanvas canvas = new MapCanvas();
        canvas.drawImage(frame, 0, 0);

        if (engine.isDebug()) {
            String debugText = "t:" + tick
                    + "\nmode:" + st.mode + " st:" + st.stRemaining
                    + "\nph:" + st.phase + " lane:" + st.shootLane
                    + "\nres:" + st.hesoReserves.size() + "/" + st.denchuReserves.size()
                    + "\nballs:" + snap.balls().size()
                    + "\nc:" + st.coin + " tr:" + st.tray;
            canvas.drawText(0, 0, debugText, DEBUG_TEXT);
            if (lastClickX >= 0 && lastClickY >= 0) {
                canvas.drawRect(lastClickX, lastClickY, 1, 1, DEBUG_TEXT);
            }
        }

        return canvas.toMapBytes();
    }

    private void drawOceanLcd(Graphics2D g, PachinkoState st, long tick) {
        int left = PachinkoBallAnimator.FIELD_LEFT;
        int top = PachinkoBallAnimator.FIELD_TOP;
        int w = PachinkoBallAnimator.FIELD_RIGHT - left;
        int h = PachinkoBallAnimator.FIELD_BOTTOM - top;

        // Dynamic ocean gradient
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
            topColor = new Color(0x05, 0x1F, 0x47);
            bottomColor = new Color(0x0E, 0x74, 0x90);
        }

        g.setPaint(new GradientPaint(left, top, topColor, left, top + h, bottomColor));
        g.fillRect(left, top, w, h);

        // Caustic underwater sunbeams
        g.setColor(new Color(255, 255, 255, 22));
        for (int i = 0; i < 4; i++) {
            int rx = left + 10 + i * 25 + (int) ((tick / 3 + i * 7) % 10) - 5;
            int[] px = {rx, rx + 8, rx + 22, rx + 10};
            int[] py = {top, top, top + 86, top + 86};
            g.fillPolygon(px, py, 4);
        }

        // Seafloor sand, coral & kelp silhouettes
        g.setColor(new Color(0x0C, 0x18, 0x2C, 140));
        g.fillRect(left, 111, w, 12);
        g.setColor(new Color(0xF4, 0x3F, 0x5E, 115));
        g.fillOval(16, 106, 8, 9);
        g.fillOval(22, 103, 6, 10);
        g.setColor(new Color(0x10, 0xB9, 0x81, 115));
        g.fillRect(80, 102, 3, 14);
        g.fillRect(85, 105, 3, 11);
        g.fillRect(75, 106, 2, 10);

        // Ambient rising ocean bubbles
        g.setColor(new Color(224, 242, 254, 115));
        for (int i = 0; i < 11; i++) {
            int bx = left + 12 + ((i * 19 + 5) % (w - 20));
            int by = top + h - 6 - (int) ((tick * (1 + (i % 2)) + i * 15) % (h - 12));
            int r = (i % 3 == 0) ? 3 : 2;
            g.drawOval(bx, by, r, r);
        }

        // 3-Row x 3-Column Scrolling Ocean Reels
        drawScrollingThreeRowReels(g, st, tick);

        // Phase-specific visual effects (pure graphics; text callouts are in TextDisplay)
        switch (st.phase) {
            case PSEUDO_NEXT -> drawPseudoWaveEffect(g, st.phaseTicks);
            case REACH_PREVIEW -> {
                if (st.previewType == PachinkoStaging.PreviewType.FISH_SCHOOL) {
                    drawFishSchoolOverlay(g, st.phaseTicks);
                } else {
                    drawBubbleSurgeOverlay(g, st.phaseTicks);
                }
            }
            case SP_REACH -> drawSpReachFrame(g, tick);
            case PUSH_CHANCE -> drawPushButtonGraphic(g, tick);
            case JACKPOT_INTRO, JACKPOT_ROUND, JACKPOT_END -> drawJackpotSparkles(g, tick);
            default -> {
            }
        }

        // Pearl reserve row above Heso
        drawPearlReserves(g, st, tick);

        // Reveal flash when PUSH is pressed
        if (st.pushFlashTicks > 0) {
            int alpha = Math.min(210, st.pushFlashTicks * 28);
            g.setColor(new Color(255, 250, 210, alpha));
            g.fillRect(left, top, w, h);
        }
    }

    private void drawScrollingThreeRowReels(Graphics2D g, PachinkoState st, long tick) {
        // Subtle dark translucent reel backdrop
        g.setColor(new Color(0, 12, 32, 125));
        g.fillRoundRect(REEL_VIEW_X - 2, REEL_VIEW_Y - 2, REEL_VIEW_W + 4, REEL_VIEW_H + 4, 6, 6);

        // Center payline highlight band
        boolean hotLine = st.phase == PachinkoState.Phase.SP_REACH
                || st.phase == PachinkoState.Phase.PUSH_CHANCE
                || st.phase == PachinkoState.Phase.JACKPOT_INTRO
                || st.phase == PachinkoState.Phase.JACKPOT_ROUND;
        int centerRowY = REEL_VIEW_Y + (REEL_VIEW_H - TILE_H) / 2;
        g.setColor(hotLine
                ? new Color(255, 215, 64, ((tick / 2) % 2 == 0) ? 95 : 55)
                : new Color(56, 189, 248, 45));
        g.fillRect(REEL_VIEW_X - 1, centerRowY - 1, REEL_VIEW_W + 2, TILE_H + 2);

        Shape oldClip = g.getClip();
        Area reelClip = new Area(PLAYFIELD_CLIP);
        reelClip.intersect(new Area(new Rectangle2D.Double(REEL_VIEW_X, REEL_VIEW_Y, REEL_VIEW_W, REEL_VIEW_H)));
        g.setClip(reelClip);

        boolean jackpot = st.phase == PachinkoState.Phase.JACKPOT_INTRO
                || st.phase == PachinkoState.Phase.JACKPOT_ROUND
                || st.phase == PachinkoState.Phase.JACKPOT_END;

        for (int col = 0; col < 3; col++) {
            int colX = REEL_VIEW_X + col * (TILE_W + COL_GAP_X);
            double offset = st.reelOffset[col];
            int baseIndex = (int) Math.floor(offset);
            double frac = offset - baseIndex;

            // Render 5 rows around center (-2..+2) so smooth scrolling never reveals gaps
            for (int rowDelta = -2; rowDelta <= 2; rowDelta++) {
                int idx = Math.floorMod(baseIndex + rowDelta, 9);
                int digit = idx + 1;
                int tileY = (int) Math.round(centerRowY + (rowDelta - frac) * TILE_PITCH_Y);
                if (tileY + TILE_H < REEL_VIEW_Y || tileY > REEL_VIEW_Y + REEL_VIEW_H) {
                    continue;
                }
                boolean isCenter = (rowDelta == 0 && st.reelStopped[col]);
                drawOceanSymbolTile(g, colX, tileY, digit, isCenter, jackpot);
            }
        }

        // Top and bottom depth vignette inside reel viewport
        g.setPaint(new GradientPaint(0, REEL_VIEW_Y, new Color(0, 10, 28, 165),
                0, REEL_VIEW_Y + 12, new Color(0, 10, 28, 0)));
        g.fillRect(REEL_VIEW_X, REEL_VIEW_Y, REEL_VIEW_W, 12);
        g.setPaint(new GradientPaint(0, REEL_VIEW_Y + REEL_VIEW_H - 12, new Color(0, 10, 28, 0),
                0, REEL_VIEW_Y + REEL_VIEW_H, new Color(0, 10, 28, 165)));
        g.fillRect(REEL_VIEW_X, REEL_VIEW_Y + REEL_VIEW_H - 12, REEL_VIEW_W, 12);

        g.setClip(oldClip);

        // Outer reel window rim
        g.setColor(hotLine ? GOLD_COLOR : new Color(0x38, 0xBD, 0xF8, 160));
        g.drawRoundRect(REEL_VIEW_X - 2, REEL_VIEW_Y - 2, REEL_VIEW_W + 4, REEL_VIEW_H + 4, 6, 6);
    }

    private void drawOceanSymbolTile(Graphics2D g, int x, int y, int digit, boolean isCenter, boolean jackpot) {
        Color bg;
        Color border;
        if (digit == 7 || (jackpot && isCenter)) {
            bg = new Color(0xB4, 0x53, 0x09);
            border = GOLD_COLOR;
        } else if (digit % 2 == 1) {
            bg = new Color(0xBE, 0x12, 0x3C); // Odd: coral red
            border = new Color(0xFD, 0xBA, 0x74);
        } else {
            bg = new Color(0x03, 0x69, 0xA1); // Even: ocean blue
            border = new Color(0x7D, 0xD3, 0xFC);
        }

        if (!isCenter) {
            bg = new Color(bg.getRed(), bg.getGreen(), bg.getBlue(), 195);
        }

        g.setColor(bg);
        g.fillRoundRect(x, y, TILE_W, TILE_H, 4, 4);
        g.setColor(border);
        g.drawRoundRect(x, y, TILE_W - 1, TILE_H - 1, 4, 4);

        // Top gloss stripe
        g.setColor(new Color(255, 255, 255, 50));
        g.drawLine(x + 3, y + 2, x + TILE_W - 4, y + 2);

        // Bold ocean numeral
        g.setFont(DIGIT_FONT);
        String s = String.valueOf(digit);
        g.setColor(new Color(0, 0, 0, 175));
        g.drawString(s, x + 8, y + 16);
        g.setColor(digit == 7 ? GOLD_COLOR : Color.WHITE);
        g.drawString(s, x + 7, y + 15);
    }

    private void drawPseudoWaveEffect(Graphics2D g, int phaseTicks) {
        int r = 10 + phaseTicks * 5;
        g.setColor(new Color(255, 224, 66, Math.max(40, 220 - phaseTicks * 12)));
        g.setStroke(new BasicStroke(2f));
        g.drawOval(56 - r, 52 - r, r * 2, r * 2);
        g.setStroke(new BasicStroke(1f));
    }

    private void drawBubbleSurgeOverlay(Graphics2D g, int phaseTicks) {
        for (int i = 0; i < 20; i++) {
            int bx = 12 + ((i * 17 + phaseTicks * 2) % 86);
            int by = 96 - ((phaseTicks * 3 + i * 9) % 84);
            int r = 4 + (i % 4) * 2;
            g.setColor(new Color(186, 230, 253, 180));
            g.fillOval(bx, by, r, r);
            g.setColor(Color.WHITE);
            g.drawOval(bx, by, r, r);
        }
    }

    private void drawFishSchoolOverlay(Graphics2D g, int phaseTicks) {
        int baseX = 108 - (phaseTicks * 4);
        int[][] offsets = {
                {0, 22}, {12, 30}, {6, 42}, {20, 26}, {26, 38},
                {14, 54}, {32, 46}, {8, 66}, {24, 62}, {38, 32}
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
                g.setColor(pixel == 1 ? body : (pixel == 2 ? Color.WHITE : Color.BLACK));
                g.fillRect(x + col, y + row, 1, 1);
            }
        }
    }

    private void drawSpReachFrame(Graphics2D g, long tick) {
        Color pulse = ((tick / 3) % 2 == 0) ? GOLD_COLOR : new Color(0xF9, 0x73, 0x16);
        g.setColor(pulse);
        g.setStroke(new BasicStroke(2f));
        g.drawRoundRect(REEL_VIEW_X - 3, REEL_VIEW_Y - 3, REEL_VIEW_W + 6, REEL_VIEW_H + 6, 7, 7);
        g.setStroke(new BasicStroke(1f));
    }

    private void drawPushButtonGraphic(Graphics2D g, long tick) {
        ButtonAction b = ButtonAction.PUSH_BUTTON;
        boolean flash = (tick / 3) % 2 == 0;
        int expand = (int) (tick % 7);

        // Expanding golden shockwave ring
        g.setColor(new Color(255, 224, 66, Math.max(35, 210 - expand * 28)));
        g.drawRoundRect(b.x - expand, b.y - expand, b.width + expand * 2, b.height + expand * 2, 10, 10);

        // Glowing crimson button dome (crisp label is rendered by TextDisplay above)
        g.setColor(flash ? new Color(0xEF, 0x44, 0x44, 235) : new Color(0xDC, 0x26, 0x26, 225));
        g.fillRoundRect(b.x, b.y, b.width, b.height, 8, 8);
        g.setColor(flash ? GOLD_COLOR : Color.WHITE);
        g.setStroke(new BasicStroke(1.5f));
        g.drawRoundRect(b.x, b.y, b.width, b.height, 8, 8);
        g.setStroke(new BasicStroke(1f));
    }

    private void drawJackpotSparkles(Graphics2D g, long tick) {
        for (int i = 0; i < 12; i++) {
            int sx = 12 + ((i * 23 + (int) (tick * 3)) % 88);
            int sy = 14 + ((i * 19 + (int) (tick * 2)) % 84);
            g.setColor(((tick + i) % 2 == 0) ? GOLD_COLOR : Color.WHITE);
            g.fillRect(sx, sy, 2, 2);
        }
    }

    private void drawPearlReserves(Graphics2D g, PachinkoState st, long tick) {
        drawPearlGroup(g, st.hesoReserves, 20, 92, tick);
        drawPearlGroup(g, st.denchuReserves, 70, 92, tick);
    }

    private void drawPearlGroup(Graphics2D g, List<PachinkoStaging.ReserveEntry> list, int startX, int y, long tick) {
        for (int i = 0; i < PachinkoSpec.MAX_RESERVES; i++) {
            int px = startX + i * 6;
            if (i < list.size()) {
                PachinkoStaging.ReserveColor c = list.get(i).color();
                Color fill = reserveColorToAwt(c, tick);
                if (c.isHot()) {
                    g.setColor(new Color(255, 255, 180, 170));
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

    private void drawLaneIndicatorLed(Graphics2D g, PachinkoState st, long tick) {
        // 3 compact LED bars at bottom-right strip showing L / C / R lane & shooting pulse
        int x = 113;
        int y = 102;
        PachinkoState.ShootLane[] lanes = {
                PachinkoState.ShootLane.LEFT,
                PachinkoState.ShootLane.CENTER,
                PachinkoState.ShootLane.RIGHT
        };
        Color[] activeColors = {
                new Color(0x38, 0xBD, 0xF8),
                new Color(0xFA, 0xCC, 0x15),
                new Color(0xEF, 0x44, 0x44)
        };
        for (int i = 0; i < 3; i++) {
            boolean active = st.shootLane == lanes[i];
            g.setColor(active ? activeColors[i] : new Color(0x1E, 0x29, 0x3B));
            g.fillRect(x + i * 4, y, 3, 14);
        }
        // Shooting lamp
        boolean shootOn = st.shooting && (tick / 2) % 2 == 0;
        g.setColor(shootOn ? new Color(0x4A, 0xDE, 0x80) : new Color(0x33, 0x41, 0x55));
        g.fillOval(x + 3, y + 17, 6, 6);
    }

    private void drawNailsAndPockets(Graphics2D g, PachinkoEngine.RenderSnapshot snap) {
        // Fine 2px brass nails matching ~55cm real scale
        for (PachinkoBallAnimator.Nail nail : PachinkoBallAnimator.nails()) {
            int nx = (int) Math.round(nail.x());
            int ny = (int) Math.round(nail.y());
            g.setColor(NAIL_OUTER);
            g.fillRect(nx - 1, ny - 1, 2, 2);
            g.setColor(NAIL_INNER);
            g.fillRect(nx - 1, ny - 1, 1, 1);
        }

        drawPocket(g, PachinkoBallAnimator.HESO_POCKET, HESO_FILL, true);
        drawPocket(g, PachinkoBallAnimator.DENCHU_POCKET,
                snap.denchuOpen() ? DENCHU_OPEN : DENCHU_CLOSED, snap.denchuOpen());
        drawPocket(g, PachinkoBallAnimator.ATTACKER_POCKET,
                snap.attackerOpen() ? ATTACKER_OPEN : ATTACKER_CLOSED, snap.attackerOpen());
    }

    private void drawPocket(Graphics2D g, PachinkoBallAnimator.PocketRect rect, Color fill, boolean highlight) {
        g.setColor(fill);
        g.fillRect((int) rect.x(), (int) rect.y(), (int) rect.width(), (int) rect.height());
        g.setColor(highlight ? Color.WHITE : WALL_COLOR);
        g.drawRect((int) rect.x(), (int) rect.y(), (int) rect.width(), (int) rect.height());
    }
}
