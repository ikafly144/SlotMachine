// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 ikafly144
package net.sabafly.slotmachine.slot.mining;

import net.sabafly.slotmachine.packet.MapCanvas;
import net.sabafly.slotmachine.packet.RenderScratch;
import net.sabafly.slotmachine.slot.SlotMachineEngine;
import net.sabafly.slotmachine.slot.SlotMachineRenderer;
import net.sabafly.slotmachine.slot.pachinko.PachinkoBallAnimator;
import net.sabafly.slotmachine.slot.pachinko.PachinkoBoardArt;
import org.jetbrains.annotations.Nullable;

import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Composite;
import java.awt.Font;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.Polygon;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.geom.AffineTransform;
import java.awt.geom.Area;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * 128x128 map renderer for P MINING RUSH.
 * Renders Minecraft-style sprite blocks, ores, glowing light-leaking cracks, deep-emerging cave biomes
 * and structure SP reaches, 1-block forward tunnel zoom, 3x3 3-line scrolling reels, Wither-style pearl
 * reserves & lane LEDs, and shared realistic pachinko board art.
 */
public class MiningPachinkoRenderer implements SlotMachineRenderer {

    private static final Color BG_FRAME = new Color(0x0A, 0x0D, 0x14);
    private static final Color FRAME_BEVEL = new Color(0x1E, 0x29, 0x3B);
    private static final Color FRAME_EDGE = new Color(0x38, 0xBD, 0xF8);
    private static final Color GOLD_COLOR = new Color(0xFF, 0xE0, 0x42);
    private static final Color DEBUG_TEXT = new Color(0xFF, 0x00, 0xFF);

    private static final Font GIANT_DIGIT_FONT = new Font(Font.SANS_SERIF, Font.BOLD, 42);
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
        canvas.beginFrame();
        if (!(engine instanceof MiningPachinkoEngine miningEngine)) {
            return;
        }
        MiningPachinkoEngine.RenderSnapshot snap = miningEngine.getRenderSnapshot();
        MiningPachinkoState s = snap.state();

        Graphics2D g = canvas.getGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_OFF);
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);

        // 1. Playfield background clipped to cabinet
        Shape oldClip = g.getClip();
        g.setClip(PLAYFIELD_CLIP);
        drawBoardBackground(g, s);

        // 2. Central first-person mining LCD
        drawMiningLcd(g, s, tick);

        // 3. Translucent rails/stage/windmill, Wither-style pearl reserves, sprite pockets, 1x1 nails, 2x2 balls
        PachinkoBoardArt.drawTranslucentRailsAndStage(g, LCD_X, LCD_Y, LCD_W, LCD_H, tick);
        drawPearlReserves(g, s, tick);
        PachinkoBoardArt.drawPockets(g, snap.denchuOpen(), snap.attackerOpen(), tick);
        PachinkoBoardArt.drawNails(g, snap.settingId());
        PachinkoBoardArt.drawBalls(g, snap.balls());
        drawRightShootBoardCue(g, s, tick);

        g.setClip(oldClip);

        // 4. Static cabinet frame overlay + reactive LEDs + shoot lane indicator LEDs (Wither QoL)
        g.drawImage(STATIC_OVERLAY, 0, 0, null);
        drawReactiveLeds(g, s, tick);
        drawLaneIndicatorLed(g, s, tick);

        // 5. Debug flag overlay
        if (miningEngine.isDebug()) {
            g.setFont(TINY_FONT);
            g.setColor(DEBUG_TEXT);
            String flag = miningEngine.getDebugFlagName();
            g.drawString("DBG:" + (flag != null ? flag : "AUTO"), 4, 126);
        }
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

        // Background tunnel perspective + 1-block forward zoom + deep-emerging cave biome
        drawTunnelPerspective(g, s, tick);

        float reachFadeReturn = 1.0f;
        if (s.phase == MiningPachinkoState.Phase.REACH_REVEAL) {
            int fadeSpan = Math.max(1, MiningPachinkoEngine.REACH_REVEAL_TICKS - MiningPachinkoEngine.REACH_REVEAL_FADE_START_TICK);
            float raw = (float) (s.phaseTicks - MiningPachinkoEngine.REACH_REVEAL_FADE_START_TICK) / fadeSpan;
            reachFadeReturn = Math.max(0.0f, Math.min(1.0f, raw));
        }

        // Keep structure backdrop alive behind the shattered center during REACH_REVEAL (no jarring screen cut!)
        if (s.phase == MiningPachinkoState.Phase.REACH_REVEAL && s.currentStructure != MiningPachinkoSpec.StructureReach.NONE) {
            BufferedImage structImg = structureSpriteFor(s.currentStructure);
            if (structImg != null) {
                Composite prevComp = g.getComposite();
                g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, 0.72f * (1.0f - reachFadeReturn * 0.6f)));
                g.drawImage(structImg, LCD_X, LCD_Y, LCD_W, LCD_H, null);
                g.setComposite(prevComp);
            }
        }

        // Front target block sprite (hidden during STRUCTURE_SP, PUSH_CHANCE over structure, and REACH_REVEAL start)
        boolean structureDuringPush = s.phase == MiningPachinkoState.Phase.PUSH_CHANCE
                && s.currentStructure != MiningPachinkoSpec.StructureReach.NONE;
        boolean hideGenericBlock = (s.phase == MiningPachinkoState.Phase.STRUCTURE_SP && !(s.pickaxeDropTicks > 0 && s.phaseTicks == 0))
                || structureDuringPush
                || (s.phase == MiningPachinkoState.Phase.REACH_REVEAL && reachFadeReturn <= 0.01f);
        if (!hideGenericBlock) {
            if (s.phase == MiningPachinkoState.Phase.REACH_REVEAL) {
                Composite prevComp = g.getComposite();
                g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, reachFadeReturn));
                drawTargetBlock(g, s, tick);
                g.setComposite(prevComp);
            } else {
                drawTargetBlock(g, s, tick);
            }
        }

        // Phase-specific overlays
        switch (s.phase) {
            case STRUCTURE_SP -> drawStructureOverlay(g, s, tick, false);
            case REACH_REVEAL -> drawReachRevealOverlay(g, s, tick, reachFadeReturn);
            case PSEUDO_CONTINUE -> drawPseudoOverlay(g, s);
            case TNT_REVIVAL -> drawTntRevivalOverlay(g, s);
            case BONUS_JUDGE -> drawBonusJudgeOverlay(g, s, tick);
            case LT_PROMOTE -> drawLtPromoteOverlay(g, tick);
            case YUTIME_ENTRY -> drawYutimeEntryOverlay(g, tick);
            case PUSH_CHANCE -> {
                if (structureDuringPush) {
                    drawStructureOverlay(g, s, tick, true);
                }
                drawPushButtonOverlay(g, s, tick);
            }
            default -> {
            }
        }

        // 3x3 3-line scrolling digital reels (cross-fades back in as the giant digit fades out!)
        if (s.phase != MiningPachinkoState.Phase.PUSH_CHANCE
                && s.phase != MiningPachinkoState.Phase.LT_PROMOTE
                && s.phase != MiningPachinkoState.Phase.BONUS_JUDGE
                && s.phase != MiningPachinkoState.Phase.SUDDEN_EVENT
                && s.phase != MiningPachinkoState.Phase.YUTIME_ENTRY) {
            if (s.phase == MiningPachinkoState.Phase.REACH_REVEAL) {
                if (reachFadeReturn > 0.01f) {
                    Composite prevComp = g.getComposite();
                    g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, reachFadeReturn));
                    drawScrolling3x3Reels(g, s, tick);
                    g.setComposite(prevComp);
                }
            } else {
                drawScrolling3x3Reels(g, s, tick);
            }
        }

        // Sudden blackout / darkness / drop / torch-out full-LCD choreography
        if (s.phase == MiningPachinkoState.Phase.SUDDEN_EVENT) {
            drawSuddenEventOverlay(g, s, tick);
        }

        // Top-of-LCD compact depth Y strip + Countdown / Yutime badge (hidden during sudden blackout/darkness)
        if (s.phase != MiningPachinkoState.Phase.SUDDEN_EVENT) {
            drawDepthHudStrip(g, s);
            if (s.countdownActive) {
                drawCountdownOverlay(g, s, tick);
            } else if (s.mode == MiningPachinkoSpec.Mode.OVERWORLD_NORMAL) {
                int ytRem = MiningPachinkoSpec.YUTIME_TRIGGER_SPINS - s.yutimeNormalSpins;
                if (ytRem >= 1 && ytRem <= MiningPachinkoSpec.YUTIME_COUNTDOWN_START) {
                    drawYutimeCountdownBadge(g, ytRem, tick);
                }
            }
        }

        // 7-Digit Rewrite / Multi-Line Upgrade lightning slash flash
        if (s.digitRewriteFlashTicks > 0) {
            drawLightningRewriteFlash(g, s, tick);
        }

        // Left-shoot warning border
        if (s.leftShootWarningTicks > 0 && ((tick / 3) % 2 == 0)) {
            g.setColor(new Color(239, 68, 68, 185));
            g.setStroke(new BasicStroke(2f));
            g.drawRect(LCD_X + 1, LCD_Y + 1, LCD_W - 2, LCD_H - 2);
            g.setStroke(new BasicStroke(1f));
        }

        // Full-LCD TNT explosion flash
        if (s.tntExplosionFlashTicks > 0) {
            int alpha = Math.min(220, s.tntExplosionFlashTicks * 14);
            g.setColor(new Color(0xFF, 0xEE, 0xAA, alpha));
            g.fillRect(LCD_X, LCD_Y, LCD_W, LCD_H);
        }

        // Rainbow P-Flash instant win announcement overlay
        if (s.pFlashTicks > 0) {
            drawPFlashOverlay(g, s, tick);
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
        if (s.pFlashTicks > 0) {
            bezel = rainbowColor(tick * 2);
        } else if (s.sakibareFlashTicks > 0 && ((tick / 2) % 2 == 0)) {
            bezel = new Color(0xFF, 0x22, 0x22);
        } else if (s.phase == MiningPachinkoState.Phase.YUTIME_ENTRY) {
            bezel = ((tick / 2) % 2 == 0) ? GOLD_COLOR : new Color(0x38, 0xBD, 0xF8);
        } else if (s.phase == MiningPachinkoState.Phase.STRUCTURE_SP && !(s.pickaxeDropTicks > 0 && s.phaseTicks == 0)) {
            int stage3Tick = s.mode.isRush() ? 38 : 69;
            if (s.phaseTicks >= stage3Tick && ((tick / 2) % 2 == 0)) {
                bezel = GOLD_COLOR;
            }
        } else if (s.mode == MiningPachinkoSpec.Mode.OVERWORLD_NORMAL) {
            int ytRem = MiningPachinkoSpec.YUTIME_TRIGGER_SPINS - s.yutimeNormalSpins;
            if (ytRem >= 1 && ytRem <= MiningPachinkoSpec.YUTIME_EMPHASIS_THRESHOLD && ((tick / 4) % 2 == 0)) {
                bezel = ytRem <= 10 ? new Color(0xEF, 0x44, 0x44) : GOLD_COLOR;
            }
        }
        g.setColor(bezel);
        g.drawRect(LCD_X - 1, LCD_Y - 1, LCD_W + 1, LCD_H + 1);
    }

    private @Nullable BufferedImage blockSpriteForMode(MiningPachinkoSpec.Mode mode) {
        BufferedImage cached = MinecraftAssetCache.getBlock(mode);
        if (cached != null) {
            return cached;
        }
        return switch (mode) {
            case NETHER_LT -> BLOCK_NETHERRACK;
            case DEEPSLATE_RUSH -> BLOCK_DEEPSLATE;
            case OVERWORLD_NORMAL -> BLOCK_STONE;
        };
    }

    private @Nullable BufferedImage oreSpriteFor(MiningPachinkoSpec.Mode mode, MiningPachinkoSpec.OreResult ore) {
        BufferedImage cached = MinecraftAssetCache.getOre(mode, ore);
        if (cached != null) {
            return cached;
        }
        if (mode == MiningPachinkoSpec.Mode.NETHER_LT && ore != MiningPachinkoSpec.OreResult.ANCIENT_DEBRIS) {
            return ORE_SPRITES.get(MiningPachinkoSpec.OreResult.GOLD);
        }
        return ORE_SPRITES.get(ore);
    }

    private @Nullable BufferedImage crackSpriteFor(int stage) {
        BufferedImage cached = MinecraftAssetCache.getCrack(stage);
        if (cached != null) {
            return cached;
        }
        return (stage >= 0 && stage < CRACK_SPRITES.length) ? CRACK_SPRITES[stage] : null;
    }

    private @Nullable BufferedImage biomeSpriteFor(MiningPachinkoSpec.CaveBiome biome) {
        BufferedImage cached = MinecraftAssetCache.getBiome(biome);
        return cached != null ? cached : BIOME_SPRITES.get(biome);
    }

    private @Nullable BufferedImage structureSpriteFor(MiningPachinkoSpec.StructureReach structure) {
        BufferedImage cached = MinecraftAssetCache.getStructure(structure);
        return cached != null ? cached : STRUCTURE_SPRITES.get(structure);
    }

    private double advanceProgress(MiningPachinkoState s) {
        if (s.tunnelAdvanceTicks <= 0) {
            return 1.0;
        }
        double raw = 1.0 - (double) s.tunnelAdvanceTicks / Math.max(1, s.tunnelAdvanceDuration);
        double clamped = Math.max(0.0, Math.min(1.0, raw));
        return 1.0 - Math.pow(1.0 - clamped, 2.0);
    }

    private double sceneRevealProgress(MiningPachinkoState s) {
        if (s.sceneRevealTicks <= 0) {
            return 1.0;
        }
        double raw = 1.0 - (double) s.sceneRevealTicks / Math.max(1, s.sceneRevealDuration);
        double clamped = Math.max(0.0, Math.min(1.0, raw));
        return 1.0 - Math.pow(1.0 - clamped, 2.0);
    }

    private void drawEmergingSprite(Graphics2D g, BufferedImage img, double reveal) {
        if (reveal >= 0.99) {
            g.drawImage(img, LCD_X, LCD_Y, LCD_W, LCD_H, null);
            return;
        }
        // Emerge from deep in the tunnel (42% -> 100% scale, fading in from shadow)
        double scale = 0.42 + 0.58 * reveal;
        int w = Math.max(12, (int) Math.round(LCD_W * scale));
        int h = Math.max(12, (int) Math.round(LCD_H * scale));
        int x = LCD_X + (LCD_W - w) / 2;
        int y = LCD_Y + (LCD_H - h) / 2;
        g.drawImage(img, x, y, w, h, null);
        int veilAlpha = (int) Math.round((1.0 - reveal) * 140);
        if (veilAlpha > 4) {
            g.setColor(new Color(0, 0, 0, veilAlpha));
            g.fillRect(x, y, w, h);
        }
    }

    private void drawTunnelPerspective(Graphics2D g, MiningPachinkoState s, long tick) {
        BufferedImage tile = blockSpriteForMode(s.mode);
        double adv = advanceProgress(s);
        int scrollShift = s.tunnelAdvanceTicks > 0 ? (int) Math.round(adv * 8) : 0;

        if (tile != null) {
            for (int ty = LCD_Y - 16; ty < LCD_Y + LCD_H + 16; ty += 16) {
                for (int tx = LCD_X - 16; tx < LCD_X + LCD_W + 16; tx += 16) {
                    g.drawImage(tile, tx + (scrollShift / 2), ty + scrollShift, 16, 16, null);
                }
            }
            g.setColor(new Color(0, 0, 0, 108));
            g.fillRect(LCD_X, LCD_Y, LCD_W, LCD_H);
        } else {
            g.setColor(new Color(0x33, 0x41, 0x55));
            g.fillRect(LCD_X, LCD_Y, LCD_W, LCD_H);
        }

        // Expanding perspective tunnel ring when stepping forward 1 block
        int insetX = s.tunnelAdvanceTicks > 0 ? (int) Math.round(24 - adv * 8) : 18;
        int insetTop = s.tunnelAdvanceTicks > 0 ? (int) Math.round(18 - adv * 5) : 14;
        int insetBot = s.tunnelAdvanceTicks > 0 ? (int) Math.round(20 - adv * 5) : 16;

        Color floorTint = s.mode == MiningPachinkoSpec.Mode.NETHER_LT
                ? new Color(0xEA, 0x58, 0x0C, 125)
                : new Color(0x0F, 0x17, 0x2A, 120);
        g.setColor(floorTint);
        g.fillPolygon(
                new int[]{LCD_X, LCD_X + LCD_W, LCD_X + LCD_W - insetX, LCD_X + insetX},
                new int[]{LCD_Y + LCD_H, LCD_Y + LCD_H, LCD_Y + LCD_H - insetBot, LCD_Y + LCD_H - insetBot},
                4
        );

        g.setColor(new Color(0, 0, 0, 125));
        g.drawLine(LCD_X, LCD_Y, LCD_X + insetX, LCD_Y + insetTop);
        g.drawLine(LCD_X + LCD_W, LCD_Y, LCD_X + LCD_W - insetX, LCD_Y + insetTop);
        g.drawLine(LCD_X, LCD_Y + LCD_H, LCD_X + insetX, LCD_Y + LCD_H - insetBot);
        g.drawLine(LCD_X + LCD_W, LCD_Y + LCD_H, LCD_X + LCD_W - insetX, LCD_Y + LCD_H - insetBot);
        if (s.tunnelAdvanceTicks > 0) {
            // Subtle depth frame zooming past the camera
            int ringX = LCD_X + (int) Math.round(16 * (1.0 - adv));
            int ringY = LCD_Y + (int) Math.round(12 * (1.0 - adv));
            int ringW = LCD_W - (int) Math.round(32 * (1.0 - adv));
            int ringH = LCD_H - (int) Math.round(24 * (1.0 - adv));
            g.setColor(new Color(255, 255, 255, (int) Math.round((1.0 - adv) * 65)));
            g.drawRect(ringX, ringY, Math.max(4, ringW), Math.max(4, ringH));
        }

        // Cave biome sprite emerging from the depth of the tunnel
        if (s.mode == MiningPachinkoSpec.Mode.OVERWORLD_NORMAL && s.activeBiome != MiningPachinkoSpec.CaveBiome.NONE) {
            BufferedImage biomeImg = biomeSpriteFor(s.activeBiome);
            if (biomeImg != null) {
                drawEmergingSprite(g, biomeImg, sceneRevealProgress(s));
            }
        }

        // Nether lava shimmer particles (throttled when idle & unseated for low DirtyRect bandwidth)
        if (s.mode == MiningPachinkoSpec.Mode.NETHER_LT) {
            boolean idleAmbient = s.phase == MiningPachinkoState.Phase.IDLE && !s.seated;
            long step = idleAmbient ? (tick / 8L) : tick;
            g.setColor(new Color(0xFB, 0xBF, 0x24));
            for (int i = 0; i < 6; i++) {
                int sx = LCD_X + 6 + ((int) (step * 2 + i * 15) % (LCD_W - 12));
                int sy = LCD_Y + LCD_H - 4 - ((int) (step + i * 9) % 14);
                g.fillRect(sx, sy, 2, 2);
            }
        }
    }

    private void drawTargetBlock(Graphics2D g, MiningPachinkoState s, long tick) {
        double adv = advanceProgress(s);
        int size = s.tunnelAdvanceTicks > 0 ? (int) Math.round(18 + adv * 22) : 40;
        int cx = LCD_X + LCD_W / 2;
        int cy = LCD_Y + 35;
        int bx = cx - size / 2;
        int by = cy - size / 2;

        BufferedImage blockSprite = blockSpriteForMode(s.mode);
        if (blockSprite != null) {
            g.drawImage(blockSprite, bx, by, size, size, null);
        } else {
            g.setColor(new Color(0x6B, 0x72, 0x80));
            g.fillRect(bx, by, size, size);
        }

        // Ore sprite overlay while mining the ore or during jackpot/TNT reveal (never lingers in MISS_DWELL)
        boolean showOre = s.phase == MiningPachinkoState.Phase.ORE_MINE
                || s.phase == MiningPachinkoState.Phase.JACKPOT_INTRO
                || s.phase == MiningPachinkoState.Phase.JACKPOT_ROUND
                || s.phase == MiningPachinkoState.Phase.JACKPOT_END
                || (s.phase == MiningPachinkoState.Phase.TNT_REVIVAL && s.phaseTicks >= 20);
        if (showOre && s.currentOre != MiningPachinkoSpec.OreResult.STONE) {
            BufferedImage oreSprite = oreSpriteFor(s.mode, s.currentOre);
            if (oreSprite != null) {
                g.drawImage(oreSprite, bx, by, size, size, null);
            }
        }

        // 5-stage Minecraft crack sprite progressing monotonically 0..4 (never wrapping back to 0)
        int crackStage = computeCrackStage(s);
        if (crackStage >= 0) {
            drawGlowingCracks(g, s, bx, by, size, crackStage, tick);
        }

        // Flying 2D rock debris chips during early forward-advance zoom
        if (s.tunnelAdvanceTicks > 0 && adv < 0.55) {
            Color chipCol = s.mode == MiningPachinkoSpec.Mode.NETHER_LT
                    ? new Color(0xB9, 0x1C, 0x1C)
                    : (s.mode == MiningPachinkoSpec.Mode.DEEPSLATE_RUSH
                    ? new Color(0x47, 0x55, 0x69)
                    : new Color(0x94, 0xA3, 0xB8));
            g.setColor(chipCol);
            int spread = (int) Math.round(14 + adv * 28);
            g.fillRect(cx - spread, cy - spread / 2, 3, 3);
            g.fillRect(cx + spread - 3, cy - spread / 3, 3, 3);
            g.fillRect(cx - spread / 2, cy + spread / 2, 3, 3);
            g.fillRect(cx + spread / 2, cy + spread / 3, 3, 3);
        }

        // Subtle crisp dark edge framing the target block
        g.setColor(new Color(0, 0, 0, 140));
        g.drawRect(bx, by, size - 1, size - 1);
    }

    /**
     * Computes monotonic crack stage (0..4, or -1 if no cracks). Clamps at 4 so cracks never wrap back to 0.
     */
    static int computeCrackStage(MiningPachinkoState s) {
        return switch (s.phase) {
            case MINING_SPIN -> {
                int expected = (s.mode == MiningPachinkoSpec.Mode.NETHER_LT) ? 22 : 32;
                yield Math.max(0, Math.min(4, (s.phaseTicks * 5) / expected));
            }
            case ORE_MINE -> s.tunnelAdvanceTicks > 0
                    ? -1
                    : Math.max(0, Math.min(4, (s.phaseTicks * 5) / Math.max(1, MiningPachinkoEngine.ORE_MINE_TICKS)));
            case REACH_ANNOUNCE -> Math.max(2, Math.min(4, 2 + (s.phaseTicks * 3) / 24));
            case STRUCTURE_SP -> {
                if (s.pickaxeDropTicks > 0 && s.phaseTicks == 0) {
                    yield -1;
                }
                int dur = s.mode.isRush() ? MiningPachinkoEngine.STRUCTURE_SP_RUSH_TICKS : MiningPachinkoEngine.STRUCTURE_SP_TICKS;
                yield Math.max(0, Math.min(4, (s.phaseTicks * 5) / dur));
            }
            case REACH_REVEAL -> s.phaseTicks < MiningPachinkoEngine.REACH_REVEAL_SHATTER_TICK
                    ? Math.max(0, Math.min(4, (s.phaseTicks * 5) / Math.max(1, MiningPachinkoEngine.REACH_REVEAL_SHATTER_TICK)))
                    : -1;
            case JACKPOT_ROUND -> Math.max(0, Math.min(4, ((s.phaseTicks % 7) * 5) / 6));
            default -> -1;
        };
    }

    /**
     * Draws Minecraft crack sprite with expectation-colored light leaking through the crack seams.
     */
    private void drawGlowingCracks(Graphics2D g, MiningPachinkoState s, int bx, int by, int size, int stage, long tick) {
        BufferedImage crackImg = crackSpriteFor(stage);
        if (crackImg == null) {
            return;
        }
        MiningPachinkoStaging.ReserveColor expColor = s.digestingReserveColor != null
                ? s.digestingReserveColor
                : (s.mode.isRush() ? MiningPachinkoStaging.ReserveColor.GOLD : MiningPachinkoStaging.ReserveColor.WHITE);
        Color glow = reserveColor(expColor, tick);
        boolean hot = expColor.isHot() || s.currentSpinSakibare || s.phase == MiningPachinkoState.Phase.STRUCTURE_SP;
        boolean pulse = ((tick / 2) % 2 == 0);

        // Soft ambient light leak behind the crack center as digging deepens
        if (stage >= 1) {
            int haloR = Math.max(4, (size * (stage + 1)) / 10);
            int haloAlpha = Math.min(175, (hot ? 55 : 28) * stage + (pulse && hot ? 35 : 0));
            g.setColor(new Color(glow.getRed(), glow.getGreen(), glow.getBlue(), haloAlpha));
            g.fillOval(bx + size / 2 - haloR, by + size / 2 - haloR, haloR * 2, haloR * 2);
        }

        // Base dark crack pixels
        g.drawImage(crackImg, bx, by, size, size, null);

        // Light leaking right through the crack seams (scaled 16x16 crack mask)
        int leakAlpha = Math.min(245, (hot ? 68 : 36) * (stage + 1) + (pulse ? 30 : 0));
        Color seamLight = new Color(glow.getRed(), glow.getGreen(), glow.getBlue(), leakAlpha);
        Color coreLight = new Color(255, 255, 255, Math.min(230, leakAlpha));
        g.setColor(seamLight);
        int cw = crackImg.getWidth();
        int ch = crackImg.getHeight();
        for (int py = 0; py < ch; py++) {
            for (int px = 0; px < cw; px++) {
                int argb = crackImg.getRGB(px, py);
                if (((argb >>> 24) & 0xFF) > 64) {
                    int dx = bx + (px * size) / cw;
                    int dy = by + (py * size) / ch;
                    int pw = Math.max(1, size / cw);
                    int ph = Math.max(1, size / ch);
                    g.setColor((hot && stage >= 3 && pulse && ((px + py) % 2 == 0)) ? coreLight : seamLight);
                    g.fillRect(dx, dy, pw, ph);
                }
            }
        }

        // Radiating light rays & sparkles on hot foreshadowing
        if (hot && stage >= 2) {
            int cx = bx + size / 2;
            int cy = by + size / 2;
            int rayLen = 8 + stage * 3 + (pulse ? 3 : 0);
            g.setColor(new Color(glow.getRed(), glow.getGreen(), glow.getBlue(), 165));
            g.drawLine(cx - rayLen, cy, cx + rayLen, cy);
            g.drawLine(cx, cy - rayLen, cx, cy + rayLen);
            if (stage >= 3) {
                int diag = (rayLen * 7) / 10;
                g.drawLine(cx - diag, cy - diag, cx + diag, cy + diag);
                g.drawLine(cx + diag, cy - diag, cx - diag, cy + diag);
            }
        }
    }

    private void drawStructureOverlay(Graphics2D g, MiningPachinkoState s, long tick, boolean forceFinalStage) {
        if (!forceFinalStage && s.pickaxeDropTicks > 0 && s.phaseTicks == 0) {
            // Wait for pickaxe mechanism slam & retreat before revealing the structure scene
            return;
        }
        BufferedImage structImg = structureSpriteFor(s.currentStructure);
        double reveal = forceFinalStage ? 1.0 : sceneRevealProgress(s);
        if (structImg != null) {
            drawEmergingSprite(g, structImg, reveal);
        }

        boolean rush = s.mode.isRush();
        int dur = rush ? MiningPachinkoEngine.STRUCTURE_SP_RUSH_TICKS : MiningPachinkoEngine.STRUCTURE_SP_TICKS;
        int stage2Tick = rush ? 18 : 33;
        int stage3Tick = rush ? 38 : 69;
        int stageIdx = forceFinalStage ? 2
                : ((s.phaseTicks < stage2Tick) ? 0 : ((s.phaseTicks < stage3Tick) ? 1 : 2));
        int cx = LCD_X + LCD_W / 2;
        int cy = LCD_Y + 37;
        boolean pulse = ((tick / 2) % 2 == 0);
        int crackStage = Math.max(0, Math.min(4, (s.phaseTicks * 5) / Math.max(1, dur)));

        switch (s.currentStructure) {
            case MINESHAFT -> {
                if (stageIdx == 0) {
                    // Stage 1: Advancing down the rails into the mineshaft
                    g.setColor(new Color(0x92, 0x40, 0x0E, 180));
                    g.drawLine(cx - 18, LCD_Y + LCD_H - 6, cx - 6, cy + 4);
                    g.drawLine(cx + 18, LCD_Y + LCD_H - 6, cx + 6, cy + 4);
                } else if (stageIdx == 1) {
                    // Stage 2: Breaking wooden plank barricade & cobwebs
                    g.setColor(new Color(0x78, 0x35, 0x0F));
                    g.fillRect(cx - 17, cy - 11, 34, 6);
                    g.fillRect(cx - 17, cy + 3, 34, 6);
                    g.setColor(new Color(0xE2, 0xE8, 0xF0, 170));
                    g.drawLine(cx - 16, cy - 12, cx + 16, cy + 10);
                    g.drawLine(cx + 16, cy - 12, cx - 16, cy + 10);
                    drawGlowingCracks(g, s, cx - 16, cy - 12, 32, Math.min(4, crackStage + 1), tick);
                } else {
                    // Stage 3: Cracking the Minecart Chest / Gold Ore treasure!
                    g.setColor(new Color(0x47, 0x55, 0x69));
                    g.fillRect(cx - 14, cy + 2, 28, 12);
                    g.setColor(new Color(0xB4, 0x53, 0x09));
                    g.fillRect(cx - 11, cy - 12, 22, 16);
                    g.setColor(pulse ? GOLD_COLOR : new Color(0xF5, 0x9E, 0x0B));
                    g.drawRect(cx - 11, cy - 12, 22, 16);
                    g.fillRect(cx - 2, cy - 5, 4, 4);
                    drawGlowingCracks(g, s, cx - 12, cy - 12, 24, 4, tick);
                }
            }
            case RUINED_PORTAL -> {
                // Obsidian portal frame in center
                g.setColor(new Color(0x1E, 0x10, 0x30));
                g.fillRect(cx - 16, cy - 17, 32, 34);
                g.setColor(new Color(0x58, 0x1C, 0x87));
                g.drawRect(cx - 16, cy - 17, 32, 34);
                if (stageIdx == 0) {
                    // Stage 1: Approaching cold obsidian frame
                    g.setColor(new Color(0x09, 0x09, 0x0E));
                    g.fillRect(cx - 11, cy - 12, 22, 24);
                } else if (stageIdx == 1) {
                    // Stage 2: Crying obsidian sparks charging the portal
                    g.setColor(new Color(0x3B, 0x07, 0x64, 180));
                    g.fillRect(cx - 11, cy - 12, 22, 24);
                    g.setColor(pulse ? new Color(0xE8, 0x79, 0xF9) : new Color(0xA8, 0x55, 0xF7));
                    g.drawRect(cx - 11, cy - 12, 22, 24);
                    drawGlowingCracks(g, s, cx - 12, cy - 12, 24, Math.min(4, crackStage + 1), tick);
                } else {
                    // Stage 3: Ignited purple swirling vortex!
                    g.setColor(new Color(0x93, 0x33, 0xEA, 220));
                    g.fillRect(cx - 11, cy - 12, 22, 24);
                    int r = 4 + (int) ((tick * 2) % 10);
                    g.setColor(pulse ? Color.WHITE : new Color(0xF0, 0xAB, 0xFC));
                    g.drawOval(cx - r, cy - r, r * 2, r * 2);
                }
            }
            case ANCIENT_CITY -> {
                if (stageIdx == 0) {
                    // Stage 1: Entering sculk depths
                    g.setColor(new Color(0x06, 0xB6, 0xD4, 140));
                    g.drawOval(cx - 12, cy - 12, 24, 24);
                } else if (stageIdx == 1) {
                    // Stage 2: Enduring expanding sculk sonic shockwaves
                    int r = 8 + (int) ((tick * 3) % 24);
                    g.setColor(new Color(0x22, 0xD3, 0xEE, 210));
                    g.setStroke(new BasicStroke(2f));
                    g.drawOval(cx - r, cy - r, r * 2, r * 2);
                    g.setStroke(new BasicStroke(1f));
                } else {
                    // Stage 3: Breaching the reinforced deepslate & ancient treasure core!
                    g.setColor(new Color(0x0F, 0x17, 0x2A));
                    g.fillRect(cx - 14, cy - 14, 28, 28);
                    g.setColor(pulse ? new Color(0x38, 0xBD, 0xF8) : new Color(0x06, 0xB6, 0xD4));
                    g.drawRect(cx - 14, cy - 14, 28, 28);
                    BufferedImage dia = oreSpriteFor(s.mode, MiningPachinkoSpec.OreResult.DIAMOND);
                    if (dia != null) {
                        g.drawImage(dia, cx - 11, cy - 11, 22, 22, null);
                    }
                    drawGlowingCracks(g, s, cx - 12, cy - 12, 24, 4, tick);
                }
            }
            default -> {
            }
        }

        // Act 3 climax heartbeat border glow
        if (stageIdx == 2 && !forceFinalStage) {
            int glowAlpha = pulse ? 145 : 75;
            Color accent = new Color(s.currentStructure.accentRgb());
            g.setColor(new Color(accent.getRed(), accent.getGreen(), accent.getBlue(), glowAlpha));
            g.setStroke(new BasicStroke(2f));
            g.drawRect(LCD_X + 1, LCD_Y + HUD_STRIP_H + 1, LCD_W - 2, LCD_H - HUD_STRIP_H - 2);
            g.setStroke(new BasicStroke(1f));
        }

        // Centered 3-step progress dots (zero text caption)
        int dotsW = 24;
        int dotsX = LCD_X + (LCD_W - dotsW) / 2;
        int dotsY = LCD_Y + LCD_H - 9;
        g.setColor(new Color(0, 0, 0, 155));
        g.fillRoundRect(dotsX - 4, dotsY - 2, dotsW + 8, 8, 4, 4);
        Color activeDot = new Color(s.currentStructure.accentRgb());
        for (int i = 0; i < 3; i++) {
            g.setColor(i <= stageIdx ? (i == 2 ? GOLD_COLOR : activeDot) : new Color(0x47, 0x55, 0x69));
            g.fillOval(dotsX + i * 9, dotsY, 4, 4);
        }
    }

    /**
     * Eva-style outcome reveal without switching screens: keeps the cave/structure scene intact,
     * scatters shattered block debris outward, emerges a giant outcome digit from deep inside the
     * broken wall, and smoothly cross-fades it out as the 3x3 reels fade back in.
     */
    private void drawReachRevealOverlay(Graphics2D g, MiningPachinkoState s, long tick, float reachFadeReturn) {
        if (reachFadeReturn >= 0.99f) {
            return;
        }
        int cx = LCD_X + LCD_W / 2;
        int cy = LCD_Y + LCD_H / 2 + 2;
        boolean pulse = ((tick / 2) % 2 == 0);

        // Phase A: Dramatic pre-shatter zoom (1.0x -> 1.35x) + screen shake + cracks + leaking light rays
        if (s.phaseTicks < MiningPachinkoEngine.REACH_REVEAL_SHATTER_TICK) {
            double p = (double) s.phaseTicks / Math.max(1, MiningPachinkoEngine.REACH_REVEAL_SHATTER_TICK);
            double zoom = 1.0 + 0.35 * p;
            int size = (int) Math.round(40 * zoom);
            int amp = p > 0.65 ? 3 : (p > 0.30 ? 2 : 1);
            int sx = ((s.phaseTicks % 2 == 0) ? amp : -amp);
            int sy = (((s.phaseTicks / 2) % 2 == 0) ? Math.max(1, amp - 1) : -Math.max(1, amp - 1));
            int bx = cx - size / 2 + sx;
            int by = cy - size / 2 + sy;

            BufferedImage blockSprite = blockSpriteForMode(s.mode);
            if (blockSprite != null) {
                g.drawImage(blockSprite, bx, by, size, size, null);
            } else {
                g.setColor(new Color(0x6B, 0x72, 0x80));
                g.fillRect(bx, by, size, size);
            }
            int stage = Math.max(0, Math.min(4, (int) (p * 5.0)));
            drawGlowingCracks(g, s, bx, by, size, stage, tick);

            // Light rays leaking out through the widening cracks
            Color rayCol = s.pFlashTicks > 0
                    ? rainbowColor(tick * 2)
                    : (s.revealWin || (s.digestingReserveColor != null && s.digestingReserveColor.isHot())
                    ? (s.revealDigit == 7 ? new Color(0x38, 0xBD, 0xF8) : GOLD_COLOR)
                    : new Color(0xE2, 0xE8, 0xF0));
            int rayAlpha = Math.min(230, (int) Math.round(65 + 165 * p));
            g.setColor(new Color(rayCol.getRed(), rayCol.getGreen(), rayCol.getBlue(), rayAlpha));
            int rayLen = (int) Math.round(10 + p * 30);
            int numRays = p > 0.5 ? 8 : 4;
            for (int i = 0; i < numRays; i++) {
                double ang = (i * (Math.PI * 2.0 / numRays)) + (s.phaseTicks * 0.06);
                int x2 = cx + sx + (int) Math.round(Math.cos(ang) * rayLen);
                int y2 = cy + sy + (int) Math.round(Math.sin(ang) * rayLen);
                g.drawLine(cx + sx, cy + sy, x2, y2);
            }

            // Blinding core light leak in final ticks before shatter
            if (p > 0.72) {
                double burstP = (p - 0.72) / 0.28;
                int coreR = (int) Math.round(6 + burstP * 24);
                int coreAlpha = Math.min(235, (int) Math.round(burstP * 235));
                g.setColor(new Color(255, 255, 240, coreAlpha));
                g.fillOval(cx + sx - coreR, cy + sy - coreR, coreR * 2, coreR * 2);
            }
            g.setColor(new Color(0, 0, 0, 150));
            g.drawRect(bx, by, size - 1, size - 1);
            return;
        }

        // Phase B: Block shattered! Light flood + outward debris + giant outcome digit
        int postTicks = s.phaseTicks - MiningPachinkoEngine.REACH_REVEAL_SHATTER_TICK;
        double emerge = Math.min(1.0, (double) postTicks / 8.0);
        double easedEmerge = 1.0 - Math.pow(1.0 - emerge, 2.0);

        float digitAlpha = (1.0f - reachFadeReturn) * (float) Math.min(1.0, 0.25 + 0.75 * easedEmerge);
        double digitScale = reachFadeReturn > 0.0f
                ? (1.0 - 0.45 * reachFadeReturn)
                : (0.42 + 0.58 * easedEmerge);

        // Full-LCD light flood bursting from the shattered block on wins
        if (s.revealWin && postTicks < 10) {
            int floodAlpha = Math.max(0, 210 - postTicks * 21);
            Color floodCol = s.pFlashTicks > 0
                    ? rainbowColor(tick * 3)
                    : (s.revealDigit == 7 ? new Color(0x7D, 0xD3, 0xFC) : new Color(0xFE, 0xF0, 0x8A));
            g.setColor(new Color(floodCol.getRed(), floodCol.getGreen(), floodCol.getBlue(), floodAlpha));
            g.fillRect(LCD_X, LCD_Y, LCD_W, LCD_H);
        }

        // 1. Outward flying shattered block chunks during opening break
        if (postTicks < 10) {
            Color debrisCol = s.mode == MiningPachinkoSpec.Mode.NETHER_LT
                    ? new Color(0x99, 0x1B, 0x1B, 210)
                    : (s.mode == MiningPachinkoSpec.Mode.DEEPSLATE_RUSH
                    ? new Color(0x33, 0x41, 0x55, 210)
                    : new Color(0x64, 0x74, 0x8B, 210));
            g.setColor(debrisCol);
            int dist = 10 + postTicks * 3;
            int chunk = Math.max(3, 8 - postTicks / 2);
            g.fillRect(cx - dist, cy - dist / 2, chunk, chunk);
            g.fillRect(cx + dist - chunk, cy - dist / 2, chunk, chunk);
            g.fillRect(cx - dist + 2, cy + dist / 2 - chunk, chunk, chunk);
            g.fillRect(cx + dist - chunk - 2, cy + dist / 2 - chunk, chunk, chunk);
        }

        Composite prevComp = g.getComposite();
        g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, Math.max(0.0f, Math.min(1.0f, digitAlpha))));

        // 2. Subtle deep-hole vignette behind the emerging digit (keeps surrounding cave visible!)
        int holeR = (int) Math.round(22 * digitScale + 6);
        g.setColor(new Color(0x04, 0x07, 0x0E, 175));
        g.fillOval(cx - holeR, cy - holeR, holeR * 2, holeR * 2);

        if (s.revealWin) {
            int haloR = (int) Math.round((16 + easedEmerge * 16) * digitScale);
            Color halo = (s.revealDigit == 7)
                    ? new Color(0x38, 0xBD, 0xF8, pulse ? 190 : 125)
                    : new Color(0xFA, 0xCC, 0x15, pulse ? 190 : 125);
            g.setColor(halo);
            g.fillOval(cx - haloR, cy - haloR, haloR * 2, haloR * 2);
            g.setColor(new Color(255, 255, 255, 165));
            for (int i = 0; i < 8; i++) {
                double ang = (i * Math.PI / 4.0) + (tick * 0.08);
                int x1 = cx + (int) Math.round(Math.cos(ang) * 12 * digitScale);
                int y1 = cy + (int) Math.round(Math.sin(ang) * 12 * digitScale);
                int x2 = cx + (int) Math.round(Math.cos(ang) * 34 * digitScale);
                int y2 = cy + (int) Math.round(Math.sin(ang) * 34 * digitScale);
                g.drawLine(x1, y1, x2, y2);
            }
        }

        // 3. Giant outcome digit scaled from deep inside the broken wall
        AffineTransform prevTx = g.getTransform();
        g.translate(cx, cy);
        g.scale(digitScale, digitScale);
        String digitStr = Integer.toString(s.revealDigit);
        g.setFont(GIANT_DIGIT_FONT);
        int textW = g.getFontMetrics().stringWidth(digitStr);
        int dx = -textW / 2;
        int dy = 14;

        Color fill = s.revealWin
                ? (s.revealDigit == 7
                ? (pulse ? Color.WHITE : new Color(0x38, 0xBD, 0xF8))
                : (pulse ? GOLD_COLOR : new Color(0xF9, 0x73, 0x16)))
                : new Color(0xCB, 0xD5, 0xE1);

        g.setColor(Color.BLACK);
        for (int ox = -2; ox <= 2; ox++) {
            for (int oy = -2; oy <= 2; oy++) {
                if (ox != 0 || oy != 0) {
                    g.drawString(digitStr, dx + ox, dy + oy);
                }
            }
        }
        g.setColor(fill);
        g.drawString(digitStr, dx, dy);

        g.setTransform(prevTx);
        g.setComposite(prevComp);
    }

    private void drawPseudoOverlay(Graphics2D g, MiningPachinkoState s) {
        g.setColor(new Color(0, 0, 0, 145));
        g.fillRect(LCD_X + 20, LCD_Y + 25, LCD_W - 40, 18);
        g.setColor(s.pseudoStep >= 3 ? new Color(0xFA, 0xCC, 0x15) : new Color(0x38, 0xBD, 0xF8));
        g.drawRect(LCD_X + 20, LCD_Y + 25, LCD_W - 40, 18);
        g.setFont(BANNER_FONT);
        g.drawString("x" + s.pseudoStep, LCD_X + 33, LCD_Y + 37);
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
        boolean revealed = s.phaseTicks >= MiningPachinkoEngine.BONUS_JUDGE_REVEAL_TICK;
        boolean isDiamond = s.jackpotBonusType == MiningPachinkoSpec.BonusType.DIAMOND_RUSH_10R;
        boolean flashGold = revealed ? !isDiamond : ((tick / 2) % 2 == 0);
        Color c = flashGold ? new Color(0xFA, 0xCC, 0x15) : new Color(0x38, 0xBD, 0xF8);
        g.setColor(new Color(0, 0, 0, 170));
        g.fillRect(LCD_X + 8, LCD_Y + 18, LCD_W - 16, 34);
        g.setColor(c);
        g.drawRect(LCD_X + 8, LCD_Y + 18, LCD_W - 16, 34);
        BufferedImage ore = oreSpriteFor(s.mode, flashGold ? MiningPachinkoSpec.OreResult.GOLD : MiningPachinkoSpec.OreResult.DIAMOND);
        if (ore != null) {
            g.drawImage(ore, LCD_X + 14, LCD_Y + 25, 20, 20, null);
        }
        g.setFont(BANNER_FONT);
        g.drawString(flashGold ? "6R" : "10R", LCD_X + 42, LCD_Y + 39);
    }

    private void drawLtPromoteOverlay(Graphics2D g, long tick) {
        g.setColor(new Color(0x45, 0x0A, 0x0A, 210));
        g.fillRect(LCD_X, LCD_Y, LCD_W, LCD_H);
        int r = 10 + (int) ((tick * 4) % 30);
        g.setColor(new Color(0xC0, 0x84, 0xFC));
        g.drawOval(LCD_X + LCD_W / 2 - r, LCD_Y + LCD_H / 2 - r, r * 2, r * 2);
        g.setFont(BANNER_FONT);
        g.setColor(((tick / 2) % 2 == 0) ? new Color(0xFA, 0xCC, 0x15) : Color.WHITE);
        g.drawString("LT", LCD_X + 33, LCD_Y + 38);
    }

    private void drawYutimeEntryOverlay(Graphics2D g, long tick) {
        int cx = LCD_X + LCD_W / 2;
        int cy = LCD_Y + LCD_H / 2;
        boolean pulse = (tick / 2) % 2 == 0;
        g.setColor(new Color(0x08, 0x1A, 0x33, 215));
        g.fillRect(LCD_X, LCD_Y, LCD_W, LCD_H);
        int r = 8 + (int) ((tick * 4) % 32);
        g.setColor(pulse ? GOLD_COLOR : new Color(0x38, 0xBD, 0xF8));
        g.setStroke(new BasicStroke(2f));
        g.drawOval(cx - r, cy - r, r * 2, r * 2);
        g.setStroke(new BasicStroke(1f));
        g.setFont(BANNER_FONT);
        g.setColor(pulse ? GOLD_COLOR : Color.WHITE);
        g.drawString("YUTIME", LCD_X + 22, LCD_Y + 33);
        g.setFont(TINY_FONT);
        g.setColor(new Color(0x38, 0xBD, 0xF8));
        g.drawString("ST " + MiningPachinkoSpec.YUTIME_ST_SPINS, LCD_X + 27, LCD_Y + 46);
    }

    private void drawYutimeCountdownBadge(Graphics2D g, int remaining, long tick) {
        boolean emphasize = remaining <= MiningPachinkoSpec.YUTIME_EMPHASIS_THRESHOLD;
        boolean pulse = (tick / 3) % 2 == 0;
        int bw = remaining >= 100 ? 31 : 27;
        int bx = LCD_X + LCD_W - bw - 1;
        int by = LCD_Y + 1;
        g.setColor(emphasize && pulse ? new Color(0x7F, 0x1D, 0x1D, 225) : new Color(0x09, 0x0D, 0x18, 200));
        g.fillRoundRect(bx, by, bw, 8, 2, 2);
        Color fg = emphasize
                ? (pulse ? GOLD_COLOR : new Color(0xEF, 0x44, 0x44))
                : new Color(0x38, 0xBD, 0xF8);
        g.setColor(fg);
        g.drawRoundRect(bx, by, bw - 1, 7, 2, 2);
        g.setFont(TINY_FONT);
        g.drawString("YT:" + remaining, bx + 2, by + 7);
    }

    private void drawPushButtonOverlay(Graphics2D g, MiningPachinkoState s, long tick) {
        ButtonAction b = ButtonAction.PUSH_BUTTON;
        boolean pulse = (tick / 3) % 2 == 0;
        if (s.pushMashMode) {
            Color aura = pushAuraColor(s.pushAuraTier, tick);
            // Outer aura ring around PUSH button escalating Blue -> Green -> Red -> Gold -> Rainbow
            int pad = pulse ? 4 : 2;
            g.setColor(new Color(aura.getRed(), aura.getGreen(), aura.getBlue(), pulse ? 190 : 125));
            g.fillRoundRect(b.x - pad, b.y - pad, b.width + pad * 2, b.height + pad * 2, 8, 8);
            g.setColor(new Color(0x11, 0x18, 0x27, 230));
            g.fillRoundRect(b.x, b.y, b.width, b.height, 6, 6);
            g.setColor(aura);
            g.drawRoundRect(b.x, b.y, b.width - 1, b.height - 1, 6, 6);
            g.setFont(BANNER_FONT);
            g.setColor(pulse ? Color.WHITE : aura);
            g.drawString("MASH!", b.x + 8, b.y + 11);
            // Charge progress bar inside bottom of button
            int barX = b.x + 4;
            int barY = b.y + 15;
            int barW = b.width - 8;
            int fillW = (barW * Math.min(MiningPachinkoEngine.PUSH_CHARGE_MAX, s.pushCharge))
                    / Math.max(1, MiningPachinkoEngine.PUSH_CHARGE_MAX);
            g.setColor(new Color(0x33, 0x41, 0x55));
            g.fillRect(barX, barY, barW, 4);
            g.setColor(aura);
            g.fillRect(barX, barY, fillW, 4);
        } else {
            g.setColor(pulse ? new Color(0xEF, 0x44, 0x44) : new Color(0xB9, 0x1C, 0x1C));
            g.fillRoundRect(b.x, b.y, b.width, b.height, 6, 6);
            g.setColor(pulse ? Color.YELLOW : Color.WHITE);
            g.drawRoundRect(b.x, b.y, b.width - 1, b.height - 1, 6, 6);
            g.setFont(BANNER_FONT);
            g.drawString("PUSH", b.x + 10, b.y + 14);
        }
    }

    private Color pushAuraColor(int tier, long tick) {
        return switch (tier) {
            case 4 -> rainbowColor(tick * 2);
            case 3 -> GOLD_COLOR;
            case 2 -> new Color(0xEF, 0x44, 0x44);
            case 1 -> new Color(0x4A, 0xDE, 0x80);
            default -> new Color(0x38, 0xBD, 0xF8);
        };
    }

    private static Color rainbowColor(long step) {
        float hue = ((step * 18) % 360) / 360f;
        return Color.getHSBColor(hue, 0.92f, 1.0f);
    }

    private void drawCountdownOverlay(Graphics2D g, MiningPachinkoState s, long tick) {
        int bx = LCD_X + LCD_W - 19;
        int by = LCD_Y + 1;
        boolean isZero = s.countdownValue == 0;
        boolean pulse = (tick / 2) % 2 == 0;
        Color fg = switch (s.countdownValue) {
            case 0 -> pulse ? Color.WHITE : GOLD_COLOR;
            case 1 -> new Color(0xEF, 0x44, 0x44);
            case 2 -> GOLD_COLOR;
            default -> new Color(0x38, 0xBD, 0xF8);
        };
        g.setColor(new Color(0x09, 0x0D, 0x18, 215));
        g.fillRoundRect(bx, by, 18, 12, 3, 3);
        g.setColor(fg);
        g.drawRoundRect(bx, by, 17, 11, 3, 3);
        g.setFont(BANNER_FONT);
        g.drawString(isZero ? "0!" : Integer.toString(s.countdownValue), bx + (isZero ? 4 : 6), by + 9);
    }

    private void drawLightningRewriteFlash(Graphics2D g, MiningPachinkoState s, long tick) {
        int alpha = Math.min(235, s.digitRewriteFlashTicks * 16);
        Color bolt = ((tick / 2) % 2 == 0)
                ? new Color(0x38, 0xBD, 0xF8, alpha)
                : new Color(0xFA, 0xCC, 0x15, alpha);
        g.setColor(bolt);
        g.setStroke(new BasicStroke(2f));
        int[] xs = {LCD_X + 6, LCD_X + 28, LCD_X + 22, LCD_X + 54, LCD_X + 48, LCD_X + LCD_W - 6};
        int[] ys = {LCD_Y + 14, LCD_Y + 28, LCD_Y + 34, LCD_Y + 46, LCD_Y + 52, LCD_Y + LCD_H - 8};
        g.drawPolyline(xs, ys, xs.length);
        g.setColor(new Color(255, 255, 255, Math.min(200, alpha)));
        g.setStroke(new BasicStroke(1f));
        g.drawPolyline(xs, ys, xs.length);
    }

    private void drawPFlashOverlay(Graphics2D g, MiningPachinkoState s, long tick) {
        Color rb = rainbowColor(tick * 2);
        int washAlpha = Math.min(130, s.pFlashTicks * 4);
        g.setColor(new Color(rb.getRed(), rb.getGreen(), rb.getBlue(), washAlpha));
        g.fillRect(LCD_X, LCD_Y, LCD_W, LCD_H);
        g.setColor(rb);
        g.setStroke(new BasicStroke(2.5f));
        g.drawRect(LCD_X + 1, LCD_Y + 1, LCD_W - 2, LCD_H - 2);
        g.setStroke(new BasicStroke(1f));
    }

    private void drawSuddenEventOverlay(Graphics2D g, MiningPachinkoState s, long tick) {
        int cx = LCD_X + LCD_W / 2;
        int cy = LCD_Y + LCD_H / 2;
        switch (s.currentSuddenEvent) {
            case BLACKOUT -> {
                if (s.phaseTicks < MiningPachinkoEngine.BLACKOUT_SILENCE_TICKS) {
                    g.setColor(Color.BLACK);
                    g.fillRect(LCD_X, LCD_Y, LCD_W, LCD_H);
                    if (s.phaseTicks >= MiningPachinkoEngine.BLACKOUT_SILENCE_TICKS - 6) {
                        int slitW = 8 + (s.phaseTicks - (MiningPachinkoEngine.BLACKOUT_SILENCE_TICKS - 6)) * 12;
                        g.setColor(new Color(0x38, 0xBD, 0xF8, 220));
                        g.fillRect(cx - slitW / 2, cy - 1, slitW, 2);
                        g.setColor(Color.WHITE);
                        g.fillRect(cx - slitW / 3, cy, (slitW * 2) / 3, 1);
                    }
                } else {
                    int elapsed = s.phaseTicks - MiningPachinkoEngine.BLACKOUT_SILENCE_TICKS;
                    g.setColor(new Color(0x09, 0x09, 0x14, 210));
                    g.fillRect(LCD_X, LCD_Y, LCD_W, LCD_H);
                    int r = 6 + elapsed * 3;
                    Color burst = ((tick / 2) % 2 == 0) ? new Color(0xFA, 0xCC, 0x15, 190) : new Color(0x38, 0xBD, 0xF8, 190);
                    g.setColor(burst);
                    g.drawOval(cx - r, cy - r, r * 2, r * 2);
                    drawScrolling3x3Reels(g, s, tick);
                }
            }
            case SUDDEN_DROP -> {
                if (s.phaseTicks < MiningPachinkoEngine.SUDDEN_DROP_FLASH_TICKS) {
                    g.setColor(Color.BLACK);
                    g.fillRect(LCD_X, LCD_Y, LCD_W, LCD_H);
                } else {
                    int elapsed = s.phaseTicks - MiningPachinkoEngine.SUDDEN_DROP_FLASH_TICKS;
                    int r = 8 + elapsed * 4;
                    g.setColor(new Color(0xFA, 0xCC, 0x15, Math.max(40, 220 - elapsed * 9)));
                    g.setStroke(new BasicStroke(2f));
                    g.drawOval(cx - r, cy - r, r * 2, r * 2);
                    g.setStroke(new BasicStroke(1f));
                    drawScrolling3x3Reels(g, s, tick);
                }
            }
            case WARDEN_DARKNESS -> {
                int peak = MiningPachinkoEngine.WARDEN_DARKNESS_PEAK_TICK;
                if (s.phaseTicks < peak) {
                    double p = (double) s.phaseTicks / peak;
                    double pulse = 0.85 + 0.15 * Math.sin(s.phaseTicks * 0.65);
                    int alpha = Math.min(235, (int) Math.round(220 * p * pulse));
                    g.setColor(new Color(0x02, 0x06, 0x12, alpha));
                    g.fillRect(LCD_X, LCD_Y, LCD_W, LCD_H);
                    int ringR = 28 - (int) Math.round(18 * p);
                    g.setColor(new Color(0x06, 0xB6, 0xD4, 150));
                    g.drawOval(cx - ringR, cy - ringR, ringR * 2, ringR * 2);
                } else if (s.currentSpinJackpot) {
                    int elapsed = s.phaseTicks - peak;
                    g.setColor(new Color(0x02, 0x84, 0xC7, Math.max(40, 190 - elapsed * 10)));
                    g.fillRect(LCD_X, LCD_Y, LCD_W, LCD_H);
                    drawScrolling3x3Reels(g, s, tick);
                } else {
                    int rem = Math.max(0, MiningPachinkoEngine.WARDEN_DARKNESS_TOTAL_TICKS - s.phaseTicks);
                    int alpha = Math.min(180, rem * 11);
                    drawScrolling3x3Reels(g, s, tick);
                    g.setColor(new Color(0x02, 0x06, 0x12, alpha));
                    g.fillRect(LCD_X, LCD_Y, LCD_W, LCD_H);
                }
            }
            case TORCH_BLACKOUT -> {
                if (s.phaseTicks < MiningPachinkoEngine.TORCH_SHAKE_END_TICK) {
                    int sx = ((s.phaseTicks % 2) == 0 ? 2 : -2);
                    int sy = ((s.phaseTicks % 3) == 0 ? 1 : -1);
                    g.translate(sx, sy);
                    drawScrolling3x3Reels(g, s, tick);
                    g.setColor(new Color(0x44, 0x40, 0x3C, 210));
                    for (int i = 0; i < 6; i++) {
                        int px = LCD_X + 8 + ((i * 13 + s.phaseTicks * 5) % (LCD_W - 16));
                        int py = LCD_Y + ((s.phaseTicks * 7 + i * 9) % LCD_H);
                        g.fillRect(px, py, 4, 4);
                    }
                    g.translate(-sx, -sy);
                } else if (s.phaseTicks < MiningPachinkoEngine.TORCH_RELIGHT_TICK) {
                    g.setColor(new Color(0x05, 0x04, 0x04, 245));
                    g.fillRect(LCD_X, LCD_Y, LCD_W, LCD_H);
                } else {
                    int elapsed = s.phaseTicks - MiningPachinkoEngine.TORCH_RELIGHT_TICK;
                    if (s.currentSpinJackpot) {
                        BufferedImage ore = oreSpriteFor(s.mode, s.mode == MiningPachinkoSpec.Mode.NETHER_LT
                                ? MiningPachinkoSpec.OreResult.ANCIENT_DEBRIS
                                : MiningPachinkoSpec.OreResult.DIAMOND);
                        if (ore != null) {
                            g.drawImage(ore, cx - 16, cy - 16, 32, 32, null);
                        }
                    }
                    drawScrolling3x3Reels(g, s, tick);
                    int warmAlpha = Math.max(0, 140 - elapsed * 10);
                    if (warmAlpha > 0) {
                        g.setColor(new Color(0xFB, 0x92, 0x3C, warmAlpha));
                        g.fillRect(LCD_X, LCD_Y, LCD_W, LCD_H);
                    }
                }
            }
            case NONE -> drawScrolling3x3Reels(g, s, tick);
        }
    }

    /**
     * Draws smooth vertical 3x3 scrolling digits with 3-line (CENTER, DIAG_DOWN, DIAG_UP) reach/win beams.
     */
    private void drawScrolling3x3Reels(Graphics2D g, MiningPachinkoState s, long tick) {
        int reelY = LCD_Y + HUD_STRIP_H;
        int reelH = LCD_H - HUD_STRIP_H;
        int centerRowY = reelY + (reelH - REEL_ROW_PITCH_Y) / 2;

        Shape oldClip = g.getClip();
        g.setClip(LCD_X, reelY, LCD_W, reelH);

        boolean jackpotActive = s.phase == MiningPachinkoState.Phase.JACKPOT_INTRO
                || s.phase == MiningPachinkoState.Phase.JACKPOT_ROUND
                || s.phase == MiningPachinkoState.Phase.JACKPOT_END;
        boolean showLineBeam = s.currentSpinReach
                || s.phase == MiningPachinkoState.Phase.REACH_ANNOUNCE
                || jackpotActive;

        List<MiningPachinkoStaging.PayLine> activeLines = List.of();
        if (showLineBeam && s.reelStopped[0] && s.reelStopped[2]) {
            int c0 = (int) Math.floor(s.reelOffset[0]);
            int c1 = (int) Math.floor(s.reelOffset[1]);
            int c2 = (int) Math.floor(s.reelOffset[2]);
            activeLines = s.reelStopped[1]
                    ? MiningPachinkoStaging.evaluateWinningLines(c0, c1, c2)
                    : MiningPachinkoStaging.evaluateReachLines(c0, c2);
            if (!activeLines.isEmpty()) {
                drawPaylineBeams(g, s, activeLines, centerRowY, jackpotActive, tick);
            }
        }

        for (int col = 0; col < 3; col++) {
            double offset = s.reelOffset[col];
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
                boolean onActiveLine = isCellOnPayLines(col, rowDelta, activeLines);
                g.setFont((isMid || onActiveLine) ? DIGIT_FONT_MID : DIGIT_FONT_SIDE);
                int dx = (isMid || onActiveLine) ? colX : colX + 2;
                int baselineY = drawY + ((isMid || onActiveLine) ? 15 : 14);

                Color baseColor = (digit == 7)
                        ? new Color(0x38, 0xBD, 0xF8)
                        : (digit % 2 == 1 ? new Color(0xFA, 0xCC, 0x15) : new Color(0xF8, 0xFA, 0xFC));
                if (onActiveLine && s.phase == MiningPachinkoState.Phase.REACH_ANNOUNCE && col != 1 && ((tick / 2) % 2 == 0)) {
                    baseColor = new Color(0xEF, 0x44, 0x44);
                }
                int alpha = (isMid || onActiveLine) ? 255 : 185;
                Color fill = new Color(baseColor.getRed(), baseColor.getGreen(), baseColor.getBlue(), alpha);
                Color outline = new Color(0, 0, 0, (isMid || onActiveLine) ? 245 : 175);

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

    private static boolean isCellOnPayLines(int col, int rowDelta, List<MiningPachinkoStaging.PayLine> lines) {
        for (MiningPachinkoStaging.PayLine line : lines) {
            if (line == MiningPachinkoStaging.PayLine.CENTER && rowDelta == 0) {
                return true;
            }
            if (line == MiningPachinkoStaging.PayLine.DIAG_DOWN
                    && ((col == 0 && rowDelta == -1) || (col == 1 && rowDelta == 0) || (col == 2 && rowDelta == 1))) {
                return true;
            }
            if (line == MiningPachinkoStaging.PayLine.DIAG_UP
                    && ((col == 0 && rowDelta == 1) || (col == 1 && rowDelta == 0) || (col == 2 && rowDelta == -1))) {
                return true;
            }
        }
        return false;
    }

    private void drawPaylineBeams(
            Graphics2D g,
            MiningPachinkoState s,
            List<MiningPachinkoStaging.PayLine> lines,
            int centerRowY,
            boolean jackpotActive,
            long tick
    ) {
        boolean emphasize = s.phase == MiningPachinkoState.Phase.REACH_ANNOUNCE || jackpotActive;
        int alpha = emphasize
                ? (((tick / 2) % 2 == 0) ? 235 : 145)
                : (((tick / 3) % 2 == 0) ? 165 : 95);
        Color beamCol = jackpotActive
                ? new Color(0x38, 0xBD, 0xF8, alpha)
                : (s.doubleReach ? new Color(255, 224, 66, alpha) : new Color(250, 204, 21, alpha));
        g.setColor(beamCol);
        g.setStroke(new BasicStroke(emphasize ? 2.5f : 1.8f));

        int x0 = LCD_X + 12;
        int x2 = LCD_X + 62;
        int yTop = centerRowY - REEL_ROW_PITCH_Y + 10;
        int yMid = centerRowY + 10;
        int yBot = centerRowY + REEL_ROW_PITCH_Y + 10;

        for (MiningPachinkoStaging.PayLine line : lines) {
            switch (line) {
                case CENTER -> g.drawLine(x0, yMid, x2, yMid);
                case DIAG_DOWN -> g.drawLine(x0, yTop, x2, yBot);
                case DIAG_UP -> g.drawLine(x0, yBot, x2, yTop);
            }
        }
        g.setStroke(new BasicStroke(1f));
    }

    private void drawDepthHudStrip(Graphics2D g, MiningPachinkoState s) {
        g.setColor(new Color(0, 0, 0, 155));
        g.fillRect(LCD_X, LCD_Y, LCD_W, HUD_STRIP_H);
        g.setFont(TINY_FONT);
        String label = switch (s.mode) {
            case NETHER_LT -> "LT";
            case DEEPSLATE_RUSH, OVERWORLD_NORMAL -> "Y:" + s.depthY;
        };
        g.setColor(s.mode == MiningPachinkoSpec.Mode.NETHER_LT
                ? new Color(0xF8, 0x71, 0x71)
                : (s.mode == MiningPachinkoSpec.Mode.DEEPSLATE_RUSH ? new Color(0x38, 0xBD, 0xF8) : Color.WHITE));
        g.drawString(label, LCD_X + 3, LCD_Y + 8);
    }

    /**
     * Wither-pachinko style pearl reserves: 4 left Heso slots, 4 right Denchu slots,
     * and a prominent pulsing bottom-center digesting reserve pearl.
     */
    private void drawPearlReserves(Graphics2D g, MiningPachinkoState s, long tick) {
        drawPearlGroup(g, s.hesoReserves, 18, 93, tick);
        drawPearlGroup(g, s.denchuReserves, 70, 93, tick);

        if (s.digestingReserveColor != null) {
            Color fill = reserveColor(s.digestingReserveColor, tick);
            boolean pulse = (tick / 3) % 2 == 0;
            g.setColor(pulse
                    ? new Color(255, 255, 200, 195)
                    : new Color(fill.getRed(), fill.getGreen(), fill.getBlue(), 145));
            g.fillOval(49, 88, 15, 15);
            g.setColor(new Color(0x0F, 0x17, 0x2A));
            g.fillOval(50, 89, 13, 13);
            g.setColor(fill);
            g.fillOval(51, 90, 11, 11);
            g.setColor(Color.WHITE);
            g.fillRect(54, 92, 2, 2);
            if (s.reserveStrikeTicks > 0) {
                int r = 9 + (16 - s.reserveStrikeTicks);
                int alpha = Math.min(230, s.reserveStrikeTicks * 16);
                g.setColor(new Color(0xFA, 0xCC, 0x15, alpha));
                g.drawOval(56 - r, 95 - r, r * 2, r * 2);
                g.setColor(new Color(255, 255, 255, alpha));
                g.drawLine(56 - r, 95, 56 + r, 95);
                g.drawLine(56, 95 - r, 56, 95 + r);
            }
        }
    }

    private void drawPearlGroup(Graphics2D g, List<MiningPachinkoStaging.ReserveEntry> list, int startX, int y, long tick) {
        for (int i = 0; i < MiningPachinkoSpec.MAX_RESERVES; i++) {
            int px = startX + i * 6;
            if (i < list.size()) {
                MiningPachinkoStaging.ReserveEntry entry = list.get(i);
                Color fill = reserveColor(entry.color(), tick);
                if (entry.color().isHot() || entry.sakibare()) {
                    g.setColor(entry.sakibare() && ((tick / 2) % 2 == 0)
                            ? new Color(239, 68, 68, 220)
                            : new Color(255, 255, 180, 185));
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

    private Color reserveColor(MiningPachinkoStaging.ReserveColor col, long tick) {
        if (col == MiningPachinkoStaging.ReserveColor.RAINBOW) {
            float hue = ((tick * 18) % 360) / 360f;
            return Color.getHSBColor(hue, 0.9f, 1.0f);
        }
        return new Color(col.rgb());
    }

    private void drawLaneIndicatorLed(Graphics2D g, MiningPachinkoState s, long tick) {
        int x = 113;
        int y = 102;
        boolean leftActive = s.shootLane == MiningPachinkoState.ShootLane.LEFT;
        boolean rightActive = s.shootLane == MiningPachinkoState.ShootLane.RIGHT;
        g.setColor(leftActive ? new Color(0x38, 0xBD, 0xF8) : new Color(0x1E, 0x29, 0x3B));
        g.fillRect(x, y, 5, 14);
        g.setColor(rightActive ? new Color(0xEF, 0x44, 0x44) : new Color(0x1E, 0x29, 0x3B));
        g.fillRect(x + 7, y, 5, 14);

        boolean shootOn = s.shooting && (tick / 2) % 2 == 0;
        g.setColor(shootOn ? new Color(0x4A, 0xDE, 0x80) : new Color(0x33, 0x41, 0x55));
        g.fillOval(x + 3, y + 17, 6, 6);
    }

    private void drawReactiveLeds(Graphics2D g, MiningPachinkoState s, long tick) {
        Color led;
        if (s.pFlashTicks > 0) {
            led = rainbowColor(tick * 2);
        } else if (s.leftShootWarningTicks > 0) {
            led = ((tick / 3) % 2 == 0) ? new Color(0xEF, 0x44, 0x44) : GOLD_COLOR;
        } else if (s.sakibareFlashTicks > 0) {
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

    private void drawRightShootBoardCue(Graphics2D g, MiningPachinkoState s, long tick) {
        boolean isJackpot = s.phase == MiningPachinkoState.Phase.JACKPOT_INTRO
                || s.phase == MiningPachinkoState.Phase.JACKPOT_ROUND
                || s.phase == MiningPachinkoState.Phase.LT_PROMOTE;
        boolean needRight = (isJackpot || s.mode.isRush())
                && s.phase != MiningPachinkoState.Phase.JACKPOT_END
                && s.phase != MiningPachinkoState.Phase.RUSH_RESULT;
        if (!needRight) {
            return;
        }
        boolean promptNow = s.shootLane == MiningPachinkoState.ShootLane.LEFT;
        if (!promptNow || (tick / 3) % 2 != 0) {
            return;
        }
        // Pulsing right-arrow chevron on the upper-right lane
        g.setColor(new Color(0xEF, 0x44, 0x44, 220));
        g.fillRoundRect(94, 18, 13, 12, 3, 3);
        g.setColor(GOLD_COLOR);
        g.setFont(TINY_FONT);
        g.drawString(">>", 96, 27);
    }
}
