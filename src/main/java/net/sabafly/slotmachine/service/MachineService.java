// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 ikafly144
package net.sabafly.slotmachine.service;

import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.sound.Sound;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.milkbowl.vault.economy.EconomyResponse;
import net.sabafly.slotmachine.Permissions;
import net.sabafly.slotmachine.config.MessageService;
import net.sabafly.slotmachine.config.PluginConfig;
import net.sabafly.slotmachine.database.MachineRepository;
import net.sabafly.slotmachine.packet.RenderScratch;
import net.sabafly.slotmachine.packet.VirtualScreen;
import net.sabafly.slotmachine.packet.VirtualScreenManager;
import net.sabafly.slotmachine.packet.VirtualSeatManager;
import net.sabafly.slotmachine.slot.CashoutResult;
import net.sabafly.slotmachine.slot.DataCounterRenderer;
import net.sabafly.slotmachine.slot.MachineContext;
import net.sabafly.slotmachine.slot.MachineRecord;
import net.sabafly.slotmachine.slot.MachineSnapshot;
import net.sabafly.slotmachine.slot.SlotMachineEngine;
import net.sabafly.slotmachine.slot.SlotMachineRegistry;
import net.sabafly.slotmachine.slot.SlotMachineType;
import net.sabafly.slotmachine.slot.SlotStatus;
import net.sabafly.slotmachine.sound.SlotSound;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.BooleanSupplier;

public class MachineService {
    public static class ManagedMachine {
        private final UUID id;
        private final SlotMachineType type;
        private final SlotMachineEngine engine;
        private final VirtualScreen screen;
        private final Object dbLock = new Object();
        private final AtomicLong stateRevision = new AtomicLong(0L);
        private volatile long lastSavedRevision = 0L;
        private final AtomicLong lastActiveMs = new AtomicLong(System.currentTimeMillis());
        private volatile int lastClickX = -1;
        private volatile int lastClickY = -1;
        private record PendingBgm(SlotSound loopSound, int barDelayTicks, BooleanSupplier shouldContinue, @Nullable SlotSound endSound) {}
        private final Object bgmLock = new Object();
        private volatile boolean bgmActive = false;
        private volatile @Nullable SlotSound activeBgmSound = null;
        private volatile @Nullable PendingBgm pendingBgm = null;
        private volatile @Nullable VirtualScreen topScreen;
        private volatile boolean tallMode = false;
        private volatile int chartPage = 0;
        private volatile boolean chartExpanded = false;
        private volatile boolean destroyed = false;
        private volatile boolean unloaded = false;
        private boolean hasMainRenderFingerprint = false;
        private long lastMainRenderFingerprint = 0L;
        private boolean hasTopRenderFingerprint = false;
        private long lastTopRenderFingerprint = 0L;

        public ManagedMachine(UUID id, SlotMachineType type, SlotMachineEngine engine, VirtualScreen screen) {
            this.id = id;
            this.type = type;
            this.engine = engine;
            this.screen = screen;
        }

        public UUID id() {
            return id;
        }

        public SlotMachineType type() {
            return type;
        }

        public SlotMachineEngine engine() {
            return engine;
        }

        public VirtualScreen screen() {
            return screen;
        }

        public @Nullable VirtualScreen topScreen() {
            return topScreen;
        }

        public void setTopScreen(@Nullable VirtualScreen topScreen) {
            this.topScreen = topScreen;
            this.hasTopRenderFingerprint = false;
        }

        public boolean isTopScreen(VirtualScreen candidate) {
            return candidate != null && candidate == topScreen;
        }

        public boolean isTallMode() {
            return tallMode;
        }

        public void setTallMode(boolean tallMode) {
            this.tallMode = tallMode;
        }

        public int chartPage() {
            return chartPage;
        }

        public void nextChartPage() {
            int pages = Math.max(1, engine.getDataCounterPageCount());
            this.chartPage = (this.chartPage + 1) % pages;
        }

        public boolean isChartExpanded() {
            return chartExpanded;
        }

        public void setChartExpanded(boolean chartExpanded) {
            this.chartExpanded = chartExpanded;
        }

        public void markActive(int px, int py) {
            this.lastClickX = px;
            this.lastClickY = py;
            this.lastActiveMs.set(System.currentTimeMillis());
        }

        public void touchActive() {
            this.lastActiveMs.set(System.currentTimeMillis());
        }

        public long markDirty() {
            return stateRevision.incrementAndGet();
        }

        public long stateRevision() {
            return stateRevision.get();
        }

        public long lastSavedRevision() {
            return lastSavedRevision;
        }

        public boolean isDirty() {
            return stateRevision.get() > lastSavedRevision;
        }

        public void markSaved(long savedRevision) {
            synchronized (dbLock) {
                if (savedRevision > lastSavedRevision) {
                    lastSavedRevision = savedRevision;
                }
            }
        }

        public MachineRecord toRecord() {
            MachineSnapshot snap = engine.snapshot();
            return new MachineRecord(
                    id,
                    screen.getWorldName(),
                    screen.getX(),
                    screen.getY(),
                    screen.getZ(),
                    screen.getFacing().name(),
                    screen.isVisible(),
                    screen.isGlowing(),
                    type.id(),
                    snap.settingId(),
                    snap.coin(),
                    snap.tray(),
                    snap.payOut(),
                    snap.gameCount(),
                    snap.stateJson(),
                    snap.stats(),
                    tallMode
            );
        }
    }

    private final Plugin plugin;
    private final PluginConfig config;
    private final MessageService messages;
    private final MachineRepository repository;
    private final VirtualScreenManager screenManager;
    private final MedalService medalService;
    private final BallService ballService;
    private final TicketService ticketService;
    private final EconomyService economy;
    private final AdminItemService adminItemService;
    private final SlotMachineRegistry registry;
    private final DataCounterRenderer dataCounterRenderer = new DataCounterRenderer();

    public record MachineListEntry(MachineRecord record, boolean loaded) {}

    private final Map<UUID, ManagedMachine> machines = new ConcurrentHashMap<>();
    private final Map<MachineRepository.ChunkCoord, Set<UUID>> machinesByChunk = new ConcurrentHashMap<>();
    private final Map<String, Set<Long>> occupiedChunks = new ConcurrentHashMap<>();
    private final Set<MachineRepository.ChunkCoord> loadedChunks = ConcurrentHashMap.newKeySet();
    private final Map<MachineRepository.ChunkCoord, CompletableFuture<Void>> chunkIoChains = new ConcurrentHashMap<>();
    private final Map<UUID, MachineRecord> failedUnloadSaves = new ConcurrentHashMap<>();
    private final ExecutorService dbExecutor = Executors.newSingleThreadExecutor(r -> {
        Thread thread = new Thread(r, "SlotMachine-ChunkIO");
        thread.setDaemon(true);
        return thread;
    });
    private volatile boolean stopping = false;
    private final Object lifecycleLock = new Object();
    private final Object createLock = new Object();
    private final AtomicLong tickCounter = new AtomicLong(0);
    private ScheduledTask tickTask;
    private ScheduledTask saveTask;
    private BiConsumer<Player, ManagedMachine> adminInspectHandler;
    private volatile @Nullable Consumer<Player> prizeMenuOpener;
    private volatile @Nullable Consumer<Player> exchangeMenuOpener;

    public MachineService(
            Plugin plugin,
            PluginConfig config,
            MessageService messages,
            MachineRepository repository,
            VirtualScreenManager screenManager,
            MedalService medalService,
            BallService ballService,
            TicketService ticketService,
            EconomyService economy,
            AdminItemService adminItemService,
            SlotMachineRegistry registry
    ) {
        this.plugin = plugin;
        this.config = config;
        this.messages = messages;
        this.repository = repository;
        this.screenManager = screenManager;
        this.medalService = medalService;
        this.ballService = ballService;
        this.ticketService = ticketService;
        this.economy = economy;
        this.adminItemService = adminItemService;
        this.registry = registry;
    }

    public void setAdminInspectHandler(BiConsumer<Player, ManagedMachine> handler) {
        this.adminInspectHandler = handler;
    }

    public void setPrizeMenuOpener(@Nullable Consumer<Player> prizeMenuOpener) {
        this.prizeMenuOpener = prizeMenuOpener;
    }

    public void setExchangeMenuOpener(@Nullable Consumer<Player> exchangeMenuOpener) {
        this.exchangeMenuOpener = exchangeMenuOpener;
    }

    public SlotMachineRegistry getRegistry() {
        return registry;
    }

    void registerMachineForTest(ManagedMachine machine) {
        machines.put(machine.id(), machine);
    }

    public void start() {
        stopping = false;
        screenManager.setSeatInputHandler(this::handleSeatInput);
        loadOccupiedChunkIndex();
        loadInitiallyLoadedChunks();
        screenManager.refreshPlayerPoses();
        this.tickTask = Bukkit.getAsyncScheduler().runAtFixedRate(
                plugin,
                task -> tickAll(),
                25L,
                25L,
                TimeUnit.MILLISECONDS
        );
        this.saveTask = Bukkit.getAsyncScheduler().runAtFixedRate(
                plugin,
                task -> saveAll(),
                60L,
                60L,
                TimeUnit.SECONDS
        );
    }

    public void stop() {
        stopping = true;
        screenManager.setSeatInputHandler(null);
        if (tickTask != null) tickTask.cancel();
        if (saveTask != null) saveTask.cancel();

        // Wait for all chained chunk I/O tasks (including dependent thenRunAsync saves) BEFORE shutting down dbExecutor
        drainChunkIoChains(5, TimeUnit.SECONDS);
        dbExecutor.shutdown();
        try {
            if (!dbExecutor.awaitTermination(5, TimeUnit.SECONDS)) {
                dbExecutor.shutdownNow();
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            dbExecutor.shutdownNow();
        }
        saveAll();
        synchronized (lifecycleLock) {
            machines.clear();
            machinesByChunk.clear();
            loadedChunks.clear();
            occupiedChunks.clear();
            chunkIoChains.clear();
            failedUnloadSaves.clear();
        }
    }

    private void drainChunkIoChains(long timeout, TimeUnit unit) {
        long deadlineNanos = System.nanoTime() + unit.toNanos(timeout);
        while (!chunkIoChains.isEmpty()) {
            long remainingNanos = deadlineNanos - System.nanoTime();
            if (remainingNanos <= 0) {
                break;
            }
            List<CompletableFuture<Void>> snapshot = new ArrayList<>(chunkIoChains.values());
            if (snapshot.isEmpty()) {
                break;
            }
            try {
                CompletableFuture.allOf(snapshot.toArray(new CompletableFuture[0]))
                        .get(remainingNanos, TimeUnit.NANOSECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            } catch (Exception e) {
                plugin.getLogger().log(Level.WARNING, "Error while draining pending chunk I/O chains", e);
                break;
            }
        }
    }

    void loadOccupiedChunkIndex() {
        occupiedChunks.clear();
        List<MachineRepository.ChunkCoord> coords = repository.findOccupiedChunks();
        for (MachineRepository.ChunkCoord coord : coords) {
            markChunkOccupied(coord.worldName(), coord.chunkX(), coord.chunkZ());
        }
        plugin.getLogger().info("Indexed " + coords.size() + " chunk(s) containing slot machines.");
    }

    private void loadInitiallyLoadedChunks() {
        loadInitiallyLoadedChunks(Bukkit.getWorlds());
    }

    void loadInitiallyLoadedChunks(Collection<World> worlds) {
        List<MachineRepository.ChunkCoord> targetChunks = new ArrayList<>();
        for (World world : worlds) {
            String worldName = world.getName();
            Set<Long> worldOccupied = occupiedChunks.get(worldName);
            if (worldOccupied == null || worldOccupied.isEmpty()) {
                continue;
            }
            for (Chunk chunk : world.getLoadedChunks()) {
                int cx = chunk.getX();
                int cz = chunk.getZ();
                if (!worldOccupied.contains(MachineRepository.ChunkCoord.pack(cx, cz))) {
                    continue;
                }
                MachineRepository.ChunkCoord coord = new MachineRepository.ChunkCoord(worldName, cx, cz);
                loadedChunks.add(coord);
                targetChunks.add(coord);
            }
        }
        int loadedCount = 0;
        if (!targetChunks.isEmpty()) {
            List<MachineRecord> records = repository.findByChunks(targetChunks);
            for (MachineRecord rec : records) {
                MachineRepository.ChunkCoord coord = new MachineRepository.ChunkCoord(
                        rec.worldName(),
                        rec.x() >> 4,
                        rec.z() >> 4
                );
                if (activateMachineRecord(rec, coord)) {
                    loadedCount++;
                }
            }
        }
        plugin.getLogger().info("Loaded " + loadedCount + " slot machine(s) in currently loaded chunks.");
    }

    private boolean isOccupiedChunk(String worldName, int chunkX, int chunkZ) {
        Set<Long> chunks = occupiedChunks.get(worldName);
        return chunks != null && chunks.contains(MachineRepository.ChunkCoord.pack(chunkX, chunkZ));
    }

    private void markChunkOccupied(String worldName, int chunkX, int chunkZ) {
        occupiedChunks
                .computeIfAbsent(worldName, k -> ConcurrentHashMap.newKeySet())
                .add(MachineRepository.ChunkCoord.pack(chunkX, chunkZ));
    }

    private void unmarkChunkOccupied(String worldName, int chunkX, int chunkZ) {
        Set<Long> chunks = occupiedChunks.get(worldName);
        if (chunks != null) {
            chunks.remove(MachineRepository.ChunkCoord.pack(chunkX, chunkZ));
        }
    }

    private CompletableFuture<Void> enqueueChunkIo(MachineRepository.ChunkCoord coord, Runnable task) {
        if (dbExecutor.isShutdown()) {
            return CompletableFuture.completedFuture(null);
        }
        return chunkIoChains.compute(coord, (key, existing) -> {
            CompletableFuture<Void> base = (existing != null && !existing.isDone())
                    ? existing
                    : CompletableFuture.completedFuture(null);
            CompletableFuture<Void> next = base.thenRunAsync(() -> {
                try {
                    task.run();
                } catch (Exception e) {
                    plugin.getLogger().log(Level.WARNING, "Chunk I/O failed for " + coord, e);
                }
            }, dbExecutor);
            next.whenComplete((v, ex) -> chunkIoChains.remove(coord, next));
            return next;
        });
    }

    private boolean activateMachineRecord(MachineRecord rec, MachineRepository.ChunkCoord coord) {
        SlotMachineType type = registry.get(rec.machineType());
        if (type == null) {
            plugin.getLogger().warning("Unknown slot machine type '" + rec.machineType().asString()
                    + "' for machine " + rec.id() + "; skipping.");
            return false;
        }
        SlotMachineEngine engine = type.createEngine(
                rec.settingId(),
                rec.coin(),
                rec.tray(),
                rec.payOut(),
                rec.gameCount(),
                rec.stateJson(),
                rec.stats()
        );
        VirtualScreen screen = new VirtualScreen(
                rec.id(),
                rec.worldName(),
                rec.x(),
                rec.y(),
                rec.z(),
                BlockFace.valueOf(rec.facing()),
                rec.frameVisible(),
                rec.frameGlowing() || type.glowingFrame(),
                count -> formatTrayCount(engine, count),
                engine.useCompactTray(),
                engine.showTray()
        );
        if (engine.showTray()) {
            screen.updateTray(engine.getTray());
        }
        screen.updateOverlay(engine.getOverlayLines(0L), engine.getOverlayItems(0L), engine.getOverlayMobs(0L));
        ManagedMachine managed = new ManagedMachine(rec.id(), type, engine, screen);
        VirtualScreen topScreen = null;
        if (rec.tallMode() && type.supportsTallMode()) {
            topScreen = createTopScreen(rec.id(), screen);
            managed.setTallMode(true);
            managed.setTopScreen(topScreen);
        }

        synchronized (lifecycleLock) {
            if (stopping || !loadedChunks.contains(coord) || machines.containsKey(rec.id())) {
                screen.release();
                if (topScreen != null) topScreen.release();
                return false;
            }
            machines.put(rec.id(), managed);
            machinesByChunk.computeIfAbsent(coord, k -> ConcurrentHashMap.newKeySet()).add(rec.id());
            screenManager.addScreen(screen);
            if (topScreen != null) {
                screenManager.addTopScreen(topScreen);
            }
        }
        engine.onLoad(createContext(managed, null));
        return true;
    }

    public void onChunkLoad(String worldName, int chunkX, int chunkZ) {
        if (stopping) {
            return;
        }
        MachineRepository.ChunkCoord coord = new MachineRepository.ChunkCoord(worldName, chunkX, chunkZ);
        synchronized (lifecycleLock) {
            loadedChunks.add(coord);
        }
        if (!isOccupiedChunk(worldName, chunkX, chunkZ)) {
            return;
        }
        enqueueChunkIo(coord, () -> {
            if (stopping || !loadedChunks.contains(coord)) {
                return;
            }
            List<MachineRecord> dbRecords = repository.findByChunk(worldName, chunkX, chunkZ);
            if (stopping || !loadedChunks.contains(coord)) {
                return;
            }
            // Prefer any fresher unsaved snapshot from failedUnloadSaves over stale DB rows
            Map<UUID, MachineRecord> merged = new LinkedHashMap<>();
            for (MachineRecord rec : dbRecords) {
                merged.put(rec.id(), rec);
            }
            for (MachineRecord unsaved : failedUnloadSaves.values()) {
                if (unsaved.worldName().equals(worldName)
                        && (unsaved.x() >> 4) == chunkX
                        && (unsaved.z() >> 4) == chunkZ) {
                    merged.put(unsaved.id(), unsaved);
                    try {
                        repository.save(unsaved);
                        failedUnloadSaves.remove(unsaved.id(), unsaved);
                    } catch (Exception e) {
                        plugin.getLogger().log(Level.WARNING, "Retry save on reload failed for machine " + unsaved.id(), e);
                    }
                }
            }
            if (merged.isEmpty()) {
                synchronized (lifecycleLock) {
                    Set<UUID> liveInChunk = machinesByChunk.get(coord);
                    if (liveInChunk == null || liveInChunk.isEmpty()) {
                        unmarkChunkOccupied(worldName, chunkX, chunkZ);
                    }
                }
                return;
            }
            for (MachineRecord rec : merged.values()) {
                if (stopping || !loadedChunks.contains(coord)) {
                    break;
                }
                activateMachineRecord(rec, coord);
            }
        });
    }

    public void onChunkUnload(String worldName, int chunkX, int chunkZ) {
        MachineRepository.ChunkCoord coord = new MachineRepository.ChunkCoord(worldName, chunkX, chunkZ);
        List<PendingUnloadSave> toSave = detachChunkMachinesForUnload(coord);
        if (toSave.isEmpty()) {
            return;
        }
        // Record unsaved snapshots immediately so no state is ever lost if shutdown or DB outage interrupts
        for (PendingUnloadSave item : toSave) {
            failedUnloadSaves.put(item.machine().id(), item.record());
        }
        if (stopping || dbExecutor.isShutdown()) {
            persistUnloadSaves(toSave);
            return;
        }
        enqueueChunkIo(coord, () -> persistUnloadSaves(toSave));
    }

    private void persistUnloadSaves(List<PendingUnloadSave> toSave) {
        for (PendingUnloadSave item : toSave) {
            try {
                synchronized (item.machine().dbLock) {
                    if (item.machine().destroyed) {
                        failedUnloadSaves.remove(item.machine().id(), item.record());
                        continue;
                    }
                    repository.save(item.record());
                    failedUnloadSaves.remove(item.machine().id(), item.record());
                }
            } catch (Exception e) {
                // Keep snapshot in failedUnloadSaves for retry on next saveAll() / reload / shutdown
                plugin.getLogger().log(Level.WARNING, "Failed to save unloaded machine " + item.machine().id() + "; retaining snapshot for retry", e);
            }
        }
    }

    public void onWorldUnload(String worldName) {
        List<MachineRepository.ChunkCoord> coords = new ArrayList<>();
        synchronized (lifecycleLock) {
            for (MachineRepository.ChunkCoord coord : loadedChunks) {
                if (coord.worldName().equals(worldName)) {
                    coords.add(coord);
                }
            }
            for (MachineRepository.ChunkCoord coord : machinesByChunk.keySet()) {
                if (coord.worldName().equals(worldName) && !coords.contains(coord)) {
                    coords.add(coord);
                }
            }
        }
        for (MachineRepository.ChunkCoord coord : coords) {
            onChunkUnload(coord.worldName(), coord.chunkX(), coord.chunkZ());
        }
    }

    private record PendingUnloadSave(ManagedMachine machine, MachineRecord record) {}

    private List<PendingUnloadSave> detachChunkMachinesForUnload(MachineRepository.ChunkCoord coord) {
        synchronized (lifecycleLock) {
            loadedChunks.remove(coord);
            Set<UUID> ids = machinesByChunk.remove(coord);
            if (ids == null || ids.isEmpty()) {
                return Collections.emptyList();
            }
            List<PendingUnloadSave> toSave = new ArrayList<>(ids.size());
            for (UUID id : ids) {
                ManagedMachine target = machines.get(id);
                if (target == null) {
                    continue;
                }
                MachineRecord snapshot;
                synchronized (target.dbLock) {
                    ManagedMachine removed = machines.remove(id);
                    if (removed == null) {
                        continue;
                    }
                    removed.unloaded = true;
                    removed.bgmActive = false;
                    removed.engine().onSeatChanged(false);
                    snapshot = removed.destroyed ? null : removed.toRecord();
                }
                screenManager.removeScreen(id);
                if (snapshot != null) {
                    toSave.add(new PendingUnloadSave(target, snapshot));
                }
            }
            return toSave;
        }
    }

    private record DirtyMachineSnapshot(ManagedMachine machine, long revision, MachineRecord record) {}

    private record RetryUnloadSnapshot(UUID id, MachineRecord record) {}

    void putFailedUnloadSaveForTest(UUID id, MachineRecord record) {
        failedUnloadSaves.put(id, record);
    }

    boolean hasFailedUnloadSaveForTest(UUID id) {
        return failedUnloadSaves.containsKey(id);
    }

    public void saveAll() {
        List<DirtyMachineSnapshot> dirtySnapshots = new ArrayList<>();
        for (ManagedMachine machine : machines.values()) {
            try {
                if (!machine.isDirty()) {
                    continue;
                }
                synchronized (machine.dbLock) {
                    if (machine.destroyed || machine.unloaded || !machines.containsKey(machine.id())) {
                        continue;
                    }
                    long revision = machine.stateRevision();
                    if (revision <= machine.lastSavedRevision()) {
                        continue;
                    }
                    dirtySnapshots.add(new DirtyMachineSnapshot(machine, revision, machine.toRecord()));
                }
            } catch (Exception e) {
                plugin.getLogger().log(Level.WARNING, "Failed to snapshot machine " + machine.id(), e);
            }
        }

        List<RetryUnloadSnapshot> retrySnapshots = new ArrayList<>();
        for (var entry : failedUnloadSaves.entrySet()) {
            retrySnapshots.add(new RetryUnloadSnapshot(entry.getKey(), entry.getValue()));
        }

        if (dirtySnapshots.isEmpty() && retrySnapshots.isEmpty()) {
            return;
        }

        List<MachineRecord> batchRecords = new ArrayList<>(retrySnapshots.size() + dirtySnapshots.size());
        for (RetryUnloadSnapshot retry : retrySnapshots) {
            batchRecords.add(retry.record());
        }
        for (DirtyMachineSnapshot snap : dirtySnapshots) {
            batchRecords.add(snap.record());
        }

        try {
            repository.saveAll(batchRecords);
            for (DirtyMachineSnapshot snap : dirtySnapshots) {
                snap.machine().markSaved(snap.revision());
            }
            for (RetryUnloadSnapshot retry : retrySnapshots) {
                failedUnloadSaves.remove(retry.id(), retry.record());
            }
        } catch (Exception batchEx) {
            plugin.getLogger().log(Level.WARNING, "Batch save of " + batchRecords.size() + " machine(s) failed; falling back to single-row saves", batchEx);
            for (RetryUnloadSnapshot retry : retrySnapshots) {
                try {
                    repository.save(retry.record());
                    failedUnloadSaves.remove(retry.id(), retry.record());
                } catch (Exception e) {
                    plugin.getLogger().log(Level.WARNING, "Failed to retry save for unloaded machine " + retry.id(), e);
                }
            }
            for (DirtyMachineSnapshot snap : dirtySnapshots) {
                try {
                    repository.save(snap.record());
                    snap.machine().markSaved(snap.revision());
                } catch (Exception e) {
                    plugin.getLogger().log(Level.WARNING, "Failed to save machine " + snap.machine().id(), e);
                }
            }
        }
    }

    public @Nullable ManagedMachine createAt(
            String worldName,
            int x,
            int y,
            int z,
            BlockFace facing,
            Key typeId
    ) {
        SlotMachineType type = registry.get(typeId);
        if (type == null) {
            return null;
        }
        synchronized (createLock) {
            for (ManagedMachine existing : machines.values()) {
                VirtualScreen s = existing.screen();
                if (!existing.destroyed
                        && s.getWorldName().equals(worldName)
                        && s.getX() == x
                        && s.getZ() == z
                        && (s.getY() == y || (existing.isTallMode() && s.getY() + 1 == y))) {
                    return null;
                }
            }
            if (isOccupiedChunk(worldName, x >> 4, z >> 4) && repository.existsOccupying(worldName, x, y, z)) {
                return null;
            }
            UUID id = UUID.randomUUID();
            SlotMachineEngine engine = type.createNewEngine();
            VirtualScreen screen = new VirtualScreen(
                    id,
                    worldName,
                    x,
                    y,
                    z,
                    facing,
                    false,
                    type.glowingFrame(),
                    count -> formatTrayCount(engine, count),
                    engine.useCompactTray(),
                    engine.showTray()
            );
            screen.updateOverlay(engine.getOverlayLines(0L), engine.getOverlayItems(0L), engine.getOverlayMobs(0L));
            ManagedMachine managed = new ManagedMachine(id, type, engine, screen);
            managed.markDirty();
            MachineRepository.ChunkCoord coord = new MachineRepository.ChunkCoord(worldName, x >> 4, z >> 4);
            synchronized (lifecycleLock) {
                loadedChunks.add(coord);
                markChunkOccupied(worldName, coord.chunkX(), coord.chunkZ());
                machines.put(id, managed);
                machinesByChunk.computeIfAbsent(coord, k -> ConcurrentHashMap.newKeySet()).add(id);
                screenManager.addScreen(screen);
            }
            enqueueChunkIo(coord, () -> {
                synchronized (managed.dbLock) {
                    if (!managed.destroyed) {
                        long revision = managed.stateRevision();
                        repository.save(managed.toRecord());
                        managed.markSaved(revision);
                        markChunkOccupied(worldName, coord.chunkX(), coord.chunkZ());
                    }
                }
            });
            return managed;
        }
    }

    public enum TallModeToggleResult {
        ENABLED,
        DISABLED,
        UNSUPPORTED,
        BLOCKED_SPACE,
        NOT_FOUND
    }

    private VirtualScreen createTopScreen(UUID id, VirtualScreen baseScreen) {
        return new VirtualScreen(
                id,
                baseScreen.getWorldName(),
                baseScreen.getX(),
                baseScreen.getY() + 1,
                baseScreen.getZ(),
                baseScreen.getFacing(),
                baseScreen.isVisible(),
                baseScreen.isGlowing(),
                count -> Component.empty(),
                false,
                false
        );
    }

    public TallModeToggleResult toggleTallMode(UUID id) {
        ManagedMachine machine = machines.get(id);
        if (machine == null || machine.destroyed || machine.unloaded) {
            return TallModeToggleResult.NOT_FOUND;
        }
        if (!machine.type().supportsTallMode()) {
            return TallModeToggleResult.UNSUPPORTED;
        }
        VirtualScreen base = machine.screen();
        String worldName = base.getWorldName();
        int x = base.getX();
        int topY = base.getY() + 1;
        int z = base.getZ();
        MachineRepository.ChunkCoord coord = new MachineRepository.ChunkCoord(worldName, base.getChunkX(), base.getChunkZ());

        TallModeToggleResult result;
        synchronized (createLock) {
            if (machine.destroyed || machine.unloaded) {
                return TallModeToggleResult.NOT_FOUND;
            }
            if (machine.isTallMode()) {
                synchronized (lifecycleLock) {
                    machine.setTallMode(false);
                    machine.setTopScreen(null);
                    machine.markDirty();
                    screenManager.removeTopScreen(id);
                }
                result = TallModeToggleResult.DISABLED;
            } else {
                // Check no other machine occupies (x, topY, z)
                for (ManagedMachine existing : machines.values()) {
                    VirtualScreen s = existing.screen();
                    if (!existing.destroyed && s.getWorldName().equals(worldName)
                            && s.getX() == x && s.getY() == topY && s.getZ() == z) {
                        return TallModeToggleResult.BLOCKED_SPACE;
                    }
                }
                if (isOccupiedChunk(worldName, x >> 4, z >> 4) && repository.existsAt(worldName, x, topY, z)) {
                    return TallModeToggleResult.BLOCKED_SPACE;
                }
                org.bukkit.World world = org.bukkit.Bukkit.getWorld(worldName);
                if (world != null && world.getBlockAt(x, topY, z).getType().isSolid()) {
                    return TallModeToggleResult.BLOCKED_SPACE;
                }

                VirtualScreen top = createTopScreen(id, base);
                synchronized (lifecycleLock) {
                    if (machine.destroyed || machine.unloaded) {
                        top.release();
                        return TallModeToggleResult.NOT_FOUND;
                    }
                    machine.setTallMode(true);
                    machine.setTopScreen(top);
                    machine.markDirty();
                    screenManager.addTopScreen(top);
                }
                result = TallModeToggleResult.ENABLED;
            }
        }
        enqueueChunkIo(coord, () -> {
            synchronized (machine.dbLock) {
                if (!machine.destroyed) {
                    long revision = machine.stateRevision();
                    repository.save(machine.toRecord());
                    machine.markSaved(revision);
                }
            }
        });
        return result;
    }

    private Component formatTrayCount(SlotMachineEngine engine, long trayCoins) {
        return messages.get(engine.trayCountMessageKey(), Placeholder.unparsed("count", String.valueOf(trayCoins)));
    }

    public boolean destroyMachine(UUID id) {
        ManagedMachine removed;
        MachineRepository.ChunkCoord coord;
        synchronized (lifecycleLock) {
            removed = machines.get(id);
            if (removed == null) {
                return false;
            }
            synchronized (removed.dbLock) {
                if (machines.remove(id) == null) {
                    return false;
                }
                removed.destroyed = true;
                removed.bgmActive = false;
                removed.engine().onSeatChanged(false);
            }
            failedUnloadSaves.remove(id);
            coord = new MachineRepository.ChunkCoord(
                    removed.screen().getWorldName(),
                    removed.screen().getChunkX(),
                    removed.screen().getChunkZ()
            );
            Set<UUID> chunkIds = machinesByChunk.get(coord);
            if (chunkIds != null) {
                chunkIds.remove(id);
                if (chunkIds.isEmpty()) {
                    machinesByChunk.remove(coord, chunkIds);
                }
            }
            screenManager.removeScreen(id);
        }
        enqueueChunkIo(coord, () -> {
            synchronized (removed.dbLock) {
                repository.deleteById(id);
            }
            synchronized (lifecycleLock) {
                Set<UUID> liveInChunk = machinesByChunk.get(coord);
                if ((liveInChunk == null || liveInChunk.isEmpty())
                        && repository.findByChunk(coord.worldName(), coord.chunkX(), coord.chunkZ()).isEmpty()) {
                    unmarkChunkOccupied(coord.worldName(), coord.chunkX(), coord.chunkZ());
                }
            }
        });
        return true;
    }

    /**
     * Removes a machine by UUID whether it is currently loaded in memory or only persisted in the database.
     * Serializes with pending chunk I/O and re-checks live state under lifecycleLock to prevent resurrection.
     */
    public CompletableFuture<Boolean> destroyMachineIncludingUnloaded(UUID id) {
        if (destroyMachine(id)) {
            return CompletableFuture.completedFuture(true);
        }
        if (stopping || dbExecutor.isShutdown()) {
            return CompletableFuture.failedFuture(new IllegalStateException("MachineService is stopping"));
        }
        return CompletableFuture.supplyAsync(() -> {
            MachineRecord pending = failedUnloadSaves.get(id);
            return pending != null ? java.util.Optional.of(pending) : repository.findById(id);
        }, dbExecutor).thenCompose(existing -> {
            if (existing.isEmpty()) {
                // Re-check if loaded concurrently before giving up
                return CompletableFuture.completedFuture(destroyMachine(id));
            }
            MachineRecord rec = existing.get();
            MachineRepository.ChunkCoord coord = new MachineRepository.ChunkCoord(rec.worldName(), rec.x() >> 4, rec.z() >> 4);
            CompletableFuture<Boolean> result = new CompletableFuture<>();
            enqueueChunkIo(coord, () -> {
                try {
                    boolean removedLive = false;
                    synchronized (lifecycleLock) {
                        ManagedMachine live = machines.get(id);
                        if (live != null) {
                            synchronized (live.dbLock) {
                                if (machines.remove(id) != null) {
                                    live.destroyed = true;
                                    live.bgmActive = false;
                                    live.engine().onSeatChanged(false);
                                    removedLive = true;
                                }
                            }
                            Set<UUID> chunkIds = machinesByChunk.get(coord);
                            if (chunkIds != null) {
                                chunkIds.remove(id);
                                if (chunkIds.isEmpty()) {
                                    machinesByChunk.remove(coord, chunkIds);
                                }
                            }
                            screenManager.removeScreen(id);
                        }
                        failedUnloadSaves.remove(id);
                    }
                    boolean deletedDb = repository.deleteById(id);
                    if (deletedDb || removedLive) {
                        synchronized (lifecycleLock) {
                            Set<UUID> liveInChunk = machinesByChunk.get(coord);
                            if ((liveInChunk == null || liveInChunk.isEmpty())
                                    && repository.findByChunk(coord.worldName(), coord.chunkX(), coord.chunkZ()).isEmpty()) {
                                unmarkChunkOccupied(coord.worldName(), coord.chunkX(), coord.chunkZ());
                            }
                        }
                    }
                    result.complete(deletedDb || removedLive);
                } catch (Exception e) {
                    result.completeExceptionally(e);
                }
            });
            return result;
        });
    }

    /**
     * Lists all machines from the database, merging live state for machines currently loaded in memory.
     */
    public CompletableFuture<List<MachineListEntry>> listAllMachinesAsync() {
        if (stopping || dbExecutor.isShutdown()) {
            return CompletableFuture.failedFuture(new IllegalStateException("MachineService is stopping"));
        }
        return CompletableFuture.supplyAsync(() -> {
            List<MachineRecord> dbRecords = repository.findAll();
            Map<UUID, MachineListEntry> merged = new LinkedHashMap<>();
            for (MachineRecord rec : dbRecords) {
                ManagedMachine loaded = machines.get(rec.id());
                if (loaded != null && !loaded.destroyed && !loaded.unloaded) {
                    merged.put(rec.id(), new MachineListEntry(loaded.toRecord(), true));
                } else {
                    MachineRecord unsaved = failedUnloadSaves.get(rec.id());
                    merged.put(rec.id(), new MachineListEntry(unsaved != null ? unsaved : rec, false));
                }
            }
            for (MachineRecord unsaved : failedUnloadSaves.values()) {
                merged.putIfAbsent(unsaved.id(), new MachineListEntry(unsaved, false));
            }
            // Include any newly created machines whose async insert hasn't flushed yet
            for (ManagedMachine loaded : machines.values()) {
                if (!loaded.destroyed && !loaded.unloaded && !merged.containsKey(loaded.id())) {
                    merged.put(loaded.id(), new MachineListEntry(loaded.toRecord(), true));
                }
            }
            return new ArrayList<>(merged.values());
        }, dbExecutor);
    }

    public @Nullable ManagedMachine getMachine(UUID id) {
        return machines.get(id);
    }

    public Collection<ManagedMachine> getAllMachines() {
        return Collections.unmodifiableCollection(machines.values());
    }

    private void tickAll() {
        long subTick = tickCounter.incrementAndGet();
        long now = System.currentTimeMillis();
        boolean isLogicTick = (subTick % 2) == 0;
        long tick = subTick / 2;

        if (!isLogicTick) {
            tickHighFrameRateSubFrame(tick, now);
            return;
        }

        if (tick % 5 == 1) {
            screenManager.refreshPlayerPoses();
        }

        RenderScratch scratch = RenderScratch.current();
        for (ManagedMachine machine : machines.values()) {
            if (machine.destroyed || machine.unloaded) {
                continue;
            }
            SlotMachineEngine engine = machine.engine();
            VirtualScreen screen = machine.screen();
            tickEngineAndTrackDirty(machine, tick, now);

            VirtualSeatManager.SeatSession seat = screenManager.getSeatManager().getSessionForMachine(machine.id());
            UUID seatedPlayerId = seat != null ? seat.playerId() : null;
            boolean recentlyActive = seatedPlayerId != null || (now - machine.lastActiveMs.get()) < 30_000L;

            VirtualScreen topScreen = machine.topScreen();
            if (tick % 5 == 0) {
                screenManager.updateViewersForScreen(screen);
                if (topScreen != null) {
                    screenManager.updateViewersForScreen(topScreen, false);
                }
            }

            if (screen.hasViewers()) {
                Set<UUID> viewingPlayers = screenManager.getViewingPlayers(screen, seatedPlayerId);
                boolean viewedByPlayer = !viewingPlayers.isEmpty();
                boolean fullRate = recentlyActive || viewedByPlayer;

                if (fullRate || tick % 20 == 0) {
                    screen.updateTray(engine.getTray());
                    screen.updateOverlay(engine.getOverlayLines(tick), engine.getOverlayItems(tick), engine.getOverlayMobs(tick));
                    renderMainScreenIfDirty(machine, tick, now, viewedByPlayer ? viewingPlayers : Collections.emptySet(), scratch);
                }
            }

            if (topScreen != null && topScreen.hasViewers()) {
                Set<UUID> topViewers = screenManager.getViewingPlayers(topScreen, seatedPlayerId);
                boolean topViewed = !topViewers.isEmpty();
                if (recentlyActive || topViewed || tick % 20 == 0) {
                    renderTopScreenIfDirty(machine, dataCounterRenderer, tick, topViewed ? topViewers : Collections.emptySet(), scratch);
                }
            }
        }
    }

    void tickEngineAndTrackDirty(ManagedMachine machine, long tick, long now) {
        SlotMachineEngine engine = machine.engine();
        SlotStatus statusBefore = engine.getStatus();
        int settingBefore = engine.getSettingId();
        long creditBefore = engine.getCredit();
        long trayBefore = engine.getTray();
        long payOutBefore = engine.getPayOut();
        long gameCountBefore = engine.getGameCount();
        long statsFpBefore = engine.getStatsFingerprint();

        engine.tick(tick, now, createContext(machine, null));

        SlotStatus statusAfter = engine.getStatus();
        long payOutAfter = engine.getPayOut();
        if (statusBefore != SlotStatus.IDLE
                || statusAfter != SlotStatus.IDLE
                || payOutBefore != 0L
                || payOutAfter != 0L
                || settingBefore != engine.getSettingId()
                || creditBefore != engine.getCredit()
                || trayBefore != engine.getTray()
                || payOutBefore != payOutAfter
                || gameCountBefore != engine.getGameCount()
                || statsFpBefore != engine.getStatsFingerprint()) {
            machine.markDirty();
        }
    }

    private void tickHighFrameRateSubFrame(long logicTick, long now) {
        RenderScratch scratch = RenderScratch.current();
        for (ManagedMachine machine : machines.values()) {
            if (machine.destroyed || machine.unloaded) {
                continue;
            }
            SlotMachineEngine engine = machine.engine();
            if (!engine.needsHighFrameRate()) {
                continue;
            }
            engine.subTick(now);

            VirtualScreen screen = machine.screen();
            if (!screen.hasViewers()) {
                continue;
            }
            VirtualSeatManager.SeatSession seat = screenManager.getSeatManager().getSessionForMachine(machine.id());
            UUID seatedPlayerId = seat != null ? seat.playerId() : null;
            Set<UUID> viewingPlayers = screenManager.getViewingPlayers(screen, seatedPlayerId);
            if (viewingPlayers.isEmpty()) {
                continue;
            }
            renderMainScreenIfDirty(machine, logicTick, now, viewingPlayers, scratch);
        }
    }

    /**
     * Renders the machine's main screen into {@code scratch} only when its visual-state fingerprint
     * has changed since the last render. When unchanged, flushes any stale viewers that are now looking.
     *
     * @return {@code true} if the renderer was invoked, {@code false} if skipped via dirty-gating.
     */
    public static boolean renderMainScreenIfDirty(
            ManagedMachine machine,
            long tick,
            long nowMs,
            Set<UUID> activeRecipients,
            RenderScratch scratch
    ) {
        SlotMachineEngine engine = machine.engine();
        VirtualScreen screen = machine.screen();
        if (engine.supportsRenderFingerprint()) {
            long fp = engine.computeRenderFingerprint(tick, nowMs, machine.lastClickX, machine.lastClickY);
            if (machine.hasMainRenderFingerprint && machine.lastMainRenderFingerprint == fp) {
                if (!activeRecipients.isEmpty() && screen.hasStaleViewers()) {
                    screen.syncStaleViewers(activeRecipients);
                }
                return false;
            }
            byte[] bytes = machine.type().renderer().renderInto(engine, tick, machine.lastClickX, machine.lastClickY, scratch);
            machine.lastMainRenderFingerprint = fp;
            machine.hasMainRenderFingerprint = true;
            screen.updateBytes(bytes, activeRecipients);
            return true;
        }
        byte[] bytes = machine.type().renderer().renderInto(engine, tick, machine.lastClickX, machine.lastClickY, scratch);
        screen.updateBytes(bytes, activeRecipients);
        return true;
    }

    /**
     * Renders the machine's upper data counter screen into {@code scratch} only when its visual-state
     * fingerprint has changed since the last render. When unchanged, flushes any stale viewers that are now looking.
     *
     * @return {@code true} if the renderer was invoked, {@code false} if skipped via dirty-gating.
     */
    public static boolean renderTopScreenIfDirty(
            ManagedMachine machine,
            DataCounterRenderer dataCounterRenderer,
            long tick,
            Set<UUID> activeRecipients,
            RenderScratch scratch
    ) {
        VirtualScreen topScreen = machine.topScreen();
        if (topScreen == null) {
            return false;
        }
        SlotMachineEngine engine = machine.engine();
        long topFp = dataCounterRenderer.computeFingerprint(
                machine.type(), engine, tick, machine.chartPage(), machine.isChartExpanded());
        if (machine.hasTopRenderFingerprint && machine.lastTopRenderFingerprint == topFp) {
            if (!activeRecipients.isEmpty() && topScreen.hasStaleViewers()) {
                topScreen.syncStaleViewers(activeRecipients);
            }
            return false;
        }
        byte[] topBytes = dataCounterRenderer.renderInto(
                machine.type(), engine, tick, machine.chartPage(), machine.isChartExpanded(), scratch);
        machine.lastTopRenderFingerprint = topFp;
        machine.hasTopRenderFingerprint = true;
        topScreen.updateBytes(topBytes, activeRecipients);
        return true;
    }

    public void handleSeatInput(Player player, UUID machineId, boolean forward, boolean backward, boolean left, boolean right, boolean jump, boolean shift) {
        ManagedMachine machine = machines.get(machineId);
        if (machine == null || machine.destroyed) return;

        machine.touchActive();
        if (shift) {
            machine.engine().onSeatChanged(false);
            player.playSound(Sound.sound(Key.key("ui.button.click"), Sound.Source.MASTER, 0.7f, 0.75f));
            return;
        }
        if (!player.hasPermission(Permissions.PLAY)) {
            return;
        }
        machine.engine().handleSeatInput(forward, backward, left, right, jump, System.currentTimeMillis(), createContext(machine, player));
        machine.markDirty();
    }

    public void handleClick(Player player, VirtualScreen screen, int px, int py, boolean isAttack) {
        ManagedMachine machine = machines.get(screen.getMachineId());
        if (machine == null || machine.destroyed) return;

        ItemStack mainHand = player.getInventory().getItemInMainHand();
        AdminItemService.AdminItemType adminItemType = adminItemService.getItemType(mainHand);
        if (!isAttack && adminItemType != null) {
            switch (adminItemType) {
                case ADMIN_WAND -> {
                    if (!player.hasPermission(AdminItemService.PERM_ADMIN_WAND)) {
                        player.sendMessage(messages.get(player, "command.no-permission"));
                        return;
                    }
                    if (adminInspectHandler != null) {
                        adminInspectHandler.accept(player, machine);
                    }
                }
                case SETTING_WAND -> {
                    if (!player.hasPermission(AdminItemService.PERM_SETTING_WAND)) {
                        player.sendMessage(messages.get(player, "command.no-permission"));
                        return;
                    }
                    if (player.isSneaking()) {
                        int nextMode = adminItemService.cycleSettingWand(mainHand, player.locale());
                        player.playSound(Sound.sound(Key.key("ui.button.click"), Sound.Source.MASTER, 1f, 1.2f));
                        player.sendMessage(messages.get(player, "slot.setting-wand-cycled",
                                Placeholder.unparsed("setting", adminItemService.formatSettingLabelForDisplay(nextMode, player.locale()))));
                        return;
                    }
                    int mode = adminItemService.getSettingWandValue(mainHand);
                    SlotMachineEngine engine = machine.engine();
                    if (mode == AdminItemService.SETTING_RANDOM) {
                        int maxSetting = Math.max(1, engine.getMaxSetting());
                        int rolled = ThreadLocalRandom.current().nextInt(1, maxSetting + 1);
                        int applied = engine.setSettingId(rolled);
                        machine.markDirty();
                        player.playSound(Sound.sound(Key.key("entity.experience_orb.pickup"), Sound.Source.MASTER, 1f, 1.2f));
                        player.sendMessage(messages.get(player, "slot.setting-random-applied",
                                Placeholder.unparsed("setting", String.valueOf(applied))));
                    } else {
                        int applied = engine.setSettingId(mode);
                        machine.markDirty();
                        player.playSound(Sound.sound(Key.key("ui.button.click"), Sound.Source.MASTER, 1f, 1.2f));
                        player.sendMessage(messages.get(player, "slot.setting-applied",
                                Placeholder.unparsed("setting", String.valueOf(applied))));
                    }
                }
                case PLACER -> {
                    // Prevent playing the machine while holding the machine placer
                }
            }
            return;
        }

        String requiredPerm = machine.engine().requiresPurchasePermissionOnly()
                ? Permissions.PURCHASE
                : Permissions.PLAY;
        if (!player.hasPermission(requiredPerm)) {
            if (machine.engine().requiresPurchasePermissionOnly()) {
                player.sendMessage(messages.get(player, "command.no-permission"));
            }
            return;
        }

        if (machine.isTopScreen(screen)) {
            if (!isAttack) {
                DataCounterRenderer.TopClickAction action =
                        DataCounterRenderer.resolveClick(machine.isChartExpanded(), py);
                switch (action) {
                    case EXPAND -> {
                        machine.setChartExpanded(true);
                        machine.touchActive();
                        player.playSound(Sound.sound(Key.key("ui.button.click"), Sound.Source.MASTER, 0.7f, 1.45f));
                    }
                    case COLLAPSE -> {
                        machine.setChartExpanded(false);
                        machine.touchActive();
                        player.playSound(Sound.sound(Key.key("ui.button.click"), Sound.Source.MASTER, 0.7f, 0.95f));
                    }
                    case NEXT_PAGE -> {
                        machine.nextChartPage();
                        machine.touchActive();
                        player.playSound(Sound.sound(Key.key("ui.button.click"), Sound.Source.MASTER, 0.7f, 1.3f));
                    }
                    case NONE -> {
                    }
                }
            }
            return;
        }

        SlotMachineEngine engine = machine.engine();
        if (engine.supportsSeating() && screenManager.getSeatManager().isOccupiedByOther(machine.id(), player.getUniqueId())) {
            return;
        }

        machine.markActive(px, py);
        if (engine.isDebug()) {
            player.sendPlainMessage("clicked: " + px + ", " + py + " status: " + engine.getStatus());
        }

        if (engine.supportsSeating() && !isAttack && !engine.isSeatedClickButton(px, py)) {
            if (!screenManager.getSeatManager().isSeatedAt(player.getUniqueId(), machine.id())) {
                VirtualSeatManager.SeatResult seatResult = screenManager.getSeatManager().seat(player, screen);
                if (seatResult.replacedSession() != null) {
                    ManagedMachine previous = machines.get(seatResult.replacedSession().machineId());
                    if (previous != null) {
                        previous.engine().onSeatChanged(false);
                    }
                }
                if (seatResult.seated()) {
                    if (machine.destroyed || !machines.containsKey(machine.id())) {
                        screenManager.getSeatManager().unseatPlayerAtMachine(player.getUniqueId(), machine.id(), true);
                        return;
                    }
                    engine.onSeatChanged(true);
                    player.playSound(Sound.sound(Key.key("ui.button.click"), Sound.Source.MASTER, 0.8f, 1.15f));
                }
                return;
            }
        }

        engine.handleClick(px, py, isAttack, System.currentTimeMillis(), createContext(machine, player));
        machine.markDirty();
    }

    private MachineContext createContext(ManagedMachine machine, @Nullable Player player) {
        return new MachineContext() {
            @Override
            public void playSound(SlotSound sound) {
                Location loc = machine.screen().getBukkitLocation();
                if (loc != null) {
                    sound.playAt(plugin, loc);
                }
            }

            @Override
            public void playSound(SlotSound sound, int delayTicks, @Nullable Runnable onComplete) {
                Location loc = machine.screen().getBukkitLocation();
                if (loc != null) {
                    sound.playAt(plugin, loc, delayTicks, onComplete);
                }
            }

            @Override
            public void playPlayerSound(Key soundKey, float volume, float pitch) {
                if (player != null) {
                    player.playSound(Sound.sound(soundKey, Sound.Source.MASTER, volume, pitch));
                }
            }

            @Override
            public void swingHand() {
                if (player != null) {
                    player.swingMainHand();
                }
            }

            @Override
            public void startBgmLoop(SlotSound loopSound, int barDelayTicks, BooleanSupplier shouldContinue, @Nullable SlotSound endSound) {
                MachineService.this.startBgmLoop(machine, loopSound, barDelayTicks, shouldContinue, endSound);
            }

            @Override
            public void requestLend() {
                if (player != null) {
                    handleLend(player, machine);
                }
            }

            @Override
            public void requestCashout() {
                if (player != null) {
                    handleCashout(player, machine);
                }
            }

            @Override
            public void requestWithdraw() {
                if (player != null) {
                    handleWithdraw(player, machine);
                }
            }

            @Override
            public void requestOpenPrizeMenu() {
                if (player != null && prizeMenuOpener != null) {
                    if (!player.hasPermission(Permissions.PURCHASE)) {
                        player.sendMessage(messages.get(player, "command.no-permission"));
                        return;
                    }
                    prizeMenuOpener.accept(player);
                }
            }

            @Override
            public void requestOpenExchangeMenu() {
                if (player != null && exchangeMenuOpener != null) {
                    if (!player.hasPermission(Permissions.PURCHASE)) {
                        player.sendMessage(messages.get(player, "command.no-permission"));
                        return;
                    }
                    exchangeMenuOpener.accept(player);
                }
            }

            @Override
            public void spawnParticle(
                    String particleKey,
                    double rightOffset,
                    double upOffset,
                    double forwardOffset,
                    int count,
                    double spread,
                    double speed
            ) {
                Location base = machine.screen().getBukkitLocation();
                if (base == null || base.getWorld() == null || particleKey == null) return;
                BlockFace face = machine.screen().getFacing();
                double fx = face.getModX();
                double fz = face.getModZ();
                double rx = fz;
                double rz = -fx;
                double baseOffset = machine.screen().isVisible()
                        ? VirtualScreen.VISIBLE_FRAME_PLANE_OFFSET
                        : VirtualScreen.INVISIBLE_FRAME_PLANE_OFFSET;
                Location target = base.clone().add(
                        -fx * baseOffset + fx * forwardOffset + rx * rightOffset,
                        upOffset,
                        -fz * baseOffset + fz * forwardOffset + rz * rightOffset
                );
                if (particleKey.startsWith("block:")) {
                    Material mat = Material.matchMaterial(particleKey.substring("block:".length()));
                    if (mat == null || !mat.isBlock()) {
                        mat = Material.STONE;
                    }
                    final var blockData = mat.createBlockData();
                    Bukkit.getRegionScheduler().execute(plugin, target, () ->
                            target.getWorld().spawnParticle(Particle.BLOCK, target, Math.max(1, count), spread, spread, spread, speed, blockData)
                    );
                    return;
                }
                Particle particle = resolveParticle(particleKey);
                if (particle == null) return;
                Bukkit.getRegionScheduler().execute(plugin, target, () ->
                        target.getWorld().spawnParticle(particle, target, Math.max(1, count), spread, spread, spread, speed)
                );
            }
        };
    }


    private static @Nullable Particle resolveParticle(String key) {
        if (key == null) return null;
        return switch (key) {
            case "flame" -> Particle.FLAME;
            case "soul_fire_flame" -> Particle.SOUL_FIRE_FLAME;
            case "smoke" -> Particle.SMOKE;
            case "large_smoke" -> Particle.LARGE_SMOKE;
            case "end_rod" -> Particle.END_ROD;
            case "totem_of_undying" -> Particle.TOTEM_OF_UNDYING;
            case "firework" -> Particle.FIREWORK;
            case "crit" -> Particle.CRIT;
            case "damage_indicator" -> Particle.DAMAGE_INDICATOR;
            case "enchant" -> Particle.ENCHANT;
            case "electric_spark" -> Particle.ELECTRIC_SPARK;
            case "explosion" -> Particle.EXPLOSION;
            case "happy_villager" -> Particle.HAPPY_VILLAGER;
            case "campfire_cosy_smoke" -> Particle.CAMPFIRE_COSY_SMOKE;
            case "portal" -> Particle.PORTAL;
            case "sculk_soul" -> Particle.SCULK_SOUL;
            case "explosion_emitter" -> Particle.EXPLOSION_EMITTER;
            case "wax_on" -> Particle.WAX_ON;
            default -> null;
        };
    }

    private void startBgmLoop(
            ManagedMachine machine,
            SlotSound loopSound,
            int barDelayTicks,
            BooleanSupplier shouldContinue,
            @Nullable SlotSound endSound
    ) {
        boolean canContinue = shouldContinue.getAsBoolean();
        synchronized (machine.bgmLock) {
            if (machine.bgmActive) {
                if (machine.activeBgmSound != loopSound && canContinue) {
                    machine.pendingBgm = new ManagedMachine.PendingBgm(loopSound, barDelayTicks, shouldContinue, endSound);
                }
                return;
            }
            machine.bgmActive = true;
            machine.activeBgmSound = loopSound;
            machine.pendingBgm = null;
        }
        scheduleNextBgmBar(machine, loopSound, barDelayTicks, shouldContinue, endSound);
    }

    private void scheduleNextBgmBar(
            ManagedMachine machine,
            SlotSound loopSound,
            int barDelayTicks,
            BooleanSupplier shouldContinue,
            @Nullable SlotSound endSound
    ) {
        Location loc = machine.screen().getBukkitLocation();
        if (loc == null || machine.destroyed || machines.get(machine.id()) != machine) {
            synchronized (machine.bgmLock) {
                machine.bgmActive = false;
                machine.activeBgmSound = null;
                machine.pendingBgm = null;
            }
            return;
        }
        if (shouldContinue.getAsBoolean()) {
            BooleanSupplier activeGuard = () -> !machine.destroyed && machines.get(machine.id()) == machine && shouldContinue.getAsBoolean();
            loopSound.playAt(plugin, loc, barDelayTicks, activeGuard, () ->
                    scheduleNextBgmBar(machine, loopSound, barDelayTicks, shouldContinue, endSound));
            return;
        }

        ManagedMachine.PendingBgm next;
        synchronized (machine.bgmLock) {
            next = machine.pendingBgm;
            machine.pendingBgm = null;
            machine.bgmActive = false;
            machine.activeBgmSound = null;
        }
        if (endSound != null) {
            endSound.playAt(plugin, loc, barDelayTicks, null);
        }
        if (next != null && next.shouldContinue().getAsBoolean()) {
            startBgmLoop(
                    machine,
                    next.loopSound(),
                    next.barDelayTicks(),
                    next.shouldContinue(),
                    next.endSound()
            );
        }
    }

    private void handleLend(Player player, ManagedMachine machine) {
        SlotMachineEngine engine = machine.engine();
        if (!engine.canAcceptMedals()) return;
        boolean isBall = engine.isBallCurrency();
        int price = isBall ? config.pachinko.lendPrice : config.lend.price;
        long count = isBall ? config.pachinko.lendBalls : config.lend.count;
        if (count <= 0 || price < 0) return;
        EconomyResponse response = economy.withdraw(player, price);
        if (response.transactionSuccess()) {
            if (isBall) {
                engine.addPayout(count);
            } else {
                engine.addMedals(count);
            }
            engine.addPayInStat(count);
            machine.markDirty();
            playLendSound(player);
            player.sendMessage(messages.get(player, isBall ? "slot.lend-ball-success" : "slot.lend-success",
                    Placeholder.unparsed("count", String.valueOf(count)),
                    Placeholder.unparsed("balance", economy.format(response.balance))));
        } else {
            player.playSound(net.kyori.adventure.sound.Sound.sound(
                    net.kyori.adventure.key.Key.key("block.note_block.didgeridoo"),
                    net.kyori.adventure.sound.Sound.Source.MASTER, 0.85f, 0.9f));
            player.sendMessage(messages.get(player, "slot.lend-failed",
                    Placeholder.unparsed("balance", economy.format(response.balance))));
        }
    }

    private void handleCashout(Player player, ManagedMachine machine) {
        SlotMachineEngine engine = machine.engine();
        CashoutResult cashout = engine.tryCashOut();
        if (cashout == null) return;
        machine.markDirty();

        boolean isBall = engine.isBallCurrency();
        long coins = cashout.coins();
        long games = cashout.games();
        if (coins > 0) {
            TicketService.TicketCurrency currency = isBall
                    ? TicketService.TicketCurrency.BALL
                    : TicketService.TicketCurrency.MEDAL;
            ItemStack ticket = ticketService.createTicket(player, coins, currency);
            player.getScheduler().run(plugin, task -> {
                var leftovers = player.getInventory().addItem(ticket);
                leftovers.values().forEach(item -> player.getWorld().dropItemNaturally(player.getLocation(), item));
                player.playSound(net.kyori.adventure.sound.Sound.sound(
                        net.kyori.adventure.key.Key.key("entity.item.pickup"),
                        net.kyori.adventure.sound.Sound.Source.MASTER, 0.9f, 1.15f));
                player.playSound(net.kyori.adventure.sound.Sound.sound(
                        net.kyori.adventure.key.Key.key("entity.experience_orb.pickup"),
                        net.kyori.adventure.sound.Sound.Source.MASTER, 0.75f, 1.3f));
            }, () -> {
                engine.restoreCashedOutCoins(cashout.creditCoins(), cashout.trayCoins(), coins);
                machine.markDirty();
            });
        }
        player.sendMessage(messages.get(player, isBall ? "slot.cashout-ball" : "slot.cashout",
                Placeholder.unparsed("games", String.valueOf(games)),
                Placeholder.unparsed("coins", String.valueOf(coins))));
    }

    private void handleWithdraw(Player player, ManagedMachine machine) {
        SlotMachineEngine engine = machine.engine();
        if (machine.destroyed || !engine.canAcceptMedals()) return;
        boolean isBall = engine.isBallCurrency();
        long amount = isBall ? config.pachinko.lendBalls : config.lend.count;
        UUID playerUuid = player.getUniqueId();
        String playerName = player.getName();
        Bukkit.getAsyncScheduler().runNow(plugin, task -> {
            if (machine.destroyed || machines.get(machine.id()) != machine) {
                return;
            }
            boolean success;
            long remaining;
            java.time.LocalDate withdrawDate;
            if (isBall) {
                BallService.WithdrawResult result = ballService.tryWithdrawDailyWithBalance(playerUuid, playerName, amount);
                success = result.success();
                remaining = result.remainingBalance();
                withdrawDate = result.withdrawDate();
            } else {
                MedalService.WithdrawResult result = medalService.tryWithdrawDailyWithBalance(playerUuid, playerName, amount);
                success = result.success();
                remaining = result.remainingBalance();
                withdrawDate = result.withdrawDate();
            }
            if (success) {
                synchronized (machine.dbLock) {
                    if (machine.destroyed || machines.get(machine.id()) != machine) {
                        if (isBall) {
                            ballService.refundDailyWithdraw(playerUuid, playerName, amount, withdrawDate);
                        } else {
                            medalService.refundDailyWithdraw(playerUuid, playerName, amount, withdrawDate);
                        }
                        return;
                    }
                    if (isBall) {
                        engine.addPayout(amount);
                    } else {
                        engine.addMedals(amount);
                    }
                    engine.addPayInStat(amount);
                    machine.markDirty();
                }
                playLendSound(player);
                player.sendMessage(messages.get(player, isBall ? "slot.withdraw-ball-success" : "slot.withdraw-success",
                        Placeholder.unparsed("count", String.valueOf(amount)),
                        Placeholder.unparsed("balance", String.valueOf(remaining))));
            } else {
                player.playSound(net.kyori.adventure.sound.Sound.sound(
                        net.kyori.adventure.key.Key.key("block.note_block.didgeridoo"),
                        net.kyori.adventure.sound.Sound.Source.MASTER, 0.85f, 0.9f));
                player.sendMessage(messages.get(player, isBall ? "slot.withdraw-ball-failed" : "slot.withdraw-failed",
                        Placeholder.unparsed("balance", String.valueOf(remaining))));
            }
        });
    }

    private void playLendSound(Player player) {
        player.playSound(net.kyori.adventure.sound.Sound.sound(
                net.kyori.adventure.key.Key.key("block.chain.place"),
                net.kyori.adventure.sound.Sound.Source.MASTER, 0.85f, 1.35f));
        player.playSound(net.kyori.adventure.sound.Sound.sound(
                net.kyori.adventure.key.Key.key("entity.experience_orb.pickup"),
                net.kyori.adventure.sound.Sound.Source.MASTER, 0.80f, 1.15f));
        player.getScheduler().runDelayed(plugin, task -> player.playSound(net.kyori.adventure.sound.Sound.sound(
                net.kyori.adventure.key.Key.key("entity.experience_orb.pickup"),
                net.kyori.adventure.sound.Sound.Source.MASTER, 0.80f, 1.45f)), null, 3L);
    }
}
