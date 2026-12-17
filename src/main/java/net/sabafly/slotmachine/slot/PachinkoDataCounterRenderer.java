// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 ikafly144
package net.sabafly.slotmachine.slot;

import net.sabafly.slotmachine.packet.MapCanvas;
import net.sabafly.slotmachine.packet.RenderScratch;
import org.bukkit.map.MinecraftFont;

import java.awt.*;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Renders the 128x128 upper data-counter & slump/history panel dedicated to Pachinko machines (ball units).
 * Page 0: HIT / RUSH / NOW counters + ball slump graph.
 * Page 1: Detailed pachinko stats (START, HIT, RUSH, MAX REN, IN, OUT, DIFF, rotation rate per 250 balls).
 * Page 2: Recent hit history bar chart (spins between hits, Normal vs RUSH color-coded).
 */
public class PachinkoDataCounterRenderer {
    public static final int PAGE_COUNT = 3;

    private static final Color BG_OUTER = new Color(0x0B, 0x10, 0x1B);
    private static final Color BG_PANEL = new Color(0x13, 0x1B, 0x2B);
    private static final Color BG_CHART = new Color(0x08, 0x0C, 0x14);
    private static final Color BORDER_STEEL = new Color(0x36, 0x45, 0x5E);
    private static final Color BORDER_GOLD = new Color(0xF5, 0xC4, 0x3D);
    private static final Color HEADER_BG = new Color(0x19, 0x23, 0x38);
    private static final Color TEXT_WHITE = new Color(0xF1, 0xF5, 0xF9);
    private static final Color TEXT_MUTED = new Color(0x94, 0xA3, 0xB8);
    private static final Color TEXT_HIT = new Color(0xFF, 0x4D, 0x5A);
    private static final Color TEXT_RUSH = new Color(0xFB, 0xBF, 0x24);
    private static final Color TEXT_CURRENT = new Color(0x38, 0xBD, 0xF8);
    private static final Color LINE_PLUS = new Color(0x34, 0xD3, 0x99);
    private static final Color LINE_MINUS = new Color(0xF8, 0x71, 0x71);
    private static final Color GRID_LINE = new Color(0x1E, 0x29, 0x3B);
    private static final Color ZERO_LINE = new Color(0x64, 0x74, 0x8B);

    public byte[] render(SlotMachineType type, SlotMachineEngine engine, long tick, int page) {
        return render(type, engine, tick, page, true);
    }

    public byte[] render(SlotMachineType type, SlotMachineEngine engine, long tick, int page, boolean expanded) {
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
        renderToCanvas(type, engine, tick, page, expanded, scratch.canvas());
        return scratch.canvas().toMapBytes(scratch.mapBytes());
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
            renderCompactPachinko(canvas, type, engine, stats, bonusActive, frameColor);
            return;
        }

        int normalizedPage = Math.floorMod(page, PAGE_COUNT);

        // Outer cabinet housing
        canvas.fillRect(0, 0, 128, 128, BG_OUTER);
        canvas.drawRect(0, 0, 127, 127, frameColor);
        canvas.drawRect(1, 1, 125, 125, new Color(0x20, 0x29, 0x3D));

        // Header bar (clickable to collapse back to compact view)
        canvas.fillRect(2, 2, 124, 13, HEADER_BG);
        canvas.fillRect(2, 15, 124, 1, frameColor);

        String pageBadge = (normalizedPage + 1) + "/" + PAGE_COUNT + " -";
        int badgeW = MinecraftFont.Font.getWidth(pageBadge);
        String title = DataCounterRenderer.fitHeaderTitle(type.displayName(), 123 - badgeW - 8);
        canvas.drawText(5, 5, title, bonusActive ? BORDER_GOLD : TEXT_WHITE);
        canvas.drawText(123 - badgeW, 5, pageBadge, TEXT_MUTED);

        switch (normalizedPage) {
            case 0 -> renderMainPage(canvas, engine, stats);
            case 1 -> renderDetailPage(canvas, engine, stats);
            default -> renderHistoryPage(canvas, stats);
        }

        // Bottom bar
        canvas.fillRect(2, 115, 124, 1, new Color(0x28, 0x32, 0x46));
        canvas.fillRect(2, 116, 124, 10, HEADER_BG);
        String totalStr = "TOTAL " + stats.totalGameCount;
        canvas.drawText(5, 118, totalStr, TEXT_MUTED);

        String hint = switch (normalizedPage) {
            case 0 -> "DETAIL >";
            case 1 -> "HISTORY >";
            default -> "< CHART";
        };
        int hintW = MinecraftFont.Font.getWidth(hint);
        canvas.drawText(123 - hintW, 118, hint, TEXT_CURRENT);
    }


    private void renderCompactPachinko(
            MapCanvas canvas,
            SlotMachineType type,
            SlotMachineEngine engine,
            SlotStats stats,
            boolean bonusActive,
            Color frameColor
    ) {
        int top = DataCounterRenderer.COMPACT_TOP_Y;
        int height = DataCounterRenderer.COMPACT_HEIGHT; // 58px (<= 64px)
        canvas.fillRect(0, top, 128, height, BG_OUTER);
        canvas.drawRect(0, top, 127, height - 1, frameColor);
        canvas.drawRect(1, top + 1, 125, height - 3, new Color(0x20, 0x29, 0x3D));

        // Compact header bar
        canvas.fillRect(2, top + 2, 124, 12, HEADER_BG);
        canvas.fillRect(2, top + 14, 124, 1, frameColor);

        int plusW = MinecraftFont.Font.getWidth("+");
        String title = DataCounterRenderer.fitHeaderTitle(type.displayName(), 123 - plusW - 8);
        canvas.drawText(5, top + 4, title, bonusActive ? BORDER_GOLD : TEXT_WHITE);
        canvas.drawText(123 - plusW, top + 4, "+", TEXT_CURRENT);

        // 3 counter boxes (HIT / RUSH / NOW)
        int hits = stats.totalBonusCount;
        int rush = stats.totalBigBonusCount;
        long currentSpins = engine.getGamesSinceLastBonus();
        drawCounterBox(canvas, 4, top + 17, 38, 25, "HIT", String.valueOf(hits), TEXT_HIT);
        drawCounterBox(canvas, 45, top + 17, 38, 25, "RUSH", String.valueOf(rush), TEXT_RUSH);
        drawCounterBox(canvas, 86, top + 17, 38, 25, "NOW", String.valueOf(currentSpins), TEXT_CURRENT);

        // 1-line summary bar (probability + net balls)
        canvas.fillRect(4, top + 44, 120, 11, BG_PANEL);
        canvas.drawRect(4, top + 44, 119, 10, new Color(0x28, 0x32, 0x46));

        String rateStr = formatRate(stats.totalGameCount, hits);
        canvas.drawText(7, top + 46, rateStr, TEXT_WHITE);

        long netBalls = engine.getNetProfitMedals();
        String netStr = (netBalls >= 0 ? "+" : "") + formatComma(netBalls);
        Color netColor = netBalls > 0 ? LINE_PLUS : (netBalls < 0 ? LINE_MINUS : TEXT_MUTED);
        int netW = MinecraftFont.Font.getWidth(netStr);
        canvas.drawText(121 - netW, top + 46, netStr, netColor);
    }

    private void renderMainPage(MapCanvas canvas, SlotMachineEngine engine, SlotStats stats) {
        int hits = stats.totalBonusCount;
        int rush = stats.totalBigBonusCount;
        long currentSpins = engine.getGamesSinceLastBonus();

        // 3 counter boxes (y=18..43)
        drawCounterBox(canvas, 4, 18, 38, 25, "HIT", String.valueOf(hits), TEXT_HIT);
        drawCounterBox(canvas, 45, 18, 38, 25, "RUSH", String.valueOf(rush), TEXT_RUSH);
        drawCounterBox(canvas, 86, 18, 38, 25, "NOW", String.valueOf(currentSpins), TEXT_CURRENT);

        // Rate & Net Balls strip (y=45..57)
        canvas.fillRect(4, 45, 120, 12, BG_PANEL);
        canvas.drawRect(4, 45, 119, 11, new Color(0x28, 0x32, 0x46));

        String rateStr = formatRate(stats.totalGameCount, hits);
        canvas.drawText(7, 47, rateStr, TEXT_WHITE);

        long netBalls = engine.getNetProfitMedals();
        String netStr = (netBalls >= 0 ? "+" : "") + formatComma(netBalls);
        Color netColor = netBalls > 0 ? LINE_PLUS : (netBalls < 0 ? LINE_MINUS : TEXT_MUTED);
        int netW = MinecraftFont.Font.getWidth(netStr);
        canvas.drawText(121 - netW, 47, netStr, netColor);

        // Slump graph box (y=59..113)
        int gx = 4;
        int gy = 59;
        int gw = 120;
        int gh = 54;
        canvas.fillRect(gx, gy, gw, gh, BG_CHART);
        canvas.drawRect(gx, gy, gw - 1, gh - 1, BORDER_STEEL);

        renderSlumpGraph(canvas, gx + 3, gy + 3, gw - 6, gh - 6, stats, netBalls);
    }

    private void renderDetailPage(MapCanvas canvas, SlotMachineEngine engine, SlotStats stats) {
        int hits = stats.totalBonusCount;
        int rush = stats.totalBigBonusCount;
        long netBalls = engine.getNetProfitMedals();

        canvas.fillRect(4, 18, 120, 95, BG_PANEL);
        canvas.drawRect(4, 18, 119, 94, new Color(0x28, 0x32, 0x46));

        drawStatRow(canvas, 22, "START", String.valueOf(stats.totalGameCount), TEXT_WHITE);
        drawStatRow(canvas, 33, "HIT", hits + " (" + formatRate(stats.totalGameCount, hits) + ")", TEXT_HIT);
        drawStatRow(canvas, 44, "RUSH", rush + " (" + formatRate(stats.totalGameCount, rush) + ")", TEXT_RUSH);
        drawStatRow(canvas, 55, "MAX REN", stats.maxChainCount > 0 ? stats.maxChainCount + "REN" : "---", TEXT_RUSH);
        drawStatRow(canvas, 68, "IN", formatComma(stats.totalPayIn), TEXT_MUTED);
        drawStatRow(canvas, 79, "OUT", formatComma(stats.totalPayOut), TEXT_MUTED);

        String netStr = (netBalls >= 0 ? "+" : "") + formatComma(netBalls);
        Color netColor = netBalls > 0 ? LINE_PLUS : (netBalls < 0 ? LINE_MINUS : TEXT_MUTED);
        drawStatRow(canvas, 90, "DIFF", netStr, netColor);

        double rotRate = stats.getRotationRatePer250Balls();
        String rotStr = rotRate > 0.0 ? String.format(Locale.ROOT, "%.1f/250", rotRate) : "---";
        drawStatRow(canvas, 101, "RATE", rotStr, rotRate >= 18.0 ? LINE_PLUS : TEXT_WHITE);
    }

    private void renderHistoryPage(MapCanvas canvas, SlotStats stats) {
        // Header sub-strip (y=18..29)
        canvas.fillRect(4, 18, 120, 12, BG_PANEL);
        canvas.drawRect(4, 18, 119, 11, new Color(0x28, 0x32, 0x46));
        canvas.drawText(7, 20, "HIT HISTORY", TEXT_WHITE);

        String chainStr = stats.maxChainCount > 0 ? "MAX " + stats.maxChainCount + "R" : "MAX ---";
        int cw = MinecraftFont.Font.getWidth(chainStr);
        canvas.drawText(121 - cw, 20, chainStr, TEXT_RUSH);

        // Chart box (y=32..113)
        int gx = 4;
        int gy = 32;
        int gw = 120;
        int gh = 81;
        canvas.fillRect(gx, gy, gw, gh, BG_CHART);
        canvas.drawRect(gx, gy, gw - 1, gh - 1, BORDER_STEEL);

        List<SlotStats.HitRecord> allHits = stats.hitHistory;
        if (allHits.isEmpty()) {
            String empty = "NO HITS YET";
            int ew = MinecraftFont.Font.getWidth(empty);
            canvas.drawText(gx + (gw - ew) / 2, gy + gh / 2 - 4, empty, TEXT_MUTED);
            return;
        }

        int maxDisplay = 10;
        int start = Math.max(0, allHits.size() - maxDisplay);
        List<SlotStats.HitRecord> recent = allHits.subList(start, allHits.size());

        long maxSpins = 100L;
        for (SlotStats.HitRecord h : recent) {
            if (h.gamesSinceLastHit() > maxSpins) {
                maxSpins = h.gamesSinceLastHit();
            }
        }
        long scaleMax = roundUpHistoryScale(maxSpins);

        // Grid lines inside bar chart
        int plotTop = gy + 12;
        int plotBottom = gy + gh - 12;
        int plotH = plotBottom - plotTop;
        for (int x = gx + 3; x < gx + gw - 3; x += 3) {
            canvas.setPixel(x, plotTop + plotH / 2, GRID_LINE);
        }
        canvas.fillRect(gx + 3, plotBottom, gw - 6, 1, ZERO_LINE);

        // Top-left scale & top-right legend
        canvas.drawText(gx + 4, gy + 3, String.valueOf(scaleMax), TEXT_MUTED);
        canvas.fillRect(gx + gw - 42, gy + 4, 4, 4, TEXT_RUSH);
        canvas.drawText(gx + gw - 36, gy + 3, "RUSH", TEXT_MUTED);

        int count = recent.size();
        int barW = 8;
        int gap = 3;
        int totalBarsW = count * barW + (count - 1) * gap;
        int startX = gx + (gw - totalBarsW) / 2;

        for (int i = 0; i < count; i++) {
            SlotStats.HitRecord h = recent.get(i);
            int bx = startX + i * (barW + gap);
            double ratio = Math.min(1.0, (double) h.gamesSinceLastHit() / scaleMax);
            int barH = Math.max(2, (int) Math.round(ratio * (plotH - 2)));
            int by = plotBottom - barH;

            Color barColor = h.rush() ? TEXT_RUSH : TEXT_HIT;
            canvas.fillRect(bx, by, barW, barH, barColor);
            if (i == count - 1) {
                canvas.fillRect(bx, by, barW, 1, TEXT_WHITE);
            }

            String label = h.gamesSinceLastHit() > 999 ? "999+" : String.valueOf(h.gamesSinceLastHit());
            int lw = MinecraftFont.Font.getWidth(label);
            int lx = bx + (barW - lw) / 2;
            lx = Math.max(gx + 2, Math.min(gx + gw - lw - 2, lx));
            // Alternate baseline offset slightly if tight, keep in bottom strip
            int ly = plotBottom + 2;
            if (count >= 7 && (i % 2 == 1) && lw > barW + 1) {
                // Draw value above bar when adjacent labels could touch
                ly = Math.max(plotTop - 8, by - 9);
            }
            canvas.drawText(lx, ly, label, i == count - 1 ? TEXT_WHITE : TEXT_MUTED);
        }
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
        long absMax = Math.max(1000L, Math.max(Math.abs(minNet), Math.abs(maxNet)));
        long scale = roundUpBallScale(absMax);

        int zeroY = y + h / 2;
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

        canvas.drawText(x + 1, y + 1, "+" + formatScaleLabel(scale), TEXT_MUTED);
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

    private static long roundUpBallScale(long value) {
        if (value <= 1000L) return 1000L;
        if (value <= 2500L) return 2500L;
        if (value <= 5000L) return 5000L;
        if (value <= 10000L) return 10000L;
        if (value <= 25000L) return 25000L;
        if (value <= 50000L) return 50000L;
        long step = 50000L;
        while (step * 2 < value && step < 10_000_000L) {
            step *= 2;
        }
        return ((value + step - 1) / step) * step;
    }

    private static long roundUpHistoryScale(long value) {
        if (value <= 100L) return 100L;
        if (value <= 200L) return 200L;
        if (value <= 300L) return 300L;
        if (value <= 500L) return 500L;
        return ((value + 499L) / 500L) * 500L;
    }

    private static String formatScaleLabel(long scale) {
        if (scale >= 1000L && scale % 1000L == 0L) {
            return (scale / 1000L) + "k";
        }
        if (scale >= 1000L && scale % 500L == 0L) {
            return String.format(Locale.ROOT, "%.1fk", scale / 1000.0);
        }
        return String.valueOf(scale);
    }

    private static String formatComma(long value) {
        return String.format(Locale.ROOT, "%,d", value);
    }

    private static String formatRate(long games, int count) {
        if (count <= 0 || games <= 0) {
            return "1/---";
        }
        long denom = Math.max(1L, Math.round((double) games / count));
        return "1/" + denom;
    }

    private static String sanitizeAscii(String raw) {
        if (raw == null || raw.isEmpty()) return "PACHINKO";
        StringBuilder sb = new StringBuilder(raw.length());
        for (int i = 0; i < raw.length(); i++) {
            char c = raw.charAt(i);
            if (c >= 32 && c <= 126) {
                sb.append(c);
            }
        }
        return sb.isEmpty() ? "PACHINKO" : sb.toString().trim();
    }
}
