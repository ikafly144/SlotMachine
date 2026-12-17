// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 ikafly144
package net.sabafly.slotmachine.service;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.sabafly.slotmachine.config.MessageService;
import net.sabafly.slotmachine.config.PluginConfig;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class PrizeService {
    public enum PrizeCategory {
        ALL,
        SPECIAL,
        CUSTOM
    }

    public final NamespacedKey typeKey;
    public final NamespacedKey sizeKey;
    public final NamespacedKey actionKey;
    public final NamespacedKey priceKey;

    private final PluginConfig config;
    private final MessageService messages;

    public PrizeService(Plugin plugin, PluginConfig config, MessageService messages) {
        this.config = config;
        this.messages = messages;
        this.typeKey = new NamespacedKey(plugin, "type");
        this.sizeKey = new NamespacedKey(plugin, "size");
        this.actionKey = new NamespacedKey(plugin, "action");
        this.priceKey = new NamespacedKey(plugin, "price");
    }

    public List<PrizeEntry> getAllPrizes() {
        return getPrizes(PrizeCategory.ALL, null);
    }

    public List<PrizeEntry> getPrizes(PrizeCategory category) {
        return getPrizes(category, null);
    }

    public List<PrizeEntry> getPrizes(PrizeCategory category, @Nullable Locale locale) {
        List<PrizeEntry> list = new ArrayList<>();
        if (category == PrizeCategory.ALL || category == PrizeCategory.SPECIAL) {
            list.add(new PrizeEntry(
                    createSpecialPrize(config.prize.largeItem, messages.get(locale, "item.special-prize-large"), "LARGE"),
                    config.prize.largePrice,
                    PrizeCategory.SPECIAL
            ));
            list.add(new PrizeEntry(
                    createSpecialPrize(config.prize.mediumItem, messages.get(locale, "item.special-prize-medium"), "MEDIUM"),
                    config.prize.mediumPrice,
                    PrizeCategory.SPECIAL
            ));
            list.add(new PrizeEntry(
                    createSpecialPrize(config.prize.smallItem, messages.get(locale, "item.special-prize-small"), "SMALL"),
                    config.prize.smallPrice,
                    PrizeCategory.SPECIAL
            ));
        }

        if (category == PrizeCategory.ALL || category == PrizeCategory.CUSTOM) {
            for (PluginConfig.Prize.CustomPrize cp : config.prize.customPrizes) {
                ItemStack item = new ItemStack(cp.item);
                if (cp.count > 1) {
                    item.setAmount(Math.min(cp.item.getMaxStackSize(), cp.count));
                }
                ItemMeta meta = item.getItemMeta();
                if (cp.name != null && !cp.name.isEmpty()) {
                    meta.displayName(MiniMessage.miniMessage().deserialize(cp.name));
                }
                if (cp.lore != null && !cp.lore.isEmpty()) {
                    meta.lore(cp.lore.lines().map(MiniMessage.miniMessage()::deserialize).toList());
                }
                item.setItemMeta(meta);
                if (item.getType() == Material.PLAYER_HEAD && cp.playerName != null && !cp.playerName.isBlank()) {
                    SkullMeta skullMeta = (SkullMeta) item.getItemMeta();
                    skullMeta.setPlayerProfile(Bukkit.createProfile(cp.playerName));
                    item.setItemMeta(skullMeta);
                }
                list.add(new PrizeEntry(item, cp.price, PrizeCategory.CUSTOM));
            }
        }
        return list;
    }

    private ItemStack createSpecialPrize(Material material, Component displayName, String size) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(displayName);
        meta.getPersistentDataContainer().set(typeKey, PersistentDataType.STRING, "PAY_OUT");
        meta.getPersistentDataContainer().set(sizeKey, PersistentDataType.STRING, size);
        meta.addEnchant(Enchantment.INFINITY, 1, true);
        meta.addItemFlags(ItemFlag.HIDE_ENCHANTS);
        item.setItemMeta(meta);
        return item;
    }

    public @Nullable String getSpecialPrizeSize(@Nullable ItemStack item) {
        if (item == null || !item.hasItemMeta()) return null;
        PersistentDataContainer pdc = item.getItemMeta().getPersistentDataContainer();
        String type = pdc.get(typeKey, PersistentDataType.STRING);
        if (!"PAY_OUT".equals(type)) return null;
        return pdc.get(sizeKey, PersistentDataType.STRING);
    }

    public int calculateExchangeValue(@Nullable ItemStack item) {
        String size = getSpecialPrizeSize(item);
        if (size == null || item == null) return 0;
        int unitPrice = switch (size) {
            case "LARGE" -> config.prize.largeSell;
            case "MEDIUM" -> config.prize.mediumSell;
            case "SMALL" -> config.prize.smallSell;
            default -> 0;
        };
        return unitPrice * item.getAmount();
    }

    public record PrizeEntry(ItemStack cleanItem, int price, PrizeCategory category) {
        public PrizeEntry(ItemStack cleanItem, int price) {
            this(cleanItem, price, PrizeCategory.CUSTOM);
        }
    }
}
