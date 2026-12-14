// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 ikafly144
package net.sabafly.slotmachine.slot.pachinko;

public class PachinkoBall {
    public double x;
    public double y;
    public double vx;
    public double vy;
    public int ageTicks;

    public PachinkoBall(double x, double y, double vx, double vy) {
        this.x = x;
        this.y = y;
        this.vx = vx;
        this.vy = vy;
        this.ageTicks = 0;
    }
}
