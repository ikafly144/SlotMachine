// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 ikafly144
package net.sabafly.slotmachine.slot.illusion;

import net.sabafly.slotmachine.packet.MapCanvas;
import net.sabafly.slotmachine.packet.RenderScratch;
import net.sabafly.slotmachine.slot.SlotMachineEngine;
import net.sabafly.slotmachine.slot.SlotMachineRenderer;
import net.sabafly.slotmachine.slot.SlotStatus;

import org.bukkit.map.MinecraftFont;

import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.InputStream;
import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;

public class IllusionScreenRenderer implements SlotMachineRenderer {
    public static final int REEL_ICON_WIDTH = 31;
    public static final int REEL_ICON_HEIGHT = 14;
    public static final int REEL_STRIDE = REEL_ICON_HEIGHT + 1;

    private static final Color GOLD_TEXT = new Color(0xFF, 0xD8, 0x00);
    private static final Color DEBUG_TEXT = new Color(0xFF, 0x00, 0xFF);
    private static final Color DEBUG_DOT = new Color(0xFF, 0x00, 0xFF);

    // 7-segment LED colors (ghost unlit segments + glowing lit segments)
    private static final Color SEG_GHOST_RED = new Color(0x2A, 0x0C, 0x12);
    private static final Color SEG_GHOST_GOLD = new Color(0x2A, 0x1E, 0x0A);
    private static final Color SEG_LED_RED = new Color(0xFF, 0x26, 0x2A);
    private static final Color SEG_LED_RED_CORE = new Color(0xFF, 0x9C, 0x98);
    private static final Color SEG_LED_GOLD = new Color(0xFF, 0xB8, 0x1C);
    private static final Color SEG_LED_GOLD_CORE = new Color(0xFF, 0xF2, 0x9A);
    private static final Color SEG_LED_ORANGE = new Color(0xFF, 0x58, 0x1E);
    private static final Color SEG_LED_ORANGE_CORE = new Color(0xFF, 0xBE, 0x80);

    private static final BufferedImage BASE_IMG = loadImage("/assets/illusion/classic/base.png");
    private static final BufferedImage LIGHTING_IMG = loadImage("/assets/illusion/classic/lighting.png");
    private static final BufferedImage CHANCE_IMG = loadImage("/assets/illusion/classic/chance.png");
    private static final BufferedImage SHADOW_IMG = loadImage("/assets/illusion/common/shadow.png");

    // Shared real-machine pixel-art indicators
    private static final BufferedImage BET_HOUSING_IMG = loadImage("/assets/illusion/common/indicators/bet_housing.png");
    private static final BufferedImage[] BET_LAMP_OFF = {
            loadImage("/assets/illusion/common/indicators/bet_lamp_1_off.png"),
            loadImage("/assets/illusion/common/indicators/bet_lamp_2_off.png"),
            loadImage("/assets/illusion/common/indicators/bet_lamp_3_off.png")
    };
    private static final BufferedImage[] BET_LAMP_ON = {
            loadImage("/assets/illusion/common/indicators/bet_lamp_1_on.png"),
            loadImage("/assets/illusion/common/indicators/bet_lamp_2_on.png"),
            loadImage("/assets/illusion/common/indicators/bet_lamp_3_on.png")
    };
    private static final BufferedImage REPLAY_OFF_IMG = loadImage("/assets/illusion/common/indicators/replay_off.png");
    private static final BufferedImage REPLAY_ON_IMG = loadImage("/assets/illusion/common/indicators/replay_on.png");
    private static final BufferedImage REPLAY_PULSE_IMG = loadImage("/assets/illusion/common/indicators/replay_pulse.png");
    private static final BufferedImage BTN_1BET_OFF_IMG = loadImage("/assets/illusion/common/indicators/btn_1bet_off.png");
    private static final BufferedImage BTN_1BET_ON_IMG = loadImage("/assets/illusion/common/indicators/btn_1bet_on.png");
    private static final BufferedImage BTN_MAXBET_OFF_IMG = loadImage("/assets/illusion/common/indicators/btn_maxbet_off.png");
    private static final BufferedImage BTN_MAXBET_ON_IMG = loadImage("/assets/illusion/common/indicators/btn_maxbet_on.png");
    private static final BufferedImage COUNTER_BAR_IMG = loadImage("/assets/illusion/common/indicators/counter_bar.png");

    // Dedicated pixel-art assets for My Illusion V
    private static final BufferedImage MY_BASE_IMG = loadImage("/assets/illusion/my_illusion_v/base.png");
    private static final BufferedImage MY_LIGHTING_IMG = loadImage("/assets/illusion/my_illusion_v/lighting.png");
    private static final BufferedImage MY_CHANCE_IMG = loadImage("/assets/illusion/my_illusion_v/chance.png");
    private static final BufferedImage MY_REPLAY_IMG = loadImage("/assets/illusion/my_illusion_v/replay_icon.png");
    private static final BufferedImage MY_PAW_GLOW_IMG = loadImage("/assets/illusion/my_illusion_v/paw_glow.png");

    // Dedicated pixel-art assets for Funky Illusion 2
    private static final BufferedImage FUNKY_BASE_IMG = loadImage("/assets/illusion/funky_illusion_2/base.png");
    private static final BufferedImage FUNKY_LIGHTING_IMG = loadImage("/assets/illusion/funky_illusion_2/lighting.png");
    private static final BufferedImage FUNKY_CHANCE_IMG = loadImage("/assets/illusion/funky_illusion_2/chance.png");
    private static final BufferedImage FUNKY_REPLAY_IMG = loadImage("/assets/illusion/funky_illusion_2/replay_icon.png");
    private static final BufferedImage FUNKY_EMBLEM_OFF_IMG = loadImage("/assets/illusion/funky_illusion_2/emblem_off.png");
    private static final BufferedImage FUNKY_EMBLEM_ON_IMG = loadImage("/assets/illusion/funky_illusion_2/emblem_on.png");

    private static final EnumMap<WheelPattern, BufferedImage> PATTERN_IMAGES = new EnumMap<>(WheelPattern.class);
    private static final Map<Integer, BufferedImage> TINTED_MY_CHANCE_CACHE = new ConcurrentHashMap<>();

    static {
        PATTERN_IMAGES.put(WheelPattern.SEVEN, loadImage("/assets/illusion/common/reels/seven_icon.png"));
        PATTERN_IMAGES.put(WheelPattern.CHERRY, loadImage("/assets/illusion/common/reels/cherry_icon.png"));
        PATTERN_IMAGES.put(WheelPattern.BELL, loadImage("/assets/illusion/common/reels/bell_icon.png"));
        PATTERN_IMAGES.put(WheelPattern.GRAPE, loadImage("/assets/illusion/common/reels/grape_icon.png"));
        PATTERN_IMAGES.put(WheelPattern.CLOWN, loadImage("/assets/illusion/common/reels/clown_icon.png"));
        PATTERN_IMAGES.put(WheelPattern.BAR, loadImage("/assets/illusion/common/reels/bar_icon.png"));
        PATTERN_IMAGES.put(WheelPattern.REPLAY, loadImage("/assets/illusion/classic/replay_icon.png"));
    }

    // 7-segment bitmask: bit 0=a(top), 1=b(top-right), 2=c(bot-right), 3=d(bot), 4=e(bot-left), 5=f(top-left), 6=g(mid)
    private static final int[] DIGIT_SEG_MASKS = {
            0b0111111, // 0
            0b0000110, // 1
            0b1011011, // 2
            0b1001111, // 3
            0b1100110, // 4
            0b1101101, // 5
            0b1111101, // 6
            0b0000111, // 7
            0b1111111, // 8
            0b1101111  // 9
    };

    private static BufferedImage baseImageFor(IllusionVariant variant) {
        return switch (variant) {
            case MY_ILLUSION_V -> MY_BASE_IMG;
            case FUNKY_ILLUSION_2 -> FUNKY_BASE_IMG;
            case CLASSIC -> BASE_IMG;
        };
    }

    private static BufferedImage lightingImageFor(IllusionVariant variant) {
        return switch (variant) {
            case MY_ILLUSION_V -> MY_LIGHTING_IMG;
            case FUNKY_ILLUSION_2 -> FUNKY_LIGHTING_IMG;
            case CLASSIC -> LIGHTING_IMG;
        };
    }

    private static BufferedImage patternImageFor(IllusionVariant variant, WheelPattern pattern) {
        if (pattern == WheelPattern.REPLAY) {
            if (variant == IllusionVariant.MY_ILLUSION_V) return MY_REPLAY_IMG;
            if (variant == IllusionVariant.FUNKY_ILLUSION_2) return FUNKY_REPLAY_IMG;
        }
        return PATTERN_IMAGES.get(pattern);
    }

    private static BufferedImage tintedMyChance(Color tint) {
        return TINTED_MY_CHANCE_CACHE.computeIfAbsent(tint.getRGB(), rgb -> tintImage(MY_CHANCE_IMG, tint));
    }

    private static BufferedImage tintImage(BufferedImage source, Color tint) {
        BufferedImage out = new BufferedImage(source.getWidth(), source.getHeight(), BufferedImage.TYPE_INT_ARGB);
        float tr = tint.getRed() / 255.0f;
        float tg = tint.getGreen() / 255.0f;
        float tb = tint.getBlue() / 255.0f;
        for (int y = 0; y < source.getHeight(); y++) {
            for (int x = 0; x < source.getWidth(); x++) {
                int argb = source.getRGB(x, y);
                int a = (argb >>> 24) & 0xFF;
                if (a == 0) continue;
                int r = (argb >>> 16) & 0xFF;
                int g = (argb >>> 8) & 0xFF;
                int b = argb & 0xFF;
                int lum = (r + g + b) / 3;
                if (lum > 235) {
                    out.setRGB(x, y, argb);
                } else {
                    int nr = Math.min(255, Math.round(lum * tr * 1.4f));
                    int ng = Math.min(255, Math.round(lum * tg * 1.4f));
                    int nb = Math.min(255, Math.round(lum * tb * 1.4f));
                    out.setRGB(x, y, (a << 24) | (nr << 16) | (ng << 8) | nb);
                }
            }
        }
        return out;
    }

    private static BufferedImage loadImage(String path) {
        try (InputStream stream = IllusionScreenRenderer.class.getResourceAsStream(path)) {
            Objects.requireNonNull(stream, "Missing asset: " + path);
            return ImageIO.read(stream);
        } catch (Exception e) {
            throw new IllegalStateException("Failed to load asset: " + path, e);
        }
    }

    public enum ButtonAction {
        STOP_LEFT(27, 64, 23, 14),
        STOP_CENTER(52, 64, 23, 14),
        STOP_RIGHT(77, 64, 23, 14),
        START_LEVER(16, 66, 10, 10),
        BET_1(102, 64, 11, 14),
        MAX_BET(114, 64, 11, 14),
        LEND_COINS(113, 53, 10, 10),
        CASHOUT(10, 73, 3, 3),
        WITHDRAW_MEDAL(116, 46, 4, 4);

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
        if (!(engine instanceof IllusionEngine illusion)) {
            throw new IllegalArgumentException("Expected IllusionEngine, got: " + engine.getClass().getName());
        }
        return renderIllusion(illusion, tick, lastClickX, lastClickY);
    }

    @Override
    public byte[] renderInto(SlotMachineEngine engine, long tick, int lastClickX, int lastClickY, RenderScratch scratch) {
        if (!(engine instanceof IllusionEngine illusion)) {
            throw new IllegalArgumentException("Expected IllusionEngine, got: " + engine.getClass().getName());
        }
        renderIllusionToCanvas(illusion, tick, lastClickX, lastClickY, scratch);
        return scratch.canvas().toMapBytes(scratch.mapBytes());
    }

    public byte[] renderIllusion(IllusionEngine engine, long tick, int lastClickX, int lastClickY) {
        RenderScratch scratch = RenderScratch.current();
        renderIllusionToCanvas(engine, tick, lastClickX, lastClickY, scratch);
        return scratch.canvas().toMapBytes();
    }

    private void renderIllusionToCanvas(IllusionEngine engine, long tick, int lastClickX, int lastClickY, RenderScratch scratch) {
        MapCanvas canvas = scratch.canvas();
        canvas.beginFrame();
        IllusionVariant variant = engine.getVariant();
        IllusionRamData ram = engine.getRamSnapshot();
        IllusionPremiumEffect premium = ram.premiumEffect != null ? ram.premiumEffect : IllusionPremiumEffect.NONE;

        canvas.drawImage(baseImageFor(variant), 0, 0);
        canvas.drawImage(renderReels(engine, tick, scratch), 16, 16);
        canvas.drawImage(lightingImageFor(variant), 0, 0);

        if (variant == IllusionVariant.MY_ILLUSION_V) {
            renderMyIllusionCentralLamp(canvas, ram.bonusAnnounced, premium, tick);
        } else if (variant == IllusionVariant.FUNKY_ILLUSION_2) {
            renderFunkyLampsAndLowerPanel(canvas, ram.bonusAnnounced, premium, tick);
        } else if (ram.bonusAnnounced) {
            canvas.drawImage(CHANCE_IMG, 0, 47);
        }

        renderBetIndicators(canvas, engine.getDisplayBet(), engine.getMaxBet());
        renderReplayIndicator(canvas, ram.replay, tick);
        renderBetButtons(canvas, engine, ram);
        renderCounterBar(canvas, ram);

        if (variant == IllusionVariant.CLASSIC) {
            canvas.drawText(40, 3, engine.getWheelSet().name(), GOLD_TEXT);
        } else {
            String title = variant.headerTitle();
            int titleWidth = MinecraftFont.Font.getWidth(title);
            int titleX = Math.max(4, (128 - titleWidth) / 2);
            Color titleColor = variant == IllusionVariant.MY_ILLUSION_V
                    ? new Color(0xFF, 0xD4, 0xFF)
                    : new Color(0xFF, 0x58, 0xD8);
            canvas.drawText(titleX, 3, title, titleColor);
        }

        if (engine.isDebug()) {
            String debugText = "t:" + tick
                    + "\nf:" + (ram.estOutcome != null ? ram.estOutcome.flag().name() : "")
                    + "\ng:" + ram.gameCount
                    + "\nbet:" + engine.getDisplayBet() + "/" + engine.getMaxBet()
                    + "\ncredit:" + ram.coin
                    + "\ntray:" + ram.tray
                    + "\npayOut:" + ram.payOut
                    + "\nbonus:" + ram.bonusCoinCount
                    + "\nbonusFlag:" + ram.bonusFlag
                    + "\nbonusAnnounced:" + ram.bonusAnnounced;
            canvas.drawText(0, 0, debugText, DEBUG_TEXT);
            if (lastClickX >= 0 && lastClickY >= 0) {
                canvas.drawRect(lastClickX, lastClickY, 1, 1, DEBUG_DOT);
            }
        }
    }

    private void renderBetIndicators(MapCanvas canvas, int displayBet, int maxBet) {
        // Left side of reel window, above MAGIC! lamp (x=2..13, y=17..43)
        canvas.drawImage(BET_HOUSING_IMG, 2, 17);
        for (int i = 0; i < 3; i++) {
            int level = i + 1;
            int y = 19 + i * 8;
            boolean lit = displayBet >= level && level <= maxBet;
            canvas.drawImage(lit ? BET_LAMP_ON[i] : BET_LAMP_OFF[i], 3, y);
        }
    }

    private void renderReplayIndicator(MapCanvas canvas, boolean replayLit, long tick) {
        // Right side of reel window, above withdraw/lend buttons (x=113..125, y=20..34)
        BufferedImage img = !replayLit
                ? REPLAY_OFF_IMG
                : (((tick / 4) % 2 == 0) ? REPLAY_PULSE_IMG : REPLAY_ON_IMG);
        canvas.drawImage(img, 113, 20);
    }

    private void renderBetButtons(MapCanvas canvas, IllusionEngine engine, IllusionRamData ram) {
        boolean canBet = engine.getStatus() == SlotStatus.IDLE
                && ram.payOut == 0
                && !ram.replay
                && ram.currentBet < engine.getMaxBet()
                && (ram.coin + ram.tray) > 0;

        canvas.drawImage(canBet ? BTN_1BET_ON_IMG : BTN_1BET_OFF_IMG, ButtonAction.BET_1.x, ButtonAction.BET_1.y);
        canvas.drawImage(canBet ? BTN_MAXBET_ON_IMG : BTN_MAXBET_OFF_IMG, ButtonAction.MAX_BET.x, ButtonAction.MAX_BET.y);
    }

    private void renderCounterBar(MapCanvas canvas, IllusionRamData ram) {
        // Recessed 7-segment LED fascia bar at (3, 79), size 122x13
        canvas.drawImage(COUNTER_BAR_IMG, 3, 79);

        // CREDIT (2-digit red LED in window x=14..34)
        drawSevenSegNumber(canvas, 18, 81, ram.coin, 2, true, SEG_LED_RED, SEG_LED_RED_CORE, SEG_GHOST_RED);

        // BONUS COUNT (3-digit gold LED in window x=49..78; dim ghost 888 when not in bonus)
        boolean showBonus = ram.bonusFlag != null;
        drawSevenSegNumber(canvas, 53, 81, ram.bonusCoinCount, 3, showBonus, SEG_LED_GOLD, SEG_LED_GOLD_CORE, SEG_GHOST_GOLD);

        // PAYOUT (2-digit orange-red LED in window x=93..113)
        drawSevenSegNumber(canvas, 97, 81, ram.payOut, 2, ram.payOut > 0, SEG_LED_ORANGE, SEG_LED_ORANGE_CORE, SEG_GHOST_RED);
    }

    private static void drawSevenSegNumber(
            MapCanvas canvas,
            int x,
            int y,
            long value,
            int digits,
            boolean active,
            Color onColor,
            Color coreColor,
            Color ghostColor
    ) {
        long maxVal = (long) Math.pow(10, digits) - 1L;
        long clamped = Math.max(0L, Math.min(maxVal, value));
        int[] vals = new int[digits];
        long tmp = clamped;
        for (int i = digits - 1; i >= 0; i--) {
            vals[i] = (int) (tmp % 10L);
            tmp /= 10L;
        }
        boolean started = false;
        for (int i = 0; i < digits; i++) {
            int dx = x + i * 7;
            if (!active) {
                drawSmallSevenSegMask(canvas, dx, y, 0, onColor, coreColor, ghostColor);
            } else {
                if (vals[i] != 0 || i == digits - 1) {
                    started = true;
                }
                int mask = started ? DIGIT_SEG_MASKS[vals[i]] : 0;
                drawSmallSevenSegMask(canvas, dx, y, mask, onColor, coreColor, ghostColor);
            }
        }
    }

    /**
     * Draws a crisp 5x9 pixel 7-segment LED digit with unlit ghost segments and glowing active segments.
     */
    private static void drawSmallSevenSegMask(
            MapCanvas canvas,
            int x,
            int y,
            int mask,
            Color onColor,
            Color coreColor,
            Color ghostColor
    ) {
        // Horizontal segments (a: y+0, g: y+4, d: y+8), cols x+1..x+3
        drawHSeg(canvas, x + 1, y,     3, (mask & 0b0000001) != 0, onColor, coreColor, ghostColor);
        drawHSeg(canvas, x + 1, y + 4, 3, (mask & 0b1000000) != 0, onColor, coreColor, ghostColor);
        drawHSeg(canvas, x + 1, y + 8, 3, (mask & 0b0001000) != 0, onColor, coreColor, ghostColor);
        // Vertical segments (f: left-top, b: right-top, e: left-bot, c: right-bot)
        drawVSeg(canvas, x,     y + 1, 3, (mask & 0b0100000) != 0, onColor, coreColor, ghostColor);
        drawVSeg(canvas, x + 4, y + 1, 3, (mask & 0b0000010) != 0, onColor, coreColor, ghostColor);
        drawVSeg(canvas, x,     y + 5, 3, (mask & 0b0010000) != 0, onColor, coreColor, ghostColor);
        drawVSeg(canvas, x + 4, y + 5, 3, (mask & 0b0000100) != 0, onColor, coreColor, ghostColor);
    }

    private static void drawHSeg(MapCanvas canvas, int x, int y, int len, boolean on, Color onColor, Color coreColor, Color ghostColor) {
        for (int i = 0; i < len; i++) {
            Color c = !on ? ghostColor : (i == len / 2 ? coreColor : onColor);
            canvas.setPixel(x + i, y, c);
        }
    }

    private static void drawVSeg(MapCanvas canvas, int x, int y, int len, boolean on, Color onColor, Color coreColor, Color ghostColor) {
        for (int i = 0; i < len; i++) {
            Color c = !on ? ghostColor : (i == len / 2 ? coreColor : onColor);
            canvas.setPixel(x, y + i, c);
        }
    }

    /**
     * Draws a chunky 10x17 pixel beveled 7-segment LED digit for Funky Illusion 2's lower 7-seg module.
     */
    private static void drawLargeSevenSegMask(
            MapCanvas canvas,
            int x,
            int y,
            int mask,
            Color onColor,
            Color coreColor,
            Color ghostColor
    ) {
        // Horizontal bars (2px thick, width 6 at x+2..x+7)
        drawLargeHSeg(canvas, x + 2, y,      6, (mask & 0b0000001) != 0, onColor, coreColor, ghostColor);
        drawLargeHSeg(canvas, x + 2, y + 7,  6, (mask & 0b1000000) != 0, onColor, coreColor, ghostColor);
        drawLargeHSeg(canvas, x + 2, y + 15, 6, (mask & 0b0001000) != 0, onColor, coreColor, ghostColor);
        // Vertical bars (2px thick, height 5)
        drawLargeVSeg(canvas, x,     y + 2, 5, (mask & 0b0100000) != 0, onColor, coreColor, ghostColor);
        drawLargeVSeg(canvas, x + 8, y + 2, 5, (mask & 0b0000010) != 0, onColor, coreColor, ghostColor);
        drawLargeVSeg(canvas, x,     y + 9, 6, (mask & 0b0010000) != 0, onColor, coreColor, ghostColor);
        drawLargeVSeg(canvas, x + 8, y + 9, 6, (mask & 0b0000100) != 0, onColor, coreColor, ghostColor);
    }

    private static void drawLargeHSeg(MapCanvas canvas, int x, int y, int len, boolean on, Color onColor, Color coreColor, Color ghostColor) {
        for (int dy = 0; dy < 2; dy++) {
            for (int dx = 0; dx < len; dx++) {
                boolean isCore = on && dy == 0 && dx >= 1 && dx < len - 1;
                canvas.setPixel(x + dx, y + dy, !on ? ghostColor : (isCore ? coreColor : onColor));
            }
        }
    }

    private static void drawLargeVSeg(MapCanvas canvas, int x, int y, int len, boolean on, Color onColor, Color coreColor, Color ghostColor) {
        for (int dy = 0; dy < len; dy++) {
            for (int dx = 0; dx < 2; dx++) {
                boolean isCore = on && dx == 0 && dy >= 1 && dy < len - 1;
                canvas.setPixel(x + dx, y + dy, !on ? ghostColor : (isCore ? coreColor : onColor));
            }
        }
    }

    private void renderMyIllusionCentralLamp(
            MapCanvas canvas,
            boolean lit,
            IllusionPremiumEffect premium,
            long tick
    ) {
        if (!lit) {
            return;
        }
        Color glowColor = switch (premium) {
            case MY_RAINBOW -> {
                Color[] rainbow = {
                        new Color(0xFF, 0x38, 0x58),
                        new Color(0xFF, 0xB8, 0x20),
                        new Color(0x40, 0xF0, 0x60),
                        new Color(0x30, 0xD8, 0xFF),
                        new Color(0xC8, 0x50, 0xFF)
                };
                yield rainbow[(int) ((tick / 3) % rainbow.length)];
            }
            case MY_COLOR_GREEN -> new Color(0x30, 0xF0, 0x70);
            case MY_COLOR_BLUE -> new Color(0x38, 0xB8, 0xFF);
            case MY_COLOR_RED -> new Color(0xFF, 0x28, 0x38);
            case MY_TORAPPI -> new Color(0xFF, 0xB8, 0x28);
            default -> new Color(0xFF, 0x48, 0xC8);
        };

        int stepPhase = premium == IllusionPremiumEffect.MY_STEP_UP ? (int) ((tick / 6) % 3) : 2;
        canvas.drawRect(30, 96, 67, 25, glowColor);
        if (stepPhase >= 1) {
            BufferedImage lamp = (premium == IllusionPremiumEffect.NONE)
                    ? MY_CHANCE_IMG
                    : tintedMyChance(glowColor);
            canvas.drawImage(lamp, 32, 97);
        }
        if (premium == IllusionPremiumEffect.MY_TORAPPI) {
            canvas.drawImage(MY_PAW_GLOW_IMG, 7, 99);
            canvas.drawImage(MY_PAW_GLOW_IMG, 102, 99);
        }
    }

    private void renderFunkyLampsAndLowerPanel(
            MapCanvas canvas,
            boolean lit,
            IllusionPremiumEffect premium,
            long tick
    ) {
        // Left-bottom dedicated Funky MAGIC! lamp
        if (lit) {
            boolean showLamp = !premium.isFunkyRapidFlash() || ((tick / 2) % 2 == 0);
            if (showLamp) {
                canvas.drawImage(FUNKY_CHANCE_IMG, 0, 47);
            }
            if (premium == IllusionPremiumEffect.FUNKY_ELEKI || premium == IllusionPremiumEffect.FUNKY_GAKO_MACHINEGUN) {
                Color spark = ((tick / 2) % 2 == 0) ? new Color(0xFF, 0xF0, 0x20) : new Color(0x30, 0xF0, 0xFF);
                canvas.drawRect(0, 47, 15, 15, spark);
            }
        }

        // Right lower backlit Marokichi / FUNKY emblem panel (x=67, y=96)
        boolean flash = (tick / 2) % 2 == 0;
        if (!lit) {
            canvas.drawImage(FUNKY_EMBLEM_OFF_IMG, 67, 96);
            // Left lower large 3-digit 7-seg module: dim unlit ghost "8 8 8"
            for (int i = 0; i < 3; i++) {
                drawLargeSevenSegMask(canvas, 15 + i * 14, 101, 0, SEG_LED_RED, SEG_LED_RED_CORE, SEG_GHOST_RED);
            }
            return;
        }

        BufferedImage emblem = (flash || !premium.isFunkyRapidFlash()) ? FUNKY_EMBLEM_ON_IMG : FUNKY_EMBLEM_OFF_IMG;
        canvas.drawImage(emblem, 67, 96);

        // Left lower large 3-digit 7-seg module when lit
        Color segOn;
        Color segCore;
        int[] masks;
        if (premium == IllusionPremiumEffect.FUNKY_SEVEN_SEG) {
            segOn = flash ? new Color(0xFF, 0x22, 0x28) : new Color(0xFF, 0xC8, 0x18);
            segCore = flash ? new Color(0xFF, 0xB8, 0xA8) : new Color(0xFF, 0xFA, 0xA8);
            masks = new int[]{DIGIT_SEG_MASKS[7], DIGIT_SEG_MASKS[7], DIGIT_SEG_MASKS[7]};
        } else {
            segOn = flash ? new Color(0xFF, 0x36, 0xB8) : new Color(0x28, 0xE8, 0xFF);
            segCore = new Color(0xFF, 0xF4, 0xFF);
            // "7 7 7" or "G O !" stylized 7-seg (G=0b0111101, O=0b0111111, 7=0b0000111)
            masks = flash
                    ? new int[]{DIGIT_SEG_MASKS[7], DIGIT_SEG_MASKS[7], DIGIT_SEG_MASKS[7]}
                    : new int[]{0b0111101, 0b0111111, DIGIT_SEG_MASKS[7]};
        }
        for (int i = 0; i < 3; i++) {
            drawLargeSevenSegMask(canvas, 15 + i * 14, 101, masks[i], segOn, segCore, SEG_GHOST_RED);
        }
    }

    private BufferedImage renderReels(IllusionEngine engine, long tick, RenderScratch scratch) {
        BufferedImage combined = scratch.illusionReelBuffer();
        Graphics2D g = scratch.beginIllusionReels();

        IllusionVariant variant = engine.getVariant();
        long nowMs = System.currentTimeMillis();
        Flag highlightFlag = engine.getHighlightFlag();
        PayLine highlightLine = engine.getHighlightLine();
        boolean highlightActive = highlightFlag != null && highlightLine != null;
        boolean waiting = engine.getStatus() == SlotStatus.WAITING;
        boolean winningBlinkDim = (tick / 5) % 2 == 1;

        for (ReelPosition pos : ReelPosition.values()) {
            Reel reel = engine.getReel(pos);
            int drawX = pos.getIndex() * REEL_ICON_WIDTH + pos.getIndex();
            int pixelOffset = reel.isRunning()
                    ? Math.min(REEL_STRIDE - 1, Math.max(0, (int) Math.round(reel.getFraction() * REEL_STRIDE)))
                    : reel.getBoundPixelOffset(nowMs);

            if (pixelOffset > 0) {
                g.drawImage(patternImageFor(variant, reel.getPattern(3)), drawX, pixelOffset - REEL_STRIDE, null);
            }
            for (int i = 0; i < 3; i++) {
                int y = i * REEL_STRIDE + pixelOffset;
                g.drawImage(patternImageFor(variant, reel.getPattern(2 - i)), drawX, y, null);
                if (!reel.isRunning() && (highlightActive || waiting)) {
                    boolean isWinningCell = highlightActive
                            && highlightLine.get(pos) == 2 - i
                            && highlightFlag.getWheelPatterns().size() > pos.getIndex();
                    if (waiting) {
                        // During WAIT: dim every non-winning cell (all cells on a miss), keep winning cells steadily lit
                        if (!isWinningCell) {
                            g.drawImage(SHADOW_IMG, drawX, y, null);
                        }
                    } else if (!isWinningCell || winningBlinkDim) {
                        // During IDLE highlight: dim non-winning cells steadily and blink winning cells
                        g.drawImage(SHADOW_IMG, drawX, y, null);
                    }
                }
            }
            if (pixelOffset < 0) {
                g.drawImage(patternImageFor(variant, reel.getPattern(-1)), drawX, 3 * REEL_STRIDE + pixelOffset, null);
            }
        }
        return combined;
    }
}
