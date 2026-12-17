// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 ikafly144
package net.sabafly.slotmachine.slot.pachinko;

import org.jetbrains.annotations.Nullable;

import javax.imageio.ImageIO;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Polygon;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.geom.Arc2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Shared realistic pachinko board art helper used by both PachinkoScreenRenderer and MiningPachinkoRenderer.
 * Renders subtle translucent outer/inner rails, LCD bottom stage, rotating left windmill,
 * sprite-based Heso/Denchu/Attacker pockets, 1x1 brass nails, and 2x2 metallic balls.
 */
public final class PachinkoBoardArt {
    private static final Color RAIL_SHADOW = new Color(0x0F, 0x17, 0x2A, 90);
    private static final Color RAIL_METAL = new Color(0xCB, 0xD5, 0xE1, 82);
    private static final Color RAIL_HIGHLIGHT = new Color(0xFF, 0xFF, 0xFF, 110);
    private static final Color STAGE_FILL = new Color(0x1E, 0x29, 0x3B, 78);
    private static final Color STAGE_EDGE = new Color(0xE2, 0xE8, 0xF0, 95);

    private static final Color NAIL_SHADOW = new Color(0x0F, 0x17, 0x2A, 155);
    private static final Color NAIL_HEAD = new Color(0xF5, 0xE0, 0x8E, 235);
    private static final Color INOCHI_HEAD = new Color(0xFF, 0xD1, 0x2A, 255);

    private static final Color BALL_BODY = new Color(0xCB, 0xD5, 0xE1);
    private static final Color BALL_SHINE = Color.WHITE;
    private static final Color BALL_SHADE = new Color(0x64, 0x74, 0x8B);
    private static final Color HESO_FALLBACK = new Color(0xE1, 0x1D, 0x48);
    private static final Color ATTACKER_FLASH = new Color(0xFF, 0xFF, 0xCC, 130);

    private static final BasicStroke STROKE_2 = new BasicStroke(2f);
    private static final BasicStroke STROKE_1 = new BasicStroke(1f);

    private static final Arc2D.Double OUTER_RAIL_SHADOW_ARC = new Arc2D.Double(5, 9, 102, 62, 0, 180, Arc2D.OPEN);
    private static final Arc2D.Double OUTER_RAIL_METAL_ARC = new Arc2D.Double(4, 8, 104, 62, 0, 180, Arc2D.OPEN);
    private static final Arc2D.Double OUTER_RAIL_HIGHLIGHT_ARC = new Arc2D.Double(5, 9, 102, 60, 20, 140, Arc2D.OPEN);

    private static final Map<Long, Polygon> STAGE_POLYGON_CACHE = new ConcurrentHashMap<>();
    private static final Map<Integer, BufferedImage> NAIL_LAYER_CACHE = new ConcurrentHashMap<>();

    private static final @Nullable BufferedImage HESO_IMG = loadSprite("/assets/pachinko/common/heso.png");
    private static final @Nullable BufferedImage DENCHU_CLOSED_IMG = loadSprite("/assets/pachinko/common/denchu_closed.png");
    private static final @Nullable BufferedImage DENCHU_OPEN_IMG = loadSprite("/assets/pachinko/common/denchu_open.png");
    private static final @Nullable BufferedImage ATTACKER_CLOSED_IMG = loadSprite("/assets/pachinko/common/attacker_closed.png");
    private static final @Nullable BufferedImage ATTACKER_OPEN_IMG = loadSprite("/assets/pachinko/common/attacker_open.png");
    private static final @Nullable BufferedImage WINDMILL_IMG = loadSprite("/assets/pachinko/common/windmill.png");

    private PachinkoBoardArt() {
    }

    public static boolean allSpritesLoaded() {
        return HESO_IMG != null
                && DENCHU_CLOSED_IMG != null
                && DENCHU_OPEN_IMG != null
                && ATTACKER_CLOSED_IMG != null
                && ATTACKER_OPEN_IMG != null
                && WINDMILL_IMG != null;
    }

    public static @Nullable BufferedImage loadSprite(String resourcePath) {
        try (InputStream is = PachinkoBoardArt.class.getResourceAsStream(resourcePath)) {
            if (is == null) {
                return null;
            }
            return ImageIO.read(is);
        } catch (IOException e) {
            return null;
        }
    }

    /**
     * Draws subtle translucent outer/inner launch rails, under-LCD stage trough, and rotating left windmill.
     */
    public static void drawTranslucentRailsAndStage(Graphics2D g, int lcdX, int lcdY, int lcdW, int lcdH, long tick) {
        // 1. Outer rail: left shooter channel + upper semicircular arch
        g.setStroke(STROKE_2);
        g.setColor(RAIL_SHADOW);
        g.drawLine(5, 118, 5, 40);
        g.draw(OUTER_RAIL_SHADOW_ARC);

        g.setStroke(STROKE_1);
        g.setColor(RAIL_METAL);
        g.drawLine(4, 118, 4, 40);
        g.draw(OUTER_RAIL_METAL_ARC);
        g.setColor(RAIL_HIGHLIGHT);
        g.draw(OUTER_RAIL_HIGHLIGHT_ARC);

        // 2. Inner rail (shooter channel divider + foul-return lip at top-left)
        g.setColor(RAIL_METAL);
        g.drawLine(10, 118, 10, 42);
        g.drawLine(10, 42, 13, 28);
        g.setColor(RAIL_HIGHLIGHT);
        g.drawLine(11, 118, 11, 43);

        // 3. Translucent under-LCD stage with center guide dip
        Polygon stagePoly = stagePolygonFor(lcdX, lcdY, lcdW, lcdH);
        g.setColor(STAGE_FILL);
        g.fillPolygon(stagePoly);
        g.setColor(STAGE_EDGE);
        g.drawPolygon(stagePoly);

        // 4. Translucent rotating left windmill at (18, 68)
        if (WINDMILL_IMG != null) {
            AffineTransform old = g.getTransform();
            g.translate(18.5, 68.5);
            g.rotate((tick % 36) * (Math.PI * 2.0 / 36.0));
            g.drawImage(WINDMILL_IMG, -3, -3, null);
            g.setTransform(old);
        }
    }

    private static Polygon stagePolygonFor(int lcdX, int lcdY, int lcdW, int lcdH) {
        long key = ((long) (lcdX & 0xFFFF) << 48)
                | ((long) (lcdY & 0xFFFF) << 32)
                | ((long) (lcdW & 0xFFFF) << 16)
                | (lcdH & 0xFFFFL);
        return STAGE_POLYGON_CACHE.computeIfAbsent(key, ignored -> {
            int sy = lcdY + lcdH + 1;
            int[] sx = {lcdX + 8, lcdX + lcdW - 8, lcdX + lcdW - 14, lcdX + lcdW / 2 + 5, lcdX + lcdW / 2 - 5, lcdX + 14};
            int[] syPts = {sy, sy, sy + 5, sy + 7, sy + 7, sy + 5};
            return new Polygon(sx, syPts, sx.length);
        });
    }

    /**
     * Draws sprite-based Heso, Denchu (closed/open), and Attacker (closed/open) at 2x2 ball scale.
     */
    public static void drawPockets(Graphics2D g, boolean denchuOpen, boolean attackerOpen, long tick) {
        // Heso (10x7)
        PachinkoBallAnimator.PocketRect heso = PachinkoBallAnimator.HESO_POCKET;
        if (HESO_IMG != null) {
            g.drawImage(HESO_IMG, (int) heso.x(), (int) heso.y(), null);
        } else {
            g.setColor(HESO_FALLBACK);
            g.fillRect((int) heso.x(), (int) heso.y(), (int) heso.width(), (int) heso.height());
        }

        // Denchu (closed 9x6 / open 13x7 centered on pocket)
        PachinkoBallAnimator.PocketRect denchu = PachinkoBallAnimator.DENCHU_POCKET;
        BufferedImage denchuImg = denchuOpen ? DENCHU_OPEN_IMG : DENCHU_CLOSED_IMG;
        if (denchuImg != null) {
            int dx = (int) denchu.x() - (denchuImg.getWidth() - (int) denchu.width()) / 2;
            int dy = (int) denchu.y() - (denchuImg.getHeight() - (int) denchu.height()) / 2;
            g.drawImage(denchuImg, dx, dy, null);
        }

        // Attacker (closed 14x6 / open 16x8 centered on pocket)
        PachinkoBallAnimator.PocketRect att = PachinkoBallAnimator.ATTACKER_POCKET;
        BufferedImage attImg = attackerOpen ? ATTACKER_OPEN_IMG : ATTACKER_CLOSED_IMG;
        if (attImg != null) {
            int ax = (int) att.x() - (attImg.getWidth() - (int) att.width()) / 2;
            int ay = (int) att.y() - (attImg.getHeight() - (int) att.height()) / 2;
            g.drawImage(attImg, ax, ay, null);
            if (attackerOpen && ((tick / 2) % 2 == 0)) {
                g.setColor(ATTACKER_FLASH);
                g.drawRect(ax, ay, attImg.getWidth() - 1, attImg.getHeight() - 1);
            }
        }
    }

    /**
     * Draws delicate 1x1 brass pin nails with a 1px drop shadow suited for 2x2px balls,
     * using a cached per-setting 128x128 layer image.
     */
    public static void drawNails(Graphics2D g, int settingId) {
        g.drawImage(nailLayerForSetting(settingId), 0, 0, null);
    }

    private static BufferedImage nailLayerForSetting(int settingId) {
        return NAIL_LAYER_CACHE.computeIfAbsent(settingId, id -> {
            BufferedImage layer = new BufferedImage(128, 128, BufferedImage.TYPE_INT_ARGB);
            Graphics2D ng = layer.createGraphics();
            ng.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_OFF);
            for (PachinkoBallAnimator.Nail n : PachinkoBallAnimator.nailsForSetting(id)) {
                int nx = (int) Math.round(n.x());
                int ny = (int) Math.round(n.y());
                ng.setColor(NAIL_SHADOW);
                ng.fillRect(nx + 1, ny + 1, 1, 1);
                ng.setColor(n.isInochi() ? INOCHI_HEAD : NAIL_HEAD);
                ng.fillRect(nx, ny, 1, 1);
            }
            ng.dispose();
            return layer;
        });
    }

    /**
     * Draws realistic 2x2px metallic silver pachinko balls.
     */
    public static void drawBalls(Graphics2D g, List<PachinkoBall> balls) {
        for (PachinkoBall b : balls) {
            int x = (int) Math.round(b.x) - 1;
            int y = (int) Math.round(b.y) - 1;
            g.setColor(BALL_SHINE);
            g.fillRect(x, y, 1, 1);
            g.setColor(BALL_BODY);
            g.fillRect(x + 1, y, 1, 1);
            g.fillRect(x, y + 1, 1, 1);
            g.setColor(BALL_SHADE);
            g.fillRect(x + 1, y + 1, 1, 1);
        }
    }
}
