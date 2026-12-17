// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 ikafly144
package net.sabafly.slotmachine.slot;

import net.sabafly.slotmachine.packet.MapCanvas;
import net.sabafly.slotmachine.packet.RenderScratch;
import org.bukkit.map.MinecraftFont;

import java.awt.*;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;

/**
 * Renders the 128x128 upper data-counter & slump-graph panel for 2-block tall machines.
 * Page 0: Real-machine style BB/RB/Current-G counter + slump graph.
 * Page 1: Detailed statistics (probabilities, IN/OUT, net profit, payout rate).
 */
public class DataCounterRenderer {
    public static final int PAGE_COUNT = 2;
    public static final int COMPACT_TOP_Y = 70;
    public static final int COMPACT_HEIGHT = 128 - COMPACT_TOP_Y; // 58px (<= 64px)
    public static final int HEADER_BOTTOM_Y = 16;

    public enum TopClickAction {
        NONE,
        EXPAND,
        COLLAPSE,
        NEXT_PAGE
    }

    public static TopClickAction resolveClick(boolean expanded, int py) {
        if (!expanded) {
            return py >= COMPACT_TOP_Y ? TopClickAction.EXPAND : TopClickAction.NONE;
        }
        return py < HEADER_BOTTOM_Y ? TopClickAction.COLLAPSE : TopClickAction.NEXT_PAGE;
    }

    private final PachinkoDataCounterRenderer pachinkoRenderer = new PachinkoDataCounterRenderer();

    private static final Color BG_OUTER = new Color(0x0E, 0x12, 0x1B);
    private static final Color BG_PANEL = new Color(0x16, 0x1C, 0x2A);
    private static final Color BG_CHART = new Color(0x09, 0x0D, 0x14);
    private static final Color BORDER_STEEL = new Color(0x36, 0x41, 0x56);
    private static final Color BORDER_GOLD = new Color(0xE8, 0xB9, 0x31);
    private static final Color HEADER_BG = new Color(0x1D, 0x25, 0x38);
    private static final Color TEXT_WHITE = new Color(0xF1, 0xF5, 0xF9);
    private static final Color TEXT_MUTED = new Color(0x94, 0xA3, 0xB8);
    private static final Color TEXT_BB = new Color(0xFF, 0x4D, 0x4D);
    private static final Color TEXT_RB = new Color(0xFF, 0xA9, 0x28);
    private static final Color TEXT_CURRENT = new Color(0x38, 0xBD, 0xF8);
    private static final Color LINE_PLUS = new Color(0x34, 0xD3, 0x99);
    private static final Color LINE_MINUS = new Color(0xF8, 0x71, 0x71);
    private static final Color GRID_LINE = new Color(0x1E, 0x29, 0x3B);
    private static final Color ZERO_LINE = new Color(0x64, 0x74, 0x8B);

    public byte[] render(SlotMachineType type, SlotMachineEngine engine, long tick, int page) {
        return render(type, engine, tick, page, true);
    }

    public byte[] render(SlotMachineType type, SlotMachineEngine engine, long tick, int page, boolean expanded) {
        if (engine.isBallCurrency()) {
            return pachinkoRenderer.render(type, engine, tick, page, expanded);
        }
        RenderScratch scratch = RenderScratch.current();
        renderToCanvas(type, engine, tick, page, expanded, scratch.canvas());
        return scratch.canvas().toMapBytes();
    }

    public byte[] renderInto(
            SlotMachineType type,
            SlotMachineEngine engine,
            long tick,
            int page,
            boolean expanded,
            RenderScratch scratch
    ) {
        if (engine.isBallCurrency()) {
            return pachinkoRenderer.renderInto(type, engine, tick, page, expanded, scratch);
        }
        renderToCanvas(type, engine, tick, page, expanded, scratch.canvas());
        return scratch.canvas().toMapBytes(scratch.mapBytes());
    }

    /**
     * Computes a 64-bit visual-state fingerprint for the data counter panel without allocating snapshots.
     */
    public long computeFingerprint(
            SlotMachineType type,
            SlotMachineEngine engine,
            long tick,
            int page,
            boolean expanded
    ) {
        boolean ballCurrency = engine.isBallCurrency();
        boolean bonusActive = engine.isBonusActiveForChart();
        long blinkParity = bonusActive ? ((tick / 6L) & 1L) : 0L;
        int pageCount = ballCurrency ? PachinkoDataCounterRenderer.PAGE_COUNT : PAGE_COUNT;
        int normalizedPage = expanded ? Math.floorMod(page, pageCount) : -1;

        long h = 0x9E3779B97F4A7C15L;
        String displayName = type.displayName();
        h = mix(h, displayName != null ? displayName.hashCode() : 0L);
        h = mix(h, ballCurrency ? 1L : 0L);
        h = mix(h, expanded ? 1L : 0L);
        h = mix(h, normalizedPage);
        h = mix(h, bonusActive ? 1L : 0L);
        h = mix(h, blinkParity);
        h = mix(h, engine.getGamesSinceLastBonus());
        h = mix(h, engine.getNetProfitMedals());
        h = mix(h, engine.getStatsFingerprint());
        return h;
    }

    private static long mix(long h, long value) {
        h ^= value + 0x9E3779B97F4A7C15L + (h << 6) + (h >>> 2);
        return h;
    }

    private void renderToCanvas(
            SlotMachineType type,
            SlotMachineEngine engine,
            long tick,
            int page,
            boolean expanded,
            MapCanvas canvas
    ) {
        canvas.beginFrame();
        SlotStats stats = engine.getStatsSnapshot();
        boolean bonusActive = engine.isBonusActiveForChart();
        Color frameColor = (bonusActive && (tick / 6) % 2 == 0) ? BORDER_GOLD : BORDER_STEEL;

        if (!expanded) {
            renderCompactSlot(canvas, type, engine, stats, bonusActive, frameColor);
            return;
        }

        int normalizedPage = Math.floorMod(page, PAGE_COUNT);

        // Outer cabinet housing
        canvas.fillRect(0, 0, 128, 128, BG_OUTER);
        canvas.drawRect(0, 0, 127, 127, frameColor);
        canvas.drawRect(1, 1, 125, 125, new Color(0x22, 0x2A, 0x3A));

        // Header bar (clickable to collapse back to compact view)
        canvas.fillRect(2, 2, 124, 13, HEADER_BG);
        canvas.fillRect(2, 15, 124, 1, frameColor);

        String pageBadge = (normalizedPage + 1) + "/" + PAGE_COUNT + " -";
        int badgeW = MinecraftFont.Font.getWidth(pageBadge);
        String title = fitHeaderTitle(type.displayName(), 123 - badgeW - 8);
        canvas.drawText(5, 5, title, bonusActive ? BORDER_GOLD : TEXT_WHITE);
        canvas.drawText(123 - badgeW, 5, pageBadge, TEXT_MUTED);

        if (normalizedPage == 0) {
            renderMainPage(canvas, engine, stats);
        } else {
            renderDetailPage(canvas, engine, stats);
        }

        // Bottom bar
        canvas.fillRect(2, 115, 124, 1, new Color(0x28, 0x32, 0x46));
        canvas.fillRect(2, 116, 124, 10, HEADER_BG);
        String totalStr = "TOTAL " + stats.totalGameCount + "G";
        canvas.drawText(5, 118, totalStr, TEXT_MUTED);

        String hint = normalizedPage == 0 ? "DETAIL >" : "< CHART";
        int hintW = MinecraftFont.Font.getWidth(hint);
        canvas.drawText(123 - hintW, 118, hint, TEXT_CURRENT);
    }


    private void renderCompactSlot(
            MapCanvas canvas,
            SlotMachineType type,
            SlotMachineEngine engine,
            SlotStats stats,
            boolean bonusActive,
            Color frameColor
    ) {
        int top = COMPACT_TOP_Y; // 70..127 (58px tall; y=0..69 stays transparent)
        canvas.fillRect(0, top, 128, COMPACT_HEIGHT, BG_OUTER);
        canvas.drawRect(0, top, 127, COMPACT_HEIGHT - 1, frameColor);
        canvas.drawRect(1, top + 1, 125, COMPACT_HEIGHT - 3, new Color(0x22, 0x2A, 0x3A));

        // Compact header bar (y=72..84)
        canvas.fillRect(2, top + 2, 124, 12, HEADER_BG);
        canvas.fillRect(2, top + 14, 124, 1, frameColor);

        int plusW = MinecraftFont.Font.getWidth("+");
        String title = fitHeaderTitle(type.displayName(), 123 - plusW - 8);
        canvas.drawText(5, top + 4, title, bonusActive ? BORDER_GOLD : TEXT_WHITE);
        canvas.drawText(123 - plusW, top + 4, "+", TEXT_CURRENT);

        // 3 counter boxes (y=87..111)
        int bb = stats.totalBigBonusCount;
        int rb = Math.max(0, stats.totalBonusCount - bb);
        long currentG = engine.getGamesSinceLastBonus();
        drawCounterBox(canvas, 4, top + 17, 38, 25, "BB", String.valueOf(bb), TEXT_BB);
        drawCounterBox(canvas, 45, top + 17, 38, 25, "RB", String.valueOf(rb), TEXT_RB);
        drawCounterBox(canvas, 86, top + 17, 38, 25, "NOW", String.valueOf(currentG), TEXT_CURRENT);

        // 1-line summary bar (y=114..125)
        canvas.fillRect(4, top + 44, 120, 11, BG_PANEL);
        canvas.drawRect(4, top + 44, 119, 10, new Color(0x28, 0x32, 0x46));

        String rateStr = formatRate(stats.totalGameCount, stats.totalBonusCount);
        canvas.drawText(7, top + 46, rateStr, TEXT_WHITE);

        long net = engine.getNetProfitMedals();
        String netStr = (net >= 0 ? "+" : "") + net;
        Color netColor = net > 0 ? LINE_PLUS : (net < 0 ? LINE_MINUS : TEXT_MUTED);
        int netW = MinecraftFont.Font.getWidth(netStr);
        canvas.drawText(121 - netW, top + 46, netStr, netColor);
    }

    private void renderMainPage(MapCanvas canvas, SlotMachineEngine engine, SlotStats stats) {
        int bb = stats.totalBigBonusCount;
        int rb = Math.max(0, stats.totalBonusCount - bb);
        long currentG = engine.getGamesSinceLastBonus();

        // 3 counter boxes (y=18..43)
        drawCounterBox(canvas, 4, 18, 38, 25, "BB", String.valueOf(bb), TEXT_BB);
        drawCounterBox(canvas, 45, 18, 38, 25, "RB", String.valueOf(rb), TEXT_RB);
        drawCounterBox(canvas, 86, 18, 38, 25, "NOW", String.valueOf(currentG), TEXT_CURRENT);

        // Rate & Net strip (y=45..57)
        canvas.fillRect(4, 45, 120, 12, BG_PANEL);
        canvas.drawRect(4, 45, 119, 11, new Color(0x28, 0x32, 0x46));

        String rateStr = formatRate(stats.totalGameCount, stats.totalBonusCount);
        canvas.drawText(7, 47, rateStr, TEXT_WHITE);

        long net = engine.getNetProfitMedals();
        String netStr = (net >= 0 ? "+" : "") + net;
        Color netColor = net > 0 ? LINE_PLUS : (net < 0 ? LINE_MINUS : TEXT_MUTED);
        int netW = MinecraftFont.Font.getWidth(netStr);
        canvas.drawText(121 - netW, 47, netStr, netColor);

        // Slump graph box (y=59..113)
        int gx = 4;
        int gy = 59;
        int gw = 120;
        int gh = 54;
        canvas.fillRect(gx, gy, gw, gh, BG_CHART);
        canvas.drawRect(gx, gy, gw - 1, gh - 1, BORDER_STEEL);

        renderSlumpGraph(canvas, gx + 3, gy + 3, gw - 6, gh - 6, stats, net);
    }

    private void renderDetailPage(MapCanvas canvas, SlotMachineEngine engine, SlotStats stats) {
        int bb = stats.totalBigBonusCount;
        int rb = Math.max(0, stats.totalBonusCount - bb);
        long net = engine.getNetProfitMedals();

        canvas.fillRect(4, 18, 120, 95, BG_PANEL);
        canvas.drawRect(4, 18, 119, 94, new Color(0x28, 0x32, 0x46));

        drawStatRow(canvas, 22, "GAMES", stats.totalGameCount + "G", TEXT_WHITE);
        drawStatRow(canvas, 33, "BB", bb + " (" + formatRate(stats.totalGameCount, bb) + ")", TEXT_BB);
        drawStatRow(canvas, 44, "RB", rb + " (" + formatRate(stats.totalGameCount, rb) + ")", TEXT_RB);
        drawStatRow(canvas, 55, "BONUS", stats.totalBonusCount + " (" + formatRate(stats.totalGameCount, stats.totalBonusCount) + ")", TEXT_WHITE);
        drawStatRow(canvas, 68, "IN", String.valueOf(stats.totalPayIn), TEXT_MUTED);
        drawStatRow(canvas, 79, "OUT", String.valueOf(stats.totalPayOut), TEXT_MUTED);

        String netStr = (net >= 0 ? "+" : "") + net;
        Color netColor = net > 0 ? LINE_PLUS : (net < 0 ? LINE_MINUS : TEXT_MUTED);
        drawStatRow(canvas, 90, "DIFF", netStr, netColor);

        String payoutRateStr = "---";
        if (stats.totalPayIn > 0) {
            double pct = ((stats.totalPayIn + net) * 100.0) / stats.totalPayIn;
            payoutRateStr = String.format(java.util.Locale.ROOT, "%.1f%%", pct);
        }
        drawStatRow(canvas, 101, "PAYOUT", payoutRateStr, net >= 0 ? LINE_PLUS : TEXT_WHITE);
    }

    private void drawCounterBox(MapCanvas canvas, int x, int y, int w, int h, String label, String value, Color accent) {
        canvas.fillRect(x, y, w, h, BG_PANEL);
        canvas.drawRect(x, y, w - 1, h - 1, new Color(0x2A, 0x34, 0x4A));
        canvas.fillRect(x + 1, y + 1, w - 2, 2, accent);

        int lw = MinecraftFont.Font.getWidth(label);
        canvas.drawText(x + (w - lw) / 2, y + 5, label, TEXT_MUTED);

        String val = value.length() > 5 ? value.substring(value.length() - 5) : value;
        int vw = MinecraftFont.Font.getWidth(val);
        canvas.drawText(x + (w - vw) / 2, y + 14, val, accent);
    }

    private void drawStatRow(MapCanvas canvas, int y, String label, String value, Color valueColor) {
        canvas.drawText(8, y, label, TEXT_MUTED);
        int vw = MinecraftFont.Font.getWidth(value);
        canvas.drawText(120 - vw, y, value, valueColor);
    }

    private void renderSlumpGraph(MapCanvas canvas, int x, int y, int w, int h, SlotStats stats, long currentNet) {
        List<SlotStats.SlumpPoint> points = new ArrayList<>(stats.slumpHistory);
        if (points.isEmpty()) {
            points.add(new SlotStats.SlumpPoint(0L, 0L));
        }
        SlotStats.SlumpPoint last = points.getLast();
        if (last.gameCount() != stats.totalGameCount || last.netMedals() != currentNet) {
            points.add(new SlotStats.SlumpPoint(stats.totalGameCount, currentNet));
        }

        long minNet = 0L;
        long maxNet = 0L;
        for (SlotStats.SlumpPoint p : points) {
            if (p.netMedals() < minNet) minNet = p.netMedals();
            if (p.netMedals() > maxNet) maxNet = p.netMedals();
        }
        long absMax = Math.max(100L, Math.max(Math.abs(minNet), Math.abs(maxNet)));
        // Round up to a clean step (100, 200, 500, 1000, ...)
        long scale = roundUpScale(absMax);

        int zeroY = y + h / 2;

        // Horizontal grid lines (top, mid/zero, bottom)
        for (int gx = x; gx < x + w; gx += 3) {
            canvas.setPixel(gx, y + h / 4, GRID_LINE);
            canvas.setPixel(gx, y + (h * 3) / 4, GRID_LINE);
        }
        canvas.fillRect(x, zeroY, w, 1, ZERO_LINE);

        long minG = points.getFirst().gameCount();
        long maxG = Math.max(minG + 1L, points.getLast().gameCount());

        int prevPx = -1;
        int prevPy = -1;
        long prevNet = 0L;
        for (int i = 0; i < points.size(); i++) {
            SlotStats.SlumpPoint p = points.get(i);
            int px = points.size() == 1
                    ? x + w - 1
                    : x + (int) Math.round(((double) (p.gameCount() - minG) / (maxG - minG)) * (w - 1));
            double norm = Math.max(-1.0, Math.min(1.0, (double) p.netMedals() / scale));
            int py = zeroY - (int) Math.round(norm * (h / 2.0 - 2.0));

            if (prevPx >= 0) {
                Color segColor = (p.netMedals() >= 0 && prevNet >= 0)
                        ? LINE_PLUS
                        : ((p.netMedals() <= 0 && prevNet <= 0) ? LINE_MINUS : TEXT_WHITE);
                drawLine(canvas, prevPx, prevPy, px, py, segColor);
            }
            prevPx = px;
            prevPy = py;
            prevNet = p.netMedals();
        }

        if (prevPx >= 0) {
            Color dotColor = currentNet >= 0 ? LINE_PLUS : LINE_MINUS;
            canvas.fillRect(prevPx - 1, prevPy - 1, 3, 3, dotColor);
        }

        // Tiny scale label on top-left
        canvas.drawText(x + 1, y + 1, "+" + scale, TEXT_MUTED);
    }

    private static void drawLine(MapCanvas canvas, int x0, int y0, int x1, int y1, Color color) {
        int dx = Math.abs(x1 - x0);
        int dy = Math.abs(y1 - y0);
        int sx = x0 < x1 ? 1 : -1;
        int sy = y0 < y1 ? 1 : -1;
        int err = dx - dy;
        int cx = x0;
        int cy = y0;
        while (true) {
            canvas.setPixel(cx, cy, color);
            if (cx == x1 && cy == y1) break;
            int e2 = 2 * err;
            if (e2 > -dy) {
                err -= dy;
                cx += sx;
            }
            if (e2 < dx) {
                err += dx;
                cy += sy;
            }
        }
    }

    private static long roundUpScale(long value) {
        if (value <= 100L) return 100L;
        if (value <= 250L) return 250L;
        if (value <= 500L) return 500L;
        long step = 500L;
        while (step * 2 < value && step < 1_000_000L) {
            step *= 2;
        }
        return ((value + step - 1) / step) * step;
    }

    private static String formatRate(long games, int count) {
        if (count <= 0 || games <= 0) {
            return "1/---";
        }
        long denom = Math.max(1L, Math.round((double) games / count));
        return "1/" + denom;
    }

    static String fitHeaderTitle(String raw, int maxWidthPx) {
        String clean = sanitizeAscii(raw);
        if (maxWidthPx <= 0 || MinecraftFont.Font.getWidth(clean) <= maxWidthPx) {
            return clean;
        }
        int end = clean.length();
        while (end > 1 && MinecraftFont.Font.getWidth(clean.substring(0, end)) > maxWidthPx) {
            end--;
        }
        return clean.substring(0, end).trim();
    }

    private static String sanitizeAscii(String raw) {
        if (raw == null || raw.isEmpty()) return "MACHINE";
        StringBuilder sb = new StringBuilder(raw.length());
        for (int i = 0; i < raw.length(); i++) {
            char c = raw.charAt(i);
            if (c >= 32 && c <= 126) {
                sb.append(c);
            }
        }
        return sb.isEmpty() ? "MACHINE" : sb.toString().trim();
    }
}
