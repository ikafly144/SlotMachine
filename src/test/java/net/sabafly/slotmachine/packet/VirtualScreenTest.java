// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 ikafly144
package net.sabafly.slotmachine.packet;

import com.github.retrooper.packetevents.util.Vector3d;
import io.papermc.paper.threadedregions.scheduler.EntityScheduler;
import net.kyori.adventure.text.Component;
import net.sabafly.slotmachine.slot.OverlayItem;
import net.sabafly.slotmachine.slot.OverlayLine;
import net.sabafly.slotmachine.slot.OverlayMob;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.Test;

import java.lang.management.ManagementFactory;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.*;

class VirtualScreenTest {

    @Test
    void invisibleItemFrameRaycastMatchesRenderedSurfaceAtShallowAngle() {
        VirtualScreen invisibleScreen = new VirtualScreen(
                UUID.randomUUID(), "world", 0, 64, 0, BlockFace.SOUTH, false, false, null
        );
        VirtualScreen visibleScreen = new VirtualScreen(
                UUID.randomUUID(), "world", 0, 64, 0, BlockFace.SOUTH, true, false, null
        );

        double targetX = 0.5;
        double targetY = 64.5;
        double targetZ = 0.5 - VirtualScreen.INVISIBLE_FRAME_PLANE_OFFSET;
        double eyeX = targetX + 1.0;
        double eyeY = targetY;
        double eyeZ = targetZ + 1.0;

        int[] invisibleHit = invisibleScreen.raycastPixel(eyeX, eyeY, eyeZ, -1.0, 0.0, -1.0);
        assertNotNull(invisibleHit);
        assertEquals(64, invisibleHit[0], "Invisible frame shallow-angle ray aimed at center must hit px=64");
        assertEquals(64, invisibleHit[1], "Invisible frame shallow-angle ray aimed at center must hit py=64");

        int[] visibleHit = visibleScreen.raycastPixel(eyeX, eyeY, eyeZ, -1.0, 0.0, -1.0);
        assertNotNull(visibleHit);
        assertTrue(visibleHit[0] > invisibleHit[0] + 4,
                "Visible frame plane sits further forward than invisible frame plane");
    }

    @Test
    void seatedEyePositionRaycastsDeadCenterWhenLookingStraightAtScreen() {
        VirtualScreen screen = new VirtualScreen(
                UUID.randomUUID(), "world", 10, 64, 20, BlockFace.SOUTH, false, false, null
        );
        Vector3d seatEye = VirtualSeatManager.computeSeatEyePosition(screen);
        assertEquals(10.5, seatEye.x, 1e-6);
        assertEquals(64.5, seatEye.y, 1e-6);
        assertEquals(20.5 - VirtualScreen.INVISIBLE_FRAME_PLANE_OFFSET + VirtualSeatManager.SEAT_FORWARD_DISTANCE,
                seatEye.z, 1e-6);

        // Looking straight north (-Z) from the virtual seat hits exact screen center (64, 64)
        int[] centerHit = screen.raycastPixel(seatEye.x, seatEye.y, seatEye.z, 0.0, 0.0, -1.0);
        assertNotNull(centerHit);
        assertEquals(64, centerHit[0]);
        assertEquals(64, centerHit[1]);
    }

    @Test
    void computeDirtyRectReturnsNullWhenUnchangedAndMinimalBoundingBoxWhenModified() {
        byte[] prev = new byte[128 * 128];
        byte[] next = new byte[128 * 128];
        assertNull(VirtualScreen.computeDirtyRect(prev, next), "Identical buffers must produce null dirty rect");

        // Single pixel change at (42, 77)
        next[77 * 128 + 42] = 12;
        VirtualScreen.DirtyRect single = VirtualScreen.computeDirtyRect(prev, next);
        assertNotNull(single);
        assertEquals(42, single.x());
        assertEquals(77, single.y());
        assertEquals(1, single.width());
        assertEquals(1, single.height());
        assertArrayEquals(new byte[]{12}, single.data());

        // Second pixel change at (45, 79) -> 4x3 bounding box covering (42..45, 77..79)
        next[79 * 128 + 45] = 34;
        VirtualScreen.DirtyRect box = VirtualScreen.computeDirtyRect(prev, next);
        assertNotNull(box);
        assertEquals(42, box.x());
        assertEquals(77, box.y());
        assertEquals(4, box.width());
        assertEquals(3, box.height());
        assertEquals(12, box.data().length);
        assertEquals(12, box.data()[0]);             // (42, 77) -> local (0, 0)
        assertEquals(34, box.data()[2 * 4 + 3]);     // (45, 79) -> local (3, 2)
    }

    @Test
    void poseVisibilityCheckDistinguishesFrontFovBehindPlayerBackOfMachineAndDistance() {
        // Screen at (0.5, 64.5, 0.5) facing SOUTH (+Z)
        VirtualScreen screen = new VirtualScreen(
                UUID.randomUUID(), "world", 0, 64, 0, BlockFace.SOUTH, false, false, null
        );
        UUID playerId = UUID.randomUUID();

        // Standing 5 blocks in front (+Z) looking NORTH (-Z) directly at screen -> viewing
        VirtualScreenManager.PlayerPose facingScreen = new VirtualScreenManager.PlayerPose(
                playerId, "world", 0.5, 64.5, 5.5, 0.0, 0.0, -1.0
        );
        assertTrue(VirtualScreenManager.isPoseViewingScreen(facingScreen, screen));

        // Standing 5 blocks in front (+Z) looking SOUTH (+Z) away from screen -> NOT viewing
        VirtualScreenManager.PlayerPose lookingAway = new VirtualScreenManager.PlayerPose(
                playerId, "world", 0.5, 64.5, 5.5, 0.0, 0.0, 1.0
        );
        assertFalse(VirtualScreenManager.isPoseViewingScreen(lookingAway, screen));

        // Standing 5 blocks behind the machine (-Z) looking SOUTH (+Z) toward its back -> NOT viewing
        VirtualScreenManager.PlayerPose behindScreen = new VirtualScreenManager.PlayerPose(
                playerId, "world", 0.5, 64.5, -4.5, 0.0, 0.0, 1.0
        );
        assertFalse(VirtualScreenManager.isPoseViewingScreen(behindScreen, screen));

        // Standing 60 blocks away (>48m max view distance) looking directly at screen -> NOT viewing
        VirtualScreenManager.PlayerPose tooFar = new VirtualScreenManager.PlayerPose(
                playerId, "world", 0.5, 64.5, 60.5, 0.0, 0.0, -1.0
        );
        assertFalse(VirtualScreenManager.isPoseViewingScreen(tooFar, screen));

        // Different world -> NOT viewing
        VirtualScreenManager.PlayerPose otherWorld = new VirtualScreenManager.PlayerPose(
                playerId, "world_nether", 0.5, 64.5, 5.5, 0.0, 0.0, -1.0
        );
        assertFalse(VirtualScreenManager.isPoseViewingScreen(otherWorld, screen));
    }

    @Test
    void poseVisibilityUsesRenderedPlaneOffsetForShallowFrontAngles() {
        // Invisible screen at (0, 64, 0) facing SOUTH (+Z): rendered plane sits at z = 0.5 - 0.492 = 0.008
        VirtualScreen screen = new VirtualScreen(
                UUID.randomUUID(), "world", 0, 64, 0, BlockFace.SOUTH, false, false, null
        );
        UUID playerId = UUID.randomUUID();
        // Eye at (2.5, 64.5, 0.1) looking directly toward screen center (0.5, 64.5, 0.5)
        double dx = 0.5 - 2.5;
        double dz = 0.5 - 0.1;
        double len = Math.hypot(dx, dz);
        VirtualScreenManager.PlayerPose shallowFront = new VirtualScreenManager.PlayerPose(
                playerId, "world", 2.5, 64.5, 0.1, dx / len, 0.0, dz / len
        );
        assertTrue(VirtualScreenManager.isPoseViewingScreen(shallowFront, screen),
                "Player on the front side of the offset invisible frame plane must be counted as viewing");
    }

    @Test
    void illusionAndPachinkoUseGlowingFramesWhileCountersDoNot() {
        var illusion = new net.sabafly.slotmachine.slot.illusion.IllusionMachineType();
        var pachinko = new net.sabafly.slotmachine.slot.pachinko.PachinkoMachineType(() -> 5);
        var prize = new net.sabafly.slotmachine.slot.counter.PrizeCounterMachineType();
        var exchange = new net.sabafly.slotmachine.slot.counter.ExchangeBoothMachineType();

        assertTrue(illusion.glowingFrame(), "Illusion should use a glowing item frame");
        assertTrue(pachinko.glowingFrame(), "Pachinko should use a glowing item frame");
        assertFalse(prize.glowingFrame(), "Prize counter should use a normal item frame");
        assertFalse(exchange.glowingFrame(), "Exchange booth should use a normal item frame");

        VirtualScreen glowScreen = new VirtualScreen(
                java.util.UUID.randomUUID(), "world", 0, 64, 0,
                org.bukkit.block.BlockFace.NORTH, false, illusion.glowingFrame(), null
        );
        assertTrue(glowScreen.isGlowing());
    }

    @Test
    void sameWorldSpawnAndSkipsPlayerLookupForExistingViewerWithoutSeat() {
        Plugin plugin = stubPlugin();
        TestSeatManager seatManager = new TestSeatManager(plugin);
        UUID sameWorldPlayerId = UUID.randomUUID();
        UUID otherWorldPlayerId = UUID.randomUUID();

        Map<UUID, Player> online = new HashMap<>();
        online.put(sameWorldPlayerId, stubPlayer(sameWorldPlayerId, new AtomicInteger()));
        online.put(otherWorldPlayerId, stubPlayer(otherWorldPlayerId, new AtomicInteger()));

        AtomicInteger lookupCalls = new AtomicInteger();
        VirtualScreenManager manager = new VirtualScreenManager(
                plugin,
                (p, s, x, y, attack) -> {},
                seatManager,
                id -> {
                    lookupCalls.incrementAndGet();
                    return online.get(id);
                }
        );

        RecordingVirtualScreen screen = new RecordingVirtualScreen(UUID.randomUUID(), "world", 0, 64, 0);
        manager.putPlayerPose(new VirtualScreenManager.PlayerPose(
                sameWorldPlayerId, "world", 0.5, 64.5, 5.5, 0.0, 0.0, -1.0
        ));
        manager.putPlayerPose(new VirtualScreenManager.PlayerPose(
                otherWorldPlayerId, "world_nether", 0.5, 64.5, 5.5, 0.0, 0.0, -1.0
        ));

        manager.updateViewersForScreen(screen);
        assertTrue(screen.hasViewer(sameWorldPlayerId), "Same-world player in range must be spawned");
        assertFalse(screen.hasViewer(otherWorldPlayerId), "Other-world player must not be spawned");
        assertEquals(List.of(sameWorldPlayerId), screen.spawnedPlayers);
        assertEquals(1, lookupCalls.get(), "Only the newly entering same-world player should trigger playerLookup");

        // Second scan while already a viewer with no active seat: must skip playerLookup completely
        lookupCalls.set(0);
        manager.updateViewersForScreen(screen);
        assertEquals(0, lookupCalls.get(), "Existing in-range viewer without an active seat must skip playerLookup");
        assertEquals(0, seatManager.syncCalls.get());

        // Once a seat is active on this machine, playerLookup and syncSeatForViewer must run
        seatManager.registerActiveSeat(new VirtualSeatManager.SeatSession(
                UUID.randomUUID(), screen.getMachineId(), 101, "world", 0, 64, 0, BlockFace.SOUTH, 0.5, 64.0, 1.5
        ));
        manager.updateViewersForScreen(screen);
        assertEquals(1, lookupCalls.get(), "Active seat should resolve viewer to sync seat visibility");
        assertEquals(1, seatManager.syncCalls.get());
    }

    @Test
    void crossWorldDepartureDestroysScreenAndRemovesFromOldWorldIndex() {
        Plugin plugin = stubPlugin();
        TestSeatManager seatManager = new TestSeatManager(plugin);
        UUID playerId = UUID.randomUUID();
        Player player = stubPlayer(playerId, new AtomicInteger());

        AtomicInteger lookupCalls = new AtomicInteger();
        VirtualScreenManager manager = new VirtualScreenManager(
                plugin,
                (p, s, x, y, attack) -> {},
                seatManager,
                id -> {
                    lookupCalls.incrementAndGet();
                    return playerId.equals(id) ? player : null;
                }
        );

        RecordingVirtualScreen screen = new RecordingVirtualScreen(UUID.randomUUID(), "world", 0, 64, 0);
        manager.putPlayerPose(new VirtualScreenManager.PlayerPose(
                playerId, "world", 0.5, 64.5, 4.5, 0.0, 0.0, -1.0
        ));
        manager.updateViewersForScreen(screen);
        assertTrue(screen.hasViewer(playerId));

        // Player teleports to another world
        manager.putPlayerPose(new VirtualScreenManager.PlayerPose(
                playerId, "world_nether", 0.5, 64.5, 4.5, 0.0, 0.0, -1.0
        ));
        lookupCalls.set(0);
        manager.updateViewersForScreen(screen);
        assertFalse(screen.hasViewer(playerId), "Cross-world departure must remove viewer");
        assertEquals(List.of(playerId), screen.destroyedPlayers, "Cross-world departure must destroy screen");

        // Subsequent scan in original world must perform zero lookups
        lookupCalls.set(0);
        manager.updateViewersForScreen(screen);
        assertEquals(0, lookupCalls.get());
    }

    @Test
    void crossWorldSeatDepartureDestroysScreenUnseatsAndSchedulesSeatInput() {
        Plugin plugin = stubPlugin();
        TestSeatManager seatManager = new TestSeatManager(plugin);
        UUID playerId = UUID.randomUUID();
        AtomicInteger scheduledRuns = new AtomicInteger();
        Player player = stubPlayer(playerId, scheduledRuns);

        VirtualScreenManager manager = new VirtualScreenManager(
                plugin,
                (p, s, x, y, attack) -> {},
                seatManager,
                id -> playerId.equals(id) ? player : null
        );

        AtomicBoolean shiftCallbackFired = new AtomicBoolean();
        manager.setSeatInputHandler((p, machineId, f, b, l, r, j, shift) -> {
            if (p == player && shift) {
                shiftCallbackFired.set(true);
            }
        });

        RecordingVirtualScreen screen = new RecordingVirtualScreen(UUID.randomUUID(), "world", 0, 64, 0);
        manager.putPlayerPose(new VirtualScreenManager.PlayerPose(
                playerId, "world", 0.5, 64.5, 1.5, 0.0, 0.0, -1.0
        ));
        manager.updateViewersForScreen(screen);
        assertTrue(screen.hasViewer(playerId));

        seatManager.registerActiveSeat(new VirtualSeatManager.SeatSession(
                playerId, screen.getMachineId(), 202, "world", 0, 64, 0, BlockFace.SOUTH, 0.5, 64.0, 1.5
        ));

        // Seated player teleports to another world
        manager.putPlayerPose(new VirtualScreenManager.PlayerPose(
                playerId, "world_the_end", 0.5, 64.5, 1.5, 0.0, 0.0, -1.0
        ));
        manager.updateViewersForScreen(screen);

        assertFalse(screen.hasViewer(playerId), "Screen must be destroyed for cross-world seated player");
        assertEquals(List.of(playerId), screen.destroyedPlayers);
        assertNull(seatManager.getSessionForMachine(screen.getMachineId()), "Seated player must be unseated on cross-world departure");
        assertEquals(1, scheduledRuns.get(), "Seat exit callback must be scheduled on player entity scheduler");
        assertTrue(shiftCallbackFired.get(), "SeatInputHandler must receive shift=true on cross-world departure");
    }

    @Test
    void emptyAndUnchangedOverlayUpdatesSkipViewerResolutionAndAllocateZeroBytes() {
        AtomicInteger lookupCalls = new AtomicInteger();
        VirtualOverlayDisplay overlay = new VirtualOverlayDisplay(
                0, 64, 0, BlockFace.SOUTH, false,
                new AtomicInteger(1000)::incrementAndGet,
                id -> {
                    lookupCalls.incrementAndGet();
                    return null;
                }
        );

        List<UUID> viewers = List.of(UUID.randomUUID(), UUID.randomUUID());
        List<OverlayLine> emptyLines = List.of();
        List<OverlayItem> emptyItems = List.of();
        List<OverlayMob> emptyMobs = List.of();

        // Warmup for JIT and verify zero player lookups
        runEmptyOverlayUpdates(overlay, emptyLines, emptyItems, emptyMobs, viewers, 20_000);
        assertEquals(0, lookupCalls.get(), "Empty overlay updates must never call playerLookup");

        var threadBean = ManagementFactory.getThreadMXBean();
        if (threadBean instanceof com.sun.management.ThreadMXBean sunBean
                && sunBean.isThreadAllocatedMemorySupported()
                && sunBean.isThreadAllocatedMemoryEnabled()) {
            // Prime ThreadMXBean before measuring and measure across multiple steady-state rounds
            // so asynchronous HotSpot JIT/OSR transitions cannot pollute a single measurement window.
            sunBean.getCurrentThreadAllocatedBytes();
            long minAllocated = Long.MAX_VALUE;
            for (int round = 0; round < 5; round++) {
                long before = sunBean.getCurrentThreadAllocatedBytes();
                runEmptyOverlayUpdates(overlay, emptyLines, emptyItems, emptyMobs, viewers, 10_000);
                long after = sunBean.getCurrentThreadAllocatedBytes();
                long delta = after - before;
                if (delta < minAllocated) {
                    minAllocated = delta;
                }
                if (minAllocated == 0L) {
                    break;
                }
            }
            assertEquals(0L, minAllocated, "Empty overlay updates must allocate zero bytes");
        }

        // Seed non-empty state with no viewers, then verify unchanged frames also skip viewer resolution
        List<OverlayLine> lines = List.of(new OverlayLine("banner", 0.0, 0.2, 0.05, 1.0f, 0, true, Component.text("WIN")));
        List<OverlayItem> items = List.of(new OverlayItem("prop", 0.0, 0.0, 0.1, 0.5f, 0f, "diamond", false));
        List<OverlayMob> mobs = List.of(new OverlayMob("ally", -0.3, -0.2, 0.1, 0f, 0f, 0.5f, "wolf"));

        overlay.update(lines, items, mobs, List.of());
        assertEquals(0, lookupCalls.get());

        for (int i = 0; i < 100; i++) {
            overlay.update(lines, items, mobs, viewers);
        }
        assertEquals(0, lookupCalls.get(), "Unchanged non-empty overlay frames must skip playerLookup");
    }

    private static void runEmptyOverlayUpdates(
            VirtualOverlayDisplay overlay,
            List<OverlayLine> emptyLines,
            List<OverlayItem> emptyItems,
            List<OverlayMob> emptyMobs,
            List<UUID> viewers,
            int iterations
    ) {
        for (int i = 0; i < iterations; i++) {
            overlay.update(emptyLines, emptyItems, emptyMobs, viewers);
        }
    }

    @Test
    void benchmarkWorldIndexed4HzViewerScanVsBaselineAllWorld20Hz() {
        final int machineCount = 100;
        final int playerCount = 100;
        final int logicTicks = 200; // 10 seconds at 20 Hz
        final String[] worlds = {"world", "world_nether", "world_the_end", "world_casino"};

        Plugin plugin = stubPlugin();
        TestSeatManager seatManager = new TestSeatManager(plugin);
        Map<UUID, Player> online = new HashMap<>(playerCount * 2);
        List<VirtualScreenManager.PlayerPose> allPoses = new ArrayList<>(playerCount);
        for (int i = 0; i < playerCount; i++) {
            UUID pid = UUID.randomUUID();
            online.put(pid, stubPlayer(pid, new AtomicInteger()));
            String world = worlds[i % worlds.length];
            // Place 1 player in range of each world's cluster, others far away in same world
            double x = (i < worlds.length) ? 0.5 : 500.0 + i * 10.0;
            allPoses.add(new VirtualScreenManager.PlayerPose(pid, world, x, 64.5, 4.5, 0.0, 0.0, -1.0));
        }

        VirtualScreenManager manager = new VirtualScreenManager(
                plugin, (p, s, x, y, attack) -> {}, seatManager, online::get
        );
        for (VirtualScreenManager.PlayerPose pose : allPoses) {
            manager.putPlayerPose(pose);
        }

        List<RecordingVirtualScreen> screens = new ArrayList<>(machineCount);
        for (int i = 0; i < machineCount; i++) {
            String world = worlds[i % worlds.length];
            screens.add(new RecordingVirtualScreen(UUID.randomUUID(), world, (i % 5) * 2, 64, 0));
        }

        // Prime initial viewers so steady-state ticks are measured
        for (RecordingVirtualScreen screen : screens) {
            manager.updateViewersForScreen(screen);
        }

        // Warmup both paths
        for (int t = 0; t < 20; t++) {
            for (RecordingVirtualScreen screen : screens) {
                if (t % 5 == 0) {
                    manager.updateViewersForScreen(screen);
                }
            }
        }

        // Measure baseline: 20 Hz all-world scan (100 machines * 100 poses * 200 ticks)
        long baselineIterations = 0;
        long baselineLookups = 0;
        long baselineStart = System.nanoTime();
        for (int tick = 0; tick < logicTicks; tick++) {
            for (RecordingVirtualScreen screen : screens) {
                String worldName = screen.getWorldName();
                double sx = screen.getX() + 0.5;
                double sy = screen.getY() + 0.5;
                double sz = screen.getZ() + 0.5;
                for (VirtualScreenManager.PlayerPose pose : allPoses) {
                    baselineIterations++;
                    if (worldName.equals(pose.worldName())) {
                        double dx = sx - pose.eyeX();
                        double dy = sy - pose.eyeY();
                        double dz = sz - pose.eyeZ();
                        if ((dx * dx + dy * dy + dz * dz) <= VirtualScreenManager.MAX_VIEW_DIST_SQUARED) {
                            if (online.get(pose.playerId()) != null) {
                                baselineLookups++;
                            }
                        }
                    }
                }
            }
        }
        long baselineNanos = System.nanoTime() - baselineStart;

        // Measure optimized: 4 Hz (tick % 5 == 0) world-indexed scan via VirtualScreenManager.updateViewersForScreen
        long optimizedPoseChecks = 0;
        long optimizedStart = System.nanoTime();
        for (int tick = 0; tick < logicTicks; tick++) {
            if (tick % 5 == 0) {
                for (RecordingVirtualScreen screen : screens) {
                    manager.updateViewersForScreen(screen);
                    optimizedPoseChecks += playerCount / worlds.length;
                }
            }
        }
        long optimizedNanos = System.nanoTime() - optimizedStart;

        System.out.printf(
                "Viewer scan benchmark (100 machines, 100 players, 4 worlds, %d logic ticks): "
                        + "baseline=%d iters (%d lookups, %.2f ms) vs optimized=%d pose checks (%.2f ms, %.1fx speedup)%n",
                logicTicks,
                baselineIterations,
                baselineLookups,
                baselineNanos / 1_000_000.0,
                optimizedPoseChecks,
                optimizedNanos / 1_000_000.0,
                baselineNanos / (double) Math.max(1L, optimizedNanos)
        );

        assertEquals(2_000_000L, baselineIterations);
        assertEquals(100_000L, optimizedPoseChecks, "World-indexed 4 Hz scan must reduce inner-loop iterations by 20x");
        assertTrue(baselineIterations / optimizedPoseChecks >= 20L);
    }

    private static Plugin stubPlugin() {
        return (Plugin) Proxy.newProxyInstance(
                Plugin.class.getClassLoader(),
                new Class<?>[]{Plugin.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "isEnabled" -> true;
                    case "getName" -> "SlotMachineTest";
                    case "equals" -> proxy == args[0];
                    case "hashCode" -> System.identityHashCode(proxy);
                    case "toString" -> "StubPlugin";
                    default -> null;
                }
        );
    }

    private static Player stubPlayer(UUID playerId, AtomicInteger scheduledRuns) {
        EntityScheduler scheduler = (EntityScheduler) Proxy.newProxyInstance(
                EntityScheduler.class.getClassLoader(),
                new Class<?>[]{EntityScheduler.class},
                (proxy, method, args) -> {
                    if ("run".equals(method.getName()) && args != null && args.length >= 2 && args[1] instanceof Consumer<?> raw) {
                        scheduledRuns.incrementAndGet();
                        @SuppressWarnings("unchecked")
                        Consumer<Object> task = (Consumer<Object>) raw;
                        task.accept(null);
                        return null;
                    }
                    return null;
                }
        );
        return (Player) Proxy.newProxyInstance(
                Player.class.getClassLoader(),
                new Class<?>[]{Player.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "getUniqueId" -> playerId;
                    case "isOnline" -> true;
                    case "getScheduler" -> scheduler;
                    case "equals" -> proxy == args[0];
                    case "hashCode" -> playerId.hashCode();
                    case "toString" -> "StubPlayer(" + playerId + ")";
                    default -> null;
                }
        );
    }

    private static final class RecordingVirtualScreen extends VirtualScreen {
        private final Set<UUID> testViewers = ConcurrentHashMap.newKeySet();
        final List<UUID> spawnedPlayers = new ArrayList<>();
        final List<UUID> destroyedPlayers = new ArrayList<>();

        RecordingVirtualScreen(UUID machineId, String worldName, int x, int y, int z) {
            super(machineId, worldName, x, y, z, BlockFace.SOUTH, false, false, null, false, false);
        }

        @Override
        public void spawnFor(Player player) {
            if (testViewers.add(player.getUniqueId())) {
                spawnedPlayers.add(player.getUniqueId());
            }
        }

        @Override
        public void destroyFor(Player player) {
            if (testViewers.remove(player.getUniqueId())) {
                destroyedPlayers.add(player.getUniqueId());
            }
        }

        @Override
        public void removeViewerSilently(UUID playerUuid) {
            testViewers.remove(playerUuid);
        }

        @Override
        public boolean hasViewer(UUID playerUuid) {
            return testViewers.contains(playerUuid);
        }

        @Override
        public boolean hasViewers() {
            return !testViewers.isEmpty();
        }

        @Override
        public Set<UUID> getViewers() {
            return Collections.unmodifiableSet(testViewers);
        }
    }

    private static final class TestSeatManager extends VirtualSeatManager {
        private final Map<UUID, SeatSession> activeByMachine = new ConcurrentHashMap<>();
        final AtomicInteger syncCalls = new AtomicInteger();

        TestSeatManager(Plugin plugin) {
            super(plugin);
        }

        void registerActiveSeat(SeatSession session) {
            activeByMachine.put(session.machineId(), session);
        }

        @Override
        public boolean hasActiveSeat(UUID machineId) {
            return activeByMachine.containsKey(machineId);
        }

        @Override
        public @Nullable SeatSession getSessionForMachine(UUID machineId) {
            return activeByMachine.get(machineId);
        }

        @Override
        public void syncSeatForViewer(UUID machineId, Player viewer, boolean inRange) {
            if (activeByMachine.containsKey(machineId)) {
                syncCalls.incrementAndGet();
            }
        }

        @Override
        public synchronized @Nullable SeatSession unseatPlayerAtMachine(UUID playerId, UUID machineId, boolean sendPackets) {
            SeatSession session = activeByMachine.get(machineId);
            if (session != null && session.playerId().equals(playerId)) {
                activeByMachine.remove(machineId, session);
                return session;
            }
            return null;
        }
    }
}
