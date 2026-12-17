// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 ikafly144
package net.sabafly.slotmachine.slot;

import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerMapData;
import net.sabafly.slotmachine.packet.MapCanvas;
import net.sabafly.slotmachine.packet.MapColorConverter;
import net.sabafly.slotmachine.packet.RenderScratch;
import net.sabafly.slotmachine.packet.VirtualScreen;
import net.sabafly.slotmachine.service.MachineService;
import net.sabafly.slotmachine.slot.counter.CounterMachineEngine;
import net.sabafly.slotmachine.slot.counter.CounterScreenRenderer;
import net.sabafly.slotmachine.slot.counter.ExchangeBoothMachineType;
import net.sabafly.slotmachine.slot.counter.PrizeCounterMachineType;
import net.sabafly.slotmachine.slot.illusion.IllusionEngine;
import net.sabafly.slotmachine.slot.illusion.IllusionMachineType;
import net.sabafly.slotmachine.slot.illusion.IllusionPremiumEffect;
import net.sabafly.slotmachine.slot.illusion.IllusionRamData;
import net.sabafly.slotmachine.slot.illusion.IllusionScreenRenderer;
import net.sabafly.slotmachine.slot.illusion.IllusionVariant;
import net.sabafly.slotmachine.slot.mining.MiningPachinkoEngine;
import net.sabafly.slotmachine.slot.mining.MiningPachinkoMachineType;
import net.sabafly.slotmachine.slot.mining.MiningPachinkoRenderer;
import net.sabafly.slotmachine.slot.mining.MiningPachinkoSpec;
import net.sabafly.slotmachine.slot.mining.MiningPachinkoState;
import net.sabafly.slotmachine.slot.pachinko.PachinkoBallAnimator;
import net.sabafly.slotmachine.slot.pachinko.PachinkoBoardArt;
import net.sabafly.slotmachine.slot.pachinko.PachinkoEngine;
import net.sabafly.slotmachine.slot.pachinko.PachinkoMachineType;
import net.sabafly.slotmachine.slot.pachinko.PachinkoScreenRenderer;
import net.sabafly.slotmachine.slot.pachinko.PachinkoState;
import org.bukkit.block.BlockFace;
import org.junit.jupiter.api.Test;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.lang.management.ManagementFactory;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class RenderOptimizationTest {

    private static final class RecordingVirtualScreen extends VirtualScreen {
        record SentPacket(UUID viewerId, int width, int height, int x, int y, byte[] data) {}

        final List<SentPacket> sent = new ArrayList<>();

        RecordingVirtualScreen(UUID machineId) {
            super(machineId, "world", 0, 64, 0, BlockFace.SOUTH, false, false, null, false, false);
        }

        void addTestViewer(UUID viewerId) {
            registerViewerForTest(viewerId);
        }

        @Override
        protected void sendFullFrameToViewer(UUID viewerId, WrapperPlayServerMapData[] cachedPacket) {
            sent.add(new SentPacket(viewerId, 128, 128, 0, 0, snapshotCurrentDataForTest()));
        }

        @Override
        protected void sendPartialFrameToViewer(UUID viewerId, DirtyRect dirty, WrapperPlayServerMapData[] cachedPacket) {
            sent.add(new SentPacket(
                    viewerId,
                    dirty.width(),
                    dirty.height(),
                    dirty.x(),
                    dirty.y(),
                    Arrays.copyOf(dirty.data(), dirty.data().length)
            ));
        }
    }

    @Test
    void mapColorConverterOverloadMatchesReferenceGetRgbPixelForPixel() {
        BufferedImage argb128 = new BufferedImage(128, 128, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < 128; y++) {
            for (int x = 0; x < 128; x++) {
                int alpha = ((x + y) % 7 == 0) ? 64 : 255;
                int r = (x * 2) & 0xFF;
                int g = (y * 2) & 0xFF;
                int b = ((x ^ y) * 2) & 0xFF;
                argb128.setRGB(x, y, (alpha << 24) | (r << 16) | (g << 8) | b);
            }
        }
        byte[] expected = referenceToMapBytes(argb128);
        byte[] reused = new byte[128 * 128];
        Arrays.fill(reused, (byte) 42);
        byte[] actual = MapColorConverter.toMapBytes(argb128, reused);
        assertSame(reused, actual);
        assertArrayEquals(expected, actual, "Zero-allocation 128x128 ARGB conversion must match getRGB pixel-for-pixel");

        // Smaller image must zero-fill stale bytes in reused buffer
        BufferedImage small = new BufferedImage(32, 24, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < 24; y++) {
            for (int x = 0; x < 32; x++) {
                small.setRGB(x, y, 0xFF123456);
            }
        }
        byte[] expectedSmall = referenceToMapBytes(small);
        byte[] actualSmall = MapColorConverter.toMapBytes(small, reused);
        assertArrayEquals(expectedSmall, actualSmall, "Smaller image conversion must zero-fill remainder");
    }

    @Test
    void pachinkoBoardArtCachedNailLayersMatchDirectDrawPixelForPixel() {
        Color nailShadow = new Color(0x0F, 0x17, 0x2A, 155);
        Color nailHead = new Color(0xF5, 0xE0, 0x8E, 235);
        Color inochiHead = new Color(0xFF, 0xD1, 0x2A, 255);

        for (int setting = 1; setting <= 6; setting++) {
            BufferedImage directImg = new BufferedImage(128, 128, BufferedImage.TYPE_INT_ARGB);
            Graphics2D dg = directImg.createGraphics();
            dg.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_OFF);
            dg.setColor(new Color(0x1C, 0x25, 0x32));
            dg.fillRect(0, 0, 128, 128);
            for (PachinkoBallAnimator.Nail n : PachinkoBallAnimator.nailsForSetting(setting)) {
                int nx = (int) Math.round(n.x());
                int ny = (int) Math.round(n.y());
                dg.setColor(nailShadow);
                dg.fillRect(nx + 1, ny + 1, 1, 1);
                dg.setColor(n.isInochi() ? inochiHead : nailHead);
                dg.fillRect(nx, ny, 1, 1);
            }
            dg.dispose();

            BufferedImage cachedImg = new BufferedImage(128, 128, BufferedImage.TYPE_INT_ARGB);
            Graphics2D cg = cachedImg.createGraphics();
            cg.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_OFF);
            cg.setColor(new Color(0x1C, 0x25, 0x32));
            cg.fillRect(0, 0, 128, 128);
            PachinkoBoardArt.drawNails(cg, setting);
            cg.dispose();

            assertArrayEquals(
                    MapColorConverter.toMapBytes(directImg),
                    MapColorConverter.toMapBytes(cachedImg),
                    "Cached nail layer must match direct fillRect nails pixel-for-pixel for setting " + setting
            );
        }
    }

    @Test
    void sharedRenderScratchProducesIdenticalFramesWithNoStateBleedAcrossAllCabinets() {
        RenderScratch sharedScratch = new RenderScratch();

        // 1. Illusion variants (idle, bonus announced, debug)
        IllusionScreenRenderer illusionRenderer = new IllusionScreenRenderer();
        for (IllusionVariant variant : IllusionVariant.values()) {
            IllusionMachineType type = new IllusionMachineType(variant);
            IllusionRamData ram = new IllusionRamData();
            ram.coin = 35;
            ram.bonusAnnounced = true;
            ram.premiumEffect = variant == IllusionVariant.MY_ILLUSION_V
                    ? IllusionPremiumEffect.MY_RAINBOW
                    : (variant == IllusionVariant.FUNKY_ILLUSION_2
                            ? IllusionPremiumEffect.FUNKY_SEVEN_SEG
                            : IllusionPremiumEffect.NONE);
            ram.replay = true;
            IllusionEngine engine = new IllusionEngine(variant, 6, ram, new SlotStats());

            for (long tick : new long[]{0L, 3L, 5L, 6L}) {
                byte[] fresh = illusionRenderer.render(engine, tick, 20, 30);
                byte[] viaScratch = Arrays.copyOf(
                        illusionRenderer.renderInto(engine, tick, 20, 30, sharedScratch), 128 * 128);
                assertArrayEquals(fresh, viaScratch, "Illusion " + variant + " tick=" + tick);
            }

            engine.setDebug(true);
            byte[] freshDebug = illusionRenderer.render(engine, 12L, 45, 55);
            byte[] scratchDebug = Arrays.copyOf(
                    illusionRenderer.renderInto(engine, 12L, 45, 55, sharedScratch), 128 * 128);
            assertArrayEquals(freshDebug, scratchDebug, "Illusion debug " + variant);
        }

        // 2. Pachinko (idle, blackout, jackpot, debug) interleaved on the same scratch
        PachinkoMachineType pType = new PachinkoMachineType(() -> 5);
        PachinkoScreenRenderer pRenderer = new PachinkoScreenRenderer();
        for (PachinkoState.Phase phase : new PachinkoState.Phase[]{
                PachinkoState.Phase.IDLE,
                PachinkoState.Phase.REACH_ANNOUNCE,
                PachinkoState.Phase.BLACKOUT,
                PachinkoState.Phase.JACKPOT_ROUND
        }) {
            PachinkoState st = new PachinkoState();
            st.phase = phase;
            st.phaseTicks = phase == PachinkoState.Phase.BLACKOUT ? 10 : 5;
            st.coin = 120;
            PachinkoEngine pEngine = (PachinkoEngine) pType.createEngine(3, 120, 0, 0, 10, st.toJson(), new SlotStats());
            byte[] fresh = pRenderer.render(pEngine, 14L, 60, 70);
            byte[] viaScratch = Arrays.copyOf(pRenderer.renderInto(pEngine, 14L, 60, 70, sharedScratch), 128 * 128);
            assertArrayEquals(fresh, viaScratch, "Pachinko phase=" + phase);

            pEngine.setDebug(true);
            byte[] freshDbg = pRenderer.render(pEngine, 15L, 61, 71);
            byte[] scratchDbg = Arrays.copyOf(pRenderer.renderInto(pEngine, 15L, 61, 71, sharedScratch), 128 * 128);
            assertArrayEquals(freshDbg, scratchDbg, "Pachinko debug phase=" + phase);
        }

        // 3. Mining Pachinko (normal, rush, nether LT, debug)
        MiningPachinkoMachineType mType = new MiningPachinkoMachineType(() -> 5);
        MiningPachinkoRenderer mRenderer = new MiningPachinkoRenderer();
        for (MiningPachinkoSpec.Mode mode : MiningPachinkoSpec.Mode.values()) {
            MiningPachinkoState ms = new MiningPachinkoState();
            ms.mode = mode;
            ms.phase = MiningPachinkoState.Phase.IDLE;
            ms.coin = 250;
            MiningPachinkoEngine mEngine = (MiningPachinkoEngine) mType.createEngine(4, 250, 0, 0, 20, ms.toJson(), new SlotStats());
            byte[] fresh = mRenderer.render(mEngine, 18L, -1, -1);
            byte[] viaScratch = Arrays.copyOf(mRenderer.renderInto(mEngine, 18L, -1, -1, sharedScratch), 128 * 128);
            assertArrayEquals(fresh, viaScratch, "MiningPachinko mode=" + mode);

            mEngine.setDebug(true);
            byte[] freshDbg = mRenderer.render(mEngine, 19L, -1, -1);
            byte[] scratchDbg = Arrays.copyOf(mRenderer.renderInto(mEngine, 19L, -1, -1, sharedScratch), 128 * 128);
            assertArrayEquals(freshDbg, scratchDbg, "MiningPachinko debug mode=" + mode);
        }

        // 4. Counter screens (Prize Counter & Exchange Booth)
        for (SlotMachineType cType : new SlotMachineType[]{new PrizeCounterMachineType(), new ExchangeBoothMachineType()}) {
            SlotMachineEngine cEngine = cType.createEngine(1, 0, 0, 0, 0, null, new SlotStats());
            for (long tick : new long[]{0L, 29L, 30L}) {
                byte[] fresh = cType.renderer().render(cEngine, tick, -1, -1);
                byte[] viaScratch = Arrays.copyOf(cType.renderer().renderInto(cEngine, tick, -1, -1, sharedScratch), 128 * 128);
                assertArrayEquals(fresh, viaScratch, "Counter " + cType.id() + " tick=" + tick);
            }
        }

        // 5. DataCounterRenderer (slot & pachinko, compact & expanded, all pages)
        DataCounterRenderer dcRenderer = new DataCounterRenderer();
        IllusionMachineType slotType = new IllusionMachineType(IllusionVariant.CLASSIC);
        SlotStats slotStats = new SlotStats();
        slotStats.totalGameCount = 120;
        slotStats.totalBonusCount = 2;
        slotStats.totalBigBonusCount = 1;
        slotStats.recordSlumpPoint(0, 0, true);
        slotStats.recordSlumpPoint(120, 150, true);
        IllusionEngine slotEng = new IllusionEngine(IllusionVariant.CLASSIC, 6, new IllusionRamData(), slotStats);
        for (boolean expanded : new boolean[]{false, true}) {
            for (int page = 0; page < 2; page++) {
                byte[] fresh = dcRenderer.render(slotType, slotEng, 10L, page, expanded);
                byte[] viaScratch = Arrays.copyOf(
                        dcRenderer.renderInto(slotType, slotEng, 10L, page, expanded, sharedScratch), 128 * 128);
                assertArrayEquals(fresh, viaScratch, "Slot DataCounter expanded=" + expanded + " page=" + page);
            }
        }

        PachinkoEngine pEng = (PachinkoEngine) pType.createEngine(3, 100, 0, 0, 50, null, new SlotStats());
        for (boolean expanded : new boolean[]{false, true}) {
            for (int page = 0; page < 3; page++) {
                byte[] fresh = dcRenderer.render(pType, pEng, 10L, page, expanded);
                byte[] viaScratch = Arrays.copyOf(
                        dcRenderer.renderInto(pType, pEng, 10L, page, expanded, sharedScratch), 128 * 128);
                assertArrayEquals(fresh, viaScratch, "Pachinko DataCounter expanded=" + expanded + " page=" + page);
            }
        }
    }

    @Test
    void dirtyGatingSkipsUnchangedIdleMainAndTopScreensAndReRendersOnStateChanges() {
        RenderScratch scratch = new RenderScratch();
        AtomicInteger mainRenderCalls = new AtomicInteger();
        AtomicInteger topRenderCalls = new AtomicInteger();

        IllusionMachineType baseType = new IllusionMachineType(IllusionVariant.MY_ILLUSION_V);
        SlotMachineRenderer countingRenderer = new SlotMachineRenderer() {
            private final SlotMachineRenderer delegate = baseType.renderer();

            @Override
            public byte[] render(SlotMachineEngine engine, long tick, int lastClickX, int lastClickY) {
                mainRenderCalls.incrementAndGet();
                return delegate.render(engine, tick, lastClickX, lastClickY);
            }

            @Override
            public byte[] renderInto(SlotMachineEngine engine, long tick, int lastClickX, int lastClickY, RenderScratch s) {
                mainRenderCalls.incrementAndGet();
                return delegate.renderInto(engine, tick, lastClickX, lastClickY, s);
            }
        };
        SlotMachineType wrappedType = new IllusionMachineType(IllusionVariant.MY_ILLUSION_V) {
            @Override
            public SlotMachineRenderer renderer() {
                return countingRenderer;
            }
        };

        DataCounterRenderer countingDataCounter = new DataCounterRenderer() {
            @Override
            public byte[] renderInto(SlotMachineType type, SlotMachineEngine engine, long tick, int page, boolean expanded, RenderScratch s) {
                topRenderCalls.incrementAndGet();
                return super.renderInto(type, engine, tick, page, expanded, s);
            }
        };

        UUID machineId = UUID.randomUUID();
        UUID viewerId = UUID.randomUUID();
        RecordingVirtualScreen mainScreen = new RecordingVirtualScreen(machineId);
        RecordingVirtualScreen topScreen = new RecordingVirtualScreen(machineId);
        mainScreen.addTestViewer(viewerId);
        topScreen.addTestViewer(viewerId);

        IllusionEngine engine = (IllusionEngine) baseType.createEngine(6, 50, 0, 0, 10, null, new SlotStats());
        MachineService.ManagedMachine managed = new MachineService.ManagedMachine(machineId, wrappedType, engine, mainScreen);
        managed.setTopScreen(topScreen);
        Set<UUID> active = Set.of(viewerId);
        long now = System.currentTimeMillis();

        // Tick 0: initial render must run once for main and once for top
        assertTrue(MachineService.renderMainScreenIfDirty(managed, 0L, now, active, scratch));
        assertTrue(MachineService.renderTopScreenIfDirty(managed, countingDataCounter, 0L, active, scratch));
        assertEquals(1, mainRenderCalls.get());
        assertEquals(1, topRenderCalls.get());

        // Ticks 1..50 while idle and unchanged: zero renderer invocations
        for (long t = 1L; t <= 50L; t++) {
            assertFalse(MachineService.renderMainScreenIfDirty(managed, t, now + t * 50L, active, scratch));
            assertFalse(MachineService.renderTopScreenIfDirty(managed, countingDataCounter, t, active, scratch));
        }
        assertEquals(1, mainRenderCalls.get(), "Idle main screen must not re-render when state is unchanged");
        assertEquals(1, topRenderCalls.get(), "Unchanged data counter must not re-render");

        // Changing chart page / expanded flag triggers top render immediately
        managed.setChartExpanded(true);
        assertTrue(MachineService.renderTopScreenIfDirty(managed, countingDataCounter, 51L, active, scratch));
        assertEquals(2, topRenderCalls.get());
        assertFalse(MachineService.renderTopScreenIfDirty(managed, countingDataCounter, 52L, active, scratch));

        managed.nextChartPage();
        assertTrue(MachineService.renderTopScreenIfDirty(managed, countingDataCounter, 53L, active, scratch));
        assertEquals(3, topRenderCalls.get());

        // Toggling debug mode and updating click coords triggers main render immediately
        engine.setDebug(true);
        assertTrue(MachineService.renderMainScreenIfDirty(managed, 54L, now + 54 * 50L, active, scratch));
        assertEquals(2, mainRenderCalls.get());
        managed.markActive(12, 34);
        assertTrue(MachineService.renderMainScreenIfDirty(managed, 54L, now + 54 * 50L, active, scratch));
        assertEquals(3, mainRenderCalls.get());

        // Windmill rotation in PachinkoEngine changes fingerprint across consecutive ticks
        PachinkoMachineType pType = new PachinkoMachineType(() -> 5);
        PachinkoEngine pEngine = (PachinkoEngine) pType.createEngine(3, 100, 0, 0, 0, null, new SlotStats());
        long pFp0 = pEngine.computeRenderFingerprint(0L, now, -1, -1);
        long pFp1 = pEngine.computeRenderFingerprint(1L, now + 50L, -1, -1);
        assertNotEquals(pFp0, pFp1, "Pachinko fingerprint must reflect windmill rotation across ticks");
        assertEquals(pFp0, pEngine.computeRenderFingerprint(0L, now, -1, -1));
    }

    @Test
    void staleViewerReceivesLatestFullFrameWhenLookingBackOnRenderGatedTick() {
        RenderScratch scratch = new RenderScratch();
        IllusionMachineType type = new IllusionMachineType(IllusionVariant.CLASSIC);
        UUID machineId = UUID.randomUUID();
        UUID viewerId = UUID.randomUUID();

        RecordingVirtualScreen mainScreen = new RecordingVirtualScreen(machineId);
        RecordingVirtualScreen topScreen = new RecordingVirtualScreen(machineId);
        mainScreen.addTestViewer(viewerId);
        topScreen.addTestViewer(viewerId);

        IllusionEngine engine = (IllusionEngine) type.createEngine(6, 50, 0, 0, 0, null, new SlotStats());
        MachineService.ManagedMachine managed = new MachineService.ManagedMachine(machineId, type, engine, mainScreen);
        managed.setTopScreen(topScreen);
        DataCounterRenderer dcRenderer = new DataCounterRenderer();
        long now = System.currentTimeMillis();

        // Tick 0: player is looking AWAY -> renders into internal buffer, marks viewer stale, sends 0 packets
        assertTrue(MachineService.renderMainScreenIfDirty(managed, 0L, now, Collections.emptySet(), scratch));
        assertTrue(MachineService.renderTopScreenIfDirty(managed, dcRenderer, 0L, Collections.emptySet(), scratch));
        assertTrue(mainScreen.hasStaleViewers());
        assertTrue(topScreen.hasStaleViewers());
        assertTrue(mainScreen.sent.isEmpty());
        assertTrue(topScreen.sent.isEmpty());

        // Tick 1..5: player still looking away -> gated (skipped), still stale
        for (long t = 1L; t <= 5L; t++) {
            assertFalse(MachineService.renderMainScreenIfDirty(managed, t, now + t * 50L, Collections.emptySet(), scratch));
            assertFalse(MachineService.renderTopScreenIfDirty(managed, dcRenderer, t, Collections.emptySet(), scratch));
        }
        assertTrue(mainScreen.sent.isEmpty());
        assertTrue(topScreen.sent.isEmpty());

        // Tick 6: player turns BACK toward both screens while visual state is STILL unchanged!
        Set<UUID> lookingNow = Set.of(viewerId);
        assertFalse(MachineService.renderMainScreenIfDirty(managed, 6L, now + 300L, lookingNow, scratch),
                "Main screen render should still be gated");
        assertFalse(MachineService.renderTopScreenIfDirty(managed, dcRenderer, 6L, lookingNow, scratch),
                "Top screen render should still be gated");

        // Both screens MUST have flushed a full 128x128 frame packet matching the latest rendered bytes
        assertFalse(mainScreen.hasStaleViewers());
        assertFalse(topScreen.hasStaleViewers());
        assertEquals(1, mainScreen.sent.size());
        assertEquals(1, topScreen.sent.size());

        RecordingVirtualScreen.SentPacket mainPkt = mainScreen.sent.getFirst();
        assertEquals(128, mainPkt.width());
        assertEquals(128, mainPkt.height());
        assertArrayEquals(type.renderer().render(engine, 6L, -1, -1), mainPkt.data());

        RecordingVirtualScreen.SentPacket topPkt = topScreen.sent.getFirst();
        assertEquals(128, topPkt.width());
        assertEquals(128, topPkt.height());
        assertArrayEquals(dcRenderer.render(type, engine, 6L, 0, false), topPkt.data());
    }

    @Test
    void benchmark20CabinetsOver1000TicksShowsSharpReductionInTimeAndAllocations() {
        int machineCount = 20;
        int ticks = 1_000;
        long baseNow = System.currentTimeMillis();

        List<MachineService.ManagedMachine> machines = new ArrayList<>(machineCount);
        DataCounterRenderer dcRenderer = new DataCounterRenderer();
        IllusionMachineType classicType = new IllusionMachineType(IllusionVariant.CLASSIC);
        IllusionMachineType myType = new IllusionMachineType(IllusionVariant.MY_ILLUSION_V);
        PrizeCounterMachineType prizeType = new PrizeCounterMachineType();
        ExchangeBoothMachineType exchangeType = new ExchangeBoothMachineType();

        for (int i = 0; i < machineCount; i++) {
            SlotMachineType type = switch (i % 4) {
                case 0 -> classicType;
                case 1 -> myType;
                case 2 -> prizeType;
                default -> exchangeType;
            };
            UUID id = UUID.randomUUID();
            SlotMachineEngine eng = type.createEngine(3, 50, 0, 0, 100, null, new SlotStats());
            VirtualScreen screen = new VirtualScreen(id, "world", i * 2, 64, 0, BlockFace.SOUTH, false, false, null, false, false);
            MachineService.ManagedMachine mm = new MachineService.ManagedMachine(id, type, eng, screen);
            if (type.supportsTallMode()) {
                mm.setTopScreen(new VirtualScreen(id, "world", i * 2, 65, 0, BlockFace.SOUTH, false, false, null, false, false));
            }
            machines.add(mm);
        }

        // Warmup
        RenderScratch scratch = new RenderScratch();
        for (int t = 0; t < 20; t++) {
            for (MachineService.ManagedMachine m : machines) {
                m.type().renderer().renderInto(m.engine(), t, -1, -1, scratch);
            }
        }

        com.sun.management.ThreadMXBean threadMx =
                (com.sun.management.ThreadMXBean) ManagementFactory.getThreadMXBean();
        long tid = Thread.currentThread().threadId();

        // Baseline (unconditional render + fresh byte[] allocation every tick, no dirty-gating)
        long allocBeforeBase = threadMx.getThreadAllocatedBytes(tid);
        long startBase = System.nanoTime();
        for (int t = 0; t < ticks; t++) {
            for (MachineService.ManagedMachine m : machines) {
                byte[] b = m.type().renderer().render(m.engine(), t, -1, -1);
                m.screen().updateBytes(b, Collections.emptySet());
                if (m.topScreen() != null) {
                    byte[] tb = dcRenderer.render(m.type(), m.engine(), t, m.chartPage(), m.isChartExpanded());
                    m.topScreen().updateBytes(tb, Collections.emptySet());
                }
            }
        }
        long elapsedBaseNs = System.nanoTime() - startBase;
        long allocBase = threadMx.getThreadAllocatedBytes(tid) - allocBeforeBase;

        // Optimized (dirty-gated + shared RenderScratch)
        long allocBeforeOpt = threadMx.getThreadAllocatedBytes(tid);
        long startOpt = System.nanoTime();
        for (int t = 0; t < ticks; t++) {
            long now = baseNow + t * 50L;
            for (MachineService.ManagedMachine m : machines) {
                MachineService.renderMainScreenIfDirty(m, t, now, Collections.emptySet(), scratch);
                if (m.topScreen() != null) {
                    MachineService.renderTopScreenIfDirty(m, dcRenderer, t, Collections.emptySet(), scratch);
                }
            }
        }
        long elapsedOptNs = System.nanoTime() - startOpt;
        long allocOpt = threadMx.getThreadAllocatedBytes(tid) - allocBeforeOpt;

        System.out.printf(
                "[RenderBenchmark 20 cabinets x 1000 ticks] Unconditional: %.2f ms, %.2f MB | Gated+Scratch: %.2f ms, %.2f MB (speedup=%.1fx, allocReduction=%.1fx)%n",
                elapsedBaseNs / 1_000_000.0, allocBase / (1024.0 * 1024.0),
                elapsedOptNs / 1_000_000.0, allocOpt / (1024.0 * 1024.0),
                (double) elapsedBaseNs / Math.max(1L, elapsedOptNs),
                (double) allocBase / Math.max(1L, allocOpt)
        );

        assertTrue(elapsedOptNs < elapsedBaseNs / 5,
                "Expected >5x render wall-clock speedup; base=" + elapsedBaseNs + "ns opt=" + elapsedOptNs + "ns");
        assertTrue(allocOpt < allocBase / 10,
                "Expected >10x allocation reduction; base=" + allocBase + "B opt=" + allocOpt + "B");
    }

    private static byte[] referenceToMapBytes(BufferedImage image) {
        int width = Math.min(128, image.getWidth());
        int height = Math.min(128, image.getHeight());
        byte[] result = new byte[128 * 128];
        int[] pixels = image.getRGB(0, 0, width, height, null, 0, width);
        for (int y = 0; y < height; y++) {
            int rowOffset = y * 128;
            int srcOffset = y * width;
            for (int x = 0; x < width; x++) {
                result[rowOffset + x] = MapColorConverter.matchColor(pixels[srcOffset + x]);
            }
        }
        return result;
    }
}
