package net.sabafly.slotmachine.slot.mining;

import net.sabafly.slotmachine.packet.MapCanvas;
import net.sabafly.slotmachine.slot.SlotMachineEngine;
import net.sabafly.slotmachine.slot.SlotMachineRenderer;
import net.sabafly.slotmachine.slot.pachinko.PachinkoBallAnimator;
import net.sabafly.slotmachine.slot.pachinko.PachinkoBoardArt;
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
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * 128x128 map renderer for P MINING RUSH.
 * Renders Minecraft-style sprite blocks, ores, 5-stage cracks, cave biomes, structure SP reaches,
 * 3x3 scrolling digital reels, TNT explosion revival, and shared realistic pachinko board art.
 */
public class MiningPachinkoRenderer implements SlotMachineRenderer {

    private static final Color BG_FRAME = new Color(0x0A, 0x0D, 0x14);
    private static final Color FRAME_BEVEL = new Color(0x1E, 0x29, 0x3B);
    private static final Color FRAME_EDGE = new Color(0x38, 0xBD, 0xF8);
    private static final Color DEBUG_TEXT = new Color(0xFF, 0x00, 0xFF);

    private static final Font DIGIT_FONT_MID = new Font(Font.SANS_SERIF, Font.BOLD, 16);
    private static final Font DIGIT_FONT_SIDE = new Font(Font.SANS_SERIF, Font.BOLD, 13);
    private static final Font BANNER_FONT = new Font(Font.SANS_SERIF, Font.BOLD, 8);
    private static final Font TINY_FONT = new Font(Font.SANS_SERIF, Font.BOLD, 7);

    private static final int LCD_X = 16;
    private static final int LCD_Y = 16;
    private static final int LCD_W = 80;
    private static final int LCD_H = 70;
    private static final int HUD_STRIP_H = 10;
    private static final int REEL_ROW_PITCH_Y = 20;

    private static final Shape PLAYFIELD_CLIP = buildPlayfieldClip();
    private static final BufferedImage STATIC_OVERLAY = buildStaticOverlay();

    // Sprite assets loaded from src/main/resources/assets/mining/
    private static final @Nullable BufferedImage BLOCK_STONE = PachinkoBoardArt.loadSprite("/assets/mining/blocks/stone.png");
    private static final @Nullable BufferedImage BLOCK_DEEPSLATE = PachinkoBoardArt.loadSprite("/assets/mining/blocks/deepslate.png");
    private static final @Nullable BufferedImage BLOCK_NETHERRACK = PachinkoBoardArt.loadSprite("/assets/mining/blocks/netherrack.png");

    private static final Map<MiningPachinkoSpec.OreResult, BufferedImage> ORE_SPRITES = loadOreSprites();
    private static final BufferedImage[] CRACK_SPRITES = loadCrackSprites();
    private static final Map<MiningPachinkoSpec.CaveBiome, BufferedImage> BIOME_SPRITES = loadBiomeSprites();
    private static final Map<MiningPachinkoSpec.StructureReach, BufferedImage> STRUCTURE_SPRITES = loadStructureSprites();

    private static Map<MiningPachinkoSpec.OreResult, BufferedImage> loadOreSprites() {
        Map<MiningPachinkoSpec.OreResult, BufferedImage> map = new EnumMap<>(MiningPachinkoSpec.OreResult.class);
        putIfPresent(map, MiningPachinkoSpec.OreResult.COAL, "/assets/mining/ores/coal.png");
        putIfPresent(map, MiningPachinkoSpec.OreResult.IRON, "/assets/mining/ores/iron.png");
        putIfPresent(map, MiningPachinkoSpec.OreResult.LAPIS, "/assets/mining/ores/lapis.png");
        putIfPresent(map, MiningPachinkoSpec.OreResult.REDSTONE, "/assets/mining/ores/redstone.png");
        putIfPresent(map, MiningPachinkoSpec.OreResult.GOLD, "/assets/mining/ores/gold.png");
        putIfPresent(map, MiningPachinkoSpec.OreResult.DIAMOND, "/assets/mining/ores/diamond.png");
        putIfPresent(map, MiningPachinkoSpec.OreResult.ANCIENT_DEBRIS, "/assets/mining/ores/ancient_debris.png");
        return map;
    }

    private static BufferedImage[] loadCrackSprites() {
        BufferedImage[] arr = new BufferedImage[5];
        for (int i = 0; i < 5; i++) {
            arr[i] = PachinkoBoardArt.loadSprite("/assets/mining/cracks/crack_" + i + ".png");
        }
        return arr;
    }

    private static Map<MiningPachinkoSpec.CaveBiome, BufferedImage> loadBiomeSprites() {
        Map<MiningPachinkoSpec.CaveBiome, BufferedImage> map = new EnumMap<>(MiningPachinkoSpec.CaveBiome.class);
        putIfPresent(map, MiningPachinkoSpec.CaveBiome.DRIPSTONE_CAVE, "/assets/mining/biomes/dripstone.png");
        putIfPresent(map, MiningPachinkoSpec.CaveBiome.LUSH_CAVE, "/assets/mining/biomes/lush_cave.png");
        putIfPresent(map, MiningPachinkoSpec.CaveBiome.AMETHYST_GEODE, "/assets/mining/biomes/amethyst.png");
        return map;
    }

    private static Map<MiningPachinkoSpec.StructureReach, BufferedImage> loadStructureSprites() {
        Map<MiningPachinkoSpec.StructureReach, BufferedImage> map = new EnumMap<>(MiningPachinkoSpec.StructureReach.class);
        putIfPresent(map, MiningPachinkoSpec.StructureReach.MINESHAFT, "/assets/mining/structures/mineshaft.png");
        putIfPresent(map, MiningPachinkoSpec.StructureReach.RUINED_PORTAL, "/assets/mining/structures/ruined_portal.png");
        putIfPresent(map, MiningPachinkoSpec.StructureReach.ANCIENT_CITY, "/assets/mining/structures/ancient_city.png");
        return map;
    }

    private static <K> void putIfPresent(Map<K, BufferedImage> map, K key, String path) {
        BufferedImage img = PachinkoBoardArt.loadSprite(path);
        if (img != null) {
            map.put(key, img);
        }
    }

    /**
     * Package-private verification hook for unit tests to confirm all bundled mining sprites loaded.
     */
    static boolean allSpritesLoaded() {
        if (BLOCK_STONE == null || BLOCK_DEEPSLATE == null || BLOCK_NETHERRACK == null) {
            return false;
        }
        for (BufferedImage c : CRACK_SPRITES) {
            if (c == null) return false;
        }
        return ORE_SPRITES.size() == 7 && BIOME_SPRITES.size() == 3 && STRUCTURE_SPRITES.size() == 3;
    }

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
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);

        // 1. Playfield background clipped to cabinet
        Shape oldClip = g.getClip();
        g.setClip(PLAYFIELD_CLIP);
        drawBoardBackground(g, s);

        // 2. Central first-person mining LCD
        drawMiningLcd(g, s, tick);

        // 3. Translucent rails/stage/windmill, sprite pockets, reserves, 1x1 nails, 2x2 balls
        PachinkoBoardArt.drawTranslucentRailsAndStage(g, LCD_X, LCD_Y, LCD_W, LCD_H, tick);
        PachinkoBoardArt.drawPockets(g, snap.denchuOpen(), snap.attackerOpen(), tick);
        drawReserves(g, s, tick);
        PachinkoBoardArt.drawNails(g, snap.settingId());
        PachinkoBoardArt.drawBalls(g, snap.balls());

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

    private void drawBoardBackground(Graphics2D g, MiningPachinkoState s) {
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

        g.setColor(new Color(0, 0, 0, 35));
        for (int y = 12; y < 122; y += 10) {
            g.drawLine(4, y, 108, y);
        }
    }

    private void drawMiningLcd(Graphics2D g, MiningPachinkoState s, long tick) {
        Shape prevClip = g.getClip();
        g.setClip(LCD_X, LCD_Y, LCD_W, LCD_H);

        // Background tunnel perspective + tiled block texture + biome sprite
        drawTunnelPerspective(g, s, tick);

        // Front target block sprite + ore sprite + 5-stage crack sprite
        drawTargetBlock(g, s);

        // Phase-specific overlays (structure sprites, pseudo, TNT, bonus judge, LT promote, push)
        switch (s.phase) {
            case STRUCTURE_SP -> drawStructureOverlay(g, s, tick);
            case PSEUDO_CONTINUE -> drawPseudoOverlay(g, s);
            case TNT_REVIVAL -> drawTntRevivalOverlay(g, s);
            case BONUS_JUDGE -> drawBonusJudgeOverlay(g, s, tick);
            case LT_PROMOTE -> drawLtPromoteOverlay(g, tick);
            case PUSH_CHANCE -> drawPushButtonOverlay(g, tick);
            default -> {
            }
        }

        // 3x3 scrolling digital reels (hand pickaxe is now a 3D ItemDisplay entity!)
        if (s.phase != MiningPachinkoState.Phase.PUSH_CHANCE
                && s.phase != MiningPachinkoState.Phase.LT_PROMOTE
                && s.phase != MiningPachinkoState.Phase.BONUS_JUDGE) {
            drawScrolling3x3Reels(g, s, tick);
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

    private @Nullable BufferedImage blockSpriteForMode(MiningPachinkoSpec.Mode mode) {
        return switch (mode) {
            case NETHER_LT -> BLOCK_NETHERRACK;
            case DEEPSLATE_RUSH -> BLOCK_DEEPSLATE;
            case OVERWORLD_NORMAL -> BLOCK_STONE;
        };
    }

    private void drawTunnelPerspective(Graphics2D g, MiningPachinkoState s, long tick) {
        BufferedImage tile = blockSpriteForMode(s.mode);
        if (tile != null) {
            for (int ty = LCD_Y; ty < LCD_Y + LCD_H; ty += 16) {
                for (int tx = LCD_X; tx < LCD_X + LCD_W; tx += 16) {
                    g.drawImage(tile, tx, ty, 16, 16, null);
                }
            }
            // Dim tunnel walls slightly so the front target block & 3x3 reels pop
            g.setColor(new Color(0, 0, 0, 105));
            g.fillRect(LCD_X, LCD_Y, LCD_W, LCD_H);
        } else {
            g.setColor(new Color(0x33, 0x41, 0x55));
            g.fillRect(LCD_X, LCD_Y, LCD_W, LCD_H);
        }

        // Floor shadow trapezoid
        Color floorTint = s.mode == MiningPachinkoSpec.Mode.NETHER_LT
                ? new Color(0xEA, 0x58, 0x0C, 125)
                : new Color(0x0F, 0x17, 0x2A, 120);
        g.setColor(floorTint);
        g.fillPolygon(
                new int[]{LCD_X, LCD_X + LCD_W, LCD_X + LCD_W - 14, LCD_X + 14},
                new int[]{LCD_Y + LCD_H, LCD_Y + LCD_H, LCD_Y + LCD_H - 16, LCD_Y + LCD_H - 16},
                4
        );

        // Tunnel perspective corners
        g.setColor(new Color(0, 0, 0, 120));
        g.drawLine(LCD_X, LCD_Y, LCD_X + 18, LCD_Y + 14);
        g.drawLine(LCD_X + LCD_W, LCD_Y, LCD_X + LCD_W - 18, LCD_Y + 14);
        g.drawLine(LCD_X, LCD_Y + LCD_H, LCD_X + 18, LCD_Y + LCD_H - 16);
        g.drawLine(LCD_X + LCD_W, LCD_Y + LCD_H, LCD_X + LCD_W - 18, LCD_Y + LCD_H - 16);

        // Cave biome sprite overlay (dripstone / lush cave / amethyst geode)
        if (s.mode == MiningPachinkoSpec.Mode.OVERWORLD_NORMAL && s.activeBiome != MiningPachinkoSpec.CaveBiome.NONE) {
            BufferedImage biomeImg = BIOME_SPRITES.get(s.activeBiome);
            if (biomeImg != null) {
                g.drawImage(biomeImg, LCD_X, LCD_Y, LCD_W, LCD_H, null);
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

    private void drawTargetBlock(Graphics2D g, MiningPachinkoState s) {
        int bx = LCD_X + 20;
        int by = LCD_Y + 15;
        int bw = 40;
        int bh = 40;

        BufferedImage blockSprite = blockSpriteForMode(s.mode);
        if (blockSprite != null) {
            g.drawImage(blockSprite, bx, by, bw, bh, null);
        } else {
            g.setColor(new Color(0x6B, 0x72, 0x80));
            g.fillRect(bx, by, bw, bh);
        }

        // Ore sprite overlay when revealed
        boolean showOre = s.phase == MiningPachinkoState.Phase.MISS_DWELL
                || s.phase == MiningPachinkoState.Phase.JACKPOT_INTRO
                || s.phase == MiningPachinkoState.Phase.JACKPOT_ROUND
                || s.phase == MiningPachinkoState.Phase.JACKPOT_END
                || (s.phase == MiningPachinkoState.Phase.TNT_REVIVAL && s.phaseTicks >= 20);
        if (showOre && s.currentOre != MiningPachinkoSpec.OreResult.STONE) {
            BufferedImage oreSprite = ORE_SPRITES.get(s.currentOre);
            if (oreSprite != null) {
                g.drawImage(oreSprite, bx, by, bw, bh, null);
            }
        }

        // 5-stage Minecraft crack sprite overlay while mining
        if (s.phase == MiningPachinkoState.Phase.MINING_SPIN
                || s.phase == MiningPachinkoState.Phase.REACH_ANNOUNCE
                || s.phase == MiningPachinkoState.Phase.STRUCTURE_SP) {
            int stage = Math.min(4, (s.phaseTicks / 6) % 5);
            BufferedImage crackImg = CRACK_SPRITES[stage];
            if (crackImg != null) {
                g.drawImage(crackImg, bx, by, bw, bh, null);
            }
        }

        // Subtle crisp dark edge framing the target block
        g.setColor(new Color(0, 0, 0, 140));
        g.drawRect(bx, by, bw - 1, bh - 1);
    }

    private void drawStructureOverlay(Graphics2D g, MiningPachinkoState s, long tick) {
        BufferedImage structImg = STRUCTURE_SPRITES.get(s.currentStructure);
        if (structImg != null) {
            g.drawImage(structImg, LCD_X, LCD_Y, LCD_W, LCD_H, null);
        }
        if (s.currentStructure == MiningPachinkoSpec.StructureReach.ANCIENT_CITY) {
            int r = 10 + (int) ((tick * 3) % 28);
            g.setColor(new Color(0x06, 0xB6, 0xD4, 165));
            g.drawOval(LCD_X + LCD_W / 2 - r, LCD_Y + LCD_H / 2 - r, r * 2, r * 2);
        } else if (s.currentStructure == MiningPachinkoSpec.StructureReach.RUINED_PORTAL) {
            g.setColor(new Color(0xA8, 0x55, 0xF7, 50 + (int) ((tick * 10) % 60)));
            g.fillRect(LCD_X + 20, LCD_Y + 14, 40, 42);
        }
        g.setFont(TINY_FONT);
        g.setColor(new Color(s.currentStructure.accentRgb()));
        g.drawString(s.currentStructure.label(), LCD_X + 4, LCD_Y + LCD_H - 3);
    }

    private void drawPseudoOverlay(Graphics2D g, MiningPachinkoState s) {
        g.setColor(new Color(0, 0, 0, 145));
        g.fillRect(LCD_X + 6, LCD_Y + 25, LCD_W - 12, 18);
        g.setColor(s.pseudoStep >= 3 ? new Color(0xFA, 0xCC, 0x15) : new Color(0x38, 0xBD, 0xF8));
        g.drawRect(LCD_X + 6, LCD_Y + 25, LCD_W - 12, 18);
        g.setFont(BANNER_FONT);
        g.drawString("NEXT x" + s.pseudoStep + "!", LCD_X + 18, LCD_Y + 37);
    }

    private void drawTntRevivalOverlay(Graphics2D g, MiningPachinkoState s) {
        int cx = LCD_X + LCD_W / 2;
        int cy = LCD_Y + LCD_H / 2;
        if (s.phaseTicks < 20) {
            boolean blink = (s.phaseTicks / 2) % 2 == 0;
            g.setColor(blink ? Color.WHITE : new Color(0xDC, 0x26, 0x26));
            g.fillRect(cx - 12, cy - 12, 24, 24);
            g.setColor(Color.WHITE);
            g.fillRect(cx - 12, cy - 4, 24, 8);
            g.setColor(Color.BLACK);
            g.setFont(TINY_FONT);
            g.drawString("TNT", cx - 8, cy + 3);
        } else {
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

    /**
     * Draws smooth vertical 3x3 scrolling digits clipped below the top depth HUD strip.
     */
    private void drawScrolling3x3Reels(Graphics2D g, MiningPachinkoState s, long tick) {
        int reelY = LCD_Y + HUD_STRIP_H;
        int reelH = LCD_H - HUD_STRIP_H;
        int centerRowY = reelY + (reelH - REEL_ROW_PITCH_Y) / 2;

        Shape oldClip = g.getClip();
        g.setClip(LCD_X, reelY, LCD_W, reelH);

        boolean reachActive = s.phase == MiningPachinkoState.Phase.REACH_ANNOUNCE
                || (s.currentSpinReach && s.reelStopped[0] && s.reelStopped[2]);
        boolean jackpotActive = s.phase == MiningPachinkoState.Phase.JACKPOT_INTRO
                || s.phase == MiningPachinkoState.Phase.JACKPOT_ROUND
                || s.phase == MiningPachinkoState.Phase.JACKPOT_END;

        // Subtle center payline glow on reach or jackpot
        if (reachActive || jackpotActive) {
            int alpha = ((tick / 2) % 2 == 0) ? 160 : 95;
            g.setColor(jackpotActive
                    ? new Color(0x38, 0xBD, 0xF8, alpha)
                    : new Color(0xFA, 0xCC, 0x15, alpha));
            g.setStroke(new BasicStroke(2f));
            g.drawLine(LCD_X + 4, centerRowY + 10, LCD_X + LCD_W - 4, centerRowY + 10);
            g.setStroke(new BasicStroke(1f));
        }

        for (int col = 0; col < 3; col++) {
            double offset = s.reelStopped[col]
                    ? MiningPachinkoStaging.findIndexOfDigit(col, s.displayDigits[col])
                    : s.reelOffset[col];
            int baseIndex = (int) Math.floor(offset);
            double frac = offset - baseIndex;
            int colX = LCD_X + 7 + col * 25;

            for (int rowDelta = -2; rowDelta <= 2; rowDelta++) {
                int stripIdx = Math.floorMod(baseIndex + rowDelta, MiningPachinkoStaging.REEL_LEN);
                int digit = MiningPachinkoStaging.digitAt(col, stripIdx);
                int drawY = (int) Math.round(centerRowY + (rowDelta - frac) * REEL_ROW_PITCH_Y);
                if (drawY + 18 < reelY || drawY > reelY + reelH) {
                    continue;
                }

                boolean isMid = (rowDelta == 0 && Math.abs(frac) < 0.35);
                g.setFont(isMid ? DIGIT_FONT_MID : DIGIT_FONT_SIDE);
                int dx = isMid ? colX : colX + 2;
                int baselineY = drawY + (isMid ? 15 : 14);

                Color baseColor = (digit == 7)
                        ? new Color(0x38, 0xBD, 0xF8)
                        : (digit % 2 == 1 ? new Color(0xFA, 0xCC, 0x15) : new Color(0xF8, 0xFA, 0xFC));
                if (isMid && s.phase == MiningPachinkoState.Phase.REACH_ANNOUNCE && col != 1 && ((tick / 2) % 2 == 0)) {
                    baseColor = new Color(0xEF, 0x44, 0x44);
                }
                int alpha = isMid ? 255 : 185;
                Color fill = new Color(baseColor.getRed(), baseColor.getGreen(), baseColor.getBlue(), alpha);
                Color outline = new Color(0, 0, 0, isMid ? 245 : 175);

                String text = Integer.toString(digit);
                g.setColor(outline);
                g.drawString(text, dx - 1, baselineY);
                g.drawString(text, dx + 1, baselineY);
                g.drawString(text, dx, baselineY - 1);
                g.drawString(text, dx, baselineY + 1);
                g.setColor(fill);
                g.drawString(text, dx, baselineY);
            }
        }

        g.setClip(oldClip);
    }

    private void drawDepthHudStrip(Graphics2D g, MiningPachinkoState s) {
        g.setColor(new Color(0, 0, 0, 155));
        g.fillRect(LCD_X, LCD_Y, LCD_W, HUD_STRIP_H);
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

    private void drawReserves(Graphics2D g, MiningPachinkoState s, long tick) {
        List<MiningPachinkoStaging.ReserveEntry> list = !s.denchuReserves.isEmpty() ? s.denchuReserves : s.hesoReserves;
        if (s.digestingReserveColor != null) {
            Color c = reserveColor(s.digestingReserveColor, tick);
            g.setColor(c);
            g.fillOval(53, 92, 6, 6);
            g.setColor(Color.WHITE);
            g.drawOval(53, 92, 6, 6);
        }
        for (int i = 0; i < Math.min(4, list.size()); i++) {
            MiningPachinkoStaging.ReserveEntry entry = list.get(i);
            Color c = reserveColor(entry.color(), tick);
            int rx = 20 + i * 10;
            int ry = 93;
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
