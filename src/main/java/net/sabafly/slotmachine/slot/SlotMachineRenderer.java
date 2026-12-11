package net.sabafly.slotmachine.slot;

public interface SlotMachineRenderer {
    byte[] render(SlotMachineEngine engine, long tick, int lastClickX, int lastClickY);
}
