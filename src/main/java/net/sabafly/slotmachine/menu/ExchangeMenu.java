// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 ikafly144
package net.sabafly.slotmachine.menu;

import net.kyori.adventure.key.Key;
import net.kyori.adventure.sound.Sound;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.milkbowl.vault.economy.EconomyResponse;
import net.sabafly.slotmachine.config.MessageService;
import net.sabafly.slotmachine.service.EconomyService;
import net.sabafly.slotmachine.service.PrizeService;
import org.bukkit.Material;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

import java.util.ArrayList;
import java.util.List;

public class ExchangeMenu extends BaseMenu {
    public static final int TRAY_SIZE = 36;
    public static final int DIVIDER_START = 36;
    public static final int CONTROL_START = 45;

    private final Player player;
    private final PrizeService prizeService;
    private final EconomyService economy;
    private final MessageService messages;
    private boolean finalized = false;

    public ExchangeMenu(
            Plugin plugin,
            Player player,
            PrizeService prizeService,
            EconomyService economy,
            MessageService messages
    ) {
        super(plugin, 54, messages.get(player, "menu.exchange-title"));
        this.player = player;
        this.prizeService = prizeService;
        this.economy = economy;
        this.messages = messages;
        refreshControls();
    }

    public boolean isTraySlot(int rawSlot) {
        return rawSlot >= 0 && rawSlot < TRAY_SIZE;
    }

    public boolean isControlSlot(int rawSlot) {
        return rawSlot >= DIVIDER_START && rawSlot < 54;
    }

    public void scheduleRefreshControls() {
        player.getScheduler().runDelayed(plugin, task -> {
            if (!finalized && player.getOpenInventory().getTopInventory().getHolder(false) == this) {
                refreshControls();
            }
        }, null, 1L);
    }

    public void refreshControls() {
        Inventory inv = getInventory();
        Appraisal appraisal = appraiseTray();

        Material dividerMat = appraisal.totalValue() > 0
                ? Material.LIME_STAINED_GLASS_PANE
                : Material.GRAY_STAINED_GLASS_PANE;
        ItemStack divider = createControlItem(dividerMat, Component.empty(), List.of(), "NONE", false);
        for (int i = DIVIDER_START; i < CONTROL_START; i++) {
            inv.setItem(i, divider);
        }

        ItemStack barFiller = createControlItem(Material.BLACK_STAINED_GLASS_PANE, Component.empty(), List.of(), "NONE", false);
        for (int i = CONTROL_START; i < 54; i++) {
            inv.setItem(i, barFiller);
        }

        // Slot 45: Deposit all special prizes from player inventory
        inv.setItem(45, createControlItem(
                Material.HOPPER,
                messages.get(player, "menu.exchange-insert-all-name"),
                messages.getList(player, "menu.exchange-insert-all-lore"),
                "EXCHANGE_DEPOSIT_ALL",
                false
        ));

        // Slot 49: Live appraisal readout
        List<Component> appraisalLore = new ArrayList<>();
        appraisalLore.add(messages.get(player, "menu.exchange-appraisal-large",
                Placeholder.unparsed("count", String.valueOf(appraisal.largeCount()))));
        appraisalLore.add(messages.get(player, "menu.exchange-appraisal-medium",
                Placeholder.unparsed("count", String.valueOf(appraisal.mediumCount()))));
        appraisalLore.add(messages.get(player, "menu.exchange-appraisal-small",
                Placeholder.unparsed("count", String.valueOf(appraisal.smallCount()))));
        appraisalLore.add(Component.empty());
        appraisalLore.add(messages.get(player, "menu.exchange-appraisal-total",
                Placeholder.unparsed("total", String.format("%,d", appraisal.totalValue())),
                Placeholder.unparsed("currency", economy.currencyNamePlural())));
        if (appraisal.nonExchangeableCount() > 0) {
            appraisalLore.add(messages.get(player, "menu.exchange-appraisal-non-exchangeable",
                    Placeholder.unparsed("count", String.valueOf(appraisal.nonExchangeableCount()))));
        }

        inv.setItem(49, createControlItem(
                Material.EMERALD,
                messages.get(player, "menu.exchange-appraisal-name"),
                appraisalLore,
                "NONE",
                appraisal.totalValue() > 0
        ));

        // Slot 51: Confirm exchange button
        boolean canConfirm = appraisal.totalValue() > 0;
        inv.setItem(51, createControlItem(
                canConfirm ? Material.LIME_CONCRETE : Material.GRAY_CONCRETE,
                messages.get(player, canConfirm ? "menu.exchange-confirm-name" : "menu.exchange-confirm-disabled-name"),
                canConfirm
                        ? messages.getList(player, "menu.exchange-confirm-lore",
                                Placeholder.unparsed("total", String.format("%,d", appraisal.totalValue())),
                                Placeholder.unparsed("currency", economy.currencyNamePlural()))
                        : messages.getList(player, "menu.exchange-confirm-disabled-lore"),
                "EXCHANGE_CONFIRM",
                canConfirm
        ));

        // Slot 53: Cancel and return all items
        inv.setItem(53, createControlItem(
                Material.RED_CONCRETE,
                messages.get(player, "menu.exchange-cancel-name"),
                messages.getList(player, "menu.exchange-cancel-lore"),
                "EXCHANGE_CANCEL",
                false
        ));
    }

    public int depositAllFromInventory() {
        Inventory tray = getInventory();
        ItemStack[] contents = player.getInventory().getStorageContents();
        int movedStacks = 0;

        for (int pSlot = 0; pSlot < contents.length; pSlot++) {
            ItemStack item = contents[pSlot];
            if (item == null || item.getType().isAir()) continue;
            if (prizeService.calculateExchangeValue(item) <= 0) continue;

            int emptyTray = findEmptyTraySlot(tray);
            if (emptyTray < 0) break;

            tray.setItem(emptyTray, item.clone());
            player.getInventory().setItem(pSlot, null);
            movedStacks++;
        }

        refreshControls();
        return movedStacks;
    }

    public void confirmExchange() {
        if (finalized) return;
        Inventory inv = getInventory();
        int totalDeposit = 0;
        List<Integer> exchangedSlots = new ArrayList<>();
        List<Integer> nonExchangeableSlots = new ArrayList<>();
        List<ItemStack> leftovers = new ArrayList<>();

        for (int i = 0; i < TRAY_SIZE; i++) {
            ItemStack item = inv.getItem(i);
            if (item == null || item.getType().isAir()) continue;
            int value = prizeService.calculateExchangeValue(item);
            if (value > 0) {
                totalDeposit += value;
                exchangedSlots.add(i);
            } else {
                nonExchangeableSlots.add(i);
            }
        }

        if (totalDeposit <= 0) {
            player.playSound(Sound.sound(Key.key("entity.villager.no"), Sound.Source.MASTER, 0.8f, 1.0f));
            return;
        }

        for (int slot : nonExchangeableSlots) {
            ItemStack item = inv.getItem(slot);
            if (item != null && !item.getType().isAir()) {
                leftovers.add(item.clone());
                inv.setItem(slot, null);
            }
        }

        finalized = true;
        EconomyResponse response = economy.deposit(player, totalDeposit);
        if (response.transactionSuccess()) {
            for (int slot : exchangedSlots) {
                inv.setItem(slot, null);
            }
            player.playSound(Sound.sound(Key.key("entity.player.levelup"), Sound.Source.MASTER, 0.9f, 1.3f));
            player.sendMessage(messages.get(player, "menu.exchange-paid",
                    Placeholder.unparsed("amount", String.format("%,d", totalDeposit)),
                    Placeholder.unparsed("currency", economy.currencyNamePlural())));
            plugin.getLogger().info(player.getName() + " exchanged prizes for " + totalDeposit + " " + economy.currencyNamePlural());
        } else {
            for (int slot : exchangedSlots) {
                ItemStack item = inv.getItem(slot);
                if (item != null && !item.getType().isAir()) {
                    leftovers.add(item.clone());
                    inv.setItem(slot, null);
                }
            }
            player.sendMessage(messages.get(player, "menu.exchange-failed"));
            plugin.getLogger().warning("Failed to deposit " + totalDeposit + " for " + player.getName() + ": " + response.errorMessage);
        }

        returnItems(leftovers, true);
        player.closeInventory();
    }

    public void cancelAndClose() {
        if (finalized) return;
        finalized = true;
        returnAllTrayItems();
        player.playSound(Sound.sound(Key.key("ui.button.click"), Sound.Source.MASTER, 0.9f, 0.9f));
        player.closeInventory();
    }

    public void handleClose() {
        if (finalized) return;
        finalized = true;
        returnAllTrayItems();
    }

    private void returnAllTrayItems() {
        Inventory inv = getInventory();
        List<ItemStack> items = new ArrayList<>();
        for (int i = 0; i < TRAY_SIZE; i++) {
            ItemStack item = inv.getItem(i);
            if (item != null && !item.getType().isAir()) {
                items.add(item.clone());
                inv.setItem(i, null);
            }
        }
        returnItems(items, false);
    }

    private void returnItems(List<ItemStack> items, boolean notifyRemaining) {
        if (items.isEmpty()) return;
        for (ItemStack item : items) {
            var unreturned = player.getInventory().addItem(item);
            unreturned.values().forEach(drop -> player.getWorld().dropItemNaturally(player.getLocation(), drop));
        }
        if (notifyRemaining) {
            player.sendMessage(messages.get(player, "menu.exchange-remaining-items"));
        }
    }

    private int findEmptyTraySlot(Inventory tray) {
        for (int i = 0; i < TRAY_SIZE; i++) {
            ItemStack item = tray.getItem(i);
            if (item == null || item.getType().isAir()) {
                return i;
            }
        }
        return -1;
    }

    private Appraisal appraiseTray() {
        Inventory inv = getInventory();
        int totalValue = 0;
        int large = 0;
        int medium = 0;
        int small = 0;
        int nonExchangeable = 0;
        for (int i = 0; i < TRAY_SIZE; i++) {
            ItemStack item = inv.getItem(i);
            if (item == null || item.getType().isAir()) continue;
            int value = prizeService.calculateExchangeValue(item);
            if (value > 0) {
                totalValue += value;
                String size = prizeService.getSpecialPrizeSize(item);
                if ("LARGE".equals(size)) large += item.getAmount();
                else if ("MEDIUM".equals(size)) medium += item.getAmount();
                else if ("SMALL".equals(size)) small += item.getAmount();
            } else {
                nonExchangeable++;
            }
        }
        return new Appraisal(totalValue, large, medium, small, nonExchangeable);
    }

    private ItemStack createControlItem(Material material, Component name, List<Component> lore, String action, boolean glow) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(name);
        if (!lore.isEmpty()) {
            meta.lore(lore);
        }
        if (glow) {
            meta.addEnchant(Enchantment.INFINITY, 1, true);
            meta.addItemFlags(ItemFlag.HIDE_ENCHANTS);
        }
        meta.getPersistentDataContainer().set(prizeService.actionKey, PersistentDataType.STRING, action);
        item.setItemMeta(meta);
        return item;
    }

    private record Appraisal(int totalValue, int largeCount, int mediumCount, int smallCount, int nonExchangeableCount) {}
}
