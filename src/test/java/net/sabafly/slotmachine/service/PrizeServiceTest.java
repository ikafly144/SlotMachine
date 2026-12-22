// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 ikafly144
package net.sabafly.slotmachine.service;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import net.sabafly.slotmachine.config.MessageService;
import net.sabafly.slotmachine.config.PluginConfig;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.lang.reflect.Proxy;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.*;

class PrizeServiceTest {

    private static final MiniMessage MINI_MESSAGE = MiniMessage.miniMessage();
    private static final PlainTextComponentSerializer PLAIN = PlainTextComponentSerializer.plainText();

    private static Plugin dummyPlugin() {
        return (Plugin) Proxy.newProxyInstance(
                Plugin.class.getClassLoader(),
                new Class<?>[]{Plugin.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "getName", "namespace" -> "slotmachine";
                    case "toString" -> "StubPlugin";
                    case "hashCode" -> System.identityHashCode(proxy);
                    case "equals" -> proxy == args[0];
                    default -> null;
                }
        );
    }

    private static MessageService createMessages(Path tempDir) {
        MessageService messages = new MessageService(tempDir, Logger.getLogger("PrizeServiceTest"));
        assertTrue(messages.load("en_US"));
        return messages;
    }

    private static List<PluginConfig.Prize.CustomPrize> createCustomPrizes(int count) {
        List<PluginConfig.Prize.CustomPrize> list = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            PluginConfig.Prize.CustomPrize cp = new PluginConfig.Prize.CustomPrize();
            cp.name = "<gradient:#ffd700:#ff8c00><bold>Prize #" + i + "</bold></gradient>";
            cp.lore = "<gray>Limited edition slot prize #" + i + "\n<yellow>Redeemable at the prize counter";
            cp.item = Material.DIAMOND;
            cp.count = (i % 4) + 1;
            cp.price = 100 + i * 25;
            cp.playerName = "";
            list.add(cp);
        }
        return list;
    }

    private static final class CountingPrizeService extends PrizeService {
        final AtomicInteger specialBuilds = new AtomicInteger();
        final AtomicInteger customBuilds = new AtomicInteger();
        final List<String> builtSpecialDisplayNames = new ArrayList<>();
        volatile Component lastDeserialized;

        CountingPrizeService(Plugin plugin, PluginConfig config, MessageService messages) {
            super(plugin, config, messages);
        }

        int totalBuilds() {
            return specialBuilds.get() + customBuilds.get();
        }

        void resetCounts() {
            specialBuilds.set(0);
            customBuilds.set(0);
            builtSpecialDisplayNames.clear();
        }

        @Override
        protected ItemStack createSpecialPrize(Material material, Component displayName, String size) {
            specialBuilds.incrementAndGet();
            builtSpecialDisplayNames.add(PLAIN.serialize(displayName));
            lastDeserialized = displayName;
            return null;
        }

        @Override
        protected ItemStack createCustomPrize(PluginConfig.Prize.CustomPrize cp) {
            customBuilds.incrementAndGet();
            if (cp.name != null && !cp.name.isEmpty()) {
                lastDeserialized = MINI_MESSAGE.deserialize(cp.name);
            }
            if (cp.lore != null && !cp.lore.isEmpty()) {
                List<Component> lore = cp.lore.lines().map(MINI_MESSAGE::deserialize).toList();
                if (!lore.isEmpty()) {
                    lastDeserialized = lore.getLast();
                }
            }
            return null;
        }
    }

    @Test
    void getPrizeCountHandlesAllCategoriesNullCategoryAndNullCustomPrizes(@TempDir Path tempDir) {
        PluginConfig config = new PluginConfig();
        MessageService messages = createMessages(tempDir);
        CountingPrizeService service = new CountingPrizeService(dummyPlugin(), config, messages);

        // Empty customPrizes
        assertEquals(3, service.getPrizeCount(PrizeService.PrizeCategory.SPECIAL));
        assertEquals(0, service.getPrizeCount(PrizeService.PrizeCategory.CUSTOM));
        assertEquals(3, service.getPrizeCount(PrizeService.PrizeCategory.ALL));
        assertEquals(3, service.getPrizeCount(null));

        // Populated customPrizes
        config.prize.customPrizes = createCustomPrizes(7);
        assertEquals(3, service.getPrizeCount(PrizeService.PrizeCategory.SPECIAL));
        assertEquals(7, service.getPrizeCount(PrizeService.PrizeCategory.CUSTOM));
        assertEquals(10, service.getPrizeCount(PrizeService.PrizeCategory.ALL));
        assertEquals(10, service.getPrizeCount(null));

        // Null customPrizes list
        config.prize.customPrizes = null;
        assertEquals(3, service.getPrizeCount(PrizeService.PrizeCategory.SPECIAL));
        assertEquals(0, service.getPrizeCount(PrizeService.PrizeCategory.CUSTOM));
        assertEquals(3, service.getPrizeCount(PrizeService.PrizeCategory.ALL));

        // Null prize config
        config.prize = null;
        assertEquals(3, service.getPrizeCount(PrizeService.PrizeCategory.SPECIAL));
        assertEquals(0, service.getPrizeCount(PrizeService.PrizeCategory.CUSTOM));
        assertEquals(3, service.getPrizeCount(PrizeService.PrizeCategory.ALL));

        // None of the count calls should build items
        assertEquals(0, service.totalBuilds());
    }

    @Test
    void getPrizesCachesUnmodifiableListsAcrossRepeatedCalls(@TempDir Path tempDir) {
        PluginConfig config = new PluginConfig();
        config.prize.customPrizes = createCustomPrizes(5);
        MessageService messages = createMessages(tempDir);
        CountingPrizeService service = new CountingPrizeService(dummyPlugin(), config, messages);

        List<PrizeService.PrizeEntry> firstAll = service.getPrizes(PrizeService.PrizeCategory.ALL, Locale.US);
        assertEquals(8, firstAll.size());
        assertEquals(3, service.specialBuilds.get());
        assertEquals(5, service.customBuilds.get());

        // Returned lists must be unmodifiable
        assertThrows(UnsupportedOperationException.class, () -> firstAll.add(firstAll.getFirst()));

        // Repeated calls reuse cached instances with zero rebuilds
        List<PrizeService.PrizeEntry> secondAll = service.getPrizes(PrizeService.PrizeCategory.ALL, Locale.US);
        List<PrizeService.PrizeEntry> allDefault = service.getAllPrizes();
        List<PrizeService.PrizeEntry> allNullCategory = service.getPrizes(null);
        List<PrizeService.PrizeEntry> special = service.getPrizes(PrizeService.PrizeCategory.SPECIAL, Locale.US);
        List<PrizeService.PrizeEntry> custom = service.getPrizes(PrizeService.PrizeCategory.CUSTOM, Locale.US);

        assertSame(firstAll, secondAll);
        assertSame(firstAll, allDefault);
        assertSame(firstAll, allNullCategory);
        assertEquals(3, special.size());
        assertEquals(5, custom.size());
        assertThrows(UnsupportedOperationException.class, () -> special.clear());
        assertThrows(UnsupportedOperationException.class, () -> custom.clear());

        // Still only 3 special + 5 custom builds total
        assertEquals(3, service.specialBuilds.get());
        assertEquals(5, service.customBuilds.get());
    }

    @Test
    void localeFallbackSharesCachedListsAndDistinctLocalesShareCustomPrizes(@TempDir Path tempDir) {
        PluginConfig config = new PluginConfig();
        config.prize.customPrizes = createCustomPrizes(4);
        MessageService messages = createMessages(tempDir);
        CountingPrizeService service = new CountingPrizeService(dummyPlugin(), config, messages);

        // en_US, en_GB, fr_FR, and null all resolve to en_US
        List<PrizeService.PrizeEntry> usAll = service.getPrizes(PrizeService.PrizeCategory.ALL, Locale.US);
        List<PrizeService.PrizeEntry> ukAll = service.getPrizes(PrizeService.PrizeCategory.ALL, Locale.UK);
        List<PrizeService.PrizeEntry> frAll = service.getPrizes(PrizeService.PrizeCategory.ALL, Locale.FRENCH);
        List<PrizeService.PrizeEntry> nullAll = service.getPrizes(PrizeService.PrizeCategory.ALL, null);

        assertSame(usAll, ukAll);
        assertSame(usAll, frAll);
        assertSame(usAll, nullAll);
        assertEquals(3, service.specialBuilds.get());
        assertEquals(4, service.customBuilds.get());
        List<String> enNames = List.copyOf(service.builtSpecialDisplayNames);

        // ja_JP is a distinct loaded locale: rebuilds only the 3 special prizes, reuses custom prizes
        service.builtSpecialDisplayNames.clear();
        List<PrizeService.PrizeEntry> jpAll = service.getPrizes(PrizeService.PrizeCategory.ALL, Locale.JAPAN);
        assertNotSame(usAll, jpAll);
        assertEquals(7, jpAll.size());
        assertEquals(6, service.specialBuilds.get(), "Distinct locale must build its own 3 special prizes");
        assertEquals(4, service.customBuilds.get(), "Custom prizes must be shared across locales");
        assertNotEquals(enNames, service.builtSpecialDisplayNames, "Japanese special prize names should differ from English");

        // Subsequent ja_JP SPECIAL and ALL calls hit cache
        List<PrizeService.PrizeEntry> jpSpecial = service.getPrizes(PrizeService.PrizeCategory.SPECIAL, Locale.JAPAN);
        assertEquals(3, jpSpecial.size());
        assertSame(jpAll, service.getPrizes(PrizeService.PrizeCategory.ALL, Locale.JAPANESE));
        assertEquals(6, service.specialBuilds.get());
        assertEquals(4, service.customBuilds.get());
    }

    @Test
    void cacheInvalidatesOnExplicitInvalidateConfigReplacementAndMessageReload(@TempDir Path tempDir) {
        PluginConfig config = new PluginConfig();
        config.prize.customPrizes = createCustomPrizes(2);
        MessageService messages = createMessages(tempDir);
        CountingPrizeService service = new CountingPrizeService(dummyPlugin(), config, messages);

        List<PrizeService.PrizeEntry> initial = service.getPrizes(PrizeService.PrizeCategory.ALL, Locale.US);
        assertEquals(5, initial.size());
        assertEquals(5, service.totalBuilds());

        // 1. Explicit invalidation
        service.invalidateCache();
        List<PrizeService.PrizeEntry> afterInvalidate = service.getPrizes(PrizeService.PrizeCategory.ALL, Locale.US);
        assertNotSame(initial, afterInvalidate);
        assertEquals(10, service.totalBuilds());

        // 2. Config replacement (new PluginConfig.Prize instance)
        PluginConfig.Prize replacement = new PluginConfig.Prize();
        replacement.customPrizes = createCustomPrizes(3);
        config.prize = replacement;
        List<PrizeService.PrizeEntry> afterConfigSwap = service.getPrizes(PrizeService.PrizeCategory.ALL, Locale.US);
        assertNotSame(afterInvalidate, afterConfigSwap);
        assertEquals(6, afterConfigSwap.size());
        assertEquals(6, service.getPrizeCount(PrizeService.PrizeCategory.ALL));
        assertEquals(16, service.totalBuilds());

        // 3. Message reload (increments reloadGeneration)
        long prevGen = messages.getReloadGeneration();
        assertTrue(messages.load("en_US"));
        assertTrue(messages.getReloadGeneration() > prevGen);
        List<PrizeService.PrizeEntry> afterMessageReload = service.getPrizes(PrizeService.PrizeCategory.ALL, Locale.US);
        assertNotSame(afterConfigSwap, afterMessageReload);
        assertEquals(22, service.totalBuilds());
    }

    @Test
    void regressionGetPrizeCountAndRepeatedGetPrizesDoNotTriggerRedundantBuilds(@TempDir Path tempDir) {
        PluginConfig config = new PluginConfig();
        config.prize.customPrizes = createCustomPrizes(25);
        MessageService messages = createMessages(tempDir);
        CountingPrizeService service = new CountingPrizeService(dummyPlugin(), config, messages);

        // O(1) counts must never trigger item builds
        for (int i = 0; i < 100; i++) {
            assertEquals(28, service.getPrizeCount(PrizeService.PrizeCategory.ALL));
            assertEquals(3, service.getPrizeCount(PrizeService.PrizeCategory.SPECIAL));
            assertEquals(25, service.getPrizeCount(PrizeService.PrizeCategory.CUSTOM));
            assertEquals(28, service.getPrizeCount(null));
        }
        assertEquals(0, service.totalBuilds(), "getPrizeCount must never build prize items");

        // First warm-up interaction builds each special and custom item once
        assertEquals(28, service.getPrizes(PrizeService.PrizeCategory.ALL, Locale.US).size());
        assertEquals(3, service.specialBuilds.get());
        assertEquals(25, service.customBuilds.get());

        // 50 repeated menu interactions across categories and fallback locales must perform 0 rebuilds
        service.resetCounts();
        for (int i = 0; i < 50; i++) {
            assertEquals(28, service.getPrizeCount(PrizeService.PrizeCategory.ALL));
            assertEquals(3, service.getPrizeCount(PrizeService.PrizeCategory.SPECIAL));
            assertEquals(25, service.getPrizeCount(PrizeService.PrizeCategory.CUSTOM));
            assertEquals(28, service.getPrizes(PrizeService.PrizeCategory.ALL, Locale.US).size());
            assertEquals(3, service.getPrizes(PrizeService.PrizeCategory.SPECIAL, Locale.UK).size());
            assertEquals(25, service.getPrizes(PrizeService.PrizeCategory.CUSTOM, Locale.FRENCH).size());
        }
        assertEquals(0, service.totalBuilds(), "Warm cache must perform zero redundant item rebuilds");
    }

    @Test
    void benchmark100CustomPrizesCachedAndCountsVsUncachedBaseline(@TempDir Path tempDir) {
        PluginConfig config = new PluginConfig();
        config.prize.customPrizes = createCustomPrizes(100);
        MessageService messages = createMessages(tempDir);
        CountingPrizeService service = new CountingPrizeService(dummyPlugin(), config, messages);

        int warmupIterations = 10;
        int measuredIterations = 100;

        // Warmup
        for (int i = 0; i < warmupIterations; i++) {
            service.invalidateCache();
            service.getPrizes(PrizeService.PrizeCategory.ALL, Locale.US);
            service.getPrizeCount(PrizeService.PrizeCategory.ALL);
        }

        // Baseline: uncached rebuilds (simulating pre-fix PrizeMenu: 5 size checks + 1 catalog read per interaction)
        service.resetCounts();
        long blackhole = 0;
        long startBase = System.nanoTime();
        for (int i = 0; i < measuredIterations; i++) {
            service.invalidateCache();
            blackhole += service.getPrizes(PrizeService.PrizeCategory.ALL, Locale.US).size();
            service.invalidateCache();
            blackhole += service.getPrizes(PrizeService.PrizeCategory.ALL, Locale.US).size();
            service.invalidateCache();
            blackhole += service.getPrizes(PrizeService.PrizeCategory.SPECIAL, Locale.US).size();
            service.invalidateCache();
            blackhole += service.getPrizes(PrizeService.PrizeCategory.CUSTOM, Locale.US).size();
            service.invalidateCache();
            blackhole += service.getPrizes(PrizeService.PrizeCategory.ALL, Locale.US).size();
            service.invalidateCache();
            blackhole += service.getPrizes(PrizeService.PrizeCategory.ALL, Locale.US).size();
        }
        long elapsedBaseNs = System.nanoTime() - startBase;
        int baselineBuilds = service.totalBuilds();

        // Optimized: warm cache + O(1) getPrizeCount
        service.getPrizes(PrizeService.PrizeCategory.ALL, Locale.US);
        service.resetCounts();
        long startOpt = System.nanoTime();
        for (int i = 0; i < measuredIterations; i++) {
            blackhole += service.getPrizeCount(PrizeService.PrizeCategory.ALL);
            blackhole += service.getPrizeCount(PrizeService.PrizeCategory.ALL);
            blackhole += service.getPrizeCount(PrizeService.PrizeCategory.SPECIAL);
            blackhole += service.getPrizeCount(PrizeService.PrizeCategory.CUSTOM);
            blackhole += service.getPrizeCount(PrizeService.PrizeCategory.ALL);
            blackhole += service.getPrizes(PrizeService.PrizeCategory.ALL, Locale.US).size();
        }
        long elapsedOptNs = System.nanoTime() - startOpt;
        int optimizedBuilds = service.totalBuilds();

        double speedup = (double) elapsedBaseNs / Math.max(1L, elapsedOptNs);
        System.out.printf(
                "[PrizeServiceBenchmark 100 custom prizes x %d interactions] Uncached: %.2f ms (%d builds) | Cached+Counts: %.3f ms (%d builds) (speedup=%.1fx, sink=%d)%n",
                measuredIterations,
                elapsedBaseNs / 1_000_000.0, baselineBuilds,
                elapsedOptNs / 1_000_000.0, optimizedBuilds,
                speedup, blackhole
        );

        assertTrue(baselineBuilds > 0);
        assertEquals(0, optimizedBuilds, "Warm cached interactions must perform zero item builds");
        assertTrue(elapsedOptNs < elapsedBaseNs / 10,
                "Expected >10x speedup; base=" + elapsedBaseNs + "ns opt=" + elapsedOptNs + "ns");
    }
}
