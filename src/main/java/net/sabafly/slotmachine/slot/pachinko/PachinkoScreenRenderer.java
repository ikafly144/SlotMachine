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
 * Full-height 128x128 (~55cm real-scale) Wither Subjugation pachinko map renderer.
 * Draws Nether/Wither backdrops, 3-row scrolling symbol reels, pixel-art Wither boss & attacks,
 * pearl reserves, visibly setting-adjusted nails (1-6), and front-glass silver balls.
 * Crisp text callouts and 3D weapons/skulls/totem/nether-star are rendered via VirtualOverlayDisplay.
 */
public class PachinkoScreenRenderer implements SlotMachineRenderer {

    private static final Color BG_FRAME = new Color(0x0D, 0x0B, 0x14);
    private static final Color ARCH_COLOR = new Color(0xD4, 0xA0, 0x32);
    private static final Color WALL_COLOR = new Color(0x94, 0xA3, 0xB8, 155);
    private static final Color NAIL_OUTER = new Color(0xC8, 0x9F, 0x30, 200);
    private static final Color NAIL_INNER = new Color(0xFF, 0xFA, 0xD0, 235);
    private static final Color INOCHI_OUTER = new Color(0xF5, 0x9E, 0x0B, 240);
    private static final Color INOCHI_INNER = new Color(0xFF, 0xFF, 0xE0, 255);

    private static final Color HESO_FILL = new Color(0xE1, 0x1D, 0x48, 185);
    private static final Color DENCHU_CLOSED = new Color(0x33, 0x41, 0x55, 150);
    private static final Color DENCHU_OPEN = new Color(0xA8, 0x55, 0xF7, 230);
    private static final Color ATTACKER_CLOSED = new Color(0x3F, 0x3F, 0x46, 150);
    private static final Color ATTACKER_OPEN = new Color(0xF5, 0x9E, 0x0B, 240);

    private static final Color BALL_SHADOW = new Color(0x1E, 0x29, 0x3B);
    private static final Color BALL_BODY = new Color(0xE2, 0xE8, 0xF0);
    private static final Color BALL_SHINE = Color.WHITE;
    private static final Color GOLD_COLOR = new Color(0xFF, 0xE0, 0x42);
    private static final Color DEBUG_TEXT = new Color(0xFF, 0x00, 0xFF);

    private static final Font DIGIT_FONT = new Font(Font.SANS_SERIF, Font.BOLD, 16);
    private static final Font TINY_FONT = new Font(Font.SANS_SERIF, Font.BOLD, 7);

    private static final int REEL_VIEW_X = 16;
    private static final int REEL_VIEW_Y = 18;
    private static final int REEL_VIEW_W = 80;
    private static final int REEL_VIEW_H = 68;
    private static final int TILE_W = 24;
    private static final int TILE_H = 20;
    private static final int TILE_PITCH_Y = 22;
    private static final int COL_GAP_X = 4;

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

        Area frameArea = new Area(new Rectangle2D.Double(0, 0, 128, 128));
        frameArea.subtract(new Area(PLAYFIELD_CLIP));
        g.setColor(BG_FRAME);
        g.fill(frameArea);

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

        g.setColor(WALL_COLOR);
        g.setStroke(new BasicStroke(1f));
        g.drawLine((int) PachinkoBallAnimator.SHOOTER_WALL_X, (int) PachinkoBallAnimator.SHOOTER_WALL_TOP_Y,
                (int) PachinkoBallAnimator.SHOOTER_WALL_X, PachinkoBallAnimator.FIELD_BOTTOM - 4);

        g.setColor(new Color(0x09, 0x09, 0x0E));
        g.fillRect(PachinkoBallAnimator.FIELD_LEFT + 1, PachinkoBallAnimator.FIELD_BOTTOM - 3,
                PachinkoBallAnimator.FIELD_RIGHT - PachinkoBallAnimator.FIELD_LEFT - 2, 3);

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

        // 1. Full-screen Wither Subjugation LCD behind the glass
        Shape prevClip = g.getClip();
        g.setClip(PLAYFIELD_CLIP);
        drawWitherLcd(g, st, tick);
        g.setClip(prevClip);

        // 2. Cabinet bezel, arch border, shooter rail, right-side utility buttons
        g.drawImage(STATIC_OVERLAY, 0, 0, null);

        // 3. Shoot lane indicator LEDs on lower-right side strip
        drawLaneIndicatorLed(g, st, tick);

        // 4. Setting-adjusted nails (visibly wider on higher settings!) & pockets
        drawNailsAndPockets(g, snap);

        // 5. Front-glass 2-3px silver pachinko balls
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
            String debugText = "t:" + tick + " set:" + snap.settingId()
                    + "\nmode:" + st.mode + " st:" + st.stRemaining
                    + "\nph:" + st.phase + " lane:" + st.shootLane
                    + "\nwpn:" + st.currentWeapon.name()
                    + "\nres:" + st.hesoReserves.size() + "/" + st.denchuReserves.size()
                    + "\nc:" + st.coin + " tr:" + st.tray;
            canvas.drawText(0, 0, debugText, DEBUG_TEXT);
            if (lastClickX >= 0 && lastClickY >= 0) {
                canvas.drawRect(lastClickX, lastClickY, 1, 1, DEBUG_TEXT);
            }
        }

        return canvas.toMapBytes();
    }

    private void drawWitherLcd(Graphics2D g, PachinkoState st, long tick) {
        int left = PachinkoBallAnimator.FIELD_LEFT;
        int top = PachinkoBallAnimator.FIELD_TOP;
        int w = PachinkoBallAnimator.FIELD_RIGHT - left;
        int h = PachinkoBallAnimator.FIELD_BOTTOM - top;

        // Dynamic Nether / Wither battle sky gradient
        Color topColor;
        Color bottomColor;
        boolean isJackpot = st.phase == PachinkoState.Phase.JACKPOT_INTRO
                || st.phase == PachinkoState.Phase.JACKPOT_ROUND
                || st.phase == PachinkoState.Phase.JACKPOT_END;
        boolean isBattle = st.phase == PachinkoState.Phase.WITHER_SUMMON
                || st.phase == PachinkoState.Phase.BATTLE_EQUIP
                || st.phase == PachinkoState.Phase.BATTLE_CLASH
                || st.phase == PachinkoState.Phase.PUSH_CHANCE;

        if (isJackpot) {
            float hue = ((tick * 10) % 360) / 360f;
            topColor = Color.getHSBColor(hue, 0.78f, 0.72f);
            bottomColor = new Color(0x92, 0x40, 0x0E);
        } else if (st.phase == PachinkoState.Phase.REVIVAL) {
            topColor = new Color(0x06, 0x5F, 0x46);
            bottomColor = new Color(0xD9, 0x77, 0x06);
        } else if (st.phase == PachinkoState.Phase.BATTLE_DEFEAT) {
            topColor = new Color(0x45, 0x0A, 0x0A);
            bottomColor = new Color(0x18, 0x04, 0x04);
        } else if (isBattle) {
            topColor = new Color(0x12, 0x06, 0x1E);
            bottomColor = new Color(0x3B, 0x07, 0x64);
        } else if (st.phase == PachinkoState.Phase.SKULL_COLLECT) {
            topColor = new Color(0x1E, 0x1B, 0x4B);
            bottomColor = new Color(0x0F, 0x76, 0x6E);
        } else if (st.mode == PachinkoState.Mode.ST) {
            topColor = new Color(0x3B, 0x07, 0x64);
            bottomColor = new Color(0x99, 0x1B, 0x1B);
        } else {
            // Nether Fortress exploration backdrop
            topColor = new Color(0x22, 0x09, 0x10);
            bottomColor = new Color(0x6D, 0x1D, 0x16);
        }

        g.setPaint(new GradientPaint(left, top, topColor, left, top + h, bottomColor));
        g.fillRect(left, top, w, h);

        // Beacon light pillar during jackpot
        if (isJackpot) {
            g.setColor(new Color(255, 250, 200, 120));
            g.fillRect(48, top, 16, h);
            g.setColor(new Color(255, 255, 255, 170));
            g.fillRect(52, top, 8, h);
        }

        // Nether fortress bridge & pillar silhouettes at bottom
        g.setColor(new Color(0x1B, 0x0B, 0x12, 165));
        g.fillRect(left, 110, w, 14);
        g.fillRect(18, 96, 7, 24);
        g.fillRect(82, 96, 7, 24);

        // Rising embers / soul particles
        Color emberColor = (st.phase == PachinkoState.Phase.SKULL_COLLECT || isBattle)
                ? new Color(168, 85, 247, 150)
                : new Color(251, 146, 60, 150);
        g.setColor(emberColor);
        for (int i = 0; i < 12; i++) {
            int ex = left + 10 + ((i * 19 + 5) % (w - 18));
            int ey = top + h - 6 - (int) ((tick * (1 + (i % 2)) + i * 13) % (h - 10));
            g.fillRect(ex, ey, 2, 2);
        }

        // 3-Row x 3-Column Scrolling Reels
        drawScrollingThreeRowReels(g, st, tick);

        // Battle & special visual overlays
        switch (st.phase) {
            case SKULL_COLLECT -> drawSkullCollectAura(g, st.phaseTicks);
            case WITHER_SUMMON -> drawWitherBossSprite(g, 56, 36 - Math.min(8, st.phaseTicks / 2), false, tick);
            case BATTLE_EQUIP -> drawWitherBossSprite(g, 56, 30, false, tick);
            case BATTLE_CLASH -> {
                boolean armor = st.currentWitherAttack == PachinkoStaging.WitherAttack.WITHER_ARMOR;
                int shake = st.currentWitherAttack == PachinkoStaging.WitherAttack.CHARGE
                        ? ((tick % 2 == 0) ? -3 : 3) : 0;
                drawWitherBossSprite(g, 56 + shake, 30, armor, tick);
                drawWitherAttackEffect(g, st.currentWitherAttack, st.phaseTicks);
                if (st.allyJoined && st.currentAlly != PachinkoStaging.AllyType.NONE) {
                    drawAllyFlash(g, st.currentAlly, tick);
                }
            }
            case PUSH_CHANCE -> {
                drawWitherBossSprite(g, 56, 28, st.currentWitherAttack == PachinkoStaging.WitherAttack.WITHER_ARMOR, tick);
                drawPushButtonGraphic(g, tick);
            }
            case BATTLE_DEFEAT -> {
                // Classic Minecraft YOU DIED red death tint
                g.setColor(new Color(140, 10, 10, 145));
                g.fillRect(left, top, w, h);
            }
            case REVIVAL -> drawTotemRevivalRays(g, st.phaseTicks);
            case JACKPOT_INTRO, JACKPOT_ROUND, JACKPOT_END -> drawJackpotSparkles(g, tick);
            default -> {
            }
        }

        // Pearl reserve row above Heso
        drawPearlReserves(g, st, tick);

        if (st.pushFlashTicks > 0) {
            int alpha = Math.min(220, st.pushFlashTicks * 26);
            g.setColor(new Color(255, 245, 190, alpha));
            g.fillRect(left, top, w, h);
        }
    }

    private void drawScrollingThreeRowReels(Graphics2D g, PachinkoState st, long tick) {
        g.setColor(new Color(12, 6, 18, 135));
        g.fillRoundRect(REEL_VIEW_X - 2, REEL_VIEW_Y - 2, REEL_VIEW_W + 4, REEL_VIEW_H + 4, 6, 6);

        boolean hotLine = st.phase == PachinkoState.Phase.BATTLE_CLASH
                || st.phase == PachinkoState.Phase.PUSH_CHANCE
                || st.phase == PachinkoState.Phase.REVIVAL
                || st.phase == PachinkoState.Phase.JACKPOT_INTRO
                || st.phase == PachinkoState.Phase.JACKPOT_ROUND;
        int centerRowY = REEL_VIEW_Y + (REEL_VIEW_H - TILE_H) / 2;
        g.setColor(hotLine
                ? new Color(255, 215, 64, ((tick / 2) % 2 == 0) ? 95 : 55)
                : new Color(168, 85, 247, 48));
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

            for (int rowDelta = -2; rowDelta <= 2; rowDelta++) {
                int idx = Math.floorMod(baseIndex + rowDelta, 9);
                int digit = idx + 1;
                int tileY = (int) Math.round(centerRowY + (rowDelta - frac) * TILE_PITCH_Y);
                if (tileY + TILE_H < REEL_VIEW_Y || tileY > REEL_VIEW_Y + REEL_VIEW_H) {
                    continue;
                }
                boolean isCenter = (rowDelta == 0 && st.reelStopped[col]);
                drawNetherSymbolTile(g, colX, tileY, digit, isCenter, jackpot);
            }
        }

        // Top & bottom depth vignette
        g.setPaint(new GradientPaint(0, REEL_VIEW_Y, new Color(12, 4, 18, 175),
                0, REEL_VIEW_Y + 12, new Color(12, 4, 18, 0)));
        g.fillRect(REEL_VIEW_X, REEL_VIEW_Y, REEL_VIEW_W, 12);
        g.setPaint(new GradientPaint(0, REEL_VIEW_Y + REEL_VIEW_H - 12, new Color(12, 4, 18, 0),
                0, REEL_VIEW_Y + REEL_VIEW_H, new Color(12, 4, 18, 175)));
        g.fillRect(REEL_VIEW_X, REEL_VIEW_Y + REEL_VIEW_H - 12, REEL_VIEW_W, 12);

        g.setClip(oldClip);

        g.setColor(hotLine ? GOLD_COLOR : new Color(0xA8, 0x55, 0xF7, 165));
        g.drawRoundRect(REEL_VIEW_X - 2, REEL_VIEW_Y - 2, REEL_VIEW_W + 4, REEL_VIEW_H + 4, 6, 6);
    }

    private void drawNetherSymbolTile(Graphics2D g, int x, int y, int digit, boolean isCenter, boolean jackpot) {
        Color bg;
        Color border;
        if (digit == 7 || (jackpot && isCenter)) {
            bg = new Color(0xB4, 0x53, 0x09); // Nether Star gold
            border = GOLD_COLOR;
        } else if (digit % 2 == 1) {
            bg = new Color(0x99, 0x1B, 0x1B); // Odd: Blaze crimson
            border = new Color(0xFB, 0x92, 0x3C);
        } else {
            bg = new Color(0x1E, 0x3A, 0x5F); // Even: Soul fire blue
            border = new Color(0x38, 0xBD, 0xF8);
        }

        if (!isCenter) {
            bg = new Color(bg.getRed(), bg.getGreen(), bg.getBlue(), 195);
        }

        g.setColor(bg);
        g.fillRoundRect(x, y, TILE_W, TILE_H, 4, 4);
        g.setColor(border);
        g.drawRoundRect(x, y, TILE_W - 1, TILE_H - 1, 4, 4);

        g.setColor(new Color(255, 255, 255, 45));
        g.drawLine(x + 3, y + 2, x + TILE_W - 4, y + 2);

        g.setFont(DIGIT_FONT);
        String s = String.valueOf(digit);
        g.setColor(new Color(0, 0, 0, 185));
        g.drawString(s, x + 8, y + 16);
        g.setColor(digit == 7 ? GOLD_COLOR : Color.WHITE);
        g.drawString(s, x + 7, y + 15);
    }

    private void drawWitherBossSprite(Graphics2D g, int cx, int cy, boolean armor, long tick) {
        // Wither armor cyan glow
        if (armor) {
            g.setColor(new Color(56, 189, 248, ((tick / 2) % 2 == 0) ? 140 : 85));
            g.fillOval(cx - 19, cy - 10, 38, 28);
        }
        // Ribcage / spine body
        g.setColor(new Color(0x18, 0x18, 0x1B));
        g.fillRect(cx - 12, cy - 2, 24, 4);
        g.fillRect(cx - 3, cy + 2, 6, 14);
        g.setColor(new Color(0x3F, 0x3F, 0x46));
        g.fillRect(cx - 7, cy + 4, 14, 2);
        g.fillRect(cx - 6, cy + 8, 12, 2);
        g.fillRect(cx - 4, cy + 12, 8, 2);

        // 3 Wither heads (center large, left & right smaller)
        drawWitherHead(g, cx - 5, cy - 10, 10, 9);
        drawWitherHead(g, cx - 16, cy - 7, 8, 7);
        drawWitherHead(g, cx + 8, cy - 7, 8, 7);
    }

    private void drawWitherHead(Graphics2D g, int x, int y, int w, int h) {
        g.setColor(new Color(0x27, 0x27, 0x2A));
        g.fillRect(x, y, w, h);
        g.setColor(new Color(0x52, 0x52, 0x5B));
        g.drawRect(x, y, w - 1, h - 1);
        // Glowing white eyes
        g.setColor(Color.WHITE);
        g.fillRect(x + 2, y + 3, 2, 2);
        g.fillRect(x + w - 4, y + 3, 2, 2);
    }

    private void drawWitherAttackEffect(Graphics2D g, PachinkoStaging.WitherAttack attack, int phaseTicks) {
        int y = 40 + (phaseTicks * 2) % 44;
        if (attack == PachinkoStaging.WitherAttack.BLUE_SKULL) {
            g.setColor(new Color(56, 189, 248, 210));
            g.fillOval(48, y, 16, 16);
            g.setColor(Color.WHITE);
            g.drawOval(48, y, 16, 16);
        } else if (attack == PachinkoStaging.WitherAttack.BLACK_SKULL) {
            g.setColor(new Color(30, 30, 36, 220));
            g.fillOval(34, y, 10, 10);
            g.fillOval(68, y - 6, 10, 10);
            g.setColor(new Color(168, 85, 247));
            g.drawOval(34, y, 10, 10);
            g.drawOval(68, y - 6, 10, 10);
        }
    }

    private void drawAllyFlash(Graphics2D g, PachinkoStaging.AllyType ally, long tick) {
        Color aura = switch (ally) {
            case AXOLOTL -> new Color(0xF4, 0x72, 0xB6, 170);
            case BEES -> new Color(0xFA, 0xCC, 0x15, 170);
            case WOLF -> new Color(0xE2, 0xE8, 0xF0, 170);
            case IRON_GOLEM -> new Color(0xEF, 0x44, 0x44, 185);
            case PLAYER -> Color.getHSBColor(((tick * 24) % 360) / 360f, 0.9f, 1.0f);
            default -> new Color(0, 0, 0, 0);
        };
        g.setColor(aura);
        g.setStroke(new BasicStroke(2f));
        g.drawRoundRect(REEL_VIEW_X - 3, REEL_VIEW_Y - 3, REEL_VIEW_W + 6, REEL_VIEW_H + 6, 7, 7);
        g.setStroke(new BasicStroke(1f));
    }

    private void drawSkullCollectAura(Graphics2D g, int phaseTicks) {
        int r = 10 + phaseTicks * 5;
        g.setColor(new Color(45, 212, 191, Math.max(40, 220 - phaseTicks * 12)));
        g.setStroke(new BasicStroke(2f));
        g.drawOval(56 - r, 52 - r, r * 2, r * 2);
        g.setStroke(new BasicStroke(1f));
    }

    private void drawTotemRevivalRays(Graphics2D g, int phaseTicks) {
        int r = 8 + phaseTicks * 3;
        g.setColor(new Color(250, 204, 21, 180));
        g.setStroke(new BasicStroke(2f));
        g.drawOval(56 - r, 52 - r, r * 2, r * 2);
        g.setColor(new Color(74, 222, 128, 170));
        g.drawOval(56 - r / 2, 52 - r / 2, r, r);
        g.setStroke(new BasicStroke(1f));
    }

    private void drawPushButtonGraphic(Graphics2D g, long tick) {
        ButtonAction b = ButtonAction.PUSH_BUTTON;
        boolean flash = (tick / 3) % 2 == 0;
        int expand = (int) (tick % 7);

        g.setColor(new Color(255, 224, 66, Math.max(35, 210 - expand * 28)));
        g.drawRoundRect(b.x - expand, b.y - expand, b.width + expand * 2, b.height + expand * 2, 10, 10);

        g.setColor(flash ? new Color(0xEF, 0x44, 0x44, 235) : new Color(0xDC, 0x26, 0x26, 225));
        g.fillRoundRect(b.x, b.y, b.width, b.height, 8, 8);
        g.setColor(flash ? GOLD_COLOR : Color.WHITE);
        g.setStroke(new BasicStroke(1.5f));
        g.drawRoundRect(b.x, b.y, b.width, b.height, 8, 8);
        g.setStroke(new BasicStroke(1f));
    }

    private void drawJackpotSparkles(Graphics2D g, long tick) {
        for (int i = 0; i < 14; i++) {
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
                    g.setColor(new Color(255, 255, 180, 175));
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
        boolean shootOn = st.shooting && (tick / 2) % 2 == 0;
        g.setColor(shootOn ? new Color(0x4A, 0xDE, 0x80) : new Color(0x33, 0x41, 0x55));
        g.fillOval(x + 3, y + 17, 6, 6);
    }

    private void drawNailsAndPockets(Graphics2D g, PachinkoEngine.RenderSnapshot snap) {
        // Draw setting-adjusted nails; Inochi-kugi (Heso gate pair) are slightly brighter so nail reading is intuitive
        for (PachinkoBallAnimator.Nail nail : PachinkoBallAnimator.nailsForSetting(snap.settingId())) {
            int nx = (int) Math.round(nail.x());
            int ny = (int) Math.round(nail.y());
            if (nail.isInochi()) {
                g.setColor(INOCHI_OUTER);
                g.fillOval(nx - 1, ny - 1, 3, 3);
                g.setColor(INOCHI_INNER);
                g.fillRect(nx, ny, 1, 1);
            } else {
                g.setColor(NAIL_OUTER);
                g.fillRect(nx - 1, ny - 1, 2, 2);
                g.setColor(NAIL_INNER);
                g.fillRect(nx - 1, ny - 1, 1, 1);
            }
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
