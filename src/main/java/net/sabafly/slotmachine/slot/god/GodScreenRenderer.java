// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 ikafly144
package net.sabafly.slotmachine.slot.god;

import net.sabafly.slotmachine.packet.MapCanvas;
import net.sabafly.slotmachine.slot.SlotMachineEngine;
import net.sabafly.slotmachine.slot.SlotMachineRenderer;
import net.sabafly.slotmachine.slot.SlotStatus;

import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.InputStream;
import java.util.EnumMap;
import java.util.Objects;

public class GodScreenRenderer implements SlotMachineRenderer {
    public static final int REEL_ICON_WIDTH = 31;
    public static final int REEL_ICON_HEIGHT = 12;
    public static final int REEL_STRIDE = REEL_ICON_HEIGHT + 1;

    private static final Color GOLD = new Color(0xFF, 0xD8, 0x40);
    private static final Color GOLD_BRIGHT = new Color(0xFF, 0xF4, 0xB8);
    private static final Color RED_GLOW = new Color(0xFF, 0x42, 0x42);
    private static final Color CYAN_GLOW = new Color(0x38, 0xE0, 0xFF);
    private static final Color PURPLE_GLOW = new Color(0xC8, 0x60, 0xFF);
    private static final Color LAMP_OFF = new Color(0x28, 0x1A, 0x1A);
    private static final Color REP_OFF = new Color(0x14, 0x24, 0x34);
    private static final Color DEBUG_TEXT = new Color(0xFF, 0x00, 0xFF);

    private static final BufferedImage BASE_IMG = loadImage("/assets/god/base.png");
    private static final BufferedImage DOOR_NORMAL_IMG = loadImage("/assets/god/door_normal.png");
    private static final BufferedImage DOOR_RED_IMG = loadImage("/assets/god/door_red.png");
    private static final BufferedImage DOOR_GOLD_IMG = loadImage("/assets/god/door_gold.png");
    private static final EnumMap<GodSymbol, BufferedImage> SYMBOL_IMAGES = new EnumMap<>(GodSymbol.class);

    static {
        SYMBOL_IMAGES.put(GodSymbol.GOD, loadImage("/assets/god/god_icon.png"));
        SYMBOL_IMAGES.put(GodSymbol.RED7, loadImage("/assets/god/red7_icon.png"));
        SYMBOL_IMAGES.put(GodSymbol.YELLOW7, loadImage("/assets/god/yellow7_icon.png"));
        SYMBOL_IMAGES.put(GodSymbol.BLUE7, loadImage("/assets/god/blue7_icon.png"));
        SYMBOL_IMAGES.put(GodSymbol.ICE, loadImage("/assets/god/ice_icon.png"));
        SYMBOL_IMAGES.put(GodSymbol.FEATHER, loadImage("/assets/god/feather_icon.png"));
        SYMBOL_IMAGES.put(GodSymbol.BLANK, loadImage("/assets/god/blank_icon.png"));
    }

    private static BufferedImage loadImage(String path) {
        try (InputStream stream = GodScreenRenderer.class.getResourceAsStream(path)) {
            Objects.requireNonNull(stream, "Missing GOD asset: " + path);
            return ImageIO.read(stream);
        } catch (Exception e) {
            throw new IllegalStateException("Failed to load GOD asset: " + path, e);
        }
    }

    public enum ButtonAction {
        CASHOUT(4, 107, 10, 11),
        START_LEVER(16, 106, 12, 12),
        STOP_LEFT(31, 106, 19, 12),
        STOP_CENTER(52, 106, 19, 12),
        STOP_RIGHT(73, 106, 19, 12),
        WITHDRAW_MEDAL(96, 107, 13, 11),
        LEND_COINS(111, 107, 13, 11);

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

    public static ButtonAction hitTest(int px, int py) {
        for (ButtonAction action : ButtonAction.values()) {
            if (action.contains(px, py)) {
                return action;
            }
        }
        return null;
    }

    @Override
    public byte[] render(SlotMachineEngine engine, long tick, int lastClickX, int lastClickY) {
        if (!(engine instanceof GodEngine god)) {
            throw new IllegalArgumentException("Expected GodEngine, got: " + engine.getClass().getName());
        }
        return renderGod(god, tick, lastClickX, lastClickY);
    }

    public byte[] renderGod(GodEngine engine, long tick, int lastClickX, int lastClickY) {
        MapCanvas canvas = new MapCanvas();
        canvas.drawImage(BASE_IMG, 0, 0);

        GodState st = engine.getStateSnapshot();

        // 1. Top LCD screen (x=5..122, y=5..59 -> 118x55)
        if (engine.isFreezeActive()) {
            // Iconic pitch-black blackout freeze!
            canvas.fillRect(5, 5, 118, 55, Color.BLACK);
        } else {
            renderLcd(canvas, engine, st, tick);
        }

        // 2. Middle 3-reel window (x=16..110, y=64..101 -> 95x38)
        canvas.drawImage(renderReels(engine), 16, 64);

        // 3. Push-order navigation overlay above/across reel top edge
        int[] navi = engine.getVisibleNaviOrder();
        if (navi != null && !engine.isFreezeActive()) {
            renderNaviOverlay(canvas, navi, engine.getStopCount());
        }

        // 4. Left 3BET LED & Right REPLAY LED
        boolean betLit = engine.getStatus() == SlotStatus.PLAYING || st.replay || (st.coin + st.tray) >= GodSpec.BET_COINS;
        renderSideLamps(canvas, betLit && !engine.isFreezeActive(), st.replay && !engine.isFreezeActive(), tick);

        // 5. Bottom digital readout bar (y=120..124)
        renderReadoutBar(canvas, st);

        if (engine.isDebug()) {
            String dbg = "G:" + st.gamesSinceLastGg
                    + " M:" + st.mode.name()
                    + " P:" + st.phase.name()
                    + "\nSTK:" + st.ggStockCount
                    + " LP:" + st.ggLoopRate
                    + " PEN:" + st.penaltyRemaining;
            canvas.drawText(2, 2, dbg, DEBUG_TEXT);
        }

        return canvas.toMapBytes();
    }

    private void renderLcd(MapCanvas canvas, GodEngine engine, GodState st, long tick) {
        // Stage background sky gradient (Kamigami no Kiseki stages)
        Color bgTop;
        Color bgBot;
        switch (st.stage) {
            case GG_GOD -> {
                bgTop = new Color(0x8A, 0x62, 0x0C);
                bgBot = new Color(0x36, 0x22, 0x06);
            }
            case GG_AMAZING -> {
                bgTop = new Color(0x6E, 0x54, 0x10);
                bgBot = new Color(0x28, 0x1A, 0x08);
            }
            case GG_ZEUS -> {
                bgTop = new Color(0x4E, 0x1C, 0x68);
                bgBot = new Color(0x1E, 0x0C, 0x34);
            }
            case GG_POSEIDON -> {
                bgTop = new Color(0x10, 0x48, 0x72);
                bgBot = new Color(0x08, 0x1E, 0x36);
            }
            case GG_OLYMPUS -> {
                bgTop = new Color(0x1E, 0x3E, 0x78);
                bgBot = new Color(0x0E, 0x1A, 0x38);
            }
            case SGG_JUPITER -> {
                bgTop = new Color(0x78, 0x38, 0x14);
                bgBot = new Color(0x2C, 0x12, 0x08);
            }
            case SGG_PLUTO -> {
                bgTop = new Color(0x44, 0x14, 0x62);
                bgBot = new Color(0x18, 0x06, 0x26);
            }
            case SGG_SATURN -> {
                bgTop = new Color(0x62, 0x4A, 0x18);
                bgBot = new Color(0x24, 0x18, 0x08);
            }
            case SGG_MARS -> {
                bgTop = new Color(0x68, 0x18, 0x1A);
                bgBot = new Color(0x28, 0x08, 0x0C);
            }
            case SGG_MOON, SGG_RETRY_STAGE -> {
                bgTop = new Color(0x26, 0x24, 0x48);
                bgBot = new Color(0x0E, 0x0C, 0x20);
            }
            case Z_ZONE_STAGE, Z_GAME_STAGE -> {
                bgTop = new Color(0x0A, 0x4C, 0x62);
                bgBot = new Color(0x06, 0x1C, 0x2C);
            }
            case GAIA_STAGE -> {
                bgTop = new Color(0x0E, 0x4E, 0x42);
                bgBot = new Color(0x08, 0x20, 0x24);
            }
            case G_ZONE_STAGE -> {
                bgTop = new Color(0x18, 0x18, 0x3E);
                bgBot = new Color(0x08, 0x08, 0x1C);
            }
            case ATHENA -> {
                bgTop = new Color(0x5A, 0x2A, 0x44);
                bgBot = new Color(0x22, 0x10, 0x1E);
            }
            case ACROPOLIS -> {
                bgTop = new Color(0x52, 0x28, 0x14);
                bgBot = new Color(0x22, 0x10, 0x0A);
            }
            case ARTEMIS -> {
                bgTop = new Color(0x16, 0x2E, 0x4C);
                bgBot = new Color(0x0A, 0x14, 0x24);
            }
            case APHRODITE -> {
                bgTop = new Color(0x30, 0x22, 0x42);
                bgBot = new Color(0x14, 0x0E, 0x1E);
            }
            default -> { // APOLLO
                bgTop = new Color(0x1C, 0x24, 0x38);
                bgBot = new Color(0x0C, 0x10, 0x1C);
            }
        }
        canvas.fillRect(5, 5, 118, 28, bgTop);
        canvas.fillRect(5, 33, 118, 27, bgBot);

        // Subtle temple columns on left/right
        Color colColor = new Color(0x36, 0x32, 0x44);
        canvas.fillRect(6, 14, 4, 38, colColor);
        canvas.fillRect(118, 14, 4, 38, colColor);

        // Aurora shimmer overlay in Gaia stage or AURORA effect
        GodEngine.EffectType eff = engine.getActiveEffect();
        if (st.stage == GodStage.GAIA_STAGE || eff == GodEngine.EffectType.AURORA) {
            Color a1 = ((tick / 3) % 2 == 0) ? new Color(0x38, 0xF0, 0xB8) : new Color(0x48, 0xD8, 0xFF);
            Color a2 = new Color(0xA0, 0x60, 0xFF);
            for (int x = 10; x < 118; x += 4) {
                int wy = 13 + (int) (((x + tick * 2) / 6) % 3);
                canvas.fillRect(x, wy, 3, 2, (x % 8 == 0) ? a1 : a2);
            }
        }

        // Top HUD inside LCD: Phase/Stage label + remaining games / ceiling counter
        switch (st.phase) {
            case GG -> {
                String label = (st.stage == GodStage.GG_GOD) ? "GOD STG"
                        : (st.zeusMode || st.stage == GodStage.GG_ZEUS) ? "ZEUS"
                        : "GG SET" + st.ggSetCount;
                drawMiniText(canvas, 8, 7, label, GOLD);
                drawMiniText(canvas, 76, 7, "REM " + st.ggRemainingGames + "G", GOLD_BRIGHT);
            }
            case SGG -> {
                String planet = st.stage.name().replace("SGG_", "");
                drawMiniText(canvas, 8, 7, "SGG " + planet, RED_GLOW);
                drawMiniText(canvas, 78, 7, "REM " + st.sggRemaining + "G", GOLD_BRIGHT);
            }
            case SGG_RETRY -> {
                drawMiniText(canvas, 8, 7, "SGG RETRY", PURPLE_GLOW);
                drawMiniText(canvas, 84, 7, st.sggRetryRemaining + "G", GOLD_BRIGHT);
            }
            case Z_ZONE -> {
                drawMiniText(canvas, 8, 7, "Z-ZONE Y:" + st.zZoneYellowStreak, CYAN_GLOW);
                drawMiniText(canvas, 84, 7, st.zZoneRemaining + "G", GOLD_BRIGHT);
            }
            case Z_GAME -> {
                drawMiniText(canvas, 8, 7, "Z-GAME!!", CYAN_GLOW);
                drawMiniText(canvas, 72, 7, "STK+" + st.zGameStockEarned, GOLD_BRIGHT);
            }
            case GAIA -> {
                drawMiniText(canvas, 8, 7, "GAIA", new Color(0x48, 0xF0, 0xC8));
                drawMiniText(canvas, 76, 7, "REM " + st.gaiaRemainingGames + "G", GOLD_BRIGHT);
            }
            case G_ZONE -> {
                drawMiniText(canvas, 8, 7, "G-ZONE", CYAN_GLOW);
                drawMiniText(canvas, 84, 7, st.gZoneRemaining + "G", GOLD_BRIGHT);
            }
            default -> {
                drawMiniText(canvas, 8, 7, st.stage.name(), GOLD);
                drawMiniText(canvas, 84, 7, st.gamesSinceLastGg + "G", Color.LIGHT_GRAY);
            }
        }

        // 3 large digital LCD numbers in center (y=16..40)
        int[] digits = st.lcdDigits;
        boolean spinning = engine.getStatus() == SlotStatus.PLAYING;
        for (int i = 0; i < 3; i++) {
            int dx = 16 + i * 36;
            int val = (spinning && engine.getReel(i).isRunning())
                    ? (1 + (int) ((tick + i * 3) % 7))
                    : digits[i];
            drawLargeLcdDigit(canvas, dx, 16, val);
        }

        // Role history 5 slots at bottom of LCD (y=50..57)
        renderHistorySlots(canvas, st.history);

        // Penalty warning overlay
        if (st.penaltyRemaining > 0 && st.phase == GodState.Phase.NORMAL) {
            canvas.fillRect(14, 41, 100, 7, new Color(0x90, 0x10, 0x10));
            drawMiniText(canvas, 22, 42, "PENALTY " + st.penaltyRemaining + "G", GOLD_BRIGHT);
        }

        // Visual staging overlays while spinning
        if (spinning) {
            if (eff == GodEngine.EffectType.ARTEMIS_ARROW) {
                int ax = 12 + (int) ((tick * 12) % 92);
                canvas.fillRect(ax, 27, 22, 2, CYAN_GLOW);
                canvas.fillRect(ax + 18, 25, 4, 6, Color.WHITE);
            } else if (eff == GodEngine.EffectType.BLACKHOLE) {
                int r = 10 + (int) ((tick / 2) % 5);
                canvas.fillRect(64 - r, 30 - r / 2, r * 2, r, new Color(0x10, 0x06, 0x1E));
                canvas.drawRect(64 - r, 30 - r / 2, r * 2 - 1, r - 1, PURPLE_GLOW);
            } else if (eff == GodEngine.EffectType.HEAT_HAZE) {
                Color haze = ((tick / 2) % 2 == 0) ? new Color(0xFF, 0xA8, 0x30) : new Color(0xE0, 0x60, 0x20);
                for (int x = 12; x < 116; x += 8) {
                    int hy = 42 + (int) (((x + tick) / 4) % 3);
                    canvas.fillRect(x, hy, 5, 1, haze);
                }
            }
        }

        // Sky Door overlay (before door opens while spinning)
        if (spinning && !engine.isDoorOpen()
                && (eff == GodEngine.EffectType.DOOR_NORMAL
                || eff == GodEngine.EffectType.DOOR_RED
                || eff == GodEngine.EffectType.DOOR_GOLD)) {
            BufferedImage door = switch (eff) {
                case DOOR_GOLD -> DOOR_GOLD_IMG;
                case DOOR_RED -> DOOR_RED_IMG;
                default -> DOOR_NORMAL_IMG;
            };
            canvas.drawImage(door, 5, 5);
        }

        // Thunder lightning bolt effect
        if (engine.isThunderFlashing() && (tick % 2 == 0)) {
            Color bolt = eff == GodEngine.EffectType.GOD_THUNDER ? GOLD_BRIGHT : CYAN_GLOW;
            for (int y = 6; y < 58; y++) {
                int bx = 64 + ((y / 8) % 2 == 0 ? (y % 8) - 4 : 4 - (y % 8));
                canvas.fillRect(bx, y, 2, 1, bolt);
            }
        }

        // Event banner
        String banner = engine.getBannerText();
        if (!banner.isEmpty()) {
            canvas.fillRect(10, 26, 108, 11, new Color(0x10, 0x0C, 0x18));
            canvas.drawRect(10, 26, 107, 10, new Color(engine.getBannerColorRgb()));
            drawMiniText(canvas, 14, 29, toAsciiBanner(banner), new Color(engine.getBannerColorRgb()));
        }
    }

    private String toAsciiBanner(String raw) {
        if (raw.contains("GOD揃い")) return "GOD STAGE!!";
        if (raw.contains("GOD降臨")) return "GOD FREEZE!!";
        if (raw.contains("天井") && raw.contains("Z-ZONE")) return "CEILING Z-ZONE";
        if (raw.contains("天井")) return "CEILING GG!!";
        if (raw.contains("左から")) return "LEFT FIRST!!";
        if (raw.contains("赤7")) return "SGG STOCK +1!";
        if (raw.contains("0揃い")) return "0-0-0 Z-ZONE!";
        if (raw.contains("Z-GAME 突入")) return "Z-GAME START!";
        if (raw.contains("引き戻し")) return "SGG RETRY 3G!";
        return raw;
    }

    private void renderHistorySlots(MapCanvas canvas, String history) {
        int startX = 36;
        int y = 50;
        for (int i = 0; i < GodSpec.HISTORY_SIZE; i++) {
            int x = startX + i * 11;
            canvas.fillRect(x, y, 9, 7, new Color(0x14, 0x16, 0x20));
            canvas.drawRect(x, y, 8, 6, new Color(0x52, 0x46, 0x2A));
            if (i < history.length()) {
                char code = history.charAt(i);
                Color fill = switch (code) {
                    case 'Y' -> GOLD;
                    case 'B' -> CYAN_GLOW;
                    case 'W' -> Color.WHITE;
                    case 'R' -> RED_GLOW;
                    case 'G' -> GOLD_BRIGHT;
                    default -> null;
                };
                if (fill != null) {
                    canvas.fillRect(x + 2, y + 2, 5, 3, fill);
                }
            }
        }
    }

    private void renderNaviOverlay(MapCanvas canvas, int[] naviOrder, int stopCount) {
        // Draw 1 / 2 / 3 order badges above each reel
        for (int orderIdx = 0; orderIdx < 3; orderIdx++) {
            int reelIdx = naviOrder[orderIdx];
            int bx = 25 + reelIdx * (REEL_ICON_WIDTH + 1);
            int by = 64;
            boolean nextToPress = (orderIdx == stopCount);
            Color bg = nextToPress ? new Color(0xFF, 0xC8, 0x18) : new Color(0x2A, 0x24, 0x14);
            Color fg = nextToPress ? Color.BLACK : GOLD;
            canvas.fillRect(bx, by, 13, 9, bg);
            canvas.drawRect(bx, by, 12, 8, GOLD_BRIGHT);
            drawMiniGlyph(canvas, bx + 5, by + 2, (char) ('1' + orderIdx), fg);
        }
    }

    private void renderSideLamps(MapCanvas canvas, boolean betLit, boolean replayLit, long tick) {
        // Left 3BET lamp (x=4..13, y=72..92)
        canvas.fillRect(4, 72, 10, 21, new Color(0x16, 0x14, 0x1E));
        canvas.drawRect(4, 72, 9, 20, new Color(0x64, 0x52, 0x24));
        Color[] betColors = {GOLD, new Color(0xFF, 0x92, 0x18), RED_GLOW};
        for (int i = 0; i < 3; i++) {
            canvas.fillRect(6, 74 + i * 6, 6, 5, betLit ? betColors[i] : LAMP_OFF);
        }

        // Right REPLAY lamp (x=114..123, y=74..90)
        canvas.fillRect(114, 74, 10, 17, new Color(0x16, 0x14, 0x1E));
        canvas.drawRect(114, 74, 9, 16, new Color(0x38, 0x52, 0x64));
        Color repColor = !replayLit ? REP_OFF : (((tick / 4) % 2 == 0) ? Color.WHITE : CYAN_GLOW);
        canvas.fillRect(115, 75, 8, 15, repColor);
        drawMiniGlyph(canvas, 117, 80, 'R', replayLit ? Color.BLACK : new Color(0x3C, 0x5A, 0x70));
    }

    private void renderReadoutBar(MapCanvas canvas, GodState st) {
        drawMiniText(canvas, 6, 120, "CR:" + st.coin, GOLD);
        drawMiniText(canvas, 48, 120, "PAY:" + st.payOut, GOLD_BRIGHT);
        drawMiniText(canvas, 88, 120, "G:" + st.gameCount, Color.LIGHT_GRAY);
    }

    private BufferedImage renderReels(GodEngine engine) {
        int totalW = REEL_ICON_WIDTH * 3 + 2;
        int totalH = REEL_ICON_HEIGHT * 3 + 2;
        BufferedImage combined = new BufferedImage(totalW, totalH, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = combined.createGraphics();

        for (int r = 0; r < 3; r++) {
            GodReel reel = engine.getReel(r);
            int drawX = r * REEL_ICON_WIDTH + r;
            int pixelOffset = reel.isRunning()
                    ? Math.min(REEL_STRIDE - 1, Math.max(0, (int) Math.round(reel.getFraction() * REEL_STRIDE)))
                    : 0;

            if (pixelOffset > 0) {
                g.drawImage(SYMBOL_IMAGES.get(reel.getPattern(3)), drawX, pixelOffset - REEL_STRIDE, null);
            }
            for (int i = 0; i < 3; i++) {
                int y = i * REEL_STRIDE + pixelOffset;
                g.drawImage(SYMBOL_IMAGES.get(reel.getPattern(2 - i)), drawX, y, null);
            }
        }
        g.dispose();
        return combined;
    }

    /**
     * Draws bold, thick-stroke Million God style metallic LCD digits (24x24px)
     * with dark outline, drop shadow, and 3-tone vertical metallic gradient.
     */
    private static void drawLargeLcdDigit(MapCanvas canvas, int x, int y, int val) {
        String[] bitmap = largeDigitBitmap(val);
        Color[] palette = largeDigitPalette(val);
        Color shadow = new Color(0x10, 0x08, 0x06);
        Color outline = new Color(0x24, 0x10, 0x08);
        int h = bitmap.length;
        int w = bitmap[0].length();
        int scale = 3;

        // 1. Drop shadow + outline pass
        for (int r = 0; r < h; r++) {
            for (int c = 0; c < w; c++) {
                if (bitmap[r].charAt(c) == '1') {
                    int px = x + c * scale;
                    int py = y + r * scale;
                    canvas.fillRect(px + 2, py + 2, scale, scale, shadow);
                    canvas.fillRect(px - 1, py - 1, scale + 2, scale + 2, outline);
                }
            }
        }

        // 2. Metallic vertical gradient fill + top-left bevel highlight
        for (int r = 0; r < h; r++) {
            Color fill = palette[Math.min(palette.length - 1, (r * palette.length) / h)];
            for (int c = 0; c < w; c++) {
                if (bitmap[r].charAt(c) == '1') {
                    int px = x + c * scale;
                    int py = y + r * scale;
                    canvas.fillRect(px, py, scale, scale, fill);
                    boolean topEmpty = (r == 0 || bitmap[r - 1].charAt(c) != '1');
                    if (topEmpty) {
                        canvas.fillRect(px, py, scale, 1, palette[0]);
                    }
                }
            }
        }
    }

    private static Color[] largeDigitPalette(int val) {
        if (val == 0) {
            // 0 (Z-ZONE): luminous cyan-platinum
            return new Color[]{
                    new Color(0xF0, 0xFF, 0xFF),
                    new Color(0x60, 0xF0, 0xFF),
                    new Color(0x20, 0xB8, 0xE8),
                    new Color(0x10, 0x68, 0x98)
            };
        }
        if (val == 7) {
            return new Color[]{
                    new Color(0xFF, 0xD8, 0xB8),
                    new Color(0xFF, 0x48, 0x38),
                    new Color(0xE0, 0x18, 0x1C),
                    new Color(0x98, 0x0C, 0x12)
            };
        }
        if (val == 8 || val == 9) {
            return new Color[]{
                    new Color(0xFF, 0xFF, 0xE0),
                    new Color(0xFF, 0xE6, 0x70),
                    new Color(0xF0, 0xB0, 0x20),
                    new Color(0xB8, 0x70, 0x10)
            };
        }
        if (val % 2 == 1) {
            // Odd digits (1, 3, 5): rich imperial gold
            return new Color[]{
                    new Color(0xFF, 0xFA, 0xC8),
                    new Color(0xFF, 0xD4, 0x38),
                    new Color(0xE6, 0x9C, 0x18),
                    new Color(0xA4, 0x5E, 0x0C)
            };
        }
        // Even digits (2, 4, 6): cool steel/azure silver
        return new Color[]{
                new Color(0xE8, 0xF8, 0xFF),
                new Color(0x70, 0xC8, 0xF8),
                new Color(0x38, 0x8C, 0xD8),
                new Color(0x1E, 0x4E, 0x8C)
        };
    }

    private static String[] largeDigitBitmap(int val) {
        return switch (val) {
            case 0 -> new String[]{
                    "01111110",
                    "11111111",
                    "11100111",
                    "11100111",
                    "11100111",
                    "11100111",
                    "11111111",
                    "01111110"
            };
            case 1 -> new String[]{
                    "00111100",
                    "01111100",
                    "11111100",
                    "00111100",
                    "00111100",
                    "00111100",
                    "00111100",
                    "11111111"
            };
            case 2 -> new String[]{
                    "01111110",
                    "11111111",
                    "11000111",
                    "00011110",
                    "01111100",
                    "11110000",
                    "11111111",
                    "11111111"
            };
            case 3 -> new String[]{
                    "11111110",
                    "11111111",
                    "00000111",
                    "00111110",
                    "00111111",
                    "00000111",
                    "11111111",
                    "11111110"
            };
            case 4 -> new String[]{
                    "00011110",
                    "00111110",
                    "01110110",
                    "11100110",
                    "11111111",
                    "11111111",
                    "00000110",
                    "00000110"
            };
            case 5 -> new String[]{
                    "11111111",
                    "11111111",
                    "11100000",
                    "11111110",
                    "11111111",
                    "00000111",
                    "11111111",
                    "11111110"
            };
            case 6 -> new String[]{
                    "01111110",
                    "11111111",
                    "11100000",
                    "11111110",
                    "11111111",
                    "11100111",
                    "11111111",
                    "01111110"
            };
            case 7 -> new String[]{
                    "11111111",
                    "11111111",
                    "11000111",
                    "00001110",
                    "00011110",
                    "00111100",
                    "00111100",
                    "00111100"
            };
            case 8 -> new String[]{ // V
                    "11100111",
                    "11100111",
                    "11100111",
                    "11100111",
                    "01111110",
                    "01111110",
                    "00111100",
                    "00011000"
            };
            case 9 -> new String[]{ // S
                    "01111111",
                    "11111111",
                    "11100000",
                    "01111110",
                    "00111111",
                    "00000111",
                    "11111111",
                    "11111110"
            };
            default -> new String[]{
                    "01111110",
                    "11111111",
                    "11100111",
                    "11100111",
                    "11100111",
                    "11100111",
                    "11111111",
                    "01111110"
            };
        };
    }

    private static void drawMiniText(MapCanvas canvas, int x, int y, String text, Color color) {
        int cx = x;
        for (int i = 0; i < text.length(); i++) {
            char ch = Character.toUpperCase(text.charAt(i));
            if (ch == ' ') {
                cx += 3;
                continue;
            }
            drawMiniGlyph(canvas, cx, y, ch, color);
            cx += 4;
        }
    }

    private static void drawMiniGlyph(MapCanvas canvas, int x, int y, char ch, Color color) {
        int[] rows = glyphRows(ch);
        for (int r = 0; r < rows.length; r++) {
            int bits = rows[r];
            for (int c = 0; c < 3; c++) {
                if ((bits & (1 << (2 - c))) != 0) {
                    canvas.setPixel(x + c, y + r, color);
                }
            }
        }
    }

    private static int[] glyphRows(char ch) {
        return switch (ch) {
            case '0' -> new int[]{0b111, 0b101, 0b101, 0b101, 0b111};
            case '1' -> new int[]{0b010, 0b110, 0b010, 0b010, 0b111};
            case '2' -> new int[]{0b110, 0b001, 0b010, 0b100, 0b111};
            case '3' -> new int[]{0b110, 0b001, 0b010, 0b001, 0b110};
            case '4' -> new int[]{0b101, 0b101, 0b111, 0b001, 0b001};
            case '5' -> new int[]{0b111, 0b100, 0b110, 0b001, 0b110};
            case '6' -> new int[]{0b011, 0b100, 0b111, 0b101, 0b111};
            case '7' -> new int[]{0b111, 0b001, 0b010, 0b010, 0b010};
            case '8' -> new int[]{0b111, 0b101, 0b111, 0b101, 0b111};
            case '9' -> new int[]{0b111, 0b101, 0b111, 0b001, 0b110};
            case 'A' -> new int[]{0b010, 0b101, 0b111, 0b101, 0b101};
            case 'B' -> new int[]{0b110, 0b101, 0b110, 0b101, 0b110};
            case 'C' -> new int[]{0b011, 0b100, 0b100, 0b100, 0b011};
            case 'D' -> new int[]{0b110, 0b101, 0b101, 0b101, 0b110};
            case 'E' -> new int[]{0b111, 0b100, 0b110, 0b100, 0b111};
            case 'F' -> new int[]{0b111, 0b100, 0b110, 0b100, 0b100};
            case 'G' -> new int[]{0b011, 0b100, 0b101, 0b101, 0b011};
            case 'H' -> new int[]{0b101, 0b101, 0b111, 0b101, 0b101};
            case 'I' -> new int[]{0b111, 0b010, 0b010, 0b010, 0b111};
            case 'J' -> new int[]{0b001, 0b001, 0b001, 0b101, 0b010};
            case 'K' -> new int[]{0b101, 0b101, 0b110, 0b101, 0b101};
            case 'L' -> new int[]{0b100, 0b100, 0b100, 0b100, 0b111};
            case 'M' -> new int[]{0b101, 0b111, 0b111, 0b101, 0b101};
            case 'N' -> new int[]{0b101, 0b111, 0b111, 0b111, 0b101};
            case 'O' -> new int[]{0b010, 0b101, 0b101, 0b101, 0b010};
            case 'P' -> new int[]{0b110, 0b101, 0b110, 0b100, 0b100};
            case 'Q' -> new int[]{0b010, 0b101, 0b101, 0b111, 0b011};
            case 'R' -> new int[]{0b110, 0b101, 0b110, 0b101, 0b101};
            case 'S' -> new int[]{0b011, 0b100, 0b010, 0b001, 0b110};
            case 'T' -> new int[]{0b111, 0b010, 0b010, 0b010, 0b010};
            case 'U' -> new int[]{0b101, 0b101, 0b101, 0b101, 0b111};
            case 'V' -> new int[]{0b101, 0b101, 0b101, 0b101, 0b010};
            case 'W' -> new int[]{0b101, 0b101, 0b111, 0b111, 0b101};
            case 'X' -> new int[]{0b101, 0b101, 0b010, 0b101, 0b101};
            case 'Y' -> new int[]{0b101, 0b101, 0b010, 0b010, 0b010};
            case 'Z' -> new int[]{0b111, 0b001, 0b010, 0b100, 0b111};
            case ':' -> new int[]{0b000, 0b010, 0b000, 0b010, 0b000};
            case '-' -> new int[]{0b000, 0b000, 0b111, 0b000, 0b000};
            case '+' -> new int[]{0b000, 0b010, 0b111, 0b010, 0b000};
            case '!' -> new int[]{0b010, 0b010, 0b010, 0b000, 0b010};
            default -> new int[]{0, 0, 0, 0, 0};
        };
    }
}
