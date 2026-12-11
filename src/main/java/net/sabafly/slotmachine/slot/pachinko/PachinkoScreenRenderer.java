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
import java.awt.Polygon;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.geom.Area;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.util.List;

/**
 * Modern P-machine 128x128 Wither Subjugation pachinko map renderer.
 * - Sleek chamfered black/purple metallic modern pachinko cabinet frame with reactive LED sidebars & Wither crest
 * - Backgroundless bold outlined colored digits (3x3, 3 paylines)
 * - Compact corner mini-reels during story phases, Wither boss bar & 10-heart HP HUD
 * - Dramatic CUT_IN and pitch-black BLACKOUT (プチュン) animations
 * - Solid gap-free digesting reserve pearl highlighted at bottom-center.
 */
public class PachinkoScreenRenderer implements SlotMachineRenderer {

    private static final Color BG_FRAME = new Color(0x0B, 0x09, 0x12);
    private static final Color FRAME_BEVEL = new Color(0x2E, 0x1A, 0x47);
    private static final Color FRAME_EDGE = new Color(0xA8, 0x55, 0xF7);
    private static final Color WALL_COLOR = new Color(0x94, 0xA3, 0xB8, 150);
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

    private static final Font DIGIT_FONT = new Font(Font.SANS_SERIF, Font.BOLD, 18);
    private static final Font MINI_DIGIT_FONT = new Font(Font.SANS_SERIF, Font.BOLD, 8);
    private static final Font TINY_FONT = new Font(Font.SANS_SERIF, Font.BOLD, 7);

    private static final int REEL_VIEW_X = 16;
    private static final int REEL_VIEW_Y = 18;
    private static final int REEL_VIEW_W = 80;
    private static final int REEL_VIEW_H = 66;
    private static final int COL_WIDTH = 24;
    private static final int COL_GAP_X = 4;
    private static final int ROW_PITCH_Y = 21;

    private static final Shape PLAYFIELD_CLIP = buildModernPlayfieldClip();
    private static final BufferedImage STATIC_OVERLAY = buildStaticOverlay();

    public enum ButtonAction {
        PUSH_BUTTON(34, 58, 44, 22),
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

    /**
     * Sleek chamfered wide-LCD modern pachinko playfield aperture (no old circular arch!).
     */
    private static Shape buildModernPlayfieldClip() {
        int[] xs = {14, 98, 109, 109, 102, 10, 3, 3};
        int[] ys = {8, 8, 19, 117, 123, 123, 117, 19};
        return new Polygon(xs, ys, xs.length);
    }

    private static BufferedImage buildStaticOverlay() {
        BufferedImage img = new BufferedImage(128, 128, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_OFF);

        // Dark obsidian metallic outer cabinet housing
        Area frameArea = new Area(new Rectangle2D.Double(0, 0, 128, 128));
        frameArea.subtract(new Area(PLAYFIELD_CLIP));
        g.setColor(BG_FRAME);
        g.fill(frameArea);

        // Angular metallic purple bevel border around modern wide LCD
        g.setColor(FRAME_BEVEL);
        g.setStroke(new BasicStroke(3f));
        g.draw(PLAYFIELD_CLIP);
        g.setColor(FRAME_EDGE);
        g.setStroke(new BasicStroke(1f));
        g.draw(PLAYFIELD_CLIP);

        // Top modern Wither Crest emblem (x=36..76, y=1..8)
        g.setColor(new Color(0x1E, 0x10, 0x30));
        g.fillPolygon(new int[]{34, 78, 72, 40}, new int[]{1, 1, 8, 8}, 4);
        g.setColor(new Color(0xC0, 0x84, 0xFC));
        g.drawPolygon(new int[]{34, 78, 72, 40}, new int[]{1, 1, 8, 8}, 4);
        // 3 Wither crest glowing eyes
        g.setColor(Color.WHITE);
        g.fillRect(45, 3, 3, 2);
        g.fillRect(54, 3, 4, 2);
        g.fillRect(64, 3, 3, 2);

        // Shooter rail inner guide
        g.setColor(WALL_COLOR);
        g.setStroke(new BasicStroke(1f));
        g.drawLine((int) PachinkoBallAnimator.SHOOTER_WALL_X, (int) PachinkoBallAnimator.SHOOTER_WALL_TOP_Y,
                (int) PachinkoBallAnimator.SHOOTER_WALL_X, PachinkoBallAnimator.FIELD_BOTTOM - 4);

        // Out-hole drain strip at bottom
        g.setColor(new Color(0x09, 0x09, 0x0E));
        g.fillRect(12, PachinkoBallAnimator.FIELD_BOTTOM - 3, 88, 3);

        // Right-side utility buttons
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

        // 2. Modern P-machine bezel, Wither crest, right-side utility buttons
        g.drawImage(STATIC_OVERLAY, 0, 0, null);

        // 3. Reactive LED sidebars on left/right frame bevels
        drawReactiveLedSidebars(g, st, tick);

        // 4. Shoot lane indicator LEDs on lower-right side strip
        drawLaneIndicatorLed(g, st, tick);

        // 5. Setting-adjusted nails & pockets (hidden during silent blackout!)
        if (st.phase != PachinkoState.Phase.BLACKOUT || st.phaseTicks >= 38) {
            drawNailsAndPockets(g, snap);
        }

        // 6. Front-glass 2-3px silver pachinko balls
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
                    + "\nph:" + st.phase + " hp:" + st.playerHp + "/" + st.witherHp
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

    private void drawReactiveLedSidebars(Graphics2D g, PachinkoState st, long tick) {
        if (st.phase == PachinkoState.Phase.BLACKOUT && st.phaseTicks < 34) {
            return; // Pitch dark during blackout freeze!
        }

        Color led;
        if (st.leftShootWarningTicks > 0) {
            led = ((tick / 3) % 2 == 0) ? new Color(0xEF, 0x44, 0x44) : GOLD_COLOR;
        } else if (st.phase == PachinkoState.Phase.JACKPOT_INTRO
                || st.phase == PachinkoState.Phase.JACKPOT_ROUND
                || st.phase == PachinkoState.Phase.REVIVAL
                || (st.phase == PachinkoState.Phase.BLACKOUT && st.phaseTicks >= 34)) {
            led = Color.getHSBColor(((tick * 22) % 360) / 360f, 0.95f, 1.0f);
        } else if (st.phase == PachinkoState.Phase.CUT_IN) {
            led = cutInColorToAwt(st.currentCutIn, tick);
        } else if (st.isStoryBattlePhase()) {
            led = ((tick / 4) % 2 == 0) ? new Color(0xEF, 0x44, 0x44) : new Color(0xA8, 0x55, 0xF7);
        } else if (st.mode == PachinkoState.Mode.ST) {
            led = new Color(0xC0, 0x26, 0xD3);
        } else {
            led = new Color(0x7C, 0x3A, 0xED);
        }

        g.setColor(led);
        // Left & right angular side LED bars
        g.fillRect(1, 24, 2, 86);
        g.fillRect(109, 24, 2, 86);
        // Top corner accent LEDs
        g.fillRect(18, 4, 12, 2);
        g.fillRect(82, 4, 12, 2);
    }

    private void drawWitherLcd(Graphics2D g, PachinkoState st, long tick) {
        int left = PachinkoBallAnimator.FIELD_LEFT;
        int top = PachinkoBallAnimator.FIELD_TOP;
        int w = PachinkoBallAnimator.FIELD_RIGHT - left;
        int h = PachinkoBallAnimator.FIELD_BOTTOM - top;

        // Premium Blackout (プチュン) freeze takes over the whole screen!
        if (st.phase == PachinkoState.Phase.BLACKOUT) {
            g.setColor(Color.BLACK);
            g.fillRect(left, top, w, h);
            if (st.phaseTicks >= 32 && st.phaseTicks < 42) {
                // Glowing Wither eyes snap open in the pitch dark!
                g.setColor(Color.WHITE);
                g.fillRect(46, 48, 6, 4);
                g.fillRect(60, 48, 6, 4);
                g.setColor(new Color(0x38, 0xBD, 0xF8, 175));
                g.fillRect(28, 52, 5, 3);
                g.fillRect(36, 52, 5, 3);
                g.fillRect(72, 52, 5, 3);
                g.fillRect(80, 52, 5, 3);
            } else if (st.phaseTicks >= 42) {
                Color rainbow = Color.getHSBColor(((tick * 35) % 360) / 360f, 0.9f, 1.0f);
                g.setColor(rainbow);
                g.fillRect(left, top, w, h);
            }
            return;
        }

        boolean isJackpot = st.phase == PachinkoState.Phase.JACKPOT_INTRO
                || st.phase == PachinkoState.Phase.JACKPOT_ROUND
                || st.phase == PachinkoState.Phase.JACKPOT_END;
        boolean isStory = st.isStoryBattlePhase();

        Color topColor;
        Color bottomColor;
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
        } else if (st.phase == PachinkoState.Phase.EQUIP_ACQUIRE) {
            topColor = new Color(0x2E, 0x16, 0x06);
            bottomColor = new Color(0x78, 0x35, 0x0F);
        } else if (isStory) {
            topColor = new Color(0x12, 0x06, 0x1E);
            bottomColor = new Color(0x3B, 0x07, 0x64);
        } else if (st.phase == PachinkoState.Phase.SKULL_COLLECT) {
            topColor = new Color(0x1E, 0x1B, 0x4B);
            bottomColor = new Color(0x0F, 0x76, 0x6E);
        } else if (st.mode == PachinkoState.Mode.ST) {
            topColor = new Color(0x3B, 0x07, 0x64);
            bottomColor = new Color(0x99, 0x1B, 0x1B);
        } else {
            topColor = new Color(0x22, 0x09, 0x10);
            bottomColor = new Color(0x6D, 0x1D, 0x16);
        }

        g.setPaint(new GradientPaint(left, top, topColor, left, top + h, bottomColor));
        g.fillRect(left, top, w, h);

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
        Color emberColor = (st.phase == PachinkoState.Phase.SKULL_COLLECT || isStory)
                ? new Color(168, 85, 247, 150)
                : new Color(251, 146, 60, 150);
        g.setColor(emberColor);
        for (int i = 0; i < 12; i++) {
            int ex = left + 10 + ((i * 19 + 5) % (w - 18));
            int ey = top + h - 6 - (int) ((tick * (1 + (i % 2)) + i * 13) % (h - 10));
            g.fillRect(ex, ey, 2, 2);
        }

        // Reels
        if (isStory) {
            drawCornerMiniReels(g, st, tick);
        } else {
            drawFullBackgroundlessReels(g, st, tick);
        }

        // Story / battle visuals & Minecraft HUD
        switch (st.phase) {
            case SKULL_COLLECT -> drawSkullCollectAura(g, st.phaseTicks);
            case EQUIP_ACQUIRE -> drawEquipAcquireRays(g, st.phaseTicks, tick);
            case WITHER_SUMMON -> {
                int wy = 48 - Math.min(8, st.phaseTicks / 4);
                drawWitherBossSprite(g, 56, wy, false, tick);
                drawWitherBossBar(g, st.witherHp, false);
                drawPlayerHeartsHud(g, st, tick);
            }
            case BATTLE_CLASH -> {
                boolean armor = st.currentWitherAttack == PachinkoStaging.WitherAttack.WITHER_ARMOR;
                int shake = st.currentWitherAttack == PachinkoStaging.WitherAttack.CHARGE
                        ? ((tick % 2 == 0) ? -3 : 3) : 0;
                drawWitherBossSprite(g, 56 + shake, 42, armor, tick);
                drawWitherAttackEffect(g, st.currentWitherAttack, st.phaseTicks);
                if (st.allyJoined && st.currentAlly != PachinkoStaging.AllyType.NONE) {
                    drawAllyFlash(g, st.currentAlly, tick);
                }
                drawWitherBossBar(g, st.witherHp, armor);
                drawPlayerHeartsHud(g, st, tick);
            }
            case CUT_IN -> {
                drawCutInOverlay(g, st.currentCutIn, st.phaseTicks, tick);
            }
            case PUSH_CHANCE -> {
                boolean armor = st.currentWitherAttack == PachinkoStaging.WitherAttack.WITHER_ARMOR;
                drawWitherBossSprite(g, 56, 36, armor, tick);
                drawWitherBossBar(g, st.witherHp, armor);
                drawPushButtonGraphic(g, tick);
                drawPlayerHeartsHud(g, st, tick);
            }
            case BATTLE_FINISHER -> {
                boolean directWin = st.currentSpinJackpot && !st.currentSpinRevival;
                boolean armor = st.currentWitherAttack == PachinkoStaging.WitherAttack.WITHER_ARMOR;
                int shake = ((tick % 2 == 0) ? -2 : 2);
                if (!directWin || st.witherHp > 0) {
                    drawWitherBossSprite(g, 56 + shake, 42, armor, tick);
                }
                drawFinisherEffect(g, st, directWin, tick);
                drawWitherBossBar(g, st.witherHp, armor);
                drawPlayerHeartsHud(g, st, tick);
            }
            case BATTLE_DEFEAT -> {
                g.setColor(new Color(140, 10, 10, 155));
                g.fillRect(left, top, w, h);
                drawPlayerHeartsHud(g, st, tick);
            }
            case REVIVAL -> {
                drawTotemRevivalRays(g, st.phaseTicks);
                drawPlayerHeartsHud(g, st, tick);
            }
            case JACKPOT_INTRO, JACKPOT_ROUND, JACKPOT_END -> drawJackpotSparkles(g, tick);
            default -> {
            }
        }

        // Red damage vignette
        if (st.damageFlashTicks > 0) {
            int alpha = Math.min(180, st.damageFlashTicks * 20);
            g.setColor(new Color(220, 20, 20, alpha));
            g.setStroke(new BasicStroke(4f));
            g.drawRect(left + 2, top + 2, w - 4, h - 4);
            g.setStroke(new BasicStroke(1f));
        }

        // Left-shoot warning pulsing crimson border
        if (st.leftShootWarningTicks > 0 && ((tick / 3) % 2 == 0)) {
            g.setColor(new Color(239, 68, 68, 175));
            g.setStroke(new BasicStroke(3f));
            g.drawRect(left + 3, top + 6, w - 6, h - 10);
            g.setStroke(new BasicStroke(1f));
        }

        // Pearl reserves (with gap-free bottom-center highlighted digesting pearl)
        drawPearlReserves(g, st, tick);

        if (st.pushFlashTicks > 0) {
            int alpha = Math.min(220, st.pushFlashTicks * 24);
            g.setColor(new Color(255, 245, 190, alpha));
            g.fillRect(left, top, w, h);
        }
    }

    private void drawCutInOverlay(Graphics2D g, PachinkoStaging.CutInColor cutIn, int phaseTicks, long tick) {
        Color band = cutInColorToAwt(cutIn, tick);
        // Full-width dramatic diagonal slash band
        int[] xs = {3, 109, 109, 3};
        int[] ys = {34, 24, 62, 72};
        g.setColor(new Color(band.getRed(), band.getGreen(), band.getBlue(), 225));
        g.fillPolygon(xs, ys, 4);

        g.setColor(Color.WHITE);
        g.setStroke(new BasicStroke(2f));
        g.drawLine(3, 34, 109, 24);
        g.drawLine(3, 72, 109, 62);

        // Speedlines streaking across the cut-in band
        g.setStroke(new BasicStroke(1f));
        for (int i = 0; i < 6; i++) {
            int ly = 32 + i * 6;
            int lx = ((phaseTicks * 9 + i * 17) % 80) + 6;
            g.setColor(new Color(255, 255, 255, 190));
            g.drawLine(lx, ly, lx + 24, ly - 2);
        }

        // Giant glowing Wither eyes piercing through the cut-in
        g.setColor(new Color(0x14, 0x0A, 0x1E, 230));
        g.fillRect(36, 40, 40, 16);
        g.setColor(Color.WHITE);
        g.fillRect(42, 45, 9, 5);
        g.fillRect(61, 45, 9, 5);
    }

    private static Color cutInColorToAwt(PachinkoStaging.CutInColor cutIn, long tick) {
        return switch (cutIn) {
            case BLUE -> new Color(0x25, 0x63, 0xEB);
            case RED -> new Color(0xDC, 0x26, 0x26);
            case GOLD -> new Color(0xEA, 0xB3, 0x08);
            case RAINBOW -> Color.getHSBColor(((tick * 28) % 360) / 360f, 0.95f, 1.0f);
        };
    }

    private void drawFullBackgroundlessReels(Graphics2D g, PachinkoState st, long tick) {
        int centerRowY = REEL_VIEW_Y + (REEL_VIEW_H - ROW_PITCH_Y) / 2;

        boolean showLineBeam = st.currentSpinReach
                || st.phase == PachinkoState.Phase.JACKPOT_INTRO
                || st.phase == PachinkoState.Phase.JACKPOT_ROUND
                || st.phase == PachinkoState.Phase.JACKPOT_END;
        if (showLineBeam && st.reelStopped[0] && st.reelStopped[2]) {
            drawPaylineBeams(g, st, centerRowY, tick);
        }

        Shape oldClip = g.getClip();
        Area reelClip = new Area(PLAYFIELD_CLIP);
        reelClip.intersect(new Area(new Rectangle2D.Double(REEL_VIEW_X - 2, REEL_VIEW_Y, REEL_VIEW_W + 4, REEL_VIEW_H)));
        g.setClip(reelClip);

        boolean jackpot = st.phase == PachinkoState.Phase.JACKPOT_INTRO
                || st.phase == PachinkoState.Phase.JACKPOT_ROUND
                || st.phase == PachinkoState.Phase.JACKPOT_END;

        for (int col = 0; col < 3; col++) {
            int colX = REEL_VIEW_X + col * (COL_WIDTH + COL_GAP_X);
            double offset = st.reelOffset[col];
            int baseIndex = (int) Math.floor(offset);
            double frac = offset - baseIndex;

            for (int rowDelta = -2; rowDelta <= 2; rowDelta++) {
                int stripIdx = Math.floorMod(baseIndex + rowDelta, 9);
                int digit = PachinkoStaging.digitAt(col, stripIdx);
                int drawY = (int) Math.round(centerRowY + (rowDelta - frac) * ROW_PITCH_Y);
                if (drawY + 20 < REEL_VIEW_Y || drawY > REEL_VIEW_Y + REEL_VIEW_H) {
                    continue;
                }
                boolean isMid = (rowDelta == 0);
                Color color = digitColor(digit, jackpot && isMid, isMid);
                drawOutlinedBoldDigit(g, DIGIT_FONT, String.valueOf(digit), colX + 6, drawY + 16, color);
            }
        }

        g.setClip(oldClip);
    }

    private void drawPaylineBeams(Graphics2D g, PachinkoState st, int centerRowY, long tick) {
        List<PachinkoStaging.PayLine> lines = PachinkoStaging.evaluateReachLines(
                (int) Math.floor(st.reelOffset[0]),
                (int) Math.floor(st.reelOffset[2])
        );
        if (lines.isEmpty()) return;

        int alpha = ((tick / 3) % 2 == 0) ? 165 : 95;
        g.setColor(st.doubleReach ? new Color(255, 224, 66, alpha) : new Color(250, 204, 21, alpha));
        g.setStroke(new BasicStroke(2f));

        int x0 = REEL_VIEW_X + 11;
        int x2 = REEL_VIEW_X + 2 * (COL_WIDTH + COL_GAP_X) + 11;
        int yTop = centerRowY - ROW_PITCH_Y + 10;
        int yMid = centerRowY + 10;
        int yBot = centerRowY + ROW_PITCH_Y + 10;

        for (PachinkoStaging.PayLine line : lines) {
            switch (line) {
                case CENTER -> g.drawLine(x0, yMid, x2, yMid);
                case DIAG_DOWN -> g.drawLine(x0, yTop, x2, yBot);
                case DIAG_UP -> g.drawLine(x0, yBot, x2, yTop);
            }
        }
        g.setStroke(new BasicStroke(1f));
    }

    private void drawCornerMiniReels(Graphics2D g, PachinkoState st, long tick) {
        int mx = 14;
        int my = 20;
        for (int col = 0; col < 3; col++) {
            int digit = st.displayDigits[col];
            Color c = digitColor(digit, false, true);
            drawOutlinedBoldDigit(g, MINI_DIGIT_FONT, String.valueOf(digit), mx + col * 8, my + 8, c);
        }
        if (st.currentSpinReach) {
            g.setColor(((tick / 4) % 2 == 0) ? GOLD_COLOR : new Color(0xC0, 0x84, 0xFC));
            g.fillRect(mx, my + 10, 22, 1);
        }
    }

    private static Color digitColor(int digit, boolean forceGold, boolean primaryRow) {
        Color base;
        if (forceGold || digit == 7) {
            base = GOLD_COLOR;
        } else if (digit == 3) {
            base = new Color(0xFF, 0x4D, 0x4D);
        } else if (digit % 2 == 1) {
            base = new Color(0xFB, 0x92, 0x3C);
        } else {
            base = new Color(0x7D, 0xD3, 0xFC);
        }
        return primaryRow ? base : new Color(base.getRed(), base.getGreen(), base.getBlue(), 195);
    }

    private static void drawOutlinedBoldDigit(Graphics2D g, Font font, String text, int x, int y, Color fill) {
        g.setFont(font);
        g.setColor(new Color(0x09, 0x05, 0x0E, 230));
        g.drawString(text, x - 1, y);
        g.drawString(text, x + 1, y);
        g.drawString(text, x, y - 1);
        g.drawString(text, x, y + 1);
        g.drawString(text, x + 1, y + 1);
        g.setColor(fill);
        g.drawString(text, x, y);
    }

    private void drawWitherBossBar(Graphics2D g, int witherHp, boolean armor) {
        int bx = 26;
        int by = 12;
        int bw = 60;
        int bh = 4;
        g.setColor(new Color(20, 10, 28, 210));
        g.fillRect(bx - 1, by - 1, bw + 2, bh + 2);
        int fillW = Math.max(0, Math.min(bw, (witherHp * bw) / PachinkoState.MAX_WITHER_HP));
        if (fillW > 0) {
            g.setColor(armor ? new Color(0x38, 0xBD, 0xF8) : new Color(0xC0, 0x26, 0xD3));
            g.fillRect(bx, by, fillW, bh);
            g.setColor(new Color(255, 255, 255, 95));
            g.fillRect(bx, by, fillW, 1);
        }
        g.setColor(armor ? new Color(0x7D, 0xD3, 0xFC) : new Color(0xE8, 0x79, 0xF9));
        g.drawRect(bx - 1, by - 1, bw + 1, bh + 1);
    }

    private void drawPlayerHeartsHud(Graphics2D g, PachinkoState st, long tick) {
        int startX = 26;
        int y = 81;
        boolean poisoned = st.witherEffectTicks > 0;
        boolean flashWhite = st.damageFlashTicks > 0 && (tick % 2 == 0);

        for (int i = 0; i < 10; i++) {
            int hx = startX + i * 6;
            int heartThreshold = (i + 1) * 2;
            boolean full = st.playerHp >= heartThreshold;
            boolean half = !full && st.playerHp == heartThreshold - 1;

            g.setColor(flashWhite ? Color.WHITE : new Color(0x18, 0x09, 0x10));
            g.fillRect(hx, y + 1, 5, 3);
            g.fillRect(hx + 1, y, 1, 1);
            g.fillRect(hx + 3, y, 1, 1);
            g.fillRect(hx + 1, y + 4, 3, 1);
            g.fillRect(hx + 2, y + 5, 1, 1);

            Color fillColor = poisoned
                    ? (((tick / 3) % 2 == 0) ? new Color(0x3B, 0x07, 0x64) : new Color(0x1F, 0x1B, 0x24))
                    : new Color(0xEF, 0x44, 0x44);

            if (full) {
                g.setColor(fillColor);
                g.fillRect(hx + 1, y + 1, 3, 3);
                g.fillRect(hx + 2, y + 4, 1, 1);
                g.setColor(poisoned ? new Color(0xA8, 0x55, 0xF7) : new Color(0xFC, 0xA5, 0xA5));
                g.fillRect(hx + 1, y + 1, 1, 1);
            } else if (half) {
                g.setColor(fillColor);
                g.fillRect(hx + 1, y + 1, 2, 3);
            } else {
                g.setColor(new Color(0x3F, 0x2A, 0x33));
                g.fillRect(hx + 1, y + 1, 3, 3);
            }
        }
    }

    private void drawWitherBossSprite(Graphics2D g, int cx, int cy, boolean armor, long tick) {
        if (armor) {
            g.setColor(new Color(56, 189, 248, ((tick / 2) % 2 == 0) ? 140 : 85));
            g.fillOval(cx - 21, cy - 11, 42, 30);
        }
        g.setColor(new Color(0x18, 0x18, 0x1B));
        g.fillRect(cx - 14, cy - 2, 28, 4);
        g.fillRect(cx - 3, cy + 2, 6, 15);
        g.setColor(new Color(0x3F, 0x3F, 0x46));
        g.fillRect(cx - 8, cy + 4, 16, 2);
        g.fillRect(cx - 6, cy + 8, 12, 2);
        g.fillRect(cx - 4, cy + 12, 8, 2);

        drawWitherHead(g, cx - 5, cy - 11, 10, 9);
        drawWitherHead(g, cx - 17, cy - 7, 8, 7);
        drawWitherHead(g, cx + 9, cy - 7, 8, 7);
    }

    private void drawWitherHead(Graphics2D g, int x, int y, int w, int h) {
        g.setColor(new Color(0x27, 0x27, 0x2A));
        g.fillRect(x, y, w, h);
        g.setColor(new Color(0x52, 0x52, 0x5B));
        g.drawRect(x, y, w - 1, h - 1);
        g.setColor(Color.WHITE);
        g.fillRect(x + 2, y + 3, 2, 2);
        g.fillRect(x + w - 4, y + 3, 2, 2);
    }

    private void drawEquipAcquireRays(Graphics2D g, int phaseTicks, long tick) {
        int r = 10 + (phaseTicks * 2) % 36;
        g.setColor(new Color(250, 204, 21, 175));
        g.setStroke(new BasicStroke(2f));
        g.drawOval(56 - r, 48 - r, r * 2, r * 2);
        g.setColor(new Color(255, 255, 220, ((tick / 2) % 2 == 0) ? 160 : 90));
        g.fillOval(44, 36, 24, 24);
        g.setStroke(new BasicStroke(1f));
    }

    private void drawWitherAttackEffect(Graphics2D g, PachinkoStaging.WitherAttack attack, int phaseTicks) {
        int y = 44 + (phaseTicks * 2) % 36;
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

    private void drawFinisherEffect(Graphics2D g, PachinkoState st, boolean directWin, long tick) {
        if (directWin) {
            g.setStroke(new BasicStroke(2.5f));
            int p = st.phaseTicks;
            g.setColor(st.currentWeapon.isRanged() ? new Color(0x38, 0xBD, 0xF8, 220) : GOLD_COLOR);
            g.drawLine(32, 24 + (p % 10), 80, 62 - (p % 10));
            g.setColor(Color.WHITE);
            g.drawLine(80, 24 + (p % 10), 32, 62 - (p % 10));
            if (st.witherHp <= 0) {
                int r = 10 + ((int) (tick % 12)) * 3;
                g.setColor(new Color(255, 245, 190, 200));
                g.drawOval(56 - r, 42 - r, r * 2, r * 2);
            }
            g.setStroke(new BasicStroke(1f));
        } else {
            int r = 8 + (st.phaseTicks * 2) % 34;
            g.setColor(new Color(220, 38, 38, 190));
            g.setStroke(new BasicStroke(2f));
            g.drawOval(56 - r, 46 - r, r * 2, r * 2);
            g.setStroke(new BasicStroke(1f));
        }
    }

    private void drawAllyFlash(Graphics2D g, PachinkoStaging.AllyType ally, long tick) {
        Color aura = switch (ally) {
            case AXOLOTL -> new Color(0xF4, 0x72, 0xB6, 175);
            case BEES -> new Color(0xFA, 0xCC, 0x15, 175);
            case WOLF -> new Color(0xE2, 0xE8, 0xF0, 175);
            case IRON_GOLEM -> new Color(0xEF, 0x44, 0x44, 195);
            case PLAYER -> Color.getHSBColor(((tick * 24) % 360) / 360f, 0.9f, 1.0f);
            default -> new Color(0, 0, 0, 0);
        };
        g.setColor(aura);
        g.setStroke(new BasicStroke(2f));
        g.drawOval(24, 22, 64, 52);
        g.setStroke(new BasicStroke(1f));
    }

    private void drawSkullCollectAura(Graphics2D g, int phaseTicks) {
        int r = 10 + (phaseTicks * 3) % 45;
        g.setColor(new Color(45, 212, 191, Math.max(40, 220 - phaseTicks * 5)));
        g.setStroke(new BasicStroke(2f));
        g.drawOval(56 - r, 52 - r, r * 2, r * 2);
        g.setStroke(new BasicStroke(1f));
    }

    private void drawTotemRevivalRays(Graphics2D g, int phaseTicks) {
        int r = 8 + (phaseTicks * 2) % 44;
        g.setColor(new Color(250, 204, 21, 190));
        g.setStroke(new BasicStroke(2f));
        g.drawOval(56 - r, 50 - r, r * 2, r * 2);
        g.setColor(new Color(74, 222, 128, 175));
        g.drawOval(56 - r / 2, 50 - r / 2, r, r);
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

    /**
     * Gap-free solid concentric fillOval layers for the highlighted digesting pearl at bottom-center.
     */
    private void drawPearlReserves(Graphics2D g, PachinkoState st, long tick) {
        drawPearlGroup(g, st.hesoReserves, 18, 93, tick);
        drawPearlGroup(g, st.denchuReserves, 70, 93, tick);

        if (st.digestingReserveColor != null) {
            Color fill = reserveColorToAwt(st.digestingReserveColor, tick);
            boolean pulse = (tick / 3) % 2 == 0;
            // Solid concentric circles -> zero dark gap between ring and fill!
            g.setColor(pulse ? new Color(255, 255, 200, 195) : new Color(fill.getRed(), fill.getGreen(), fill.getBlue(), 145));
            g.fillOval(49, 88, 15, 15);
            g.setColor(new Color(0x14, 0x0A, 0x1E));
            g.fillOval(50, 89, 13, 13);
            g.setColor(fill);
            g.fillOval(51, 90, 11, 11);
            g.setColor(Color.WHITE);
            g.fillRect(54, 92, 2, 2);
        }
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
