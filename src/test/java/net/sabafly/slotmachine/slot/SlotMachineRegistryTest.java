// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 ikafly144
package net.sabafly.slotmachine.slot;

import net.kyori.adventure.key.Key;
import net.sabafly.slotmachine.slot.illusion.IllusionMachineType;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class SlotMachineRegistryTest {

    @Test
    void registersAndResolvesNamespacedKeys() {
        SlotMachineRegistry registry = new SlotMachineRegistry();
        IllusionMachineType illusion = new IllusionMachineType();
        registry.register(illusion);

        assertSame(illusion, registry.get(Key.key("slotmachine", "illusion")));
        assertSame(illusion, registry.find("slotmachine:illusion"));
        assertSame(illusion, registry.find("illusion"));
        assertSame(illusion, registry.find("ILLUSION"));
        assertSame(illusion, registry.getDefault());
        assertNull(registry.find("unknown:type"));
        assertNull(registry.find("invalid key with spaces"));
        assertNull(registry.find(""));
    }

    @Test
    void rejectsDuplicateRegistrationAndCyclesTypes() {
        SlotMachineRegistry registry = new SlotMachineRegistry();
        IllusionMachineType illusion = new IllusionMachineType();
        SlotMachineType custom = new StubMachineType(Key.key("custom", "video_slot"), "VIDEO");

        registry.register(illusion);
        assertThrows(IllegalArgumentException.class, () -> registry.register(new IllusionMachineType()));

        registry.register(custom);
        assertEquals(2, registry.all().size());
        assertSame(custom, registry.nextType(illusion.id()));
        assertSame(illusion, registry.nextType(custom.id()));
        assertSame(illusion, registry.nextType(null));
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

    @Test
    void resolvesLegacyAliasesWithoutPollutingRegisteredKeys() {
        SlotMachineRegistry registry = new SlotMachineRegistry();
        var classic = new net.sabafly.slotmachine.slot.illusion.IllusionMachineType();
        registry.register(classic);
        registry.registerAlias(net.kyori.adventure.key.Key.key("slotmachine", "juggler"), classic.id());

        assertSame(classic, registry.get(net.kyori.adventure.key.Key.key("slotmachine", "juggler")));
        assertSame(classic, registry.find("juggler"));
        assertSame(classic, registry.find("slotmachine:juggler"));
        assertEquals(1, registry.all().size());
        assertFalse(registry.keys().contains(net.kyori.adventure.key.Key.key("slotmachine", "juggler")));
    }
}
