// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 ikafly144
package net.sabafly.slotmachine.listener;

import net.kyori.adventure.key.Key;
import net.kyori.adventure.sound.Sound;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.sabafly.slotmachine.Permissions;
import net.sabafly.slotmachine.config.MessageService;
import net.sabafly.slotmachine.menu.ConfigMenu;
import net.sabafly.slotmachine.menu.ExchangeMenu;
import net.sabafly.slotmachine.menu.PrizeMenu;
import net.sabafly.slotmachine.service.BallService;
import net.sabafly.slotmachine.service.MachineService;
import net.sabafly.slotmachine.service.MedalService;
import net.sabafly.slotmachine.service.PrizeService;
import net.sabafly.slotmachine.service.TicketService;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;

public class MenuListener implements Listener {
    private static final int MAX_BULK_PURCHASE = 10;

    private final Plugin plugin;
    private final MachineService machineService;
    private final MedalService medalService;
    private final BallService ballService;
    private final PrizeService prizeService;
    private final TicketService ticketService;
    private final MessageService messages;
    private final Set<UUID> inFlightPlayers = ConcurrentHashMap.newKeySet();

    public MenuListener(
            Plugin plugin,
            MachineService machineService,
            MedalService medalService,
            BallService ballService,
            PrizeService prizeService,
            TicketService ticketService,
            MessageService messages
    ) {
        this.plugin = plugin;
        this.machineService = machineService;
        this.medalService = medalService;
        this.ballService = ballService;
        this.prizeService = prizeService;
        this.ticketService = ticketService;
        this.messages = messages;
    }

    @EventHandler(ignoreCancelled = true)
    public void onInventoryClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) return;
        Inventory top = event.getInventory();

        if (top.getHolder(false) instanceof ConfigMenu configMenu) {
            handleConfigClick(event, player, configMenu);
        } else if (top.getHolder(false) instanceof PrizeMenu prizeMenu) {
            handlePrizeClick(event, player, prizeMenu);
        } else if (top.getHolder(false) instanceof ExchangeMenu exchangeMenu) {
            handleExchangeClick(event, player, exchangeMenu);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onInventoryDrag(InventoryDragEvent event) {
        Inventory top = event.getInventory();
        if (top.getHolder(false) instanceof ConfigMenu || top.getHolder(false) instanceof PrizeMenu) {
            int topSize = top.getSize();
            for (int rawSlot : event.getRawSlots()) {
                if (rawSlot < topSize) {
                    event.setCancelled(true);
                    return;
                }
            }
        } else if (top.getHolder(false) instanceof ExchangeMenu exchangeMenu) {
            for (int rawSlot : event.getRawSlots()) {
                if (exchangeMenu.isControlSlot(rawSlot)) {
                    event.setCancelled(true);
                    return;
                }
            }
            exchangeMenu.scheduleRefreshControls();
        }
    }

    private void handleConfigClick(InventoryClickEvent event, Player player, ConfigMenu configMenu) {
        event.setCancelled(true);
        if (!player.hasPermission(Permissions.WAND)) return;

        Inventory clickedInv = event.getClickedInventory();
        if (clickedInv == null || !(clickedInv.getHolder(false) instanceof ConfigMenu)) return;

        ItemStack clicked = event.getCurrentItem();
        if (clicked == null || !clicked.hasItemMeta()) return;
        String action = clicked.getItemMeta().getPersistentDataContainer()
                .getOrDefault(configMenu.getActionKey(), PersistentDataType.STRING, "NONE");

        MachineService.ManagedMachine machine = configMenu.getMachine();
        if (machine == null) return;

        switch (action) {
            case "CANCEL_GAME" -> {
                machine.engine().cancelPlay();
                machine.markDirty();
            }
            case "TOGGLE_FLAG" -> {
                machine.engine().nextDebugFlag();
                machine.markDirty();
            }
            case "TOGGLE_SETTING" -> {
                machine.engine().nextSetting();
                machine.markDirty();
            }
            case "TOGGLE_DEBUG" -> {
                machine.engine().toggleDebug();
                machine.markDirty();
            }
            case "RESET" -> {
                machine.engine().resetRam();
                machine.markDirty();
            }
            case "RESET_STATS" -> {
                machine.engine().resetStats();
                machine.markDirty();
            }
            case "TOGGLE_TALL_MODE" -> {
                var res = machineService.toggleTallMode(machine.id());
                if (res == MachineService.TallModeToggleResult.BLOCKED_SPACE) {
                    player.sendMessage(messages.get(player, "slot.tall-mode-blocked"));
                    player.playSound(Sound.sound(Key.key("entity.villager.no"), Sound.Source.MASTER, 0.8f, 1.0f));
                    return;
                }
                if (res == MachineService.TallModeToggleResult.UNSUPPORTED || res == MachineService.TallModeToggleResult.NOT_FOUND) {
                    return;
                }
            }
            case "DESTROY" -> {
                machineService.destroyMachine(machine.id());
                player.sendMessage(messages.get(player, "slot.machine-destroyed"));
                player.closeInventory();
                return;
            }
            default -> {
                return;
            }
        }
        configMenu.refresh();
        player.playSound(Sound.sound(Key.key("ui.button.click"), Sound.Source.MASTER, 1f, 1f));
    }

    private void handlePrizeClick(InventoryClickEvent event, Player player, PrizeMenu prizeMenu) {
        Inventory clickedInv = event.getClickedInventory();
        boolean isPlayerInv = clickedInv != null
                && clickedInv.getType() == InventoryType.PLAYER
                && (event.getClick() == ClickType.LEFT || event.getClick() == ClickType.RIGHT || event.getClick() == ClickType.MIDDLE);

        if (!isPlayerInv) {
            event.setCancelled(true);
        }
        if (isPlayerInv || !player.hasPermission(Permissions.PURCHASE)) return;

        ItemStack clicked = event.getCurrentItem();
        if (clicked == null || !clicked.hasItemMeta()) return;

        ItemMeta meta = clicked.getItemMeta();
        String action = meta.getPersistentDataContainer()
                .getOrDefault(prizeService.actionKey, PersistentDataType.STRING, "NONE");

        switch (action) {
            case "TAB_ALL" -> {
                prizeMenu.switchCategory(PrizeService.PrizeCategory.ALL);
                player.playSound(Sound.sound(Key.key("ui.button.click"), Sound.Source.MASTER, 1f, 1.1f));
            }
            case "TAB_SPECIAL" -> {
                prizeMenu.switchCategory(PrizeService.PrizeCategory.SPECIAL);
                player.playSound(Sound.sound(Key.key("ui.button.click"), Sound.Source.MASTER, 1f, 1.1f));
            }
            case "TAB_CUSTOM" -> {
                prizeMenu.switchCategory(PrizeService.PrizeCategory.CUSTOM);
                player.playSound(Sound.sound(Key.key("ui.button.click"), Sound.Source.MASTER, 1f, 1.1f));
            }
            case "PREV_PAGE" -> {
                prizeMenu.switchPage(prizeMenu.getPage() - 1);
                player.playSound(Sound.sound(Key.key("ui.button.click"), Sound.Source.MASTER, 1f, 1f));
            }
            case "NEXT_PAGE" -> {
                prizeMenu.switchPage(prizeMenu.getPage() + 1);
                player.playSound(Sound.sound(Key.key("ui.button.click"), Sound.Source.MASTER, 1f, 1f));
            }
            case "TOGGLE_CURRENCY" -> {
                prizeMenu.toggleCurrencyMode();
                player.playSound(Sound.sound(Key.key("ui.button.click"), Sound.Source.MASTER, 1f, 1.15f));
            }
            case "CLOSE" -> {
                player.playSound(Sound.sound(Key.key("ui.button.click"), Sound.Source.MASTER, 1f, 0.9f));
                player.closeInventory();
            }
            case "PURCHASE" -> {
                PrizeService.PrizeEntry entry = prizeMenu.getPrizeAtSlot(event.getRawSlot());
                if (entry == null) return;
                if (entry.price() < 0) return;

                UUID playerUuid = player.getUniqueId();
                if (!inFlightPlayers.add(playerUuid)) return;

                String playerName = player.getName();
                boolean isBall = prizeMenu.getCurrencyMode() == PrizeMenu.CurrencyMode.BALL;
                long unitPrice = prizeMenu.getRequiredCost(entry.price());
                int maxCount = (event.isShiftClick() && unitPrice > 0) ? MAX_BULK_PURCHASE : 1;
                ItemStack rewardTemplate = entry.cleanItem().clone();

                CompletableFuture<PurchaseOutcome> purchaseFuture = isBall
                        ? ballService.tryPurchaseUpToWithBalanceAsync(playerUuid, playerName, unitPrice, maxCount)
                                .thenApply(r -> new PurchaseOutcome(r.success(), r.purchasedCount(), r.remainingBalance()))
                        : medalService.tryPurchaseUpToWithBalanceAsync(playerUuid, playerName, unitPrice, maxCount)
                                .thenApply(r -> new PurchaseOutcome(r.success(), r.purchasedCount(), r.remainingBalance()));

                purchaseFuture.whenComplete((result, ex) -> {
                    if (ex != null || result == null) {
                        plugin.getLogger().log(Level.WARNING, "Failed to process prize purchase for " + playerUuid, ex);
                        inFlightPlayers.remove(playerUuid);
                        return;
                    }
                    Runnable refundIfNeeded = () -> {
                        if (result.success() && unitPrice > 0 && result.purchasedCount() > 0) {
                            long refundAmount = unitPrice * result.purchasedCount();
                            CompletableFuture<Long> refundFuture = isBall
                                    ? ballService.addBallAsync(playerUuid, playerName, refundAmount)
                                    : medalService.addMedalAsync(playerUuid, playerName, refundAmount);
                            refundFuture.exceptionally(refundEx -> {
                                plugin.getLogger().log(Level.SEVERE, "Failed to refund " + refundAmount + " to " + playerUuid, refundEx);
                                return null;
                            });
                        }
                    };
                    var scheduled = player.getScheduler().run(plugin, task -> {
                        try {
                            if (!player.isOnline()) {
                                refundIfNeeded.run();
                                return;
                            }
                            if (result.success()) {
                                for (int i = 0; i < result.purchasedCount(); i++) {
                                    ItemStack reward = rewardTemplate.clone();
                                    var leftovers = player.getInventory().addItem(reward);
                                    leftovers.values().forEach(drop -> player.getWorld().dropItemNaturally(player.getLocation(), drop));
                                }
                                if (result.purchasedCount() > 1) {
                                    player.sendMessage(messages.get(player, "menu.prize-purchased-bulk",
                                            Placeholder.component("item", rewardTemplate.displayName()),
                                            Placeholder.unparsed("count", String.valueOf(result.purchasedCount()))));
                                } else {
                                    player.sendMessage(messages.get(player, "menu.prize-purchased",
                                            Placeholder.component("item", rewardTemplate.displayName())));
                                }
                                if (player.getOpenInventory().getTopInventory().getHolder(false) == prizeMenu) {
                                    if (isBall) {
                                        prizeMenu.renderWithBallBalance(result.remainingBalance());
                                    } else {
                                        prizeMenu.renderWithMedalBalance(result.remainingBalance());
                                    }
                                }
                                player.playSound(Sound.sound(Key.key("entity.experience_orb.pickup"), Sound.Source.MASTER, 0.9f, 1.25f));
                            } else {
                                player.sendMessage(messages.get(player, isBall ? "menu.prize-not-enough-balls" : "menu.prize-not-enough-medals"));
                                if (player.getOpenInventory().getTopInventory().getHolder(false) == prizeMenu) {
                                    if (isBall) {
                                        prizeMenu.renderWithBallBalance(result.remainingBalance());
                                    } else {
                                        prizeMenu.renderWithMedalBalance(result.remainingBalance());
                                    }
                                }
                                player.playSound(Sound.sound(Key.key("entity.villager.no"), Sound.Source.MASTER, 0.8f, 1.0f));
                            }
                        } finally {
                            inFlightPlayers.remove(playerUuid);
                        }
                    }, () -> {
                        try {
                            refundIfNeeded.run();
                        } finally {
                            inFlightPlayers.remove(playerUuid);
                        }
                    });
                    if (scheduled == null) {
                        try {
                            refundIfNeeded.run();
                        } finally {
                            inFlightPlayers.remove(playerUuid);
                        }
                    }
                });
            }
            case "DEPOSIT_TICKETS", "ADD_MEDAL" -> {
                UUID playerUuid = player.getUniqueId();
                String playerName = player.getName();

                ItemStack cursor = event.getCursor();
                if (cursor != null && !cursor.getType().isAir()) {
                    TicketService.TicketParseResult parsed = ticketService.parseTicket(cursor);
                    if (parsed != null) {
                        if (!parsed.valid()) {
                            player.sendMessage(messages.get(player, "menu.prize-ticket-expired"));
                            player.playSound(Sound.sound(Key.key("entity.villager.no"), Sound.Source.MASTER, 0.8f, 1.0f));
                            return;
                        }
                        if (!inFlightPlayers.add(playerUuid)) return;

                        int stackAmount = Math.max(1, cursor.getAmount());
                        long totalCoins = parsed.coins() > Long.MAX_VALUE / stackAmount
                                ? Long.MAX_VALUE
                                : parsed.coins() * stackAmount;
                        boolean isBall = parsed.currency() == TicketService.TicketCurrency.BALL;
                        ItemStack rollbackStack = cursor.clone();
                        player.setItemOnCursor(null);

                        CompletableFuture<Long> depositFuture = isBall
                                ? ballService.addBallAsync(playerUuid, playerName, totalCoins)
                                : medalService.addMedalAsync(playerUuid, playerName, totalCoins);

                        depositFuture.whenComplete((nextBalance, ex) -> {
                            var scheduled = player.getScheduler().run(plugin, task -> {
                                try {
                                    if (ex != null || nextBalance == null) {
                                        plugin.getLogger().log(Level.WARNING, "Failed to deposit cursor ticket for " + playerUuid, ex);
                                        if (player.isOnline()) {
                                            var leftovers = player.getInventory().addItem(rollbackStack);
                                            leftovers.values().forEach(drop -> player.getWorld().dropItemNaturally(player.getLocation(), drop));
                                        }
                                        return;
                                    }
                                    if (!player.isOnline()) return;
                                    if (player.getOpenInventory().getTopInventory().getHolder(false) == prizeMenu) {
                                        if (isBall) {
                                            prizeMenu.renderWithBallBalance(nextBalance);
                                        } else {
                                            prizeMenu.renderWithMedalBalance(nextBalance);
                                        }
                                    }
                                    player.sendMessage(messages.get(player, isBall ? "menu.prize-ball-ticket-added" : "menu.prize-ticket-added",
                                            Placeholder.unparsed("amount", String.format("%,d", totalCoins)),
                                            Placeholder.unparsed("balance", String.format("%,d", nextBalance))));
                                    player.playSound(Sound.sound(Key.key("entity.experience_orb.pickup"), Sound.Source.MASTER, 1f, 1.2f));
                                } finally {
                                    inFlightPlayers.remove(playerUuid);
                                }
                            }, () -> inFlightPlayers.remove(playerUuid));
                            if (scheduled == null) {
                                if (ex != null) {
                                    plugin.getLogger().log(Level.WARNING, "Failed to deposit cursor ticket for offline player " + playerUuid, ex);
                                }
                                inFlightPlayers.remove(playerUuid);
                            }
                        });
                        return;
                    }
                }

                // Deposit all valid tickets from the player's inventory in one click (separated by currency)
                long medalAdded = 0L;
                long ballAdded = 0L;
                int expiredCount = 0;
                List<Integer> medalSlots = new ArrayList<>();
                List<Integer> ballSlots = new ArrayList<>();
                List<ItemStack> medalRollback = new ArrayList<>();
                List<ItemStack> ballRollback = new ArrayList<>();
                ItemStack[] storage = player.getInventory().getStorageContents();
                for (int i = 0; i < storage.length; i++) {
                    ItemStack stack = storage[i];
                    if (stack == null || stack.getType().isAir()) continue;
                    TicketService.TicketParseResult parsed = ticketService.parseTicket(stack);
                    if (parsed == null) continue;
                    if (!parsed.valid()) {
                        expiredCount++;
                        continue;
                    }
                    int stackAmount = Math.max(1, stack.getAmount());
                    long add = parsed.coins() > Long.MAX_VALUE / stackAmount
                            ? Long.MAX_VALUE
                            : parsed.coins() * stackAmount;
                    if (parsed.currency() == TicketService.TicketCurrency.BALL) {
                        ballAdded = (ballAdded > Long.MAX_VALUE - add) ? Long.MAX_VALUE : ballAdded + add;
                        ballSlots.add(i);
                        ballRollback.add(stack.clone());
                    } else {
                        medalAdded = (medalAdded > Long.MAX_VALUE - add) ? Long.MAX_VALUE : medalAdded + add;
                        medalSlots.add(i);
                        medalRollback.add(stack.clone());
                    }
                }

                if (medalAdded > 0L || ballAdded > 0L) {
                    if (!inFlightPlayers.add(playerUuid)) return;

                    for (int slot : medalSlots) {
                        player.getInventory().setItem(slot, null);
                    }
                    for (int slot : ballSlots) {
                        player.getInventory().setItem(slot, null);
                    }

                    long finalMedalAdded = medalAdded;
                    long finalBallAdded = ballAdded;
                    CompletableFuture<DepositOutcome> medalFuture = finalMedalAdded > 0L
                            ? medalService.addMedalAsync(playerUuid, playerName, finalMedalAdded)
                                    .handle((bal, ex) -> new DepositOutcome(bal, ex))
                            : CompletableFuture.completedFuture(null);
                    CompletableFuture<DepositOutcome> ballFuture = finalBallAdded > 0L
                            ? ballService.addBallAsync(playerUuid, playerName, finalBallAdded)
                                    .handle((bal, ex) -> new DepositOutcome(bal, ex))
                            : CompletableFuture.completedFuture(null);

                    medalFuture.thenCombine(ballFuture, DepositBatchOutcome::new).whenComplete((batch, ignored) -> {
                        var scheduled = player.getScheduler().run(plugin, task -> {
                            try {
                                if (!player.isOnline()) return;
                                boolean anySuccess = false;
                                long nextMedal = prizeMenu.getCachedMedalBalance();
                                long nextBall = prizeMenu.getCachedBallBalance();

                                if (batch.medal() != null) {
                                    if (batch.medal().error() != null || batch.medal().balance() == null) {
                                        plugin.getLogger().log(Level.WARNING, "Failed to deposit medal tickets for " + playerUuid, batch.medal().error());
                                        for (ItemStack item : medalRollback) {
                                            var leftovers = player.getInventory().addItem(item);
                                            leftovers.values().forEach(drop -> player.getWorld().dropItemNaturally(player.getLocation(), drop));
                                        }
                                    } else {
                                        anySuccess = true;
                                        nextMedal = batch.medal().balance();
                                        player.sendMessage(messages.get(player, "menu.prize-ticket-added",
                                                Placeholder.unparsed("amount", String.format("%,d", finalMedalAdded)),
                                                Placeholder.unparsed("balance", String.format("%,d", nextMedal))));
                                    }
                                }
                                if (batch.ball() != null) {
                                    if (batch.ball().error() != null || batch.ball().balance() == null) {
                                        plugin.getLogger().log(Level.WARNING, "Failed to deposit ball tickets for " + playerUuid, batch.ball().error());
                                        for (ItemStack item : ballRollback) {
                                            var leftovers = player.getInventory().addItem(item);
                                            leftovers.values().forEach(drop -> player.getWorld().dropItemNaturally(player.getLocation(), drop));
                                        }
                                    } else {
                                        anySuccess = true;
                                        nextBall = batch.ball().balance();
                                        player.sendMessage(messages.get(player, "menu.prize-ball-ticket-added",
                                                Placeholder.unparsed("amount", String.format("%,d", finalBallAdded)),
                                                Placeholder.unparsed("balance", String.format("%,d", nextBall))));
                                    }
                                }
                                if (anySuccess) {
                                    if (player.getOpenInventory().getTopInventory().getHolder(false) == prizeMenu) {
                                        prizeMenu.render(nextMedal, nextBall);
                                    }
                                    player.playSound(Sound.sound(Key.key("entity.experience_orb.pickup"), Sound.Source.MASTER, 1f, 1.2f));
                                }
                            } finally {
                                inFlightPlayers.remove(playerUuid);
                            }
                        }, () -> inFlightPlayers.remove(playerUuid));
                        if (scheduled == null) {
                            inFlightPlayers.remove(playerUuid);
                        }
                    });
                } else if (expiredCount > 0) {
                    player.sendMessage(messages.get(player, "menu.prize-ticket-expired"));
                    player.playSound(Sound.sound(Key.key("entity.villager.no"), Sound.Source.MASTER, 0.8f, 1.0f));
                } else {
                    player.sendMessage(messages.get(player, "menu.prize-no-valid-tickets"));
                    player.playSound(Sound.sound(Key.key("ui.button.click"), Sound.Source.MASTER, 0.8f, 0.8f));
                }
            }
            default -> {
            }
        }
    }

    private void handleExchangeClick(InventoryClickEvent event, Player player, ExchangeMenu exchangeMenu) {
        int rawSlot = event.getRawSlot();
        if (exchangeMenu.isControlSlot(rawSlot)) {
            event.setCancelled(true);
            if (!player.hasPermission(Permissions.PURCHASE)) return;

            ItemStack clicked = event.getCurrentItem();
            if (clicked == null || !clicked.hasItemMeta()) return;
            String action = clicked.getItemMeta().getPersistentDataContainer()
                    .getOrDefault(prizeService.actionKey, PersistentDataType.STRING, "NONE");

            switch (action) {
                case "EXCHANGE_DEPOSIT_ALL" -> {
                    int moved = exchangeMenu.depositAllFromInventory();
                    if (moved > 0) {
                        player.playSound(Sound.sound(Key.key("entity.item.pickup"), Sound.Source.MASTER, 0.9f, 1.2f));
                    } else {
                        player.playSound(Sound.sound(Key.key("ui.button.click"), Sound.Source.MASTER, 0.8f, 0.8f));
                    }
                }
                case "EXCHANGE_CONFIRM" -> exchangeMenu.confirmExchange();
                case "EXCHANGE_CANCEL" -> exchangeMenu.cancelAndClose();
                default -> {
                }
            }
            return;
        }

        // Allow free interaction with tray slots (0..35) and player inventory, refreshing appraisal on next tick
        exchangeMenu.scheduleRefreshControls();
    }

    @EventHandler(ignoreCancelled = true)
    public void onInventoryClose(InventoryCloseEvent event) {
        if (!(event.getPlayer() instanceof Player player)) return;
        Inventory inv = event.getInventory();
        if (inv.getHolder(false) instanceof ExchangeMenu exchangeMenu) {
            exchangeMenu.handleClose();
        } else if (inv.getHolder(false) instanceof PrizeMenu prizeMenu && !prizeMenu.isSwitchingPage()) {
            long medalBalance = prizeMenu.getCachedMedalBalance();
            long ballBalance = prizeMenu.getCachedBallBalance();
            player.sendMessage(messages.get(player, "menu.prize-balance-closed-both",
                    Placeholder.unparsed("medals", String.format("%,d", medalBalance)),
                    Placeholder.unparsed("balls", String.format("%,d", ballBalance))));
        }
    }

    private record PurchaseOutcome(boolean success, int purchasedCount, long remainingBalance) {}

    private record DepositOutcome(@Nullable Long balance, @Nullable Throwable error) {}

    private record DepositBatchOutcome(@Nullable DepositOutcome medal, @Nullable DepositOutcome ball) {}
}
