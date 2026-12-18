// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 ikafly144
package net.sabafly.slotmachine;

import io.papermc.paper.plugin.lifecycle.event.types.LifecycleEvents;
import net.sabafly.slotmachine.command.SlotMachineCommand;
import net.sabafly.slotmachine.config.MessageService;
import net.sabafly.slotmachine.config.PluginConfig;
import net.sabafly.slotmachine.database.DatabaseManager;
import net.sabafly.slotmachine.database.H2BallRepository;
import net.sabafly.slotmachine.database.H2MachineRepository;
import net.sabafly.slotmachine.database.H2MedalRepository;
import net.sabafly.slotmachine.listener.AdminToolListener;
import net.sabafly.slotmachine.listener.MachineChunkListener;
import net.sabafly.slotmachine.listener.MenuListener;
import net.sabafly.slotmachine.listener.SeatListener;
import net.sabafly.slotmachine.menu.ConfigMenu;
import net.sabafly.slotmachine.packet.VirtualScreenManager;
import net.sabafly.slotmachine.service.AdminItemService;
import net.sabafly.slotmachine.service.BallService;
import net.sabafly.slotmachine.service.EconomyService;
import net.sabafly.slotmachine.service.MachineService;
import net.sabafly.slotmachine.service.MedalService;
import net.sabafly.slotmachine.service.PrizeService;
import net.sabafly.slotmachine.service.TicketService;
import net.sabafly.slotmachine.slot.SlotMachineRegistry;
import net.sabafly.slotmachine.menu.ExchangeMenu;
import net.sabafly.slotmachine.menu.PrizeMenu;
import net.sabafly.slotmachine.slot.counter.ExchangeBoothMachineType;
import net.sabafly.slotmachine.slot.counter.PrizeCounterMachineType;
import net.sabafly.slotmachine.slot.god.GodMachineType;
import net.sabafly.slotmachine.slot.illusion.IllusionMachineType;
import net.sabafly.slotmachine.slot.illusion.IllusionVariant;
import net.sabafly.slotmachine.slot.pachinko.PachinkoMachineType;
import net.sabafly.slotmachine.slot.mining.MinecraftAssetCache;
import net.sabafly.slotmachine.slot.mining.MiningPachinkoMachineType;
import org.bukkit.plugin.java.JavaPlugin;
import org.spongepowered.configurate.CommentedConfigurationNode;
import org.spongepowered.configurate.ConfigurateException;
import org.spongepowered.configurate.loader.HeaderMode;
import org.spongepowered.configurate.yaml.NodeStyle;
import org.spongepowered.configurate.yaml.YamlConfigurationLoader;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.SQLException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.logging.Level;

public final class SlotMachine extends JavaPlugin {
    private PluginConfig config;
    private MessageService messageService;
    private DatabaseManager databaseManager;
    private ExecutorService currencyIoExecutor;
    private VirtualScreenManager screenManager;
    private SlotMachineRegistry machineRegistry;
    private MachineService machineService;
    private MedalService medalService;
    private BallService ballService;
    private PrizeService prizeService;
    private TicketService ticketService;
    private EconomyService economyService;
    private AdminItemService adminItemService;

    @Override
    public void onEnable() {
        if (!loadConfigFile()) {
            getServer().getPluginManager().disablePlugin(this);
            return;
        }

        this.messageService = new MessageService(getDataFolder().toPath(), getLogger());
        if (!this.messageService.load(config.defaultLocale)) {
            getLogger().warning("Failed to load language files; falling back to default message keys.");
        }

        this.economyService = EconomyService.fromServer(getServer());
        if (this.economyService == null) {
            getLogger().severe("Vault economy provider not found. Disabling SlotMachine.");
            getServer().getPluginManager().disablePlugin(this);
            return;
        }

        if (getServer().getPluginManager().getPlugin("packetevents") == null) {
            getLogger().severe("PacketEvents plugin not found. Disabling SlotMachine.");
            getServer().getPluginManager().disablePlugin(this);
            return;
        }

        try {
            this.databaseManager = new DatabaseManager(getDataFolder().toPath(), config.database, getLogger());
        } catch (SQLException | IllegalArgumentException e) {
            getLogger().severe("Failed to initialize database: " + e.getMessage());
            getServer().getPluginManager().disablePlugin(this);
            return;
        }

        this.machineRegistry = new SlotMachineRegistry();
        this.machineRegistry.register(new IllusionMachineType(messageService));
        this.machineRegistry.register(new IllusionMachineType(IllusionVariant.MY_ILLUSION_V, messageService));
        this.machineRegistry.register(new IllusionMachineType(IllusionVariant.FUNKY_ILLUSION_2, messageService));
        // Legacy DB compatibility aliases for pre-rebrand machine IDs
        this.machineRegistry.registerAlias(net.kyori.adventure.key.Key.key("slotmachine", "juggler"), IllusionVariant.CLASSIC.typeId());
        this.machineRegistry.registerAlias(net.kyori.adventure.key.Key.key("slotmachine", "my_juggler_v"), IllusionVariant.MY_ILLUSION_V.typeId());
        this.machineRegistry.registerAlias(net.kyori.adventure.key.Key.key("slotmachine", "funky_juggler_2"), IllusionVariant.FUNKY_ILLUSION_2.typeId());
        this.machineRegistry.register(new GodMachineType());
        this.machineRegistry.register(new PachinkoMachineType(() -> config.pachinko.ballsPerMedal, messageService));
        this.machineRegistry.registerAlias(PachinkoMachineType.LEGACY_ID, PachinkoMachineType.ID);
        this.machineRegistry.register(new MiningPachinkoMachineType(() -> config.pachinko.ballsPerMedal, messageService));
        MinecraftAssetCache.initializeAsync(getDataFolder().toPath(), getServer().getMinecraftVersion(), getLogger());
        this.machineRegistry.register(new PrizeCounterMachineType(messageService));
        this.machineRegistry.register(new ExchangeBoothMachineType(messageService));

        var medalRepo = new H2MedalRepository(databaseManager);
        var ballRepo = new H2BallRepository(databaseManager);
        var machineRepo = new H2MachineRepository(databaseManager);

        AtomicInteger currencyThreadCounter = new AtomicInteger(1);
        this.currencyIoExecutor = Executors.newFixedThreadPool(4, r -> {
            Thread t = new Thread(r, "SlotMachine-CurrencyIO-" + currencyThreadCounter.getAndIncrement());
            t.setDaemon(true);
            return t;
        });

        this.medalService = new MedalService(medalRepo, config, currencyIoExecutor);
        this.ballService = new BallService(ballRepo, config, currencyIoExecutor);
        this.ticketService = new TicketService(this, messageService);
        this.prizeService = new PrizeService(this, config, messageService);
        this.adminItemService = new AdminItemService(this, messageService, machineRegistry);

        this.screenManager = new VirtualScreenManager(this, (player, screen, px, py, isAttack) -> {
            if (machineService != null) {
                machineService.handleClick(player, screen, px, py, isAttack);
            }
        });

        this.machineService = new MachineService(
                this,
                config,
                messageService,
                machineRepo,
                screenManager,
                medalService,
                ballService,
                ticketService,
                economyService,
                adminItemService,
                machineRegistry
        );
        this.machineService.setAdminInspectHandler((player, machine) ->
                player.openInventory(new ConfigMenu(this, player, machine, messageService).getInventory()));
        this.machineService.setPrizeMenuOpener(player -> PrizeMenu.openAsync(
                this,
                player,
                1,
                medalService,
                ballService,
                prizeService,
                ticketService,
                messageService,
                config.pachinko.ballsPerMedal
        ));
        this.machineService.setExchangeMenuOpener(player -> player.getScheduler().run(this, task -> {
            ExchangeMenu menu = new ExchangeMenu(this, player, prizeService, economyService, messageService);
            player.openInventory(menu.getInventory());
        }, null));

        this.screenManager.register();
        this.machineService.start();

        getServer().getPluginManager().registerEvents(
                new MenuListener(this, machineService, medalService, ballService, prizeService, ticketService, messageService),
                this
        );
        getServer().getPluginManager().registerEvents(
                new AdminToolListener(adminItemService, machineService, messageService),
                this
        );
        getServer().getPluginManager().registerEvents(
                new MachineChunkListener(machineService),
                this
        );
        getServer().getPluginManager().registerEvents(
                new SeatListener(screenManager),
                this
        );

        SlotMachineCommand command = new SlotMachineCommand(
                this,
                medalService,
                ballService,
                machineService,
                prizeService,
                ticketService,
                economyService,
                messageService,
                adminItemService,
                machineRegistry,
                () -> config.pachinko.ballsPerMedal
        );
        getLifecycleManager().registerEventHandler(LifecycleEvents.COMMANDS, event ->
                event.registrar().register(command.buildNode(), "SlotMachine main command", command.aliases()));

        getLogger().info("SlotMachine enabled (version " + getPluginMeta().getVersion() + ")");
    }

    public SlotMachineRegistry getMachineRegistry() {
        return machineRegistry;
    }

    @Override
    public void onDisable() {
        if (machineService != null) {
            try {
                machineService.stop();
            } catch (Exception e) {
                getLogger().log(Level.SEVERE, "Error stopping machineService", e);
            }
        }
        if (screenManager != null) {
            try {
                screenManager.unregister();
            } catch (Exception e) {
                getLogger().log(Level.SEVERE, "Error unregistering screenManager", e);
            }
        }
        if (currencyIoExecutor != null) {
            currencyIoExecutor.shutdown();
            try {
                if (!currencyIoExecutor.awaitTermination(5, TimeUnit.SECONDS)) {
                    currencyIoExecutor.shutdownNow();
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                currencyIoExecutor.shutdownNow();
            }
        }
        if (databaseManager != null) {
            try {
                databaseManager.close();
            } catch (Exception e) {
                getLogger().log(Level.SEVERE, "Error closing databaseManager", e);
            }
        }
        getLogger().info("SlotMachine disabled");
    }

    public boolean reloadAllConfigs() {
        boolean configOk = loadConfigFile();
        boolean messagesOk = messageService == null || messageService.load(config.defaultLocale);
        return configOk && messagesOk;
    }

    private boolean loadConfigFile() {
        try {
            Path dataDir = getDataFolder().toPath();
            Files.createDirectories(dataDir);
            Path configPath = dataDir.resolve("config.yml");
            if (Files.notExists(configPath)) {
                saveDefaultConfig();
            }
            YamlConfigurationLoader loader = YamlConfigurationLoader.builder()
                    .path(configPath)
                    .indent(2)
                    .headerMode(HeaderMode.PRESET)
                    .nodeStyle(NodeStyle.BLOCK)
                    .build();
            CommentedConfigurationNode node = loader.load();
            PluginConfig loaded = node.get(PluginConfig.class, new PluginConfig());
            if (this.config == null) {
                this.config = loaded;
            } else {
                // Mutate existing config instance fields so injected services see updated values
                this.config.defaultLocale = loaded.defaultLocale;
                this.config.database = loaded.database;
                this.config.lend = loaded.lend;
                this.config.prize = loaded.prize;
                this.config.pachinko = loaded.pachinko;
            }
            node.set(PluginConfig.class, this.config);
            loader.save(node);
            return true;
        } catch (ConfigurateException e) {
            getLogger().severe("Failed to load config.yml: " + e.getMessage());
            return false;
        } catch (Exception e) {
            getLogger().severe("Unexpected error loading config.yml: " + e.getMessage());
            return false;
        }
    }
}
