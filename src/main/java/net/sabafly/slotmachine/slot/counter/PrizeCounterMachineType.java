package net.sabafly.slotmachine.slot.counter;

import net.kyori.adventure.key.Key;
import net.sabafly.slotmachine.slot.SlotMachineEngine;
import net.sabafly.slotmachine.slot.SlotMachineRenderer;
import net.sabafly.slotmachine.slot.SlotMachineType;
import net.sabafly.slotmachine.slot.SlotStats;
import org.jetbrains.annotations.Nullable;

public class PrizeCounterMachineType implements SlotMachineType {
    public static final Key ID = Key.key("slotmachine", "prize_counter");

    private final CounterScreenRenderer renderer = new CounterScreenRenderer(CounterMachineEngine.CounterKind.PRIZE_COUNTER);

    @Override
    public Key id() {
        return ID;
    }

    @Override
    public String displayName() {
        return "景品交換所";
    }

    @Override
    public int defaultSetting() {
        return 1;
    }

    @Override
    public int maxSetting() {
        return 1;
    }

    @Override
    public SlotMachineEngine createNewEngine() {
        return new CounterMachineEngine(ID, CounterMachineEngine.CounterKind.PRIZE_COUNTER, new SlotStats());
    }

    @Override
    public SlotMachineEngine createEngine(
            int settingId,
            long coin,
            long tray,
            long payOut,
            long gameCount,
            @Nullable String stateJson,
            SlotStats stats
    ) {
        return new CounterMachineEngine(ID, CounterMachineEngine.CounterKind.PRIZE_COUNTER, stats);
    }

    @Override
    public SlotMachineRenderer renderer() {
        return renderer;
    }
}
