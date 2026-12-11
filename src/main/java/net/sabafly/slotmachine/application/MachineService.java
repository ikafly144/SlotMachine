package net.sabafly.slotmachine.application;

import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.sound.Sound;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.milkbowl.vault.economy.EconomyResponse;
import net.sabafly.slotmachine.domain.machine.MachineRecord;
import net.sabafly.slotmachine.domain.slot.*;
import net.sabafly.slotmachine.infrastructure.config.MessageService;
import net.sabafly.slotmachine.infrastructure.config.PluginConfig;
import net.sabafly.slotmachine.infrastructure.economy.EconomyService;
import net.sabafly.slotmachine.infrastructure.packet.VirtualScreen;
import net.sabafly.slotmachine.infrastructure.packet.VirtualScreenManager;
import net.sabafly.slotmachine.infrastructure.persistence.MachineRepository;
import net.sabafly.slotmachine.infrastructure.sound.SlotSound;
import net.sabafly.slotmachine.presentation.ui.SlotScreenRenderer;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.Nullable;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.BiConsumer;

public class MachineService {
    public static class ManagedMachine {
        private final UUID id;
        private final SlotEngine engine;
        private final VirtualScreen screen;
        private final Object dbLock = new Object();
        private final AtomicLong lastActiveMs = new AtomicLong(System.currentTimeMillis());
        private volatile int lastClickX = -1;
        private volatile int lastClickY = -1;
        private volatile boolean bgmActive = false;
        private volatile boolean destroyed = false;

        public ManagedMachine(UUID id, SlotEngine engine, VirtualScreen screen) {
            this.id = id;
            this.engine = engine;
            this.screen = screen;
        }

        public UUID id() { return id; }
        public SlotEngine engine() { return engine; }
        public VirtualScreen screen() { return screen; }

        public void markActive(int px, int py) {
            this.lastClickX = px;
            this.lastClickY = py;
            this.lastActiveMs.set(System.currentTimeMillis());
        }

        public MachineRecord toRecord() {
            return new MachineRecord(
                    id,
                    screen.getWorldName(),
                    screen.getX(),
                    screen.getY(),
                    screen.getZ(),
                    screen.getFacing().name(),
                    screen.isVisible(),
                    screen.isGlowing(),
                    engine.getWheelSet(),
                    engine.getSettingSet(),
                    engine.getSettingId(),
                    engine.getRamSnapshot(),
                    engine.getStatsSnapshot()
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
    private final SlotScreenRenderer renderer = new SlotScreenRenderer();

    private final Map<UUID, ManagedMachine> machines = new ConcurrentHashMap<>();
    private final Object createLock = new Object();
    private final AtomicLong tickCounter = new AtomicLong(0);
    private ScheduledTask tickTask;
    private ScheduledTask saveTask;
    private BiConsumer<Player, ManagedMachine> adminInspectHandler;

    public MachineService(
            Plugin plugin,
            PluginConfig config,
            MessageService messages,
            MachineRepository repository,
            VirtualScreenManager screenManager,
            MedalService medalService,
            TicketService ticketService,
            EconomyService economy,
            AdminItemService adminItemService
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
    }

    public void setAdminInspectHandler(BiConsumer<Player, ManagedMachine> handler) {
        this.adminInspectHandler = handler;
    }

    public void start() {
        loadAll();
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
        if (tickTask != null) tickTask.cancel();
        if (saveTask != null) saveTask.cancel();
        saveAll();
        machines.clear();
    }

    public void loadAll() {
        List<MachineRecord> records = repository.findAll();
        for (MachineRecord rec : records) {
            SlotEngine engine = new SlotEngine(rec.wheelSet(), rec.settingSet(), rec.settingId(), rec.ramData(), rec.stats());
            VirtualScreen screen = new VirtualScreen(
                    rec.id(),
                    rec.worldName(),
                    rec.x(),
                    rec.y(),
                    rec.z(),
                    BlockFace.valueOf(rec.facing()),
                    rec.frameVisible(),
                    rec.frameGlowing(),
                    this::formatTrayCount
            );
            screen.updateTray(rec.ramData().tray);
            ManagedMachine managed = new ManagedMachine(rec.id(), engine, screen);
            machines.put(rec.id(), managed);
            screenManager.addScreen(screen);
            if (engine.isBonusNow()) {
                startBonusBgmLoop(managed);
            }
        }
        plugin.getLogger().info("Loaded " + records.size() + " slot machines from database.");
    }

    public void saveAll() {
        for (ManagedMachine machine : machines.values()) {
            synchronized (machine.dbLock) {
                if (!machine.destroyed && machines.containsKey(machine.id())) {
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
            WheelSet wheelSet,
            SettingSet settingSet
    ) {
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
            UUID id = UUID.randomUUID();
            SlotEngine engine = new SlotEngine(wheelSet, settingSet, 2);
            VirtualScreen screen = new VirtualScreen(
                    id,
                    worldName,
                    x,
                    y,
                    z,
                    facing,
                    false,
                    false,
                    this::formatTrayCount
            );
            ManagedMachine managed = new ManagedMachine(id, engine, screen);
            machines.put(id, managed);
            screenManager.addScreen(screen);
            Bukkit.getAsyncScheduler().runNow(plugin, task -> {
                synchronized (managed.dbLock) {
                    if (!managed.destroyed && machines.containsKey(id)) {
                        repository.save(managed.toRecord());
                    }
                }
            });
            return managed;
        }
    }

    private Component formatTrayCount(long trayCoins) {
        return messages.get("display.tray-count", Placeholder.unparsed("count", String.valueOf(trayCoins)));
    }

    public boolean destroyMachine(UUID id) {
        ManagedMachine removed = machines.remove(id);
        if (removed == null) return false;
        removed.destroyed = true;
        removed.bgmActive = false;
        screenManager.removeScreen(id);
        Bukkit.getAsyncScheduler().runNow(plugin, task -> {
            synchronized (removed.dbLock) {
                repository.delete(id);
            }
        });
        return true;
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

        for (ManagedMachine machine : machines.values()) {
            SlotEngine engine = machine.engine();
            if (engine.getStatus() == SlotStatus.WAITING) {
                SlotEngine.StartResult waitResult = engine.processWaitTick(ThreadLocalRandom.current(), now);
                if (waitResult == SlotEngine.StartResult.STARTED) {
                    Location loc = machine.screen().getBukkitLocation();
                    if (loc != null) {
                        playStartSound(engine, loc);
                    }
                }
            }

            engine.stepReels(tick);

            if (engine.processPayoutTick(tick)) {
                Location loc = machine.screen().getBukkitLocation();
                if (loc != null) {
                    SlotSound.PAYOUT_TICK.playAt(plugin, loc);
                }
            }

            boolean recentlyActive = (now - machine.lastActiveMs.get()) < 30_000L;
            if (recentlyActive || tick % 20 == 0) {
                screenManager.updateViewersForScreen(machine.screen());
                machine.screen().updateTray(engine.getRamSnapshot().tray);
                if (!machine.screen().getViewers().isEmpty()) {
                    byte[] bytes = renderer.render(engine, tick, machine.lastClickX, machine.lastClickY);
                    machine.screen().updateBytes(bytes);
                }
            }
        }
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
                    SlotEngine engine = machine.engine();
                    if (mode == AdminItemService.SETTING_RANDOM) {
                        int rolled = ThreadLocalRandom.current().nextInt(1, engine.getSettingSet().size() + 1);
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

        if (!player.hasPermission("slotmachine.play")) return;

        machine.markActive(px, py);
        if (machine.engine().isDebug()) {
            player.sendPlainMessage("clicked: " + px + ", " + py + " status: " + machine.engine().getStatus());
        }

        if (isAttack) return;

        SlotScreenRenderer.ButtonAction action = SlotScreenRenderer.hitTest(px, py);
        if (action == null) return;

        Location loc = screen.getBukkitLocation();
        if (loc == null) return;

        SlotEngine engine = machine.engine();
        switch (action) {
            case STOP_LEFT -> handleStop(engine, ReelPosition.LEFT, machine, loc);
            case STOP_CENTER -> handleStop(engine, ReelPosition.CENTER, machine, loc);
            case STOP_RIGHT -> handleStop(engine, ReelPosition.RIGHT, machine, loc);
            case START_LEVER -> {
                SlotEngine.StartResult result = engine.start(ThreadLocalRandom.current(), System.currentTimeMillis());
                if (result == SlotEngine.StartResult.STARTED) {
                    playStartSound(engine, loc);
                } else if (result == SlotEngine.StartResult.INSUFFICIENT_COINS) {
                    player.playSound(Sound.sound(Key.key("block.note_block.didgeridoo"), Sound.Source.MASTER, 1f, 1f));
                }
            }
            case LEND_COINS -> handleLend(player, engine);
            case CASHOUT -> handleCashout(player, engine);
            case WITHDRAW_MEDAL -> handleWithdraw(player, machine);
        }
    }

    private void playStartSound(SlotEngine engine, Location loc) {
        switch (engine.getLastStartEffect()) {
            case SILENT -> {
                // Silent start cue
            }
            case DELAYED -> SlotSound.START.playAt(plugin, loc, 4, null);
            case NORMAL -> SlotSound.START.playAt(plugin, loc);
        }
    }

    private void handleStop(SlotEngine engine, ReelPosition pos, ManagedMachine machine, Location loc) {
        if (!engine.getStatus().isPlaying() || !engine.getReel(pos).isRunning()) return;
        SlotSound.CLICK_CHORD.playAt(plugin, loc);
        SlotEngine.StopResult result = engine.stopReel(pos);
        if (!result.allStopped()) {
            if (result.bonusTenpai()) {
                SlotSound.TENPAI.playAt(plugin, loc);
            }
            return;
        }

        if (result.bonusAnnouncedNow()) {
            SlotSound.BONUS_ANNOUNCE.playAt(plugin, loc);
        }
        if (result.lost()) {
            SlotSound.LOSE.playAt(plugin, loc);
            return;
        }
        if (result.matchedFlag() == Flag.F_REPLAY) {
            SlotSound.REPLAY.playAt(plugin, loc);
        } else if (result.matchedFlag() == Flag.F_GRAPE) {
            SlotSound.GRAPE.playAt(plugin, loc);
        }
        if (result.bonusStarted()) {
            if (result.matchedFlag() == Flag.F_BB) {
                SlotSound.BIG_WIN.playAt(plugin, loc, 0, () -> startBonusBgmLoop(machine));
            } else {
                startBonusBgmLoop(machine);
            }
        }
    }

    private void startBonusBgmLoop(ManagedMachine machine) {
        if (machine.bgmActive) return;
        machine.bgmActive = true;
        scheduleNextBgmBar(machine);
    }

    private void scheduleNextBgmBar(ManagedMachine machine) {
        Location loc = machine.screen().getBukkitLocation();
        if (loc == null || machine.destroyed || !machines.containsKey(machine.id())) {
            machine.bgmActive = false;
            return;
        }
        if (machine.engine().isBonusNow()) {
            SlotSound.BIG_BGM.playAt(plugin, loc, 6, () -> scheduleNextBgmBar(machine));
        } else {
            machine.bgmActive = false;
            SlotSound.BIG_END.playAt(plugin, loc, 6, null);
        }
    }

    private void handleLend(Player player, SlotEngine engine) {
        if (engine.getStatus() != SlotStatus.IDLE || engine.getRamSnapshot().payOut > 0) return;
        PluginConfig.Lend lend = config.lend;
        EconomyResponse response = economy.withdraw(player, lend.price);
        if (response.transactionSuccess()) {
            engine.addPayout(lend.count);
            engine.addPayInStat(lend.count);
            player.sendMessage(messages.get("slot.lend-success",
                    Placeholder.unparsed("count", String.valueOf(lend.count)),
                    Placeholder.unparsed("balance", economy.format(response.balance))));
        } else {
            player.sendMessage(messages.get("slot.lend-failed",
                    Placeholder.unparsed("balance", economy.format(response.balance))));
        }
    }

    private void handleCashout(Player player, SlotEngine engine) {
        SlotEngine.CashoutResult cashout = engine.tryCashOut();
        if (cashout == null) return;

        long coins = cashout.coins();
        long games = cashout.games();
        if (coins > 0) {
            ItemStack ticket = ticketService.createTicket(coins);
            player.getScheduler().run(plugin, task -> {
                var leftovers = player.getInventory().addItem(ticket);
                leftovers.values().forEach(item -> player.getWorld().dropItemNaturally(player.getLocation(), item));
            }, () -> engine.restoreCashedOutCoins(cashout.creditCoins(), cashout.trayCoins()));
        }
        player.sendMessage(messages.get("slot.cashout",
                Placeholder.unparsed("games", String.valueOf(games)),
                Placeholder.unparsed("coins", String.valueOf(coins))));
    }

    private void handleWithdraw(Player player, ManagedMachine machine) {
        SlotEngine engine = machine.engine();
        if (machine.destroyed || engine.getStatus() != SlotStatus.IDLE || engine.getRamSnapshot().payOut > 0) return;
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
                    engine.addPayout(amount);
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
