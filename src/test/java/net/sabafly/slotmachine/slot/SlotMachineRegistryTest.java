package net.sabafly.slotmachine.slot;

import net.kyori.adventure.key.Key;
import net.sabafly.slotmachine.slot.juggler.JugglerMachineType;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class SlotMachineRegistryTest {

    @Test
    void registersAndResolvesNamespacedKeys() {
        SlotMachineRegistry registry = new SlotMachineRegistry();
        JugglerMachineType juggler = new JugglerMachineType();
        registry.register(juggler);

        assertSame(juggler, registry.get(Key.key("slotmachine", "juggler")));
        assertSame(juggler, registry.find("slotmachine:juggler"));
        assertSame(juggler, registry.find("juggler"));
        assertSame(juggler, registry.find("JUGGLER"));
        assertSame(juggler, registry.getDefault());
        assertNull(registry.find("unknown:type"));
        assertNull(registry.find("invalid key with spaces"));
        assertNull(registry.find(""));
    }

    @Test
    void rejectsDuplicateRegistrationAndCyclesTypes() {
        SlotMachineRegistry registry = new SlotMachineRegistry();
        JugglerMachineType juggler = new JugglerMachineType();
        SlotMachineType custom = new StubMachineType(Key.key("custom", "video_slot"), "VIDEO");

        registry.register(juggler);
        assertThrows(IllegalArgumentException.class, () -> registry.register(new JugglerMachineType()));

        registry.register(custom);
        assertEquals(2, registry.all().size());
        assertSame(custom, registry.nextType(juggler.id()));
        assertSame(juggler, registry.nextType(custom.id()));
        assertSame(juggler, registry.nextType(null));
    }

    private record StubMachineType(Key id, String displayName) implements SlotMachineType {
        @Override
        public int maxSetting() {
            return 6;
        }

        @Override
        public int defaultSetting() {
            return 1;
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
            throw new UnsupportedOperationException();
        }

        @Override
        public SlotMachineRenderer renderer() {
            return (engine, tick, x, y) -> new byte[128 * 128];
        }
    }
}
