// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 ikafly144
package net.sabafly.slotmachine.slot;

public interface SlotMachineRenderer {
    byte[] render(SlotMachineEngine engine, long tick, int lastClickX, int lastClickY);
}
