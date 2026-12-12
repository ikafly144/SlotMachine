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
import net.sabafly.slotmachine.packet.VirtualScreen;
import net.sabafly.slotmachine.packet.VirtualScreenManager;
import net.sabafly.slotmachine.packet.VirtualSeatManager;
import net.sabafly.slotmachine.slot.CashoutResult;
import net.sabafly.slotmachine.slot.MachineContext;
import net.sabafly.slotmachine.slot.MachineRecord;
import net.sabafly.slotmachine.slot.MachineSnapshot;
import net.sabafly.slotmachine.slot.SlotMachineEngine;
import net.sabafly.slotmachine.slot.SlotMachineRegistry;
import net.sabafly.slotmachine.slot.SlotMachineType;
import net.sabafly.slotmachine.sound.SlotSound;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Location;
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
        private final AtomicLong lastActiveMs = new AtomicLong(System.currentTimeMillis());
        private volatile int lastClickX = -1;
        private volatile int lastClickY = -1;
        private volatile boolean bgmActive = false;
        private volatile boolean destroyed = false;
        private volatile boolean unloaded = false;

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

        public void markActive(int px, int py) {
            this.lastClickX = px;
            this.lastClickY = py;
            this.lastActiveMs.set(System.currentTimeMillis());
        }

        public void touchActive() {
            this.lastActiveMs.set(System.currentTimeMillis());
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
                    snap.stats()
            );
        }
    }

    private final Plugin plugin;
    private final PluginConfig config;
    private final MessageService messages;
    private final MachineRepository repository;
    private final VirtualScreenManager screenManager;
    private final MedalService medalService;
    private final TicketService ticketService;
    private final EconomyService economy;
    private final AdminItemService adminItemService;
    private final SlotMachineRegistry registry;

    public record MachineListEntry(MachineRecord record, boolean loaded) {}

    private final Map<UUID, ManagedMachine> machines = new ConcurrentHashMap<>();
    private final Map<MachineRepository.ChunkCoord, Set<UUID>> machinesByChunk = new ConcurrentHashMap<>();
    private final Map<String, Set<Long>> occupiedChunks = new ConcurrentHashMap<>();
    private final Set<MachineRepository.ChunkCoord> loadedChunks = ConcurrentHashMap.newKeySet();
    private final Map<MachineRepository.ChunkCoord, CompletableFuture<Void>> chunkIoChains = new ConcurrentHashMap<>();
    private final ExecutorService dbExecutor = Executors.newSingleThreadExecutor(r -> {
        Thread thread = new Thread(r, "SlotMachine-ChunkIO");
        thread.setDaemon(true);
        return thread;
    });
    private volatile boolean stopping = false;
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

    public void start() {
        stopping = false;
        screenManager.setSeatInputHandler(this::handleSeatInput);
        loadOccupiedChunkIndex();
        loadInitiallyLoadedChunks();
        screenManager.refreshPlayerPoses();
        this.tickTask = Bukkit.getAsyncScheduler().runAtFixedRate(
                plugin,
                task -> tickAll(),
                50L,
                50L,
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
        machines.clear();
        machinesByChunk.clear();
        loadedChunks.clear();
        occupiedChunks.clear();
        chunkIoChains.clear();
    }

    private void loadOccupiedChunkIndex() {
        occupiedChunks.clear();
        List<MachineRepository.ChunkCoord> coords = repository.findOccupiedChunks();
        for (MachineRepository.ChunkCoord coord : coords) {
            markChunkOccupied(coord.worldName(), coord.chunkX(), coord.chunkZ());
        }
        plugin.getLogger().info("Indexed " + coords.size() + " chunk(s) containing slot machines.");
    }

    private void loadInitiallyLoadedChunks() {
        int loadedCount = 0;
        for (World world : Bukkit.getWorlds()) {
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
                List<MachineRecord> records = repository.findByChunk(worldName, cx, cz);
                for (MachineRecord rec : records) {
                    if (activateMachineRecord(rec, coord)) {
                        loadedCount++;
                    }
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

    private void enqueueChunkIo(MachineRepository.ChunkCoord coord, Runnable task) {
        if (stopping || dbExecutor.isShutdown()) {
            return;
        }
        chunkIoChains.compute(coord, (key, existing) -> {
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
        if (machines.containsKey(rec.id())) {
            return false;
        }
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
                rec.frameGlowing(),
                count -> formatTrayCount(engine, count),
                engine.useCompactTray(),
                engine.showTray()
        );
        if (engine.showTray()) {
            screen.updateTray(engine.getTray());
        }
        screen.updateOverlay(engine.getOverlayLines(0L), engine.getOverlayItems(0L), engine.getOverlayMobs(0L));
        ManagedMachine managed = new ManagedMachine(rec.id(), type, engine, screen);
        if (machines.putIfAbsent(rec.id(), managed) != null) {
            return false;
        }
        machinesByChunk.computeIfAbsent(coord, k -> ConcurrentHashMap.newKeySet()).add(rec.id());
        screenManager.addScreen(screen);
        engine.onLoad(createContext(managed, null));
        return true;
    }

    public void onChunkLoad(String worldName, int chunkX, int chunkZ) {
        if (stopping) {
            return;
        }
        MachineRepository.ChunkCoord coord = new MachineRepository.ChunkCoord(worldName, chunkX, chunkZ);
        loadedChunks.add(coord);
        if (!isOccupiedChunk(worldName, chunkX, chunkZ)) {
            return;
        }
        enqueueChunkIo(coord, () -> {
            if (stopping || !loadedChunks.contains(coord)) {
                return;
            }
            List<MachineRecord> records = repository.findByChunk(worldName, chunkX, chunkZ);
            if (stopping || !loadedChunks.contains(coord)) {
                return;
            }
            if (records.isEmpty()) {
                unmarkChunkOccupied(worldName, chunkX, chunkZ);
                return;
            }
            for (MachineRecord rec : records) {
                if (stopping || !loadedChunks.contains(coord)) {
                    break;
                }
                activateMachineRecord(rec, coord);
            }
            // Guard against a concurrent unload racing with activation
            if (stopping || !loadedChunks.contains(coord)) {
                detachChunkMachinesForUnload(coord);
            }
        });
    }

    public void onChunkUnload(String worldName, int chunkX, int chunkZ) {
        MachineRepository.ChunkCoord coord = new MachineRepository.ChunkCoord(worldName, chunkX, chunkZ);
        loadedChunks.remove(coord);
        List<PendingUnloadSave> toSave = detachChunkMachinesForUnload(coord);
        if (toSave.isEmpty()) {
            return;
        }
        if (stopping) {
            for (PendingUnloadSave item : toSave) {
                synchronized (item.machine().dbLock) {
                    if (!item.machine().destroyed) {
                        repository.save(item.record());
                    }
                }
            }
            return;
        }
        enqueueChunkIo(coord, () -> {
            for (PendingUnloadSave item : toSave) {
                synchronized (item.machine().dbLock) {
                    if (!item.machine().destroyed) {
                        repository.save(item.record());
                    }
                }
            }
        });
    }

    public void onWorldUnload(String worldName) {
        List<MachineRepository.ChunkCoord> coords = new ArrayList<>();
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
        for (MachineRepository.ChunkCoord coord : coords) {
            onChunkUnload(coord.worldName(), coord.chunkX(), coord.chunkZ());
        }
    }

    private record PendingUnloadSave(ManagedMachine machine, MachineRecord record) {}

    private List<PendingUnloadSave> detachChunkMachinesForUnload(MachineRepository.ChunkCoord coord) {
        Set<UUID> ids = machinesByChunk.remove(coord);
        if (ids == null || ids.isEmpty()) {
            return Collections.emptyList();
        }
        List<PendingUnloadSave> toSave = new ArrayList<>(ids.size());
        for (UUID id : ids) {
            ManagedMachine removed = machines.remove(id);
            if (removed == null) {
                continue;
            }
            removed.unloaded = true;
            removed.bgmActive = false;
            removed.engine().onSeatChanged(false);
            screenManager.removeScreen(id);
            if (!removed.destroyed) {
                toSave.add(new PendingUnloadSave(removed, removed.toRecord()));
            }
        }
        return toSave;
    }

    public void saveAll() {
        for (ManagedMachine machine : machines.values()) {
            synchronized (machine.dbLock) {
                if (!machine.destroyed && !machine.unloaded && machines.containsKey(machine.id())) {
                    repository.save(machine.toRecord());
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
                        && s.getY() == y
                        && s.getZ() == z) {
                    return null;
                }
            }
            if (isOccupiedChunk(worldName, x >> 4, z >> 4) && repository.existsAt(worldName, x, y, z)) {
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
                    false,
                    count -> formatTrayCount(engine, count),
                    engine.useCompactTray(),
                    engine.showTray()
            );
            screen.updateOverlay(engine.getOverlayLines(0L), engine.getOverlayItems(0L), engine.getOverlayMobs(0L));
            ManagedMachine managed = new ManagedMachine(id, type, engine, screen);
            MachineRepository.ChunkCoord coord = new MachineRepository.ChunkCoord(worldName, x >> 4, z >> 4);
            loadedChunks.add(coord);
            markChunkOccupied(worldName, coord.chunkX(), coord.chunkZ());
            machines.put(id, managed);
            machinesByChunk.computeIfAbsent(coord, k -> ConcurrentHashMap.newKeySet()).add(id);
            screenManager.addScreen(screen);
            enqueueChunkIo(coord, () -> {
                synchronized (managed.dbLock) {
                    if (!managed.destroyed) {
                        repository.save(managed.toRecord());
                    }
                }
            });
            return managed;
        }
    }

    private Component formatTrayCount(SlotMachineEngine engine, long trayCoins) {
        return messages.get(engine.trayCountMessageKey(), Placeholder.unparsed("count", String.valueOf(trayCoins)));
    }

    public boolean destroyMachine(UUID id) {
        ManagedMachine removed = machines.remove(id);
        if (removed == null) return false;
        removed.destroyed = true;
        removed.bgmActive = false;
        removed.engine().onSeatChanged(false);
        MachineRepository.ChunkCoord coord = new MachineRepository.ChunkCoord(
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
        enqueueChunkIo(coord, () -> {
            synchronized (removed.dbLock) {
                repository.deleteById(id);
            }
            Set<UUID> liveInChunk = machinesByChunk.get(coord);
            if ((liveInChunk == null || liveInChunk.isEmpty())
                    && repository.findByChunk(coord.worldName(), coord.chunkX(), coord.chunkZ()).isEmpty()) {
                unmarkChunkOccupied(coord.worldName(), coord.chunkX(), coord.chunkZ());
            }
        });
        return true;
    }

    /**
     * Removes a machine by UUID whether it is currently loaded in memory or only persisted in the database.
     */
    public CompletableFuture<Boolean> destroyMachineIncludingUnloaded(UUID id) {
        if (destroyMachine(id)) {
            return CompletableFuture.completedFuture(true);
        }
        if (stopping || dbExecutor.isShutdown()) {
            return CompletableFuture.completedFuture(false);
        }
        return CompletableFuture.supplyAsync(() -> {
            var existing = repository.findById(id);
            if (existing.isEmpty()) {
                return false;
            }
            MachineRecord rec = existing.get();
            boolean deleted = repository.deleteById(id);
            if (deleted) {
                int cx = rec.x() >> 4;
                int cz = rec.z() >> 4;
                MachineRepository.ChunkCoord coord = new MachineRepository.ChunkCoord(rec.worldName(), cx, cz);
                Set<UUID> liveInChunk = machinesByChunk.get(coord);
                if ((liveInChunk == null || liveInChunk.isEmpty())
                        && repository.findByChunk(rec.worldName(), cx, cz).isEmpty()) {
                    unmarkChunkOccupied(rec.worldName(), cx, cz);
                }
            }
            return deleted;
        }, dbExecutor);
    }

    /**
     * Lists all machines from the database, merging live state for machines currently loaded in memory.
     */
    public CompletableFuture<List<MachineListEntry>> listAllMachinesAsync() {
        if (stopping || dbExecutor.isShutdown()) {
            return CompletableFuture.completedFuture(Collections.emptyList());
        }
        return CompletableFuture.supplyAsync(() -> {
            List<MachineRecord> dbRecords = repository.findAll();
            Map<UUID, MachineListEntry> merged = new LinkedHashMap<>();
            for (MachineRecord rec : dbRecords) {
                ManagedMachine loaded = machines.get(rec.id());
                if (loaded != null && !loaded.destroyed && !loaded.unloaded) {
                    merged.put(rec.id(), new MachineListEntry(loaded.toRecord(), true));
                } else {
                    merged.put(rec.id(), new MachineListEntry(rec, false));
                }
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
        long tick = tickCounter.incrementAndGet();
        long now = System.currentTimeMillis();

        if (tick % 5 == 1) {
            screenManager.refreshPlayerPoses();
        }

        for (ManagedMachine machine : machines.values()) {
            if (machine.destroyed || machine.unloaded) {
                continue;
            }
            SlotMachineEngine engine = machine.engine();
            VirtualScreen screen = machine.screen();
            engine.tick(tick, now, createContext(machine, null));

            VirtualSeatManager.SeatSession seat = screenManager.getSeatManager().getSessionForMachine(machine.id());
            UUID seatedPlayerId = seat != null ? seat.playerId() : null;
            boolean recentlyActive = seatedPlayerId != null || (now - machine.lastActiveMs.get()) < 30_000L;

            if (tick % 5 == 0 || recentlyActive) {
                screenManager.updateViewersForScreen(screen);
            }

            if (!screen.hasViewers()) {
                continue;
            }

            Set<UUID> viewingPlayers = screenManager.getViewingPlayers(screen, seatedPlayerId);
            boolean viewedByPlayer = !viewingPlayers.isEmpty();
            boolean fullRate = recentlyActive || viewedByPlayer;

            if (fullRate || tick % 20 == 0) {
                screen.updateTray(engine.getTray());
                screen.updateOverlay(engine.getOverlayLines(tick), engine.getOverlayItems(tick), engine.getOverlayMobs(tick));
                byte[] bytes = machine.type().renderer().render(engine, tick, machine.lastClickX, machine.lastClickY);
                if (viewedByPlayer) {
                    screen.updateBytes(bytes, viewingPlayers);
                } else {
                    // Nobody is currently looking at the screen: update internal buffer and mark viewers stale
                    // so zero map packets are sent until a player turns back toward the machine.
                    screen.updateBytes(bytes, Collections.emptySet());
                }
            }
        }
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
                        player.sendMessage(messages.get("command.no-permission"));
                        return;
                    }
                    if (adminInspectHandler != null) {
                        adminInspectHandler.accept(player, machine);
                    }
                }
                case SETTING_WAND -> {
                    if (!player.hasPermission(AdminItemService.PERM_SETTING_WAND)) {
                        player.sendMessage(messages.get("command.no-permission"));
                        return;
                    }
                    if (player.isSneaking()) {
                        int nextMode = adminItemService.cycleSettingWand(mainHand);
                        player.playSound(Sound.sound(Key.key("ui.button.click"), Sound.Source.MASTER, 1f, 1.2f));
                        player.sendMessage(messages.get("slot.setting-wand-cycled",
                                Placeholder.unparsed("setting", adminItemService.formatSettingLabelForDisplay(nextMode))));
                        return;
                    }
                    int mode = adminItemService.getSettingWandValue(mainHand);
                    SlotMachineEngine engine = machine.engine();
                    if (mode == AdminItemService.SETTING_RANDOM) {
                        int maxSetting = Math.max(1, engine.getMaxSetting());
                        int rolled = ThreadLocalRandom.current().nextInt(1, maxSetting + 1);
                        int applied = engine.setSettingId(rolled);
                        player.playSound(Sound.sound(Key.key("entity.experience_orb.pickup"), Sound.Source.MASTER, 1f, 1.2f));
                        player.sendMessage(messages.get("slot.setting-random-applied",
                                Placeholder.unparsed("setting", String.valueOf(applied))));
                    } else {
                        int applied = engine.setSettingId(mode);
                        player.playSound(Sound.sound(Key.key("ui.button.click"), Sound.Source.MASTER, 1f, 1.2f));
                        player.sendMessage(messages.get("slot.setting-applied",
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
                player.sendMessage(messages.get("command.no-permission"));
            }
            return;
        }

        machine.markActive(px, py);
        if (machine.engine().isDebug()) {
            player.sendPlainMessage("clicked: " + px + ", " + py + " status: " + machine.engine().getStatus());
        }

        SlotMachineEngine engine = machine.engine();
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
            public void startBgmLoop(SlotSound loopSound, int barDelayTicks, BooleanSupplier shouldContinue, @Nullable SlotSound endSound) {
                MachineService.this.startBgmLoop(machine, loopSound, barDelayTicks, shouldContinue, endSound);
            }

            @Override
            public void requestLend() {
                if (player != null) {
                    handleLend(player, machine.engine());
                }
            }

            @Override
            public void requestCashout() {
                if (player != null) {
                    handleCashout(player, machine.engine());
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
                        player.sendMessage(messages.get("command.no-permission"));
                        return;
                    }
                    prizeMenuOpener.accept(player);
                }
            }

            @Override
            public void requestOpenExchangeMenu() {
                if (player != null && exchangeMenuOpener != null) {
                    if (!player.hasPermission(Permissions.PURCHASE)) {
                        player.sendMessage(messages.get("command.no-permission"));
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
                if (base == null || base.getWorld() == null) return;
                Particle particle = resolveParticle(particleKey);
                if (particle == null) return;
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
        if (machine.bgmActive) return;
        machine.bgmActive = true;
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
        if (loc == null || machine.destroyed || !machines.containsKey(machine.id())) {
            machine.bgmActive = false;
            return;
        }
        if (shouldContinue.getAsBoolean()) {
            BooleanSupplier activeGuard = () -> !machine.destroyed && machines.containsKey(machine.id()) && shouldContinue.getAsBoolean();
            loopSound.playAt(plugin, loc, barDelayTicks, activeGuard, () ->
                    scheduleNextBgmBar(machine, loopSound, barDelayTicks, shouldContinue, endSound));
        } else {
            machine.bgmActive = false;
            if (endSound != null) {
                endSound.playAt(plugin, loc, barDelayTicks, null);
            }
        }
    }

    private void handleLend(Player player, SlotMachineEngine engine) {
        if (!engine.canAcceptMedals()) return;
        PluginConfig.Lend lend = config.lend;
        EconomyResponse response = economy.withdraw(player, lend.price);
        if (response.transactionSuccess()) {
            engine.addMedals(lend.count);
            engine.addPayInStat(lend.count);
            player.sendMessage(messages.get("slot.lend-success",
                    Placeholder.unparsed("count", String.valueOf(lend.count)),
                    Placeholder.unparsed("balance", economy.format(response.balance))));
        } else {
            player.sendMessage(messages.get("slot.lend-failed",
                    Placeholder.unparsed("balance", economy.format(response.balance))));
        }
    }

    private void handleCashout(Player player, SlotMachineEngine engine) {
        CashoutResult cashout = engine.tryCashOut();
        if (cashout == null) return;

        long coins = cashout.coins();
        long games = cashout.games();
        if (coins > 0) {
            ItemStack ticket = ticketService.createTicket(coins);
            player.getScheduler().run(plugin, task -> {
                var leftovers = player.getInventory().addItem(ticket);
                leftovers.values().forEach(item -> player.getWorld().dropItemNaturally(player.getLocation(), item));
            }, () -> engine.restoreCashedOutCoins(cashout.creditCoins(), cashout.trayCoins(), coins));
        }
        player.sendMessage(messages.get("slot.cashout",
                Placeholder.unparsed("games", String.valueOf(games)),
                Placeholder.unparsed("coins", String.valueOf(coins))));
    }

    private void handleWithdraw(Player player, ManagedMachine machine) {
        SlotMachineEngine engine = machine.engine();
        if (machine.destroyed || !engine.canAcceptMedals()) return;
        long amount = config.lend.count;
        UUID playerUuid = player.getUniqueId();
        String playerName = player.getName();
        Bukkit.getAsyncScheduler().runNow(plugin, task -> {
            if (machine.destroyed || !machines.containsKey(machine.id())) {
                return;
            }
            MedalService.WithdrawResult result = medalService.tryWithdrawDailyWithBalance(playerUuid, playerName, amount);
            if (result.success()) {
                synchronized (machine.dbLock) {
                    if (machine.destroyed || !machines.containsKey(machine.id())) {
                        medalService.refundDailyWithdraw(playerUuid, playerName, amount);
                        return;
                    }
                    engine.addMedals(amount);
                    engine.addPayInStat(amount);
                }
                player.sendMessage(messages.get("slot.withdraw-success",
                        Placeholder.unparsed("count", String.valueOf(amount)),
                        Placeholder.unparsed("balance", String.valueOf(result.remainingBalance()))));
            } else {
                player.sendMessage(messages.get("slot.withdraw-failed",
                        Placeholder.unparsed("balance", String.valueOf(result.remainingBalance()))));
            }
        });
    }
}
