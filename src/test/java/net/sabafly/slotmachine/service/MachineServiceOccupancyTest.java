// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 ikafly144
package net.sabafly.slotmachine.service;

import net.kyori.adventure.key.Key;
import net.sabafly.slotmachine.Permissions;
import net.sabafly.slotmachine.packet.VirtualScreen;
import net.sabafly.slotmachine.packet.VirtualScreenManager;
import net.sabafly.slotmachine.packet.VirtualSeatManager;
import net.sabafly.slotmachine.packet.VirtualSeatManagerTestAccess;
import net.sabafly.slotmachine.slot.SlotMachineEngine;
import net.sabafly.slotmachine.slot.SlotMachineType;
import net.sabafly.slotmachine.slot.SlotStats;
import net.sabafly.slotmachine.slot.counter.CounterMachineEngine;
import net.sabafly.slotmachine.slot.illusion.IllusionEngine;
import net.sabafly.slotmachine.slot.illusion.IllusionRamData;
import net.sabafly.slotmachine.slot.illusion.IllusionScreenRenderer;
import net.sabafly.slotmachine.slot.illusion.IllusionVariant;
import net.sabafly.slotmachine.slot.mining.MiningPachinkoEngine;
import net.sabafly.slotmachine.slot.mining.MiningPachinkoMachineType;
import net.sabafly.slotmachine.slot.mining.MiningPachinkoRenderer;
import net.sabafly.slotmachine.slot.mining.MiningPachinkoState;
import net.sabafly.slotmachine.slot.pachinko.PachinkoEngine;
import net.sabafly.slotmachine.slot.pachinko.PachinkoMachineType;
import net.sabafly.slotmachine.slot.pachinko.PachinkoScreenRenderer;
import net.sabafly.slotmachine.slot.pachinko.PachinkoState;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.*;

class MachineServiceOccupancyTest {

    private static Plugin dummyPlugin() {
        return (Plugin) Proxy.newProxyInstance(
                Plugin.class.getClassLoader(),
                new Class<?>[]{Plugin.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "getName" -> "SlotMachine";
                    case "namespace" -> "slotmachine";
                    case "isEnabled" -> false;
                    default -> null;
                }
        );
    }

    private static Player dummyPlayer(UUID id, Set<String> permissions) {
        PlayerInventory inventory = (PlayerInventory) Proxy.newProxyInstance(
                PlayerInventory.class.getClassLoader(),
                new Class<?>[]{PlayerInventory.class},
                (proxy, method, args) -> null
        );
        return (Player) Proxy.newProxyInstance(
                Player.class.getClassLoader(),
                new Class<?>[]{Player.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "getUniqueId" -> id;
                    case "getName" -> "Player-" + id.toString().substring(0, 6);
                    case "getInventory" -> inventory;
                    case "hasPermission" -> args != null && args.length == 1 && permissions.contains(String.valueOf(args[0]));
                    case "isOnline" -> true;
                    case "isSneaking" -> false;
                    case "locale" -> Locale.ENGLISH;
                    case "equals" -> proxy == args[0];
                    case "hashCode" -> id.hashCode();
                    default -> null;
                }
        );
    }

    private static final class StubAdminItemService extends AdminItemService {
        private final Function<@Nullable ItemStack, @Nullable AdminItemType> resolver;

        private StubAdminItemService(Plugin plugin, Function<@Nullable ItemStack, @Nullable AdminItemType> resolver) {
            super(plugin, null, null);
            this.resolver = resolver;
        }

        @Override
        public @Nullable AdminItemType getItemType(@Nullable ItemStack item) {
            return resolver.apply(item);
        }
    }

    private record EngineSpy(SlotMachineEngine proxy, AtomicInteger handleClickCalls) {
        static EngineSpy wrap(SlotMachineEngine delegate, boolean forwardHandleClick) {
            AtomicInteger calls = new AtomicInteger();
            SlotMachineEngine proxy = (SlotMachineEngine) Proxy.newProxyInstance(
                    SlotMachineEngine.class.getClassLoader(),
                    new Class<?>[]{SlotMachineEngine.class},
                    (p, method, args) -> {
                        if ("handleClick".equals(method.getName())) {
                            calls.incrementAndGet();
                            if (!forwardHandleClick) {
                                return null;
                            }
                        }
                        return method.invoke(delegate, args);
                    }
            );
            return new EngineSpy(proxy, calls);
        }
    }

    private record Harness(
            MachineService service,
            VirtualSeatManager seatManager,
            Set<UUID> onlinePlayers,
            AtomicReference<AdminItemService.AdminItemType> heldAdminItem
    ) {}

    private static Harness createHarness() {
        Plugin plugin = dummyPlugin();
        Set<UUID> onlinePlayers = new HashSet<>();
        VirtualSeatManager seatManager = VirtualSeatManagerTestAccess.createSeatManager(plugin, onlinePlayers::contains);
        VirtualScreenManager screenManager = VirtualSeatManagerTestAccess.createScreenManager(
                plugin,
                (p, s, px, py, atk) -> {},
                seatManager
        );
        AtomicReference<AdminItemService.AdminItemType> heldAdminItem = new AtomicReference<>(null);
        AdminItemService adminItemService = new StubAdminItemService(plugin, item -> heldAdminItem.get());

        MachineService service = new MachineService(
                plugin,
                null,
                null,
                null,
                screenManager,
                null,
                null,
                null,
                null,
                adminItemService,
                null
        );
        return new Harness(service, seatManager, onlinePlayers, heldAdminItem);
    }

    private static VirtualScreen newScreen(UUID machineId) {
        return new VirtualScreen(machineId, "world", 10, 65, 20, BlockFace.SOUTH, false, false, null);
    }

    private static void seatPlayer(VirtualSeatManager seatManager, UUID playerId, UUID machineId) {
        VirtualSeatManagerTestAccess.putSession(
                seatManager,
                new VirtualSeatManager.SeatSession(
                        playerId,
                        machineId,
                        2001,
                        "world",
                        10,
                        65,
                        20,
                        BlockFace.SOUTH,
                        10.5,
                        64.0,
                        21.5
                )
        );
    }

    @Test
    void bystanderClicksRejectedAcrossIllusionButtonsAndAttack() {
        Harness harness = createHarness();
        UUID machineId = UUID.randomUUID();
        UUID occupantId = UUID.randomUUID();
        UUID bystanderId = UUID.randomUUID();
        harness.onlinePlayers().add(occupantId);
        harness.onlinePlayers().add(bystanderId);

        IllusionRamData ram = new IllusionRamData();
        ram.coin = 50;
        ram.tray = 100;
        IllusionEngine realEngine = new IllusionEngine(IllusionVariant.CLASSIC, 3, ram, new SlotStats());
        EngineSpy spy = EngineSpy.wrap(realEngine, true);
        VirtualScreen screen = newScreen(machineId);
        harness.service().registerMachineForTest(new MachineService.ManagedMachine(machineId, (SlotMachineType) null, spy.proxy(), screen));
        seatPlayer(harness.seatManager(), occupantId, machineId);

        Player bystander = dummyPlayer(bystanderId, Set.of(Permissions.PLAY));

        int[][] illusionButtons = {
                {11, 74},  // CASHOUT
                {116, 56}, // LEND_COINS
                {117, 47}, // WITHDRAW_MEDAL
                {105, 68}, // BET_1
                {118, 68}, // MAX_BET
                {20, 70}   // START_LEVER (non-seated button)
        };
        assertEquals(IllusionScreenRenderer.ButtonAction.CASHOUT, IllusionScreenRenderer.hitTest(11, 74));
        assertEquals(IllusionScreenRenderer.ButtonAction.LEND_COINS, IllusionScreenRenderer.hitTest(116, 56));
        assertEquals(IllusionScreenRenderer.ButtonAction.WITHDRAW_MEDAL, IllusionScreenRenderer.hitTest(117, 47));
        assertEquals(IllusionScreenRenderer.ButtonAction.BET_1, IllusionScreenRenderer.hitTest(105, 68));
        assertEquals(IllusionScreenRenderer.ButtonAction.MAX_BET, IllusionScreenRenderer.hitTest(118, 68));

        for (int[] coords : illusionButtons) {
            harness.service().handleClick(bystander, screen, coords[0], coords[1], false);
            harness.service().handleClick(bystander, screen, coords[0], coords[1], true);
        }

        assertEquals(0, spy.handleClickCalls().get(), "Bystander must not invoke engine.handleClick on occupied Illusion machine");
        assertEquals(50, realEngine.getCredit(), "Seated player's credit must remain unchanged");
        assertEquals(100, realEngine.getTray(), "Seated player's tray must remain unchanged");
        assertEquals(0, realEngine.getCurrentBet(), "Seated player's bet must remain unchanged");

        // Seated player themselves can still click BET_1 without extra clicks
        Player occupant = dummyPlayer(occupantId, Set.of(Permissions.PLAY));
        harness.service().handleClick(occupant, screen, 105, 68, false);
        assertEquals(1, spy.handleClickCalls().get(), "Seated player click must dispatch to engine.handleClick");
        assertEquals(1, realEngine.getCurrentBet(), "Seated player BET_1 must mutate bet");
    }

    @Test
    void bystanderClicksRejectedAcrossPachinkoButtonsAndAttack() {
        Harness harness = createHarness();
        UUID machineId = UUID.randomUUID();
        UUID occupantId = UUID.randomUUID();
        UUID bystanderId = UUID.randomUUID();
        harness.onlinePlayers().add(occupantId);
        harness.onlinePlayers().add(bystanderId);

        PachinkoState state = new PachinkoState();
        state.coin = 250;
        state.phase = PachinkoState.Phase.PUSH_CHANCE;
        PachinkoEngine realEngine = new PachinkoEngine(PachinkoMachineType.ID, 3, state, new SlotStats(), () -> 5);
        EngineSpy spy = EngineSpy.wrap(realEngine, false);
        VirtualScreen screen = newScreen(machineId);
        harness.service().registerMachineForTest(new MachineService.ManagedMachine(machineId, (SlotMachineType) null, spy.proxy(), screen));
        seatPlayer(harness.seatManager(), occupantId, machineId);

        Player bystander = dummyPlayer(bystanderId, Set.of(Permissions.PLAY));

        assertEquals(PachinkoScreenRenderer.ButtonAction.CASHOUT, PachinkoScreenRenderer.hitTest(118, 80));
        assertEquals(PachinkoScreenRenderer.ButtonAction.LEND_COINS, PachinkoScreenRenderer.hitTest(118, 20));
        assertEquals(PachinkoScreenRenderer.ButtonAction.WITHDRAW_MEDAL, PachinkoScreenRenderer.hitTest(118, 50));
        assertEquals(PachinkoScreenRenderer.ButtonAction.PUSH_BUTTON, PachinkoScreenRenderer.hitTest(50, 68));
        assertTrue(realEngine.isSeatedClickButton(50, 68), "PUSH_BUTTON during PUSH_CHANCE is a seated click button");

        int[][] pachinkoButtons = {
                {118, 80}, // CASHOUT
                {118, 20}, // LEND_COINS
                {118, 50}, // WITHDRAW_MEDAL
                {50, 68}   // PUSH_BUTTON
        };
        for (int[] coords : pachinkoButtons) {
            harness.service().handleClick(bystander, screen, coords[0], coords[1], false);
            harness.service().handleClick(bystander, screen, coords[0], coords[1], true);
        }

        assertEquals(0, spy.handleClickCalls().get(), "Bystander must not invoke engine.handleClick on occupied Pachinko machine");
        assertEquals(250, realEngine.getCredit());

        // Seated player clicking PUSH_BUTTON is allowed
        Player occupant = dummyPlayer(occupantId, Set.of(Permissions.PLAY));
        harness.service().handleClick(occupant, screen, 50, 68, false);
        assertEquals(1, spy.handleClickCalls().get());
    }

    @Test
    void bystanderClicksRejectedAcrossMiningPachinkoButtonsAndAttack() {
        Harness harness = createHarness();
        UUID machineId = UUID.randomUUID();
        UUID occupantId = UUID.randomUUID();
        UUID bystanderId = UUID.randomUUID();
        harness.onlinePlayers().add(occupantId);
        harness.onlinePlayers().add(bystanderId);

        MiningPachinkoState state = new MiningPachinkoState();
        state.coin = 300;
        state.phase = MiningPachinkoState.Phase.PUSH_CHANCE;
        MiningPachinkoEngine realEngine = new MiningPachinkoEngine(MiningPachinkoMachineType.ID, 3, state, new SlotStats(), () -> 5);
        EngineSpy spy = EngineSpy.wrap(realEngine, false);
        VirtualScreen screen = newScreen(machineId);
        harness.service().registerMachineForTest(new MachineService.ManagedMachine(machineId, (SlotMachineType) null, spy.proxy(), screen));
        seatPlayer(harness.seatManager(), occupantId, machineId);

        Player bystander = dummyPlayer(bystanderId, Set.of(Permissions.PLAY));

        assertEquals(MiningPachinkoRenderer.ButtonAction.CASHOUT, MiningPachinkoRenderer.hitTest(118, 80));
        assertEquals(MiningPachinkoRenderer.ButtonAction.LEND_COINS, MiningPachinkoRenderer.hitTest(118, 20));
        assertEquals(MiningPachinkoRenderer.ButtonAction.WITHDRAW_MEDAL, MiningPachinkoRenderer.hitTest(118, 50));
        assertEquals(MiningPachinkoRenderer.ButtonAction.PUSH_BUTTON, MiningPachinkoRenderer.hitTest(50, 68));
        assertTrue(realEngine.isSeatedClickButton(50, 68));

        int[][] miningButtons = {
                {118, 80}, // CASHOUT
                {118, 20}, // LEND_COINS
                {118, 50}, // WITHDRAW_MEDAL
                {50, 68}   // PUSH_BUTTON
        };
        for (int[] coords : miningButtons) {
            harness.service().handleClick(bystander, screen, coords[0], coords[1], false);
            harness.service().handleClick(bystander, screen, coords[0], coords[1], true);
        }

        assertEquals(0, spy.handleClickCalls().get(), "Bystander must not invoke engine.handleClick on occupied MiningPachinko machine");
        assertEquals(300, realEngine.getCredit());

        // Seated player clicking CASHOUT is allowed
        Player occupant = dummyPlayer(occupantId, Set.of(Permissions.PLAY));
        harness.service().handleClick(occupant, screen, 118, 80, false);
        assertEquals(1, spy.handleClickCalls().get());
    }

    @Test
    void offlineOccupantIsClearedAndNewPlayerCanInteract() {
        Harness harness = createHarness();
        UUID machineId = UUID.randomUUID();
        UUID offlineOccupantId = UUID.randomUUID();
        UUID newPlayerId = UUID.randomUUID();
        harness.onlinePlayers().add(newPlayerId);

        IllusionRamData ram = new IllusionRamData();
        ram.coin = 50;
        IllusionEngine realEngine = new IllusionEngine(IllusionVariant.CLASSIC, 3, ram, new SlotStats());
        EngineSpy spy = EngineSpy.wrap(realEngine, true);
        VirtualScreen screen = newScreen(machineId);
        harness.service().registerMachineForTest(new MachineService.ManagedMachine(machineId, (SlotMachineType) null, spy.proxy(), screen));
        seatPlayer(harness.seatManager(), offlineOccupantId, machineId);

        Player newPlayer = dummyPlayer(newPlayerId, Set.of(Permissions.PLAY));
        harness.service().handleClick(newPlayer, screen, 105, 68, false);

        assertNull(harness.seatManager().getSessionForMachine(machineId), "Offline occupant session must be removed");
        assertEquals(1, spy.handleClickCalls().get(), "New player must be allowed to interact once stale session is cleared");
        assertEquals(1, realEngine.getCurrentBet());
    }

    @Test
    void unoccupiedMachinePreservesExistingBehavior() {
        Harness harness = createHarness();
        UUID machineId = UUID.randomUUID();
        UUID playerId = UUID.randomUUID();
        harness.onlinePlayers().add(playerId);

        IllusionRamData ram = new IllusionRamData();
        ram.coin = 50;
        IllusionEngine realEngine = new IllusionEngine(IllusionVariant.CLASSIC, 3, ram, new SlotStats());
        EngineSpy spy = EngineSpy.wrap(realEngine, true);
        VirtualScreen screen = newScreen(machineId);
        harness.service().registerMachineForTest(new MachineService.ManagedMachine(machineId, (SlotMachineType) null, spy.proxy(), screen));

        Player player = dummyPlayer(playerId, Set.of(Permissions.PLAY));
        harness.service().handleClick(player, screen, 118, 68, false); // MAX_BET on free machine

        assertEquals(1, spy.handleClickCalls().get());
        assertEquals(3, realEngine.getCurrentBet());
    }

    @Test
    void adminWandRunsBeforeOccupancyGuard() {
        Harness harness = createHarness();
        UUID machineId = UUID.randomUUID();
        UUID occupantId = UUID.randomUUID();
        UUID adminId = UUID.randomUUID();
        harness.onlinePlayers().add(occupantId);
        harness.onlinePlayers().add(adminId);

        IllusionEngine realEngine = new IllusionEngine(IllusionVariant.CLASSIC, 3, new IllusionRamData(), new SlotStats());
        EngineSpy spy = EngineSpy.wrap(realEngine, false);
        VirtualScreen screen = newScreen(machineId);
        harness.service().registerMachineForTest(new MachineService.ManagedMachine(machineId, (SlotMachineType) null, spy.proxy(), screen));
        seatPlayer(harness.seatManager(), occupantId, machineId);

        AtomicInteger inspectCalls = new AtomicInteger();
        harness.service().setAdminInspectHandler((p, m) -> inspectCalls.incrementAndGet());
        harness.heldAdminItem().set(AdminItemService.AdminItemType.ADMIN_WAND);

        Player admin = dummyPlayer(adminId, Set.of(Permissions.PLAY, AdminItemService.PERM_ADMIN_WAND));
        harness.service().handleClick(admin, screen, 11, 74, false);

        assertEquals(1, inspectCalls.get(), "Admin wand must still inspect an occupied machine");
        assertEquals(0, spy.handleClickCalls().get());
    }

    @Test
    void counterMachineIsNotBlockedByOccupancyGuard() {
        Harness harness = createHarness();
        UUID machineId = UUID.randomUUID();
        UUID otherPlayerId = UUID.randomUUID();
        UUID clickingPlayerId = UUID.randomUUID();
        harness.onlinePlayers().add(otherPlayerId);
        harness.onlinePlayers().add(clickingPlayerId);

        CounterMachineEngine counterEngine = new CounterMachineEngine(
                Key.key("slotmachine", "prize_counter"),
                CounterMachineEngine.CounterKind.PRIZE_COUNTER,
                new SlotStats(),
                null
        );
        assertFalse(counterEngine.supportsSeating(), "CounterMachineEngine must not support seating");
        EngineSpy spy = EngineSpy.wrap(counterEngine, false);
        VirtualScreen screen = newScreen(machineId);
        harness.service().registerMachineForTest(new MachineService.ManagedMachine(machineId, (SlotMachineType) null, spy.proxy(), screen));
        seatPlayer(harness.seatManager(), otherPlayerId, machineId);

        Player player = dummyPlayer(clickingPlayerId, Set.of(Permissions.PURCHASE));
        harness.service().handleClick(player, screen, 64, 64, false);

        assertEquals(1, spy.handleClickCalls().get(), "CounterMachineEngine clicks must not be blocked by seat occupancy");
    }
}
