// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 ikafly144
package net.sabafly.slotmachine.packet;

import org.bukkit.block.BlockFace;
import org.jetbrains.annotations.Nullable;

/**
 * Pure, Bukkit-independent finder for a safe standing position in front of a virtual slot machine screen.
 */
public final class DismountPositionFinder {
    public static final double PLAYER_HEIGHT = 1.8;
    private static final double EPSILON = 1.0e-6;
    private static final int[] VERTICAL_SUPPORT_OFFSETS = {-2, -1, -3};

    private DismountPositionFinder() {
    }

    public record Position(double x, double y, double z) {
    }

    public interface BlockProbe {
        boolean isLoaded(int x, int z);

        boolean isPassable(int x, int y, int z);

        boolean isHazardous(int x, int y, int z);

        /**
         * Returns the highest solid collision Y offset relative to block Y (typically in (0, 1], up to 1.5 for fences),
         * or {@link Double#NaN} if the block cannot support a standing player.
         */
        double supportTopOffset(int x, int y, int z);
    }

    public static @Nullable Position findSafePosition(
            int screenX,
            int screenY,
            int screenZ,
            BlockFace facing,
            BlockProbe probe
    ) {
        int nx = facing.getModX();
        int nz = facing.getModZ();

        int[][] columns;
        if (nx == 0 && nz == 0) {
            columns = new int[][]{{screenX, screenZ}};
        } else {
            int rx = -nz;
            int rz = nx;
            columns = new int[][]{
                    {screenX + nx, screenZ + nz},
                    {screenX, screenZ},
                    {screenX + 2 * nx, screenZ + 2 * nz},
                    {screenX + nx + rx, screenZ + nz + rz},
                    {screenX + nx - rx, screenZ + nz - rz},
                    {screenX + rx, screenZ + rz},
                    {screenX - rx, screenZ - rz}
            };
        }

        for (int[] col : columns) {
            int bx = col[0];
            int bz = col[1];
            if (!probe.isLoaded(bx, bz)) {
                continue;
            }
            for (int dy : VERTICAL_SUPPORT_OFFSETS) {
                int supportY = screenY + dy;
                Position candidate = evaluateSupport(bx, supportY, bz, probe);
                if (candidate != null) {
                    return candidate;
                }
            }
        }
        return null;
    }

    private static @Nullable Position evaluateSupport(int bx, int supportY, int bz, BlockProbe probe) {
        if (probe.isHazardous(bx, supportY, bz)) {
            return null;
        }
        double topOffset = probe.supportTopOffset(bx, supportY, bz);
        if (Double.isNaN(topOffset) || topOffset <= 0.0) {
            return null;
        }

        double standY = supportY + topOffset;
        double headTopY = standY + PLAYER_HEIGHT;
        int minCheckY = supportY + 1;
        int maxCheckY = (int) Math.floor(headTopY - EPSILON);

        for (int y = minCheckY; y <= maxCheckY; y++) {
            if (!probe.isPassable(bx, y, bz) || probe.isHazardous(bx, y, bz)) {
                return null;
            }
        }

        return new Position(bx + 0.5, standY, bz + 0.5);
    }
}
