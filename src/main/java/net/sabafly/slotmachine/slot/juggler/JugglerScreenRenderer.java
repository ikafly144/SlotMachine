package net.sabafly.slotmachine.slot.juggler;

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

public class JugglerScreenRenderer implements SlotMachineRenderer {
    public static final int REEL_ICON_WIDTH = 31;
    public static final int REEL_ICON_HEIGHT = 14;
    public static final int REEL_STRIDE = REEL_ICON_HEIGHT + 1;

    private static final Color GOLD_TEXT = new Color(0xFF, 0xD8, 0x00);
    private static final Color DEBUG_TEXT = new Color(0xFF, 0x00, 0xFF);
    private static final Color DEBUG_DOT = new Color(0xFF, 0x00, 0xFF);

    private static final Color LAMP_HOUSING = new Color(0x18, 0x1A, 0x20);
    private static final Color LAMP_BORDER = new Color(0x38, 0x3C, 0x46);
    private static final Color BET_LAMP_OFF = new Color(0x3B, 0x1A, 0x1A);
    private static final Color BET_LAMP_1_ON = new Color(0xFF, 0xD4, 0x28);
    private static final Color BET_LAMP_2_ON = new Color(0xFF, 0x92, 0x18);
    private static final Color BET_LAMP_3_ON = new Color(0xFF, 0x44, 0x22);
    private static final Color BET_GLYPH_ON = new Color(0x1A, 0x10, 0x08);
    private static final Color BET_GLYPH_OFF = new Color(0x6E, 0x48, 0x48);

    private static final Color REPLAY_LAMP_OFF = new Color(0x14, 0x26, 0x36);
    private static final Color REPLAY_LAMP_ON = new Color(0x1E, 0xD8, 0xFF);
    private static final Color REPLAY_LAMP_PULSE = new Color(0x88, 0xF4, 0xFF);
    private static final Color REPLAY_GLYPH_ON = new Color(0x06, 0x22, 0x30);
    private static final Color REPLAY_GLYPH_OFF = new Color(0x3C, 0x5C, 0x70);

    private static final Color BTN_BEZEL = new Color(0x20, 0x24, 0x2C);
    private static final Color BTN_1B_ACTIVE = new Color(0xD8, 0x9B, 0x20);
    private static final Color BTN_MAX_ACTIVE = new Color(0xD8, 0x34, 0x28);
    private static final Color BTN_DISABLED = new Color(0x46, 0x4A, 0x54);
    private static final Color BTN_HIGHLIGHT = new Color(0xFF, 0xF0, 0xC8);
    private static final Color BTN_GLYPH_ON = new Color(0xFF, 0xFF, 0xFF);
    private static final Color BTN_GLYPH_OFF = new Color(0x88, 0x8C, 0x96);

    private static final BufferedImage BASE_IMG = loadImage("/assets/juggler/base.png");
    private static final BufferedImage LIGHTING_IMG = loadImage("/assets/juggler/lighting.png");
    private static final BufferedImage GOGO_IMG = loadImage("/assets/juggler/gogo.png");
    private static final BufferedImage SHADOW_IMG = loadImage("/assets/juggler/shadow.png");
    private static final EnumMap<WheelPattern, BufferedImage> PATTERN_IMAGES = new EnumMap<>(WheelPattern.class);

    static {
        PATTERN_IMAGES.put(WheelPattern.SEVEN, loadImage("/assets/juggler/seven_icon.png"));
        PATTERN_IMAGES.put(WheelPattern.CHERRY, loadImage("/assets/juggler/cherry_icon.png"));
        PATTERN_IMAGES.put(WheelPattern.BELL, loadImage("/assets/juggler/bell_icon.png"));
        PATTERN_IMAGES.put(WheelPattern.GRAPE, loadImage("/assets/juggler/grape_icon.png"));
        PATTERN_IMAGES.put(WheelPattern.CLOWN, loadImage("/assets/juggler/clown_icon.png"));
        PATTERN_IMAGES.put(WheelPattern.BAR, loadImage("/assets/juggler/bar_icon.png"));
        PATTERN_IMAGES.put(WheelPattern.REPLAY, loadImage("/assets/juggler/replay_icon.png"));
    }

    private static BufferedImage loadImage(String path) {
        try (InputStream stream = JugglerScreenRenderer.class.getResourceAsStream(path)) {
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
        if (!(engine instanceof JugglerEngine juggler)) {
            throw new IllegalArgumentException("Expected JugglerEngine, got: " + engine.getClass().getName());
        }
        return renderJuggler(juggler, tick, lastClickX, lastClickY);
    }

    public byte[] renderJuggler(JugglerEngine engine, long tick, int lastClickX, int lastClickY) {
        MapCanvas canvas = new MapCanvas();
        canvas.drawImage(BASE_IMG, 0, 0);
        canvas.drawImage(renderReels(engine, tick), 16, 16);
        canvas.drawImage(LIGHTING_IMG, 0, 0);

        JugglerRamData ram = engine.getRamSnapshot();
        if (ram.bonusAnnounced) {
            canvas.drawImage(GOGO_IMG, 0, 47);
        }

        renderBetIndicators(canvas, engine.getDisplayBet(), engine.getMaxBet());
        renderReplayIndicator(canvas, ram.replay, tick);
        renderBetButtons(canvas, engine, ram);

        canvas.drawText(25, 81, String.valueOf(ram.coin), GOLD_TEXT);
        if (ram.bonusFlag != null) {
            canvas.drawText(55, 81, String.valueOf(ram.bonusCoinCount), GOLD_TEXT);
        }
        canvas.drawText(88, 81, String.valueOf(ram.payOut), GOLD_TEXT);
        canvas.drawText(40, 3, engine.getWheelSet().name(), GOLD_TEXT);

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

        return canvas.toMapBytes();
    }

    private void renderBetIndicators(MapCanvas canvas, int displayBet, int maxBet) {
        // Left side of reel window, above GOGO lamp (x=2..13, y=17..43)
        canvas.fillRect(2, 17, 12, 27, LAMP_HOUSING);
        canvas.drawRect(2, 17, 11, 26, LAMP_BORDER);

        Color[] onColors = {BET_LAMP_1_ON, BET_LAMP_2_ON, BET_LAMP_3_ON};
        char[] labels = {'1', '2', '3'};
        for (int i = 0; i < 3; i++) {
            int level = i + 1;
            int y = 19 + i * 8;
            boolean lit = displayBet >= level && level <= maxBet;
            canvas.fillRect(4, y, 8, 7, lit ? onColors[i] : BET_LAMP_OFF);
            drawMiniGlyph(canvas, 6, y + 1, labels[i], lit ? BET_GLYPH_ON : BET_GLYPH_OFF);
        }
    }

    private void renderReplayIndicator(MapCanvas canvas, boolean replayLit, long tick) {
        // Right side of reel window, above withdraw/lend buttons (x=113..125, y=20..34)
        canvas.fillRect(113, 20, 13, 15, LAMP_HOUSING);
        canvas.drawRect(113, 20, 12, 14, LAMP_BORDER);

        Color fill = !replayLit
                ? REPLAY_LAMP_OFF
                : (((tick / 4) % 2 == 0) ? REPLAY_LAMP_PULSE : REPLAY_LAMP_ON);
        canvas.fillRect(114, 21, 11, 13, fill);

        Color glyphColor = replayLit ? REPLAY_GLYPH_ON : REPLAY_GLYPH_OFF;
        drawMiniGlyph(canvas, 114, 25, 'R', glyphColor);
        drawMiniGlyph(canvas, 118, 25, 'E', glyphColor);
        drawMiniGlyph(canvas, 122, 25, 'P', glyphColor);
    }

    private void renderBetButtons(MapCanvas canvas, JugglerEngine engine, JugglerRamData ram) {
        boolean canBet = engine.getStatus() == SlotStatus.IDLE
                && ram.payOut == 0
                && !ram.replay
                && ram.currentBet < engine.getMaxBet()
                && (ram.coin + ram.tray) > 0;

        drawControlButton(canvas, ButtonAction.BET_1, canBet ? BTN_1B_ACTIVE : BTN_DISABLED, canBet, '1', 'B');
        drawControlButton(canvas, ButtonAction.MAX_BET, canBet ? BTN_MAX_ACTIVE : BTN_DISABLED, canBet, 'M', 'X');
    }

    private void drawControlButton(MapCanvas canvas, ButtonAction btn, Color faceColor, boolean active, char c1, char c2) {
        canvas.fillRect(btn.x, btn.y, btn.width, btn.height, BTN_BEZEL);
        canvas.fillRect(btn.x + 1, btn.y + 1, btn.width - 2, btn.height - 2, faceColor);
        if (active) {
            canvas.fillRect(btn.x + 1, btn.y + 1, btn.width - 2, 1, BTN_HIGHLIGHT);
        }
        Color glyphColor = active ? BTN_GLYPH_ON : BTN_GLYPH_OFF;
        int startX = btn.x + 2;
        int startY = btn.y + 5;
        drawMiniGlyph(canvas, startX, startY, c1, glyphColor);
        drawMiniGlyph(canvas, startX + 4, startY, c2, glyphColor);
    }

    /**
     * Draws a crisp 3x5 pixel bitmap glyph directly onto the map canvas.
     */
    private static void drawMiniGlyph(MapCanvas canvas, int x, int y, char ch, Color color) {
        int[] rows = switch (ch) {
            case '1' -> new int[]{0b010, 0b110, 0b010, 0b010, 0b111};
            case '2' -> new int[]{0b110, 0b001, 0b010, 0b100, 0b111};
            case '3' -> new int[]{0b110, 0b001, 0b010, 0b001, 0b110};
            case 'B' -> new int[]{0b110, 0b101, 0b110, 0b101, 0b110};
            case 'E' -> new int[]{0b111, 0b100, 0b110, 0b100, 0b111};
            case 'M' -> new int[]{0b101, 0b111, 0b111, 0b101, 0b101};
            case 'P' -> new int[]{0b110, 0b101, 0b110, 0b100, 0b100};
            case 'R' -> new int[]{0b110, 0b101, 0b110, 0b101, 0b101};
            case 'X' -> new int[]{0b101, 0b101, 0b010, 0b101, 0b101};
            default -> new int[]{0, 0, 0, 0, 0};
        };
        for (int r = 0; r < rows.length; r++) {
            int bits = rows[r];
            for (int c = 0; c < 3; c++) {
                if ((bits & (1 << (2 - c))) != 0) {
                    canvas.setPixel(x + c, y + r, color);
                }
            }
        }
    }

    private BufferedImage renderReels(JugglerEngine engine, long tick) {
        int totalW = REEL_ICON_WIDTH * 3 + 2;
        int totalH = REEL_ICON_HEIGHT * 3 + 2;
        BufferedImage combined = new BufferedImage(totalW, totalH, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = combined.createGraphics();

        long nowMs = System.currentTimeMillis();
        Flag highlightFlag = engine.getHighlightFlag();
        PayLine highlightLine = engine.getHighlightLine();
        boolean drawShadow = (tick / 5) % 2 == 0 && highlightFlag != null && highlightLine != null;

        for (ReelPosition pos : ReelPosition.values()) {
            Reel reel = engine.getReel(pos);
            int drawX = pos.getIndex() * REEL_ICON_WIDTH + pos.getIndex();
            int pixelOffset = reel.isRunning()
                    ? Math.min(REEL_STRIDE - 1, Math.max(0, (int) Math.round(reel.getFraction() * REEL_STRIDE)))
                    : reel.getBoundPixelOffset(nowMs);

            if (pixelOffset > 0) {
                g.drawImage(PATTERN_IMAGES.get(reel.getPattern(3)), drawX, pixelOffset - REEL_STRIDE, null);
            }
            for (int i = 0; i < 3; i++) {
                int y = i * REEL_STRIDE + pixelOffset;
                g.drawImage(PATTERN_IMAGES.get(reel.getPattern(2 - i)), drawX, y, null);
                if (!reel.isRunning()
                        && drawShadow
                        && highlightLine.get(pos) == 2 - i
                        && highlightFlag.getWheelPatterns().size() > pos.getIndex()) {
                    g.drawImage(SHADOW_IMG, drawX, y, null);
                }
            }
            if (pixelOffset < 0) {
                g.drawImage(PATTERN_IMAGES.get(reel.getPattern(-1)), drawX, 3 * REEL_STRIDE + pixelOffset, null);
            }
        }
        g.dispose();
        return combined;
    }
}
