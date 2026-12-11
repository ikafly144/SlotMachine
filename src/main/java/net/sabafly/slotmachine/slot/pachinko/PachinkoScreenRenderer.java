package net.sabafly.slotmachine.slot.pachinko;

import net.sabafly.slotmachine.packet.MapCanvas;
import net.sabafly.slotmachine.slot.SlotMachineEngine;
import net.sabafly.slotmachine.slot.SlotMachineRenderer;
import org.jetbrains.annotations.Nullable;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Arc2D;
import java.awt.image.BufferedImage;
import java.util.List;

public class PachinkoScreenRenderer implements SlotMachineRenderer {

    private static final Color BG_FRAME = new Color(0x16, 0x18, 0x22);
    private static final Color BOARD_BG = new Color(0x1B, 0x26, 0x3B);
    private static final Color ARCH_COLOR = new Color(0xC9, 0xA2, 0x27);
    private static final Color WALL_COLOR = new Color(0x64, 0x74, 0x8B);
    private static final Color NAIL_OUTER = new Color(0xD4, 0xAF, 0x37);
    private static final Color NAIL_INNER = new Color(0xFF, 0xF3, 0xB0);
    private static final Color LCD_BG_NORMAL = new Color(0x0B, 0x13, 0x2B);
    private static final Color LCD_BG_REACH = new Color(0x4A, 0x12, 0x38);
    private static final Color LCD_BG_JACKPOT = new Color(0x7F, 0x1D, 0x1D);
    private static final Color LCD_BG_ST = new Color(0x1E, 0x1B, 0x4B);
    private static final Color LCD_BORDER = new Color(0xE0, 0xAA, 0x3E);
    private static final Color HESO_COLOR = new Color(0xE1, 0x1D, 0x48);
    private static final Color DENCHU_CLOSED = new Color(0x33, 0x41, 0x55);
    private static final Color DENCHU_OPEN = new Color(0x38, 0xBD, 0xF8);
    private static final Color ATTACKER_CLOSED = new Color(0x3F, 0x3F, 0x46);
    private static final Color ATTACKER_OPEN = new Color(0xF5, 0x9E, 0x0B);
    private static final Color BALL_BODY = new Color(0xE2, 0xE8, 0xF0);
    private static final Color BALL_SHINE = Color.WHITE;
    private static final Color GOLD_TEXT = new Color(0xFF, 0xD8, 0x00);
    private static final Color DEBUG_TEXT = new Color(0xFF, 0x00, 0xFF);

    private static final Font DIGIT_FONT = new Font(Font.MONOSPACED, Font.BOLD, 16);
    private static final Font SMALL_FONT = new Font(Font.MONOSPACED, Font.BOLD, 8);
    private static final Font TINY_FONT = new Font(Font.SANS_SERIF, Font.BOLD, 7);

    private static final BufferedImage STATIC_BOARD = buildStaticBoard();

    public enum ButtonAction {
        SHOOT_TOGGLE(4, 105, 30, 19),
        POWER_1(38, 105, 10, 12),
        POWER_2(48, 105, 10, 12),
        POWER_3(58, 105, 10, 12),
        POWER_4(68, 105, 10, 12),
        POWER_5(78, 105, 10, 12),
        LEND_COINS(111, 8, 14, 16),
        WITHDRAW_MEDAL(111, 28, 14, 16),
        CASHOUT(111, 48, 14, 16);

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

    private static BufferedImage buildStaticBoard() {
        BufferedImage img = new BufferedImage(128, 128, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_OFF);

        // Outer cabinet background
        g.setColor(BG_FRAME);
        g.fillRect(0, 0, 128, 128);

        // Playfield background
        g.setColor(BOARD_BG);
        g.fillRect(PachinkoBoard.FIELD_LEFT, PachinkoBoard.FIELD_TOP,
                PachinkoBoard.FIELD_RIGHT - PachinkoBoard.FIELD_LEFT,
                PachinkoBoard.FIELD_BOTTOM - PachinkoBoard.FIELD_TOP);

        // Circular upper arch border
        g.setColor(ARCH_COLOR);
        g.setStroke(new BasicStroke(2f));
        double d = PachinkoBoard.ARCH_RADIUS * 2.0;
        g.draw(new Arc2D.Double(
                PachinkoBoard.ARCH_CENTER_X - PachinkoBoard.ARCH_RADIUS,
                PachinkoBoard.ARCH_CENTER_Y - PachinkoBoard.ARCH_RADIUS,
                d, d, 0, 180, Arc2D.OPEN
        ));

        // Left & right side borders below arch center
        g.drawLine(PachinkoBoard.FIELD_LEFT, (int) PachinkoBoard.ARCH_CENTER_Y,
                PachinkoBoard.FIELD_LEFT, PachinkoBoard.FIELD_BOTTOM);
        g.drawLine(PachinkoBoard.FIELD_RIGHT, (int) PachinkoBoard.ARCH_CENTER_Y,
                PachinkoBoard.FIELD_RIGHT, PachinkoBoard.FIELD_BOTTOM);

        // Shooter inner guide rail
        g.setColor(WALL_COLOR);
        g.setStroke(new BasicStroke(1f));
        g.drawLine((int) PachinkoBoard.SHOOTER_WALL_X, (int) PachinkoBoard.SHOOTER_WALL_TOP_Y,
                (int) PachinkoBoard.SHOOTER_WALL_X, PachinkoBoard.FIELD_BOTTOM - 4);

        // LCD pitched roof
        g.setColor(LCD_BORDER);
        int[] roofX = {PachinkoBoard.LCD_LEFT, (int) PachinkoBoard.LCD_ROOF_PEAK_X, PachinkoBoard.LCD_RIGHT};
        int[] roofY = {PachinkoBoard.LCD_TOP, (int) PachinkoBoard.LCD_ROOF_PEAK_Y, PachinkoBoard.LCD_TOP};
        g.fillPolygon(roofX, roofY, 3);

        // Nails
        for (PachinkoBoard.Nail nail : PachinkoBoard.nails()) {
            int nx = (int) Math.round(nail.x());
            int ny = (int) Math.round(nail.y());
            g.setColor(NAIL_OUTER);
            g.fillOval(nx - 1, ny - 1, 3, 3);
            g.setColor(NAIL_INNER);
            g.fillRect(nx, ny, 1, 1);
        }

        // Heso pocket (always open)
        g.setColor(HESO_COLOR);
        g.fillRect(
                (int) PachinkoBoard.HESO_POCKET.x(),
                (int) PachinkoBoard.HESO_POCKET.y(),
                (int) PachinkoBoard.HESO_POCKET.width(),
                (int) PachinkoBoard.HESO_POCKET.height()
        );
        g.setColor(Color.WHITE);
        g.drawRect(
                (int) PachinkoBoard.HESO_POCKET.x(),
                (int) PachinkoBoard.HESO_POCKET.y(),
                (int) PachinkoBoard.HESO_POCKET.width(),
                (int) PachinkoBoard.HESO_POCKET.height()
        );

        // Out pocket strip at bottom of playfield
        g.setColor(new Color(0x0F, 0x17, 0x2A));
        g.fillRect(PachinkoBoard.FIELD_LEFT + 1, PachinkoBoard.FIELD_BOTTOM - 3,
                PachinkoBoard.FIELD_RIGHT - PachinkoBoard.FIELD_LEFT - 2, 3);

        // Right-side control buttons: LEND / WITHDRAW / CASHOUT
        drawButton(g, ButtonAction.LEND_COINS, new Color(0xCA, 0x8A, 0x04), "LND");
        drawButton(g, ButtonAction.WITHDRAW_MEDAL, new Color(0x02, 0x84, 0xC7), "WDR");
        drawButton(g, ButtonAction.CASHOUT, new Color(0xDC, 0x26, 0x26), "OUT");

        // Bottom panel divider
        g.setColor(new Color(0x33, 0x41, 0x55));
        g.fillRect(0, 102, 128, 2);

        g.dispose();
        return img;
    }

    private static void drawButton(Graphics2D g, ButtonAction b, Color bg, String label) {
        g.setColor(bg);
        g.fillRect(b.x, b.y, b.width, b.height);
        g.setColor(Color.WHITE);
        g.drawRect(b.x, b.y, b.width - 1, b.height - 1);
        g.setFont(TINY_FONT);
        g.drawString(label, b.x + 1, b.y + 11);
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
        g.drawImage(STATIC_BOARD, 0, 0, null);

        // Denchu & Attacker dynamic pocket states
        drawPocket(g, PachinkoBoard.DENCHU_POCKET, snap.denchuOpen() ? DENCHU_OPEN : DENCHU_CLOSED, snap.denchuOpen());
        drawPocket(g, PachinkoBoard.ATTACKER_POCKET, snap.attackerOpen() ? ATTACKER_OPEN : ATTACKER_CLOSED, snap.attackerOpen());

        // Center LCD screen
        drawLcd(g, st, tick);

        // Active flying balls
        for (PachinkoBall ball : snap.balls()) {
            int bx = (int) Math.round(ball.x);
            int by = (int) Math.round(ball.y);
            g.setColor(BALL_BODY);
            g.fillOval(bx - 2, by - 2, 4, 4);
            g.setColor(BALL_SHINE);
            g.fillRect(bx - 1, by - 1, 1, 1);
        }

        // Right-side mode/ST badge
        drawSideStatus(g, st, tick);

        // Bottom control bar: Shoot toggle, Power 1..5, Credit/Tray counters
        drawBottomControls(g, st, tick);

        g.dispose();

        MapCanvas canvas = new MapCanvas();
        canvas.drawImage(frame, 0, 0);

        if (engine.isDebug()) {
            String debugText = "t:" + tick
                    + "\nmode:" + st.mode + " st:" + st.stRemaining
                    + "\nph:" + st.phase
                    + "\nres:" + st.hesoReserves + "/" + st.denchuReserves
                    + "\nballs:" + snap.balls().size()
                    + "\nc:" + st.coin + " tr:" + st.tray + " po:" + st.payOut;
            canvas.drawText(0, 0, debugText, DEBUG_TEXT);
            if (lastClickX >= 0 && lastClickY >= 0) {
                canvas.drawRect(lastClickX, lastClickY, 1, 1, DEBUG_TEXT);
            }
        }

        return canvas.toMapBytes();
    }

    private void drawPocket(Graphics2D g, PachinkoBoard.PocketRect rect, Color fill, boolean highlight) {
        g.setColor(fill);
        g.fillRect((int) rect.x(), (int) rect.y(), (int) rect.width(), (int) rect.height());
        g.setColor(highlight ? Color.WHITE : WALL_COLOR);
        g.drawRect((int) rect.x(), (int) rect.y(), (int) rect.width(), (int) rect.height());
    }

    private void drawLcd(Graphics2D g, PachinkoState st, long tick) {
        int x = PachinkoBoard.LCD_LEFT;
        int y = PachinkoBoard.LCD_TOP;
        int w = PachinkoBoard.LCD_RIGHT - PachinkoBoard.LCD_LEFT;
        int h = PachinkoBoard.LCD_BOTTOM - PachinkoBoard.LCD_TOP;

        Color bg = switch (st.phase) {
            case REACH -> ((tick / 4) % 2 == 0) ? LCD_BG_REACH : new Color(0x70, 0x1A, 0x75);
            case JACKPOT_INTRO, JACKPOT_ROUND, JACKPOT_END ->
                    ((tick / 4) % 2 == 0) ? LCD_BG_JACKPOT : new Color(0xB4, 0x53, 0x09);
            default -> st.mode == PachinkoState.Mode.ST ? LCD_BG_ST : LCD_BG_NORMAL;
        };
        g.setColor(bg);
        g.fillRect(x, y, w, h);
        g.setColor(LCD_BORDER);
        g.drawRect(x, y, w, h);

        // Top banner inside LCD
        g.setFont(TINY_FONT);
        if (st.phase == PachinkoState.Phase.JACKPOT_INTRO
                || st.phase == PachinkoState.Phase.JACKPOT_ROUND
                || st.phase == PachinkoState.Phase.JACKPOT_END) {
            g.setColor(GOLD_TEXT);
            g.drawString("R:" + st.jackpotCurrentRound + "/" + st.jackpotTotalRounds + " ->", x + 3, y + 8);
        } else if (st.phase == PachinkoState.Phase.REACH) {
            g.setColor(new Color(0xF4, 0x72, 0xB6));
            g.drawString("REACH!", x + 12, y + 8);
        } else if (st.mode == PachinkoState.Mode.ST) {
            g.setColor(new Color(0x38, 0xBD, 0xF8));
            g.drawString("ST:" + st.stRemaining + " >>", x + 5, y + 8);
        } else {
            g.setColor(new Color(0x94, 0xA3, 0xB8));
            g.drawString("PACHINKO", x + 8, y + 8);
        }

        // 3 large digits
        g.setFont(DIGIT_FONT);
        String digits = st.displayDigits[0] + " " + st.displayDigits[1] + " " + st.displayDigits[2];
        Color digitColor = (st.phase == PachinkoState.Phase.JACKPOT_INTRO
                || st.phase == PachinkoState.Phase.JACKPOT_ROUND
                || st.phase == PachinkoState.Phase.JACKPOT_END)
                ? GOLD_TEXT
                : (st.phase == PachinkoState.Phase.REACH ? new Color(0xF9, 0x73, 0x16) : Color.WHITE);
        g.setColor(digitColor);
        g.drawString(digits, x + 4, y + 24);

        // Reserve dots at bottom of LCD (4 heso red/yellow on left, 4 denchu cyan on right)
        for (int i = 0; i < PachinkoSpec.MAX_RESERVES; i++) {
            g.setColor(i < st.hesoReserves ? new Color(0xFB, 0x71, 0x85) : new Color(0x33, 0x41, 0x55));
            g.fillOval(x + 4 + i * 5, y + 28, 4, 4);
        }
        for (int i = 0; i < PachinkoSpec.MAX_RESERVES; i++) {
            g.setColor(i < st.denchuReserves ? new Color(0x38, 0xBD, 0xF8) : new Color(0x33, 0x41, 0x55));
            g.fillOval(x + 32 + i * 5, y + 28, 4, 4);
        }
    }

    private void drawSideStatus(Graphics2D g, PachinkoState st, long tick) {
        int x = 111;
        int y = 68;
        boolean needRight = st.mode == PachinkoState.Mode.ST
                || st.phase == PachinkoState.Phase.JACKPOT_INTRO
                || st.phase == PachinkoState.Phase.JACKPOT_ROUND;
        g.setColor(needRight && (tick / 6) % 2 == 0 ? new Color(0xEF, 0x44, 0x44) : new Color(0x1E, 0x29, 0x3B));
        g.fillRect(x, y, 14, 30);
        g.setColor(WALL_COLOR);
        g.drawRect(x, y, 14, 30);

        g.setFont(TINY_FONT);
        g.setColor(needRight ? GOLD_TEXT : Color.LIGHT_GRAY);
        g.drawString(needRight ? ">>" : "<<", x + 2, y + 11);
        g.setColor(Color.WHITE);
        g.drawString("P" + st.handlePower, x + 2, y + 24);
    }

    private void drawBottomControls(Graphics2D g, PachinkoState st, long tick) {
        // Shoot ON/OFF toggle button
        ButtonAction shoot = ButtonAction.SHOOT_TOGGLE;
        g.setColor(st.shooting ? new Color(0x16, 0xA3, 0x4A) : new Color(0x33, 0x41, 0x55));
        g.fillRect(shoot.x, shoot.y, shoot.width, shoot.height);
        g.setColor(st.shooting && (tick / 5) % 2 == 0 ? GOLD_TEXT : Color.WHITE);
        g.drawRect(shoot.x, shoot.y, shoot.width - 1, shoot.height - 1);
        g.setFont(SMALL_FONT);
        g.setColor(Color.WHITE);
        g.drawString(st.shooting ? "ON" : "OFF", shoot.x + 6, shoot.y + 13);

        // Handle power segments 1..5
        ButtonAction[] powers = {
                ButtonAction.POWER_1, ButtonAction.POWER_2, ButtonAction.POWER_3,
                ButtonAction.POWER_4, ButtonAction.POWER_5
        };
        for (int i = 0; i < powers.length; i++) {
            int level = i + 1;
            ButtonAction b = powers[i];
            boolean selected = level <= st.handlePower;
            Color fill;
            if (!selected) {
                fill = new Color(0x1E, 0x29, 0x3B);
            } else if (level <= 2) {
                fill = new Color(0x25, 0x63, 0xEB); // Left-shoot
            } else if (level == 3) {
                fill = new Color(0xD9, 0x77, 0x06); // Center
            } else {
                fill = new Color(0xDC, 0x26, 0x26); // Right-shoot
            }
            g.setColor(fill);
            g.fillRect(b.x, b.y, b.width - 1, b.height);
            g.setColor(level == st.handlePower ? GOLD_TEXT : WALL_COLOR);
            g.drawRect(b.x, b.y, b.width - 1, b.height - 1);
            g.setFont(TINY_FONT);
            g.setColor(Color.WHITE);
            g.drawString(String.valueOf(level), b.x + 3, b.y + 9);
        }

        // Credit & Tray readout
        g.setFont(TINY_FONT);
        g.setColor(GOLD_TEXT);
        g.drawString("B:" + st.coin + " T:" + st.tray, 38, 125);
        g.setColor(new Color(0x94, 0xA3, 0xB8));
        g.drawString(st.handlePower >= 4 ? "RIGHT" : "LEFT", 92, 114);
    }
}
