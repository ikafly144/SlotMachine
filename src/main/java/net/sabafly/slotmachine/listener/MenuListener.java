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

public class MenuListener implements Listener {
    private static final int MAX_BULK_PURCHASE = 10;

    private final Plugin plugin;
    private final MachineService machineService;
    private final MedalService medalService;
    private final BallService ballService;
    private final PrizeService prizeService;
    private final TicketService ticketService;
    private final MessageService messages;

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
            case "CANCEL_GAME" -> machine.engine().cancelPlay();
            case "TOGGLE_FLAG" -> machine.engine().nextDebugFlag();
            case "TOGGLE_SETTING" -> machine.engine().nextSetting();
            case "TOGGLE_DEBUG" -> machine.engine().toggleDebug();
            case "RESET" -> machine.engine().resetRam();
            case "RESET_STATS" -> machine.engine().resetStats();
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

                boolean isBall = prizeMenu.getCurrencyMode() == PrizeMenu.CurrencyMode.BALL;
                long unitPrice = prizeMenu.getRequiredCost(entry.price());
                boolean shift = event.isShiftClick();
                long balance = isBall
                        ? ballService.getBalance(player.getUniqueId())
                        : medalService.getBalance(player.getUniqueId());
                int requestedCount = (shift && unitPrice > 0)
                        ? (int) Math.max(1L, Math.min(MAX_BULK_PURCHASE, balance / unitPrice))
                        : 1;
                long totalCost = unitPrice * requestedCount;

                boolean purchased = isBall
                        ? ballService.tryPurchase(player.getUniqueId(), player.getName(), totalCost)
                        : medalService.tryPurchase(player.getUniqueId(), player.getName(), totalCost);
                if (purchased) {
                    for (int i = 0; i < requestedCount; i++) {
                        ItemStack reward = entry.cleanItem().clone();
                        var leftovers = player.getInventory().addItem(reward);
                        leftovers.values().forEach(drop -> player.getWorld().dropItemNaturally(player.getLocation(), drop));
                    }
                    if (requestedCount > 1) {
                        player.sendMessage(messages.get(player, "menu.prize-purchased-bulk",
                                Placeholder.component("item", entry.cleanItem().displayName()),
                                Placeholder.unparsed("count", String.valueOf(requestedCount))));
                    } else {
                        player.sendMessage(messages.get(player, "menu.prize-purchased",
                                Placeholder.component("item", entry.cleanItem().displayName())));
                    }
                    prizeMenu.refresh();
                    player.playSound(Sound.sound(Key.key("entity.experience_orb.pickup"), Sound.Source.MASTER, 0.9f, 1.25f));
                } else {
                    player.sendMessage(messages.get(player, isBall ? "menu.prize-not-enough-balls" : "menu.prize-not-enough-medals"));
                    player.playSound(Sound.sound(Key.key("entity.villager.no"), Sound.Source.MASTER, 0.8f, 1.0f));
                }
            }
            case "DEPOSIT_TICKETS", "ADD_MEDAL" -> {
                ItemStack cursor = event.getCursor();
                if (cursor != null && !cursor.getType().isAir()) {
                    TicketService.TicketParseResult parsed = ticketService.parseTicket(cursor);
                    if (parsed != null) {
                        if (!parsed.valid()) {
                            player.sendMessage(messages.get(player, "menu.prize-ticket-expired"));
                            player.playSound(Sound.sound(Key.key("entity.villager.no"), Sound.Source.MASTER, 0.8f, 1.0f));
                            return;
                        }
                        int stackAmount = Math.max(1, cursor.getAmount());
                        long totalCoins = parsed.coins() > Long.MAX_VALUE / stackAmount
                                ? Long.MAX_VALUE
                                : parsed.coins() * stackAmount;
                        boolean isBall = parsed.currency() == TicketService.TicketCurrency.BALL;
                        long nextBalance = isBall
                                ? ballService.addBall(player.getUniqueId(), player.getName(), totalCoins)
                                : medalService.addMedal(player.getUniqueId(), player.getName(), totalCoins);
                        player.setItemOnCursor(null);
                        prizeMenu.refresh();
                        player.sendMessage(messages.get(player, isBall ? "menu.prize-ball-ticket-added" : "menu.prize-ticket-added",
                                Placeholder.unparsed("amount", String.format("%,d", totalCoins)),
                                Placeholder.unparsed("balance", String.format("%,d", nextBalance))));
                        player.playSound(Sound.sound(Key.key("entity.experience_orb.pickup"), Sound.Source.MASTER, 1f, 1.2f));
                        return;
                    }
                }

                // Deposit all valid tickets from the player's inventory in one click (separated by currency)
                long medalAdded = 0L;
                long ballAdded = 0L;
                int expiredCount = 0;
                java.util.List<Integer> medalSlots = new java.util.ArrayList<>();
                java.util.List<Integer> ballSlots = new java.util.ArrayList<>();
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
                    } else {
                        medalAdded = (medalAdded > Long.MAX_VALUE - add) ? Long.MAX_VALUE : medalAdded + add;
                        medalSlots.add(i);
                    }
                }

                if (medalAdded > 0L || ballAdded > 0L) {
                    if (medalAdded > 0L) {
                        long nextMedalBalance = medalService.addMedal(player.getUniqueId(), player.getName(), medalAdded);
                        for (int slot : medalSlots) {
                            player.getInventory().setItem(slot, null);
                        }
                        player.sendMessage(messages.get(player, "menu.prize-ticket-added",
                                Placeholder.unparsed("amount", String.format("%,d", medalAdded)),
                                Placeholder.unparsed("balance", String.format("%,d", nextMedalBalance))));
                    }
                    if (ballAdded > 0L) {
                        long nextBallBalance = ballService.addBall(player.getUniqueId(), player.getName(), ballAdded);
                        for (int slot : ballSlots) {
                            player.getInventory().setItem(slot, null);
                        }
                        player.sendMessage(messages.get(player, "menu.prize-ball-ticket-added",
                                Placeholder.unparsed("amount", String.format("%,d", ballAdded)),
                                Placeholder.unparsed("balance", String.format("%,d", nextBallBalance))));
                    }
                    prizeMenu.refresh();
                    player.playSound(Sound.sound(Key.key("entity.experience_orb.pickup"), Sound.Source.MASTER, 1f, 1.2f));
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
            long medalBalance = medalService.getBalance(player.getUniqueId());
            long ballBalance = ballService.getBalance(player.getUniqueId());
            player.sendMessage(messages.get(player, "menu.prize-balance-closed-both",
                    Placeholder.unparsed("medals", String.format("%,d", medalBalance)),
                    Placeholder.unparsed("balls", String.format("%,d", ballBalance))));
        }
    }
}
