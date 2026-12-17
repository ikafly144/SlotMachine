// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 ikafly144
package net.sabafly.slotmachine.slot.pachinko;

import net.sabafly.slotmachine.packet.MapCanvas;
import net.sabafly.slotmachine.packet.RenderScratch;
import net.sabafly.slotmachine.slot.SlotMachineEngine;
import net.sabafly.slotmachine.slot.SlotMachineRenderer;
import net.sabafly.slotmachine.slot.mining.MinecraftAssetCache;
import org.jetbrains.annotations.Nullable;

import java.awt.AlphaComposite;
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
 * - Backgroundless bold outlined colored digits (3x3, 3 paylines) with REACH_ANNOUNCE highlight
 * - Genuine scrolling corner mini-reels during story phases, Wither boss bar & 10-heart HP HUD
 * - Wither Skeleton combat in SKULL_COLLECT, Hero/Ally CUT_IN, pitch-black BLACKOUT (プチュン)
 * - 4R flame/single-beacon vs 10R rainbow/triple-beacon + 4R->10R promotion visual staging
 * - Solid gap-free digesting reserve pearl highlighted at bottom-center.
 */
public class PachinkoScreenRenderer implements SlotMachineRenderer {

    private static final Color BG_FRAME = new Color(0x0B, 0x09, 0x12);
    private static final Color FRAME_BEVEL = new Color(0x2E, 0x1A, 0x47);
    private static final Color FRAME_EDGE = new Color(0xA8, 0x55, 0xF7);

    private static final Color GOLD_COLOR = new Color(0xFF, 0xE0, 0x42);
    private static final Color DEBUG_TEXT = new Color(0xFF, 0x00, 0xFF);

    private static final Font DIGIT_FONT = new Font(Font.SANS_SERIF, Font.BOLD, 18);
    private static final Font STREAK_CUTIN_FONT = new Font(Font.SANS_SERIF, Font.BOLD, 34);
    private static final Font MINI_DIGIT_FONT = new Font(Font.SANS_SERIF, Font.BOLD, 7);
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

    private static Shape buildModernPlayfieldClip() {
        int[] xs = {14, 98, 109, 109, 102, 10, 3, 3};
        int[] ys = {8, 8, 19, 117, 123, 123, 117, 19};
        return new Polygon(xs, ys, xs.length);
    }

    private static BufferedImage buildStaticOverlay() {
        BufferedImage img = new BufferedImage(128, 128, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_OFF);

        Area frameArea = new Area(new Rectangle2D.Double(0, 0, 128, 128));
        frameArea.subtract(new Area(PLAYFIELD_CLIP));
        g.setColor(BG_FRAME);
        g.fill(frameArea);

        g.setColor(FRAME_BEVEL);
        g.setStroke(new BasicStroke(3f));
        g.draw(PLAYFIELD_CLIP);
        g.setColor(FRAME_EDGE);
        g.setStroke(new BasicStroke(1f));
        g.draw(PLAYFIELD_CLIP);

        // Top modern Wither Crest emblem (x=34..78, y=1..8)
        g.setColor(new Color(0x1E, 0x10, 0x30));
        g.fillPolygon(new int[]{34, 78, 72, 40}, new int[]{1, 1, 8, 8}, 4);
        g.setColor(new Color(0xC0, 0x84, 0xFC));
        g.drawPolygon(new int[]{34, 78, 72, 40}, new int[]{1, 1, 8, 8}, 4);
        g.setColor(Color.WHITE);
        g.fillRect(45, 3, 3, 2);
        g.fillRect(54, 3, 4, 2);
        g.fillRect(64, 3, 3, 2);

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

    @Override
    public byte[] renderInto(SlotMachineEngine engine, long tick, int lastClickX, int lastClickY, RenderScratch scratch) {
        if (!(engine instanceof PachinkoEngine pachinko)) {
            throw new IllegalArgumentException("Expected PachinkoEngine, got: " + engine.getClass().getName());
        }
        renderPachinkoToCanvas(pachinko, tick, lastClickX, lastClickY, scratch.canvas());
        return scratch.canvas().toMapBytes(scratch.mapBytes());
    }

    public byte[] renderPachinko(PachinkoEngine engine, long tick, int lastClickX, int lastClickY) {
        RenderScratch scratch = RenderScratch.current();
        renderPachinkoToCanvas(engine, tick, lastClickX, lastClickY, scratch.canvas());
        return scratch.canvas().toMapBytes();
    }

    private void renderPachinkoToCanvas(PachinkoEngine engine, long tick, int lastClickX, int lastClickY, MapCanvas canvas) {
        PachinkoEngine.RenderSnapshot snap = engine.getRenderSnapshot();
        PachinkoState st = snap.state();

        canvas.beginFrame();
        Graphics2D g = canvas.getGraphics();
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

        // 4. Shoot lane indicator LEDs on lower-right side strip (2 lanes: LEFT / RIGHT)
        drawLaneIndicatorLed(g, st, tick);

        // 5 & 6. Translucent rails/stage/windmill, sprite pockets, 1x1 nails, and 2x2 balls (hidden during silent blackout!)
        if (st.phase != PachinkoState.Phase.BLACKOUT || st.phaseTicks >= 38) {
            Shape prevBoardClip = g.getClip();
            g.setClip(PLAYFIELD_CLIP);
            PachinkoBoardArt.drawTranslucentRailsAndStage(g, REEL_VIEW_X, REEL_VIEW_Y, REEL_VIEW_W, REEL_VIEW_H, tick);
            PachinkoBoardArt.drawPockets(g, snap.denchuOpen(), snap.attackerOpen(), tick);
            PachinkoBoardArt.drawNails(g, snap.settingId());
            PachinkoBoardArt.drawBalls(g, snap.balls());
            drawRightShootBoardCue(g, st, tick);
            g.setClip(prevBoardClip);
        }

        if (engine.isDebug()) {
            canvas.resetGraphics();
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
    }

    private void drawReactiveLedSidebars(Graphics2D g, PachinkoState st, long tick) {
        if (st.phase == PachinkoState.Phase.BLACKOUT && st.phaseTicks < 34) {
            return;
        }

        boolean isBigJackpot = isJackpotVisualPhase(st) && st.jackpotTotalRounds >= PachinkoSpec.BIG_ROUNDS;
        Color led;
        if (st.leftShootWarningTicks > 0) {
            led = ((tick / 3) % 2 == 0) ? new Color(0xEF, 0x44, 0x44) : GOLD_COLOR;
        } else if (isBigJackpot
                || st.phase == PachinkoState.Phase.REVIVAL
                || (st.phase == PachinkoState.Phase.ROUND_PROMOTE && st.phaseTicks >= 16)
                || (st.phase == PachinkoState.Phase.BLACKOUT && st.phaseTicks >= 34)) {
            led = Color.getHSBColor(((tick * 22) % 360) / 360f, 0.95f, 1.0f);
        } else if (isJackpotVisualPhase(st)) {
            led = ((tick / 3) % 2 == 0) ? GOLD_COLOR : new Color(0xF9, 0x73, 0x16);
        } else if (st.phase == PachinkoState.Phase.REACH_ANNOUNCE) {
            led = ((tick / 2) % 2 == 0) ? GOLD_COLOR : Color.WHITE;
        } else if (st.phase == PachinkoState.Phase.STREAK_CUTIN) {
            led = (st.rushStreak >= 5)
                    ? Color.getHSBColor(((tick * 28) % 360) / 360f, 0.95f, 1.0f)
                    : (((tick / 2) % 2 == 0) ? GOLD_COLOR : Color.WHITE);
        } else if (st.phase == PachinkoState.Phase.ST_RESULT) {
            led = (st.rushStreak >= 2) ? GOLD_COLOR : new Color(0x47, 0x55, 0x69);
        } else if (st.phase == PachinkoState.Phase.CUT_IN) {
            led = cutInColorToAwt(st.currentCutIn, tick);
        } else if (st.isStoryBattlePhase()) {
            led = ((tick / 4) % 2 == 0) ? new Color(0xEF, 0x44, 0x44) : new Color(0xA8, 0x55, 0xF7);
        } else if (st.mode == PachinkoState.Mode.ST) {
            boolean lastZone = st.stRemaining > 0 && st.stRemaining <= PachinkoSpec.ST_LAST_TENSION_SPINS;
            if (lastZone) {
                led = ((tick / 3) % 2 == 0) ? new Color(0xDC, 0x26, 0x26) : new Color(0x45, 0x0A, 0x0A);
            } else {
                led = new Color(0xC0, 0x26, 0xD3);
            }
        } else {
            led = new Color(0x7C, 0x3A, 0xED);
        }

        g.setColor(led);
        g.fillRect(1, 24, 2, 86);
        g.fillRect(109, 24, 2, 86);
        g.fillRect(18, 4, 12, 2);
        g.fillRect(82, 4, 12, 2);
    }

    private static boolean isJackpotVisualPhase(PachinkoState st) {
        return st.phase == PachinkoState.Phase.JACKPOT_INTRO
                || st.phase == PachinkoState.Phase.ROUND_PROMOTE
                || st.phase == PachinkoState.Phase.JACKPOT_ROUND
                || st.phase == PachinkoState.Phase.JACKPOT_END;
    }

    private void drawRightShootBoardCue(Graphics2D g, PachinkoState st, long tick) {
        boolean needRight = (isJackpotVisualPhase(st) || st.mode == PachinkoState.Mode.ST)
                && st.phase != PachinkoState.Phase.JACKPOT_END
                && st.phase != PachinkoState.Phase.ST_RESULT;
        if (!needRight) {
            return;
        }
        boolean promptNow = st.shootLane == PachinkoState.ShootLane.LEFT;
        if (!promptNow || (tick / 3) % 2 != 0) {
            return;
        }
        g.setColor(new Color(0xEF, 0x44, 0x44, 220));
        g.fillRoundRect(94, 18, 13, 12, 3, 3);
        g.setColor(GOLD_COLOR);
        g.setFont(TINY_FONT);
        g.drawString(">>", 96, 27);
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

        boolean isJackpot = isJackpotVisualPhase(st);
        boolean isBigJackpot = isJackpot && st.jackpotTotalRounds >= PachinkoSpec.BIG_ROUNDS;
        boolean isStory = st.isStoryBattlePhase();

        Color topColor;
        Color bottomColor;
        if (isJackpot) {
            if (isBigJackpot) {
                // 10R BIG: full animated rainbow gradient!
                float hueTop = ((tick * 12) % 360) / 360f;
                float hueBot = ((tick * 12 + 120) % 360) / 360f;
                topColor = Color.getHSBColor(hueTop, 0.85f, 0.78f);
                bottomColor = Color.getHSBColor(hueBot, 0.85f, 0.55f);
            } else {
                // 4R BONUS: fiery flame & gold gradient!
                topColor = new Color(0xB9, 0x1C, 0x1C);
                bottomColor = new Color(0xD9, 0x77, 0x06);
            }
        } else if (st.phase == PachinkoState.Phase.REVIVAL) {
            topColor = new Color(0x06, 0x5F, 0x46);
            bottomColor = new Color(0xD9, 0x77, 0x06);
        } else if (st.phase == PachinkoState.Phase.ST_RESULT) {
            if (st.rushStreak >= 2) {
                topColor = new Color(0x4C, 0x1D, 0x95);
                bottomColor = new Color(0xB4, 0x53, 0x09);
            } else {
                topColor = new Color(0x1E, 0x1B, 0x2E);
                bottomColor = new Color(0x0F, 0x17, 0x2A);
            }
        } else if (st.phase == PachinkoState.Phase.STREAK_CUTIN) {
            topColor = new Color(0x2E, 0x10, 0x65);
            bottomColor = new Color(0x92, 0x40, 0x0E);
        } else if (st.phase == PachinkoState.Phase.BATTLE_DEFEAT) {
            topColor = new Color(0x45, 0x0A, 0x0A);
            bottomColor = new Color(0x18, 0x04, 0x04);
        } else if (st.phase == PachinkoState.Phase.REACH_ANNOUNCE) {
            topColor = new Color(0x45, 0x1A, 0x03);
            bottomColor = new Color(0x78, 0x35, 0x0F);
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
            boolean lastZone = st.stRemaining > 0 && st.stRemaining <= PachinkoSpec.ST_LAST_TENSION_SPINS;
            if (lastZone) {
                boolean pulse = ((tick / 4) % 2 == 0);
                topColor = pulse ? new Color(0x45, 0x0A, 0x0A) : new Color(0x18, 0x04, 0x04);
                bottomColor = pulse ? new Color(0x99, 0x1B, 0x1B) : new Color(0x45, 0x0A, 0x0A);
            } else {
                topColor = new Color(0x3B, 0x07, 0x64);
                bottomColor = new Color(0x99, 0x1B, 0x1B);
            }
        } else {
            topColor = new Color(0x22, 0x09, 0x10);
            bottomColor = new Color(0x6D, 0x1D, 0x16);
        }

        g.setPaint(new GradientPaint(left, top, topColor, left, top + h, bottomColor));
        g.fillRect(left, top, w, h);

        // Beacon beams: 4R = single gold beam, 10R = upgraded triple rainbow/cyan beacon beams!
        if (isJackpot) {
            if (isBigJackpot) {
                // Left & right secondary cyan/gold beams
                g.setColor(new Color(56, 189, 248, 125));
                g.fillRect(20, top, 12, h);
                g.fillRect(80, top, 12, h);
                g.setColor(new Color(255, 255, 255, 165));
                g.fillRect(24, top, 4, h);
                g.fillRect(84, top, 4, h);
                // Center upgraded wide rainbow-white beam
                g.setColor(new Color(255, 250, 190, 155));
                g.fillRect(45, top, 22, h);
                g.setColor(new Color(255, 255, 255, 210));
                g.fillRect(51, top, 10, h);
            } else {
                // 4R: single central gold/white beacon beam
                g.setColor(new Color(255, 220, 120, 120));
                g.fillRect(49, top, 14, h);
                g.setColor(new Color(255, 250, 220, 165));
                g.fillRect(53, top, 6, h);
            }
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
        boolean idleAmbient = st.phase == PachinkoState.Phase.IDLE
                && st.mode == PachinkoState.Mode.NORMAL
                && !st.seated;
        if (idleAmbient) {
            // Low-frequency, lower-band ambient embers keep DirtyRect compact and bandwidth minimal while idle
            long ambientStep = tick / 10L;
            int bandHeight = 20;
            for (int i = 0; i < 6; i++) {
                int ex = left + 16 + ((i * 13 + 3) % (w - 32));
                int ey = top + h - 6 - (int) ((ambientStep * (1 + (i % 2)) + i * 5) % bandHeight);
                g.fillRect(ex, ey, 2, 2);
            }
        } else {
            for (int i = 0; i < 12; i++) {
                int ex = left + 10 + ((i * 19 + 5) % (w - 18));
                int ey = top + h - 6 - (int) ((tick * (1 + (i % 2)) + i * 13) % (h - 10));
                g.fillRect(ex, ey, 2, 2);
            }
        }

        // Subtle pulsing crimson tension bar at the bottom of the LCD during ST LAST 3 spins
        if (st.mode == PachinkoState.Mode.ST
                && st.stRemaining > 0
                && st.stRemaining <= PachinkoSpec.ST_LAST_TENSION_SPINS
                && !isJackpot
                && st.phase != PachinkoState.Phase.ST_RESULT
                && st.phase != PachinkoState.Phase.STREAK_CUTIN) {
            int barW = Math.max(8, ((w - 12) * st.stRemaining) / PachinkoSpec.ST_LAST_TENSION_SPINS);
            g.setColor(new Color(0, 0, 0, 140));
            g.fillRect(left + 6, top + h - 8, w - 12, 4);
            g.setColor(((tick / 3) % 2 == 0) ? new Color(0xEF, 0x44, 0x44) : GOLD_COLOR);
            g.fillRect(left + 6, top + h - 8, barW, 4);
        }

        // Reels (hidden on ST_RESULT and STREAK_CUTIN; corner mini-reels keep spinning during SKULL_COLLECT & story battle)
        if (st.phase == PachinkoState.Phase.ST_RESULT || st.phase == PachinkoState.Phase.STREAK_CUTIN) {
            // Dedicated full-screen stage drawn below
        } else if (isStory || st.phase == PachinkoState.Phase.SKULL_COLLECT) {
            drawCornerMiniReels(g, st, tick);
        } else {
            drawFullBackgroundlessReels(g, st, tick);
        }

        // Story / battle visuals & Minecraft HUD
        switch (st.phase) {
            case REACH_ANNOUNCE -> drawReachAnnounceHighlight(g, st, tick);
            case SKULL_COLLECT -> drawSkullCollectScene(g, st.phaseTicks, tick);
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
                drawCutInOverlay(g, st, tick);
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
            case DEFEAT_COOLDOWN -> {
                int fadeAlpha = Math.max(0, 120 - st.phaseTicks * 4);
                if (fadeAlpha > 0) {
                    g.setColor(new Color(80, 8, 12, fadeAlpha));
                    g.fillRect(left, top, w, h);
                }
            }
            case REVIVAL -> {
                drawTotemRevivalRays(g, st.phaseTicks);
                drawPlayerHeartsHud(g, st, tick);
            }
            case STREAK_CUTIN -> {
                drawStreakCutInOverlay(g, st.rushStreak, st.phaseTicks, tick);
            }
            case ST_RESULT -> {
                drawStResultScene(g, st, tick);
            }
            case ROUND_PROMOTE -> {
                drawRoundPromoteEffect(g, st.phaseTicks, tick);
                if (st.phaseTicks >= 16) {
                    drawJackpotSparkles(g, true, tick);
                }
            }
            case JACKPOT_INTRO, JACKPOT_ROUND, JACKPOT_END -> drawJackpotSparkles(g, isBigJackpot, tick);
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

    private void drawReachAnnounceHighlight(Graphics2D g, PachinkoState st, long tick) {
        int centerRowY = REEL_VIEW_Y + (REEL_VIEW_H - ROW_PITCH_Y) / 2;
        List<PachinkoStaging.PayLine> lines = PachinkoStaging.evaluateReachLines(
                (int) Math.floor(st.reelOffset[0]),
                (int) Math.floor(st.reelOffset[2])
        );
        if (lines.isEmpty()) return;

        boolean pulse = (tick / 2) % 2 == 0;
        Color glow = st.doubleReach
                ? Color.getHSBColor(((tick * 24) % 360) / 360f, 0.9f, 1.0f)
                : (pulse ? GOLD_COLOR : Color.WHITE);
        g.setColor(new Color(glow.getRed(), glow.getGreen(), glow.getBlue(), 210));
        g.setStroke(new BasicStroke(2.5f));

        int x0 = REEL_VIEW_X + 11;
        int x2 = REEL_VIEW_X + 2 * (COL_WIDTH + COL_GAP_X) + 11;
        int r = 11 + (int) (tick % 4);

        for (PachinkoStaging.PayLine line : lines) {
            int y0 = switch (line) {
                case CENTER -> centerRowY + 10;
                case DIAG_DOWN -> centerRowY - ROW_PITCH_Y + 10;
                case DIAG_UP -> centerRowY + ROW_PITCH_Y + 10;
            };
            int y2 = switch (line) {
                case CENTER -> centerRowY + 10;
                case DIAG_DOWN -> centerRowY + ROW_PITCH_Y + 10;
                case DIAG_UP -> centerRowY - ROW_PITCH_Y + 10;
            };
            g.drawOval(x0 - r, y0 - r, r * 2, r * 2);
            g.drawOval(x2 - r, y2 - r, r * 2, r * 2);
        }
        g.setStroke(new BasicStroke(1f));
    }

    private void drawSkullCollectScene(Graphics2D g, int phaseTicks, long tick) {
        if (phaseTicks < 38) {
            // Wither Skeleton combat on LCD!
            boolean hit = phaseTicks >= 20 && phaseTicks <= 36;
            int shake = (hit && tick % 2 == 0) ? 3 : 0;
            int cx = 56 + shake;
            int cy = 46;

            // Dark soul arena aura behind Wither Skeleton
            g.setColor(new Color(15, 118, 110, 120));
            g.fillOval(cx - 22, cy - 16, 44, 38);

            BufferedImage officialSkel = MinecraftAssetCache.getWitherSkeleton();
            if (officialSkel != null) {
                Object prevHint = g.getRenderingHint(RenderingHints.KEY_INTERPOLATION);
                g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
                if (hit && (tick % 2 == 0)) {
                    BufferedImage tinted = new BufferedImage(32, 34, BufferedImage.TYPE_INT_ARGB);
                    Graphics2D tg = tinted.createGraphics();
                    tg.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
                    tg.drawImage(officialSkel, 0, 0, 32, 34, null);
                    tg.setComposite(AlphaComposite.SrcAtop);
                    tg.setColor(new Color(0xEF, 0x44, 0x44, 155));
                    tg.fillRect(0, 0, 32, 34);
                    tg.dispose();
                    g.drawImage(tinted, cx - 14, cy - 16, 32, 34, null);
                } else {
                    g.drawImage(officialSkel, cx - 14, cy - 16, 32, 34, null);
                }
                if (prevHint != null) {
                    g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, prevHint);
                }
            } else {
                // Procedural fallback: Wither Skeleton head, torso, ribcage, and stone sword
                Color bone = (hit && (tick % 2 == 0)) ? new Color(0xEF, 0x44, 0x44) : new Color(0x27, 0x27, 0x2A);
                Color outline = (hit && (tick % 2 == 0)) ? Color.WHITE : new Color(0x52, 0x52, 0x5B);
                g.setColor(bone);
                g.fillRect(cx - 6, cy - 12, 12, 11); // skull
                g.fillRect(cx - 4, cy - 1, 8, 14);   // ribcage
                g.fillRect(cx - 9, cy, 5, 11);       // left arm
                g.fillRect(cx + 4, cy, 5, 11);       // right arm
                g.setColor(outline);
                g.drawRect(cx - 6, cy - 12, 11, 10);
                // Glowing Wither Skeleton eyes
                g.setColor(new Color(0xE2, 0xE8, 0xF0));
                g.fillRect(cx - 4, cy - 8, 2, 2);
                g.fillRect(cx + 2, cy - 8, 2, 2);
                // Stone sword held in hand
                g.setColor(new Color(0x94, 0xA3, 0xB8));
                g.setStroke(new BasicStroke(2f));
                g.drawLine(cx + 9, cy + 4, cx + 17, cy - 10);
                g.setStroke(new BasicStroke(1f));
            }

            // Player slash streaks on hit frames
            if (phaseTicks >= 19 && phaseTicks <= 24) {
                g.setColor(Color.WHITE);
                g.setStroke(new BasicStroke(2.5f));
                g.drawLine(cx - 18, cy - 14, cx + 18, cy + 12);
                g.setStroke(new BasicStroke(1f));
            } else if (phaseTicks >= 34 && phaseTicks <= 37) {
                g.setColor(GOLD_COLOR);
                g.setStroke(new BasicStroke(2.5f));
                g.drawLine(cx + 18, cy - 14, cx - 18, cy + 12);
                g.drawLine(cx - 18, cy - 12, cx + 18, cy + 14);
                g.setStroke(new BasicStroke(1f));
            }
        } else {
            // Skull obtained burst aura!
            int r = 8 + ((phaseTicks - 38) * 3) % 44;
            g.setColor(new Color(45, 212, 191, Math.max(45, 225 - (phaseTicks - 38) * 6)));
            g.setStroke(new BasicStroke(2.5f));
            g.drawOval(56 - r, 50 - r, r * 2, r * 2);
            g.setStroke(new BasicStroke(1f));
        }
    }

    private void drawCutInOverlay(Graphics2D g, PachinkoState st, long tick) {
        Color band = cutInColorToAwt(st.currentCutIn, tick);
        int[] xs = {3, 109, 109, 3};
        int[] ys = {34, 24, 62, 72};
        g.setColor(new Color(band.getRed(), band.getGreen(), band.getBlue(), 225));
        g.fillPolygon(xs, ys, 4);

        g.setColor(Color.WHITE);
        g.setStroke(new BasicStroke(2f));
        g.drawLine(3, 34, 109, 24);
        g.drawLine(3, 72, 109, 62);

        g.setStroke(new BasicStroke(1f));
        for (int i = 0; i < 6; i++) {
            int ly = 32 + i * 6;
            int lx = ((st.phaseTicks * 9 + i * 17) % 80) + 6;
            g.setColor(new Color(255, 255, 255, 190));
            g.drawLine(lx, ly, lx + 24, ly - 2);
        }

        // Prominent map-drawn face portrait sliding across the cut-in band with crisp white/dark framing!
        int slideX = 24 + Math.min(36, (st.phaseTicks * 36) / 16);
        int cy = 48;
        PachinkoStaging.AllyType ally = st.allyJoined ? st.currentAlly : PachinkoStaging.AllyType.NONE;
        drawCutInPortrait(g, ally, slideX, cy);
    }

    private static void drawCutInPortrait(Graphics2D g, PachinkoStaging.AllyType ally, int cx, int cy) {
        int x = cx - 12;
        int y = cy - 12;
        // High-contrast portrait backing frame so the map face pops over the cut-in slash band
        g.setColor(new Color(0, 0, 0, 170));
        g.fillRect(x - 2, y - 2, 28, 28);
        g.setColor(Color.WHITE);
        g.drawRect(x - 2, y - 2, 27, 27);
        x += 2;
        y += 2;
        BufferedImage officialPortrait = MinecraftAssetCache.getCutInPortrait(ally);
        if (officialPortrait != null) {
            Object prevHint = g.getRenderingHint(RenderingHints.KEY_INTERPOLATION);
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
            g.drawImage(officialPortrait, x, y, 20, 20, null);
            if (prevHint != null) {
                g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, prevHint);
            }
            g.setColor(Color.WHITE);
            g.drawRect(x - 1, y - 1, 21, 21);
            return;
        }
        switch (ally) {
            case AXOLOTL -> {
                g.setColor(new Color(0xF9, 0xA8, 0xD4));
                g.fillRect(x, y, 20, 18);
                g.setColor(new Color(0xEC, 0x48, 0x99));
                g.fillRect(x - 4, y + 2, 4, 4);
                g.fillRect(x + 20, y + 2, 4, 4);
                g.fillRect(x - 4, y + 10, 4, 4);
                g.fillRect(x + 20, y + 10, 4, 4);
                g.setColor(new Color(0x1E, 0x1B, 0x4B));
                g.fillRect(x + 4, y + 7, 3, 3);
                g.fillRect(x + 13, y + 7, 3, 3);
            }
            case BEES -> {
                g.setColor(new Color(0xFA, 0xCC, 0x15));
                g.fillRect(x, y, 20, 18);
                g.setColor(new Color(0x1C, 0x19, 0x17));
                g.fillRect(x + 2, y + 6, 4, 6);
                g.fillRect(x + 14, y + 6, 4, 6);
                g.setColor(new Color(0x38, 0xBD, 0xF8));
                g.fillRect(x + 3, y + 7, 2, 2);
                g.fillRect(x + 15, y + 7, 2, 2);
            }
            case WOLF -> {
                g.setColor(new Color(0xE2, 0xE8, 0xF0));
                g.fillRect(x, y, 20, 18);
                g.setColor(new Color(0x94, 0xA3, 0xB8));
                g.fillRect(x, y - 4, 5, 5);
                g.fillRect(x + 15, y - 4, 5, 5);
                g.setColor(new Color(0x1E, 0x29, 0x3B));
                g.fillRect(x + 4, y + 6, 3, 3);
                g.fillRect(x + 13, y + 6, 3, 3);
                g.fillRect(x + 7, y + 12, 6, 4);
            }
            case IRON_GOLEM -> {
                g.setColor(new Color(0xD6, 0xD3, 0xD1));
                g.fillRect(x, y - 2, 20, 22);
                g.setColor(new Color(0x78, 0x71, 0x6C));
                g.fillRect(x + 7, y + 9, 6, 8);
                g.setColor(new Color(0xDC, 0x26, 0x26));
                g.fillRect(x + 3, y + 6, 4, 3);
                g.fillRect(x + 13, y + 6, 4, 3);
            }
            default -> {
                // Steve / Player Head portrait
                g.setColor(new Color(0xC6, 0x8B, 0x59));
                g.fillRect(x, y, 20, 20);
                g.setColor(new Color(0x3B, 0x24, 0x16));
                g.fillRect(x, y, 20, 5);
                g.fillRect(x, y + 5, 3, 3);
                g.fillRect(x + 17, y + 5, 3, 3);
                g.setColor(Color.WHITE);
                g.fillRect(x + 3, y + 8, 5, 3);
                g.fillRect(x + 12, y + 8, 5, 3);
                g.setColor(new Color(0x31, 0x2E, 0x81));
                g.fillRect(x + 5, y + 8, 3, 3);
                g.fillRect(x + 12, y + 8, 3, 3);
                g.setColor(new Color(0x6B, 0x42, 0x26));
                g.fillRect(x + 6, y + 14, 8, 3);
            }
        }
        g.setColor(Color.WHITE);
        g.drawRect(x - 1, y - 1, 21, 21);
    }

    private void drawStreakCutInOverlay(Graphics2D g, int streak, int phaseTicks, long tick) {
        boolean highStreak = streak >= 5;
        Color band = highStreak
                ? Color.getHSBColor(((tick * 30) % 360) / 360f, 0.92f, 1.0f)
                : new Color(0xEA, 0xB3, 0x08);
        int[] xs = {3, 109, 109, 3};
        int[] ys = {28, 18, 70, 80};
        g.setColor(new Color(band.getRed(), band.getGreen(), band.getBlue(), 230));
        g.fillPolygon(xs, ys, 4);

        g.setColor(Color.WHITE);
        g.setStroke(new BasicStroke(2f));
        g.drawLine(3, 28, 109, 18);
        g.drawLine(3, 80, 109, 70);
        g.setStroke(new BasicStroke(1f));

        for (int i = 0; i < 7; i++) {
            int ly = 26 + i * 7;
            int lx = ((phaseTicks * 10 + i * 15) % 80) + 6;
            g.setColor(new Color(255, 255, 255, 195));
            g.drawLine(lx, ly, lx + 26, ly - 2);
        }

        // Giant bold outlined consecutive streak number in center!
        String num = String.valueOf(Math.max(2, streak));
        int textX = (num.length() >= 2) ? 34 : 46;
        int textY = 63;
        Color numColor = highStreak
                ? (((tick / 2) % 2 == 0) ? Color.WHITE : GOLD_COLOR)
                : Color.WHITE;
        drawOutlinedBoldDigit(g, STREAK_CUTIN_FONT, num, textX, textY, numColor);
    }

    private void drawStResultScene(Graphics2D g, PachinkoState st, long tick) {
        boolean cleared = st.rushStreak >= 2;
        if (cleared) {
            // Celebratory radial gold crest glow & sparkles
            int r = 18 + (int) ((tick % 10) * 2);
            g.setColor(new Color(250, 204, 21, 120));
            g.setStroke(new BasicStroke(2f));
            g.drawOval(56 - r, 48 - r, r * 2, r * 2);
            g.setStroke(new BasicStroke(1f));
            drawJackpotSparkles(g, st.rushStreak >= 5, tick);
        } else {
            // Somber 1-hit runout (駆け抜け) fading soul embers
            g.setColor(new Color(148, 163, 184, 95));
            for (int i = 0; i < 10; i++) {
                int sx = 12 + ((i * 21 + 7) % 88);
                int sy = 20 + (int) ((tick + i * 11) % 82);
                g.fillRect(sx, sy, 2, 2);
            }
        }
        // Subtle tension flicker right before rare Totem revival!
        if (st.stResultRevival && st.phaseTicks >= 46) {
            if (tick % 2 == 0) {
                g.setColor(new Color(0, 0, 0, 170));
                g.fillRect(3, 8, 106, 115);
            }
        }
    }

    private void drawRoundPromoteEffect(Graphics2D g, int phaseTicks, long tick) {
        if (phaseTicks < 16) {
            // Dramatic crack/lightning across 4R screen before upgrading to 10R!
            g.setColor(new Color(15, 5, 25, 130));
            g.fillRect(3, 8, 106, 115);
            g.setColor(((tick % 2) == 0) ? Color.WHITE : GOLD_COLOR);
            g.setStroke(new BasicStroke(2.5f));
            g.drawLine(14, 14, 52, 48);
            g.drawLine(52, 48, 38, 72);
            g.drawLine(38, 72, 92, 112);
            g.drawLine(94, 16, 56, 52);
            g.setStroke(new BasicStroke(1f));
        } else {
            int r = 10 + ((phaseTicks - 16) * 4) % 52;
            g.setColor(Color.getHSBColor(((tick * 30) % 360) / 360f, 0.95f, 1.0f));
            g.setStroke(new BasicStroke(3f));
            g.drawOval(56 - r, 52 - r, r * 2, r * 2);
            g.setStroke(new BasicStroke(1f));
        }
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
                || st.phase == PachinkoState.Phase.REACH_ANNOUNCE
                || isJackpotVisualPhase(st);
        if (showLineBeam && st.reelStopped[0] && st.reelStopped[2]) {
            drawPaylineBeams(g, st, centerRowY, tick);
        }

        Shape oldClip = g.getClip();
        Area reelClip = new Area(PLAYFIELD_CLIP);
        reelClip.intersect(new Area(new Rectangle2D.Double(REEL_VIEW_X - 2, REEL_VIEW_Y, REEL_VIEW_W + 4, REEL_VIEW_H)));
        g.setClip(reelClip);

        boolean jackpot = isJackpotVisualPhase(st);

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
        int c0 = (int) Math.floor(st.reelOffset[0]);
        int c1 = (int) Math.floor(st.reelOffset[1]);
        int c2 = (int) Math.floor(st.reelOffset[2]);
        List<PachinkoStaging.PayLine> lines = st.reelStopped[1]
                ? PachinkoStaging.evaluateWinningLines(c0, c1, c2)
                : PachinkoStaging.evaluateReachLines(c0, c2);
        if (lines.isEmpty()) return;

        boolean emphasize = st.phase == PachinkoState.Phase.REACH_ANNOUNCE;
        int alpha = emphasize
                ? (((tick / 2) % 2 == 0) ? 235 : 145)
                : (((tick / 3) % 2 == 0) ? 165 : 95);
        g.setColor(st.doubleReach ? new Color(255, 224, 66, alpha) : new Color(250, 204, 21, alpha));
        g.setStroke(new BasicStroke(emphasize ? 3f : 2f));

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

    /**
     * Genuine 3-column x 3-row clipped scrolling mini-reels in the top-left corner during story/battle phases.
     */
    private void drawCornerMiniReels(Graphics2D g, PachinkoState st, long tick) {
        int mx = 11;
        int my = 18;
        int mw = 25;
        int mh = 22;
        int miniPitchY = 7;
        int centerRowY = my + 7;

        Shape oldClip = g.getClip();
        Area miniClip = new Area(PLAYFIELD_CLIP);
        miniClip.intersect(new Area(new Rectangle2D.Double(mx, my, mw, mh)));
        g.setClip(miniClip);

        for (int col = 0; col < 3; col++) {
            int colX = mx + 2 + col * 8;
            double offset = st.reelOffset[col];
            int baseIndex = (int) Math.floor(offset);
            double frac = offset - baseIndex;

            for (int rowDelta = -2; rowDelta <= 2; rowDelta++) {
                int stripIdx = Math.floorMod(baseIndex + rowDelta, 9);
                int digit = PachinkoStaging.digitAt(col, stripIdx);
                int drawY = (int) Math.round(centerRowY + (rowDelta - frac) * miniPitchY);
                if (drawY + 8 < my || drawY > my + mh) {
                    continue;
                }
                boolean isMid = (rowDelta == 0);
                Color c = digitColor(digit, false, isMid);
                drawOutlinedBoldDigit(g, MINI_DIGIT_FONT, String.valueOf(digit), colX, drawY + 6, c);
            }
        }

        g.setClip(oldClip);

        if (st.currentSpinReach) {
            g.setColor(((tick / 4) % 2 == 0) ? GOLD_COLOR : new Color(0xC0, 0x84, 0xFC));
            g.fillRect(mx, my + mh + 1, mw, 1);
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
        BufferedImage officialWither = MinecraftAssetCache.getWitherBoss(armor);
        if (officialWither != null) {
            Object prevHint = g.getRenderingHint(RenderingHints.KEY_INTERPOLATION);
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
            g.drawImage(officialWither, cx - 18, cy - 12, 36, 28, null);
            if (prevHint != null) {
                g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, prevHint);
            }
            return;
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

    private void drawJackpotSparkles(Graphics2D g, boolean isBig, long tick) {
        int count = isBig ? 24 : 12;
        for (int i = 0; i < count; i++) {
            int sx = 10 + ((i * 23 + (int) (tick * 3)) % 92);
            int sy = 12 + ((i * 19 + (int) (tick * 2)) % 88);
            if (isBig) {
                g.setColor(Color.getHSBColor(((tick * 20 + i * 25) % 360) / 360f, 0.85f, 1.0f));
                g.fillRect(sx, sy, 3, 3);
            } else {
                g.setColor(((tick + i) % 2 == 0) ? GOLD_COLOR : new Color(0xFB, 0x92, 0x3C));
                g.fillRect(sx, sy, 2, 2);
            }
        }
    }

    private void drawPearlReserves(Graphics2D g, PachinkoState st, long tick) {
        drawPearlGroup(g, st.hesoReserves, 18, 93, tick);
        drawPearlGroup(g, st.denchuReserves, 70, 93, tick);

        if (st.digestingReserveColor != null) {
            Color fill = reserveColorToAwt(st.digestingReserveColor, tick);
            boolean pulse = (tick / 3) % 2 == 0;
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
        boolean leftActive = st.shootLane == PachinkoState.ShootLane.LEFT;
        boolean rightActive = st.shootLane == PachinkoState.ShootLane.RIGHT;
        g.setColor(leftActive ? new Color(0x38, 0xBD, 0xF8) : new Color(0x1E, 0x29, 0x3B));
        g.fillRect(x, y, 5, 14);
        g.setColor(rightActive ? new Color(0xEF, 0x44, 0x44) : new Color(0x1E, 0x29, 0x3B));
        g.fillRect(x + 7, y, 5, 14);

        boolean shootOn = st.shooting && (tick / 2) % 2 == 0;
        g.setColor(shootOn ? new Color(0x4A, 0xDE, 0x80) : new Color(0x33, 0x41, 0x55));
        g.fillOval(x + 3, y + 17, 6, 6);
    }

}
