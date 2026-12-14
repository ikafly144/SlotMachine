package net.sabafly.slotmachine.slot.mining;

import net.sabafly.slotmachine.packet.MapCanvas;
import net.sabafly.slotmachine.slot.SlotMachineEngine;
import net.sabafly.slotmachine.slot.SlotMachineRenderer;
import net.sabafly.slotmachine.slot.pachinko.PachinkoBall;
import net.sabafly.slotmachine.slot.pachinko.PachinkoBallAnimator;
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
 * 128x128 map renderer for P MINING RUSH.
 * Renders a first-person Minecraft mining tunnel view with block cracking, pickaxe swing,
 * cave biome chance zones, structure SP reaches, TNT explosion revival, and overlaid 3-digit reels.
 */
public class MiningPachinkoRenderer implements SlotMachineRenderer {

    private static final Color BG_FRAME = new Color(0x0A, 0x0D, 0x14);
    private static final Color FRAME_BEVEL = new Color(0x1E, 0x29, 0x3B);
    private static final Color FRAME_EDGE = new Color(0x38, 0xBD, 0xF8);
    private static final Color WALL_COLOR = new Color(0x94, 0xA3, 0xB8, 150);
    private static final Color NAIL_OUTER = new Color(0xC8, 0x9F, 0x30, 200);
    private static final Color NAIL_INNER = new Color(0xFF, 0xFA, 0xD0, 235);
    private static final Color INOCHI_OUTER = new Color(0xF5, 0x9E, 0x0B, 240);
    private static final Color INOCHI_INNER = new Color(0xFF, 0xFF, 0xE0, 255);

    private static final Color HESO_FILL = new Color(0xE1, 0x1D, 0x48, 185);
    private static final Color DENCHU_CLOSED = new Color(0x33, 0x41, 0x55, 150);
    private static final Color DENCHU_OPEN = new Color(0x06, 0xB6, 0xD4, 230);
    private static final Color ATTACKER_CLOSED = new Color(0x3F, 0x3F, 0x46, 150);
    private static final Color ATTACKER_OPEN = new Color(0xF5, 0x9E, 0x0B, 240);

    private static final Color BALL_SHADOW = new Color(0x1E, 0x29, 0x3B);
    private static final Color BALL_BODY = new Color(0xE2, 0xE8, 0xF0);
    private static final Color BALL_SHINE = Color.WHITE;
    private static final Color DEBUG_TEXT = new Color(0xFF, 0x00, 0xFF);

    private static final Font DIGIT_FONT = new Font(Font.SANS_SERIF, Font.BOLD, 17);
    private static final Font BANNER_FONT = new Font(Font.SANS_SERIF, Font.BOLD, 8);
    private static final Font TINY_FONT = new Font(Font.SANS_SERIF, Font.BOLD, 7);

    private static final int LCD_X = 16;
    private static final int LCD_Y = 16;
    private static final int LCD_W = 80;
    private static final int LCD_H = 70;

    private static final Shape PLAYFIELD_CLIP = buildPlayfieldClip();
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

    private static Shape buildPlayfieldClip() {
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

        // Top pickaxe crest emblem
        g.setColor(new Color(0x0F, 0x17, 0x2A));
        g.fillPolygon(new int[]{34, 78, 72, 40}, new int[]{1, 1, 8, 8}, 4);
        g.setColor(new Color(0x38, 0xBD, 0xF8));
        g.drawPolygon(new int[]{34, 78, 72, 40}, new int[]{1, 1, 8, 8}, 4);
        g.setColor(new Color(0xFA, 0xCC, 0x15));
        g.fillRect(52, 3, 8, 2);

        // Shooter rail guide
        g.setColor(WALL_COLOR);
        g.setStroke(new BasicStroke(1f));
        g.drawLine((int) PachinkoBallAnimator.SHOOTER_WALL_X, (int) PachinkoBallAnimator.SHOOTER_WALL_TOP_Y,
                (int) PachinkoBallAnimator.SHOOTER_WALL_X, PachinkoBallAnimator.FIELD_BOTTOM - 4);

        // Out-hole drain strip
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
        MapCanvas canvas = new MapCanvas();
        if (!(engine instanceof MiningPachinkoEngine miningEngine)) {
            return canvas.toMapBytes();
        }
        MiningPachinkoEngine.RenderSnapshot snap = miningEngine.getRenderSnapshot();
        MiningPachinkoState s = snap.state();

        BufferedImage img = new BufferedImage(128, 128, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_OFF);

        // 1. Playfield background clipped to cabinet
        Shape oldClip = g.getClip();
        g.setClip(PLAYFIELD_CLIP);
        drawBoardBackground(g, s, tick);

        // 2. Central first-person mining LCD
        drawMiningLcd(g, s, tick);

        // 3. Pockets, reserves, nails, balls
        drawPockets(g, snap.denchuOpen(), snap.attackerOpen(), tick);
        drawReserves(g, s, tick);
        drawNails(g, snap.settingId());
        drawBalls(g, snap.balls());

        g.setClip(oldClip);

        // 4. Static cabinet frame overlay + reactive LED accents
        g.drawImage(STATIC_OVERLAY, 0, 0, null);
        drawReactiveLeds(g, s, tick);

        // 5. Debug flag overlay
        if (miningEngine.isDebug()) {
            g.setFont(TINY_FONT);
            g.setColor(DEBUG_TEXT);
            String flag = miningEngine.getDebugFlagName();
            g.drawString("DBG:" + (flag != null ? flag : "AUTO"), 4, 126);
        }

        g.dispose();
        canvas.drawImage(img, 0, 0);
        return canvas.toMapBytes();
    }

    private void drawBoardBackground(Graphics2D g, MiningPachinkoState s, long tick) {
        Color top;
        Color bottom;
        if (s.mode == MiningPachinkoSpec.Mode.NETHER_LT) {
            top = new Color(0x3B, 0x0A, 0x0A);
            bottom = new Color(0x7C, 0x2D, 0x12);
        } else if (s.mode == MiningPachinkoSpec.Mode.DEEPSLATE_RUSH) {
            top = new Color(0x0F, 0x17, 0x2A);
            bottom = new Color(0x1E, 0x29, 0x3B);
        } else {
            top = new Color(0x1C, 0x25, 0x32);
            bottom = new Color(0x33, 0x41, 0x55);
        }
        g.setPaint(new GradientPaint(0, 8, top, 0, 123, bottom));
        g.fillRect(0, 8, 112, 118);

        // Subtle stone/deepslate/netherrack grid texture
        g.setColor(new Color(0, 0, 0, 35));
        for (int y = 12; y < 122; y += 10) {
            g.drawLine(4, y, 108, y);
        }
    }

    private void drawMiningLcd(Graphics2D g, MiningPachinkoState s, long tick) {
        Shape prevClip = g.getClip();
        g.setClip(LCD_X, LCD_Y, LCD_W, LCD_H);

        // Background tunnel perspective
        drawTunnelPerspective(g, s, tick);

        // Front target block (first-person view)
        drawTargetBlock(g, s, tick);

        // Phase-specific overlays
        switch (s.phase) {
            case STRUCTURE_SP -> drawStructureOverlay(g, s, tick);
            case PSEUDO_CONTINUE -> drawPseudoOverlay(g, s, tick);
            case TNT_REVIVAL -> drawTntRevivalOverlay(g, s, tick);
            case BONUS_JUDGE -> drawBonusJudgeOverlay(g, s, tick);
            case LT_PROMOTE -> drawLtPromoteOverlay(g, tick);
            case PUSH_CHANCE -> drawPushButtonOverlay(g, tick);
            default -> {
            }
        }

        // First-person pickaxe in bottom-right of LCD
        drawFirstPersonPickaxe(g, s, tick);

        // Overlaid 3-digit digital reels
        if (s.phase != MiningPachinkoState.Phase.PUSH_CHANCE
                && s.phase != MiningPachinkoState.Phase.LT_PROMOTE
                && s.phase != MiningPachinkoState.Phase.BONUS_JUDGE) {
            drawOverlayDigits(g, s, tick);
        }

        // Top-of-LCD compact depth Y & biome/stage strip
        drawDepthHudStrip(g, s);

        // Full-LCD TNT explosion flash
        if (s.tntExplosionFlashTicks > 0) {
            int alpha = Math.min(220, s.tntExplosionFlashTicks * 14);
            g.setColor(new Color(0xFF, 0xEE, 0xAA, alpha));
            g.fillRect(LCD_X, LCD_Y, LCD_W, LCD_H);
        }

        g.setClip(prevClip);

        // LCD bezel border
        Color bezel = switch (s.mode) {
            case NETHER_LT -> new Color(0xEF, 0x44, 0x44);
            case DEEPSLATE_RUSH -> new Color(0x38, 0xBD, 0xF8);
            case OVERWORLD_NORMAL -> s.activeBiome != MiningPachinkoSpec.CaveBiome.NONE
                    ? new Color(s.activeBiome.accentRgb())
                    : new Color(0x94, 0xA3, 0xB8);
        };
        if (s.sakibareFlashTicks > 0 && ((tick / 2) % 2 == 0)) {
            bezel = new Color(0xFF, 0x22, 0x22);
        }
        g.setColor(bezel);
        g.drawRect(LCD_X - 1, LCD_Y - 1, LCD_W + 1, LCD_H + 1);
    }

    private void drawTunnelPerspective(Graphics2D g, MiningPachinkoState s, long tick) {
        Color wall;
        Color floor;
        if (s.mode == MiningPachinkoSpec.Mode.NETHER_LT) {
            wall = new Color(0x5C, 0x16, 0x16);
            floor = new Color(0xEA, 0x58, 0x0C);
        } else if (s.mode == MiningPachinkoSpec.Mode.DEEPSLATE_RUSH) {
            wall = new Color(0x1E, 0x24, 0x30);
            floor = new Color(0x11, 0x16, 0x22);
        } else {
            wall = switch (s.activeBiome) {
                case DRIPSTONE_CAVE -> new Color(0x5A, 0x46, 0x38);
                case LUSH_CAVE -> new Color(0x28, 0x4B, 0x32);
                case AMETHYST_GEODE -> new Color(0x3B, 0x1D, 0x5A);
                case NONE -> new Color(0x47, 0x4E, 0x58);
            };
            floor = new Color(0x2D, 0x33, 0x3B);
        }

        g.setColor(wall);
        g.fillRect(LCD_X, LCD_Y, LCD_W, LCD_H);

        // Floor trapezoid
        g.setColor(floor);
        g.fillPolygon(
                new int[]{LCD_X, LCD_X + LCD_W, LCD_X + LCD_W - 14, LCD_X + 14},
                new int[]{LCD_Y + LCD_H, LCD_Y + LCD_H, LCD_Y + LCD_H - 16, LCD_Y + LCD_H - 16},
                4
        );

        // Tunnel perspective lines
        g.setColor(new Color(0, 0, 0, 90));
        g.drawLine(LCD_X, LCD_Y, LCD_X + 18, LCD_Y + 14);
        g.drawLine(LCD_X + LCD_W, LCD_Y, LCD_X + LCD_W - 18, LCD_Y + 14);
        g.drawLine(LCD_X, LCD_Y + LCD_H, LCD_X + 18, LCD_Y + LCD_H - 16);
        g.drawLine(LCD_X + LCD_W, LCD_Y + LCD_H, LCD_X + LCD_W - 18, LCD_Y + LCD_H - 16);

        // Biome decorations on tunnel walls
        if (s.mode == MiningPachinkoSpec.Mode.OVERWORLD_NORMAL && s.activeBiome != MiningPachinkoSpec.CaveBiome.NONE) {
            Color deco = new Color(s.activeBiome.accentRgb());
            g.setColor(deco);
            for (int i = 0; i < 4; i++) {
                int bx = LCD_X + 6 + i * 22;
                if (s.activeBiome == MiningPachinkoSpec.CaveBiome.DRIPSTONE_CAVE) {
                    g.fillPolygon(new int[]{bx, bx + 4, bx + 2}, new int[]{LCD_Y + 10, LCD_Y + 10, LCD_Y + 20}, 3);
                } else if (s.activeBiome == MiningPachinkoSpec.CaveBiome.LUSH_CAVE) {
                    g.fillRect(bx, LCD_Y + 10, 2, 10 + (i % 2) * 5);
                    g.setColor(new Color(0xFE, 0xF0, 0x8A));
                    g.fillRect(bx, LCD_Y + 18, 2, 2);
                    g.setColor(deco);
                } else if (s.activeBiome == MiningPachinkoSpec.CaveBiome.AMETHYST_GEODE) {
                    int pulse = (int) ((tick / 3 + i) % 3);
                    g.fillPolygon(new int[]{bx, bx + 5, bx + 2}, new int[]{LCD_Y + 22, LCD_Y + 22, LCD_Y + 13 - pulse}, 3);
                }
            }
        }

        // Nether lava shimmer particles
        if (s.mode == MiningPachinkoSpec.Mode.NETHER_LT) {
            g.setColor(new Color(0xFB, 0xBF, 0x24));
            for (int i = 0; i < 6; i++) {
                int sx = LCD_X + 6 + ((int) (tick * 2 + i * 15) % (LCD_W - 12));
                int sy = LCD_Y + LCD_H - 4 - ((int) (tick + i * 9) % 14);
                g.fillRect(sx, sy, 2, 2);
            }
        }
    }

    private void drawTargetBlock(Graphics2D g, MiningPachinkoState s, long tick) {
        int bx = LCD_X + 20;
        int by = LCD_Y + 14;
        int bw = 40;
        int bh = 38;

        Color baseColor = switch (s.mode) {
            case NETHER_LT -> new Color(0x7F, 0x1D, 0x1D);
            case DEEPSLATE_RUSH -> new Color(0x33, 0x41, 0x55);
            case OVERWORLD_NORMAL -> new Color(0x6B, 0x72, 0x80);
        };
        g.setColor(baseColor);
        g.fillRect(bx, by, bw, bh);

        // Pixelated block shading
        g.setColor(baseColor.brighter());
        g.fillRect(bx + 2, by + 2, bw - 4, 4);
        g.setColor(baseColor.darker());
        g.fillRect(bx, by + bh - 4, bw, 4);
        g.drawRect(bx, by, bw, bh);

        // Show ore flecks when digging / revealed
        boolean showOre = s.phase == MiningPachinkoState.Phase.MISS_DWELL
                || s.phase == MiningPachinkoState.Phase.JACKPOT_INTRO
                || s.phase == MiningPachinkoState.Phase.JACKPOT_ROUND
                || s.phase == MiningPachinkoState.Phase.JACKPOT_END
                || (s.phase == MiningPachinkoState.Phase.TNT_REVIVAL && s.phaseTicks >= 20);
        if (showOre && s.currentOre != MiningPachinkoSpec.OreResult.STONE) {
            g.setColor(new Color(s.currentOre.rgb()));
            g.fillRect(bx + 7, by + 8, 6, 4);
            g.fillRect(bx + 24, by + 12, 7, 5);
            g.fillRect(bx + 12, by + 22, 8, 5);
            g.fillRect(bx + 26, by + 26, 6, 4);
        }

        // Progressive block crack lines while mining
        if (s.phase == MiningPachinkoState.Phase.MINING_SPIN
                || s.phase == MiningPachinkoState.Phase.REACH_ANNOUNCE
                || s.phase == MiningPachinkoState.Phase.STRUCTURE_SP) {
            int stage = Math.min(4, (s.phaseTicks / 6) % 5);
            g.setColor(new Color(0x09, 0x09, 0x0B, 190));
            int cx = bx + bw / 2;
            int cy = by + bh / 2;
            if (stage >= 1) {
                g.drawLine(cx - 4, cy - 4, cx + 4, cy + 4);
            }
            if (stage >= 2) {
                g.drawLine(cx + 5, cy - 6, cx - 5, cy + 6);
            }
            if (stage >= 3) {
                g.drawLine(cx - 10, cy - 2, cx + 10, cy + 2);
                g.drawLine(cx - 2, cy - 11, cx + 2, cy + 11);
            }
            if (stage >= 4) {
                g.drawRect(cx - 12, cy - 10, 24, 20);
            }
        }
    }

    private void drawStructureOverlay(Graphics2D g, MiningPachinkoState s, long tick) {
        Color accent = new Color(s.currentStructure.accentRgb());
        if (s.currentStructure == MiningPachinkoSpec.StructureReach.MINESHAFT) {
            // Wooden support beams
            g.setColor(new Color(0x78, 0x35, 0x0F));
            g.fillRect(LCD_X + 6, LCD_Y + 12, 5, 52);
            g.fillRect(LCD_X + LCD_W - 11, LCD_Y + 12, 5, 52);
            g.fillRect(LCD_X + 6, LCD_Y + 12, LCD_W - 12, 5);
        } else if (s.currentStructure == MiningPachinkoSpec.StructureReach.RUINED_PORTAL) {
            // Obsidian portal frame + purple swirl
            g.setColor(new Color(0x1E, 0x10, 0x30));
            g.drawRect(LCD_X + 16, LCD_Y + 12, 48, 44);
            g.setColor(new Color(0xA8, 0x55, 0xF7, 110 + (int) ((tick * 12) % 90)));
            g.fillRect(LCD_X + 18, LCD_Y + 14, 44, 40);
        } else if (s.currentStructure == MiningPachinkoSpec.StructureReach.ANCIENT_CITY) {
            // Sculk cyan pulse rings
            int r = 10 + (int) ((tick * 3) % 28);
            g.setColor(new Color(0x06, 0xB6, 0xD4, 180));
            g.drawOval(LCD_X + LCD_W / 2 - r, LCD_Y + LCD_H / 2 - r, r * 2, r * 2);
        }
        g.setFont(TINY_FONT);
        g.setColor(accent);
        g.drawString(s.currentStructure.label(), LCD_X + 6, LCD_Y + LCD_H - 4);
    }

    private void drawPseudoOverlay(Graphics2D g, MiningPachinkoState s, long tick) {
        g.setColor(new Color(0, 0, 0, 120));
        g.fillRect(LCD_X + 6, LCD_Y + 24, LCD_W - 12, 18);
        g.setColor(s.pseudoStep >= 3 ? new Color(0xFA, 0xCC, 0x15) : new Color(0x38, 0xBD, 0xF8));
        g.drawRect(LCD_X + 6, LCD_Y + 24, LCD_W - 12, 18);
        g.setFont(BANNER_FONT);
        g.drawString("NEXT x" + s.pseudoStep + "!", LCD_X + 18, LCD_Y + 36);
    }

    private void drawTntRevivalOverlay(Graphics2D g, MiningPachinkoState s, long tick) {
        int cx = LCD_X + LCD_W / 2;
        int cy = LCD_Y + LCD_H / 2;
        if (s.phaseTicks < 20) {
            // Blinking TNT block in center
            boolean blink = (s.phaseTicks / 2) % 2 == 0;
            g.setColor(blink ? Color.WHITE : new Color(0xDC, 0x26, 0x26));
            g.fillRect(cx - 12, cy - 12, 24, 24);
            g.setColor(Color.WHITE);
            g.fillRect(cx - 12, cy - 4, 24, 8);
            g.setColor(Color.BLACK);
            g.setFont(TINY_FONT);
            g.drawString("TNT", cx - 8, cy + 3);
        } else {
            // Expanding explosion rings & fiery debris
            int r = 8 + (s.phaseTicks - 20) * 3;
            g.setColor(new Color(0xF9, 0x73, 0x16, 200));
            g.fillOval(cx - r, cy - r, r * 2, r * 2);
            g.setColor(new Color(0xFE, 0xF0, 0x8A, 220));
            g.fillOval(cx - r / 2, cy - r / 2, r, r);
        }
    }

    private void drawBonusJudgeOverlay(Graphics2D g, MiningPachinkoState s, long tick) {
        boolean revealed = s.phaseTicks >= 20;
        boolean isDiamond = s.jackpotBonusType == MiningPachinkoSpec.BonusType.DIAMOND_RUSH_10R;
        boolean flashGold = revealed ? !isDiamond : ((tick / 2) % 2 == 0);
        Color c = flashGold ? new Color(0xFA, 0xCC, 0x15) : new Color(0x38, 0xBD, 0xF8);
        g.setColor(new Color(0, 0, 0, 165));
        g.fillRect(LCD_X + 4, LCD_Y + 18, LCD_W - 8, 34);
        g.setColor(c);
        g.drawRect(LCD_X + 4, LCD_Y + 18, LCD_W - 8, 34);
        g.setFont(BANNER_FONT);
        g.drawString(flashGold ? "GOLD RUSH" : "DIAMOND!", LCD_X + 12, LCD_Y + 34);
        g.setFont(TINY_FONT);
        g.drawString(flashGold ? "6R CONTINUE" : "10R + NETHER LT", LCD_X + 9, LCD_Y + 46);
    }

    private void drawLtPromoteOverlay(Graphics2D g, long tick) {
        g.setColor(new Color(0x45, 0x0A, 0x0A, 210));
        g.fillRect(LCD_X, LCD_Y, LCD_W, LCD_H);
        int r = 10 + (int) ((tick * 4) % 30);
        g.setColor(new Color(0xC0, 0x84, 0xFC));
        g.drawOval(LCD_X + LCD_W / 2 - r, LCD_Y + LCD_H / 2 - r, r * 2, r * 2);
        g.setFont(BANNER_FONT);
        g.setColor(((tick / 2) % 2 == 0) ? new Color(0xFA, 0xCC, 0x15) : Color.WHITE);
        g.drawString("NETHER LT!!", LCD_X + 12, LCD_Y + 38);
    }

    private void drawPushButtonOverlay(Graphics2D g, long tick) {
        ButtonAction b = ButtonAction.PUSH_BUTTON;
        boolean pulse = (tick / 3) % 2 == 0;
        g.setColor(pulse ? new Color(0xEF, 0x44, 0x44) : new Color(0xB9, 0x1C, 0x1C));
        g.fillRoundRect(b.x, b.y, b.width, b.height, 6, 6);
        g.setColor(pulse ? Color.YELLOW : Color.WHITE);
        g.drawRoundRect(b.x, b.y, b.width - 1, b.height - 1, 6, 6);
        g.setFont(BANNER_FONT);
        g.drawString("PUSH!", b.x + 9, b.y + 14);
    }

    private void drawFirstPersonPickaxe(Graphics2D g, MiningPachinkoState s, long tick) {
        boolean swinging = s.phase == MiningPachinkoState.Phase.MINING_SPIN
                || s.phase == MiningPachinkoState.Phase.STRUCTURE_SP;
        int dy = swinging ? (int) (Math.sin(tick * 0.9) * 5) : 0;
        int px = LCD_X + LCD_W - 15;
        int py = LCD_Y + LCD_H - 16 + dy;

        // Handle
        g.setColor(new Color(0x78, 0x35, 0x0F));
        g.setStroke(new BasicStroke(2f));
        g.drawLine(px + 9, py + 11, px + 1, py + 2);
        // Pickaxe head
        g.setColor(new Color(s.currentPickaxe.rgb()));
        g.drawLine(px - 4, py + 4, px + 4, py - 2);
        g.setStroke(new BasicStroke(1f));
    }

    private void drawOverlayDigits(Graphics2D g, MiningPachinkoState s, long tick) {
        g.setFont(DIGIT_FONT);
        for (int col = 0; col < 3; col++) {
            int digit = s.reelStopped[col]
                    ? s.displayDigits[col]
                    : MiningPachinkoStaging.digitAt(col, (int) Math.floor(s.reelOffset[col]));
            int dx = LCD_X + 9 + col * 24;
            int dy = LCD_Y + 48;

            Color fill = (digit == 7)
                    ? new Color(0x38, 0xBD, 0xF8)
                    : (digit % 2 == 1 ? new Color(0xFA, 0xCC, 0x15) : new Color(0xF8, 0xFA, 0xFC));
            if (s.phase == MiningPachinkoState.Phase.REACH_ANNOUNCE && col != 1 && ((tick / 2) % 2 == 0)) {
                fill = new Color(0xEF, 0x44, 0x44);
            }

            String text = Integer.toString(digit);
            g.setColor(Color.BLACK);
            g.drawString(text, dx - 1, dy);
            g.drawString(text, dx + 1, dy);
            g.drawString(text, dx, dy - 1);
            g.drawString(text, dx, dy + 1);
            g.setColor(fill);
            g.drawString(text, dx, dy);
        }
    }

    private void drawDepthHudStrip(Graphics2D g, MiningPachinkoState s) {
        g.setColor(new Color(0, 0, 0, 150));
        g.fillRect(LCD_X, LCD_Y, LCD_W, 10);
        g.setFont(TINY_FONT);
        String label = switch (s.mode) {
            case NETHER_LT -> "NETHER LT";
            case DEEPSLATE_RUSH -> "Y:" + s.depthY + " DEEP";
            case OVERWORLD_NORMAL -> s.activeBiome != MiningPachinkoSpec.CaveBiome.NONE
                    ? "Y:" + s.depthY + " " + s.activeBiome.label().substring(0, Math.min(6, s.activeBiome.label().length()))
                    : "Y:" + s.depthY + " STONE";
        };
        g.setColor(s.mode == MiningPachinkoSpec.Mode.NETHER_LT
                ? new Color(0xF8, 0x71, 0x71)
                : (s.mode == MiningPachinkoSpec.Mode.DEEPSLATE_RUSH ? new Color(0x38, 0xBD, 0xF8) : Color.WHITE));
        g.drawString(label, LCD_X + 3, LCD_Y + 8);
    }

    private void drawPockets(Graphics2D g, boolean denchuOpen, boolean attackerOpen, long tick) {
        drawPocket(g, PachinkoBallAnimator.HESO_POCKET, HESO_FILL, Color.WHITE);
        drawPocket(g, PachinkoBallAnimator.DENCHU_POCKET, denchuOpen ? DENCHU_OPEN : DENCHU_CLOSED,
                denchuOpen ? Color.CYAN : Color.GRAY);
        drawPocket(g, PachinkoBallAnimator.ATTACKER_POCKET, attackerOpen ? ATTACKER_OPEN : ATTACKER_CLOSED,
                attackerOpen && ((tick / 2) % 2 == 0) ? Color.YELLOW : Color.GRAY);
    }

    private void drawPocket(Graphics2D g, PachinkoBallAnimator.PocketRect rect, Color fill, Color border) {
        int x = (int) rect.x();
        int y = (int) rect.y();
        int w = (int) rect.width();
        int h = (int) rect.height();
        g.setColor(fill);
        g.fillRect(x, y, w, h);
        g.setColor(border);
        g.drawRect(x, y, w, h);
    }

    private void drawReserves(Graphics2D g, MiningPachinkoState s, long tick) {
        List<MiningPachinkoStaging.ReserveEntry> list = !s.denchuReserves.isEmpty() ? s.denchuReserves : s.hesoReserves;
        // Digesting reserve pearl at bottom-center
        if (s.digestingReserveColor != null) {
            Color c = reserveColor(s.digestingReserveColor, tick);
            g.setColor(c);
            g.fillOval(53, 91, 6, 6);
            g.setColor(Color.WHITE);
            g.drawOval(53, 91, 6, 6);
        }
        // Waiting reserve pearls
        for (int i = 0; i < Math.min(4, list.size()); i++) {
            MiningPachinkoStaging.ReserveEntry entry = list.get(i);
            Color c = reserveColor(entry.color(), tick);
            int rx = 20 + i * 10;
            int ry = 92;
            g.setColor(c);
            g.fillOval(rx, ry, 5, 5);
            if (entry.sakibare()) {
                g.setColor(((tick / 2) % 2 == 0) ? Color.YELLOW : Color.RED);
                g.drawOval(rx - 1, ry - 1, 7, 7);
            }
        }
    }

    private Color reserveColor(MiningPachinkoStaging.ReserveColor col, long tick) {
        if (col == MiningPachinkoStaging.ReserveColor.RAINBOW) {
            float hue = ((tick * 12) % 360) / 360f;
            return Color.getHSBColor(hue, 0.9f, 1.0f);
        }
        return new Color(col.rgb());
    }

    private void drawNails(Graphics2D g, int settingId) {
        for (PachinkoBallAnimator.Nail n : PachinkoBallAnimator.nailsForSetting(settingId)) {
            int nx = (int) Math.round(n.x());
            int ny = (int) Math.round(n.y());
            g.setColor(n.isInochi() ? INOCHI_OUTER : NAIL_OUTER);
            g.fillRect(nx - 1, ny - 1, 3, 3);
            g.setColor(n.isInochi() ? INOCHI_INNER : NAIL_INNER);
            g.fillRect(nx, ny, 1, 1);
        }
    }

    private void drawBalls(Graphics2D g, List<PachinkoBall> balls) {
        for (PachinkoBall b : balls) {
            int x = (int) Math.round(b.x);
            int y = (int) Math.round(b.y);
            g.setColor(BALL_SHADOW);
            g.fillOval(x - 1, y - 1, 4, 4);
            g.setColor(BALL_BODY);
            g.fillOval(x - 2, y - 2, 4, 4);
            g.setColor(BALL_SHINE);
            g.fillRect(x - 1, y - 1, 1, 1);
        }
    }

    private void drawReactiveLeds(Graphics2D g, MiningPachinkoState s, long tick) {
        Color led;
        if (s.sakibareFlashTicks > 0) {
            led = ((tick / 2) % 2 == 0) ? new Color(0xFF, 0x1E, 0x1E) : new Color(0xFA, 0xCC, 0x15);
        } else if (s.mode == MiningPachinkoSpec.Mode.NETHER_LT) {
            led = ((tick / 4) % 2 == 0) ? new Color(0xEF, 0x44, 0x44) : new Color(0xF9, 0x73, 0x16);
        } else if (s.mode == MiningPachinkoSpec.Mode.DEEPSLATE_RUSH) {
            led = new Color(0x38, 0xBD, 0xF8);
        } else {
            led = new Color(0x47, 0x55, 0x69);
        }
        g.setColor(led);
        g.fillRect(0, 18, 2, 92);
        g.fillRect(110, 18, 2, 92);
    }
}
