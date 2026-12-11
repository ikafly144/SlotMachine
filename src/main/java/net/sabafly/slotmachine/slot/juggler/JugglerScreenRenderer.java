package net.sabafly.slotmachine.slot.juggler;

import net.sabafly.slotmachine.packet.MapCanvas;
import net.sabafly.slotmachine.slot.SlotMachineEngine;
import net.sabafly.slotmachine.slot.SlotMachineRenderer;

import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Objects;

public class JugglerScreenRenderer implements SlotMachineRenderer {
    public static final int REEL_ICON_WIDTH = 31;
    public static final int REEL_ICON_HEIGHT = 14;

    private static final Color GOLD_TEXT = new Color(0xFF, 0xD8, 0x00);
    private static final Color DEBUG_TEXT = new Color(0xFF, 0x00, 0xFF);
    private static final Color DEBUG_DOT = new Color(0xFF, 0x00, 0xFF);

    private static final BufferedImage BASE_IMG = loadImage("/assets/base.png");
    private static final BufferedImage LIGHTING_IMG = loadImage("/assets/lighting.png");
    private static final BufferedImage GOGO_IMG = loadImage("/assets/gogo.png");
    private static final BufferedImage SHADOW_IMG = loadImage("/assets/shadow.png");
    private static final EnumMap<WheelPattern, BufferedImage> PATTERN_IMAGES = new EnumMap<>(WheelPattern.class);

    static {
        PATTERN_IMAGES.put(WheelPattern.SEVEN, loadImage("/assets/seven_icon.png"));
        PATTERN_IMAGES.put(WheelPattern.CHERRY, loadImage("/assets/cherry_icon.png"));
        PATTERN_IMAGES.put(WheelPattern.BELL, loadImage("/assets/bell_icon.png"));
        PATTERN_IMAGES.put(WheelPattern.GRAPE, loadImage("/assets/grape_icon.png"));
        PATTERN_IMAGES.put(WheelPattern.CLOWN, loadImage("/assets/clown_icon.png"));
        PATTERN_IMAGES.put(WheelPattern.BAR, loadImage("/assets/bar_icon.png"));
        PATTERN_IMAGES.put(WheelPattern.REPLAY, loadImage("/assets/replay_icon.png"));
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

    private BufferedImage renderReels(JugglerEngine engine, long tick) {
        List<List<BufferedImage>> reelImages = new ArrayList<>(3);
        for (ReelPosition pos : ReelPosition.values()) {
            Reel reel = engine.getReel(pos);
            List<BufferedImage> imgs = new ArrayList<>(4);
            if (reel.isRunning() && (tick + pos.getIndex()) % 2 == 0) {
                imgs.add(PATTERN_IMAGES.get(reel.getPattern(3)));
            }
            imgs.add(PATTERN_IMAGES.get(reel.getPattern(2)));
            imgs.add(PATTERN_IMAGES.get(reel.getPattern(1)));
            imgs.add(PATTERN_IMAGES.get(reel.getPattern(0)));
            reelImages.add(imgs);
        }

        int totalW = REEL_ICON_WIDTH * 3 + 2;
        int totalH = REEL_ICON_HEIGHT * 3 + 2;
        BufferedImage combined = new BufferedImage(totalW, totalH, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = combined.createGraphics();

        Flag highlightFlag = engine.getHighlightFlag();
        PayLine highlightLine = engine.getHighlightLine();
        boolean drawShadow = (tick / 5) % 2 == 0 && highlightFlag != null && highlightLine != null;

        for (ReelPosition pos : ReelPosition.values()) {
            Reel reel = engine.getReel(pos);
            List<BufferedImage> imgs = reelImages.get(pos.getIndex());
            int drawX = pos.getIndex() * REEL_ICON_WIDTH + pos.getIndex();
            boolean halfOffset = reel.isRunning() && (tick + pos.getIndex()) % 2 == 0;

            for (int i = 0; i < imgs.size(); i++) {
                int y = i * REEL_ICON_HEIGHT + i;
                if (halfOffset) {
                    y -= REEL_ICON_HEIGHT / 2;
                }
                g.drawImage(imgs.get(i), drawX, y, null);
                if (drawShadow && highlightLine.get(pos) == 2 - i
                        && highlightFlag.getWheelPatterns().size() > pos.getIndex()) {
                    g.drawImage(SHADOW_IMG, drawX, y, null);
                }
            }
        }
        g.dispose();
        return combined;
    }
}
