// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 ikafly144
package net.sabafly.slotmachine.slot;

import net.sabafly.slotmachine.packet.RenderScratch;

public interface SlotMachineRenderer {
    byte[] render(SlotMachineEngine engine, long tick, int lastClickX, int lastClickY);

    /**
     * Renders into the caller-supplied thread-local {@link RenderScratch} buffer without allocating
     * per-frame 128x128 images or pixel arrays. The returned array may be owned by {@code scratch}
     * and overwritten by subsequent renders on the same thread.
     */
    default byte[] renderInto(SlotMachineEngine engine, long tick, int lastClickX, int lastClickY, RenderScratch scratch) {
        return render(engine, tick, lastClickX, lastClickY);
    }
}
