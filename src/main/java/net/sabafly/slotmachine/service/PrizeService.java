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
import java.util.concurrent.ConcurrentHashMap;

public class PrizeService {
    private static final int SPECIAL_PRIZE_COUNT = 3;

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
    private volatile @Nullable CacheSnapshot cache;

    public PrizeService(Plugin plugin, PluginConfig config, MessageService messages) {
        this.config = config;
        this.messages = messages;
        this.typeKey = new NamespacedKey(plugin, "type");
        this.sizeKey = new NamespacedKey(plugin, "size");
        this.actionKey = new NamespacedKey(plugin, "action");
        this.priceKey = new NamespacedKey(plugin, "price");
    }

    public void invalidateCache() {
        this.cache = null;
    }

    public int getPrizeCount(@Nullable PrizeCategory category) {
        PrizeCategory effective = category != null ? category : PrizeCategory.ALL;
        return switch (effective) {
            case SPECIAL -> SPECIAL_PRIZE_COUNT;
            case CUSTOM -> getCustomPrizeCount(config.prize);
            case ALL -> SPECIAL_PRIZE_COUNT + getCustomPrizeCount(config.prize);
        };
    }

    public List<PrizeEntry> getAllPrizes() {
        return getPrizes(PrizeCategory.ALL, null);
    }

    public List<PrizeEntry> getPrizes(@Nullable PrizeCategory category) {
        return getPrizes(category, null);
    }

    public List<PrizeEntry> getPrizes(@Nullable PrizeCategory category, @Nullable Locale locale) {
        PrizeCategory effective = category != null ? category : PrizeCategory.ALL;
        CacheSnapshot snapshot = getOrCreateSnapshot();
        if (effective == PrizeCategory.CUSTOM) {
            return getCustomPrizes(snapshot);
        }
        String localeKey = messages.resolveLocaleKey(locale);
        if (effective == PrizeCategory.SPECIAL) {
            return getSpecialPrizes(snapshot, localeKey, locale);
        }
        return snapshot.allByLocale.computeIfAbsent(localeKey, ignored -> {
            List<PrizeEntry> special = getSpecialPrizes(snapshot, localeKey, locale);
            List<PrizeEntry> custom = getCustomPrizes(snapshot);
            List<PrizeEntry> combined = new ArrayList<>(special.size() + custom.size());
            combined.addAll(special);
            combined.addAll(custom);
            return List.copyOf(combined);
        });
    }

    private CacheSnapshot getOrCreateSnapshot() {
        PluginConfig.Prize prizeConfig = config.prize;
        long reloadGeneration = messages.getReloadGeneration();
        CacheSnapshot snapshot = this.cache;
        if (snapshot != null && snapshot.prizeConfig == prizeConfig && snapshot.reloadGeneration == reloadGeneration) {
            return snapshot;
        }
        synchronized (this) {
            snapshot = this.cache;
            if (snapshot != null && snapshot.prizeConfig == prizeConfig && snapshot.reloadGeneration == reloadGeneration) {
                return snapshot;
            }
            snapshot = new CacheSnapshot(prizeConfig, reloadGeneration);
            this.cache = snapshot;
            return snapshot;
        }
    }

    private List<PrizeEntry> getSpecialPrizes(CacheSnapshot snapshot, String localeKey, @Nullable Locale locale) {
        return snapshot.specialByLocale.computeIfAbsent(localeKey, ignored -> buildSpecialPrizes(snapshot.prizeConfig, locale));
    }

    private List<PrizeEntry> getCustomPrizes(CacheSnapshot snapshot) {
        List<PrizeEntry> existing = snapshot.customPrizes;
        if (existing != null) {
            return existing;
        }
        synchronized (snapshot) {
            existing = snapshot.customPrizes;
            if (existing != null) {
                return existing;
            }
            List<PrizeEntry> built = buildCustomPrizes(snapshot.prizeConfig);
            snapshot.customPrizes = built;
            return built;
        }
    }

    private List<PrizeEntry> buildSpecialPrizes(@Nullable PluginConfig.Prize prizeConfig, @Nullable Locale locale) {
        PluginConfig.Prize effectivePrize = prizeConfig != null ? prizeConfig : new PluginConfig.Prize();
        return List.of(
                new PrizeEntry(
                        createSpecialPrize(effectivePrize.largeItem, messages.get(locale, "item.special-prize-large"), "LARGE"),
                        effectivePrize.largePrice,
                        PrizeCategory.SPECIAL
                ),
                new PrizeEntry(
                        createSpecialPrize(effectivePrize.mediumItem, messages.get(locale, "item.special-prize-medium"), "MEDIUM"),
                        effectivePrize.mediumPrice,
                        PrizeCategory.SPECIAL
                ),
                new PrizeEntry(
                        createSpecialPrize(effectivePrize.smallItem, messages.get(locale, "item.special-prize-small"), "SMALL"),
                        effectivePrize.smallPrice,
                        PrizeCategory.SPECIAL
                )
        );
    }

    private List<PrizeEntry> buildCustomPrizes(@Nullable PluginConfig.Prize prizeConfig) {
        if (prizeConfig == null || prizeConfig.customPrizes == null || prizeConfig.customPrizes.isEmpty()) {
            return List.of();
        }
        List<PrizeEntry> list = new ArrayList<>(prizeConfig.customPrizes.size());
        for (PluginConfig.Prize.CustomPrize cp : prizeConfig.customPrizes) {
            list.add(new PrizeEntry(createCustomPrize(cp), cp.price, PrizeCategory.CUSTOM));
        }
        return List.copyOf(list);
    }

    private static int getCustomPrizeCount(@Nullable PluginConfig.Prize prizeConfig) {
        if (prizeConfig == null || prizeConfig.customPrizes == null) {
            return 0;
        }
        return prizeConfig.customPrizes.size();
    }

    protected ItemStack createCustomPrize(PluginConfig.Prize.CustomPrize cp) {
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
        return item;
    }

    protected ItemStack createSpecialPrize(Material material, Component displayName, String size) {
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

    private static final class CacheSnapshot {
        final @Nullable PluginConfig.Prize prizeConfig;
        final long reloadGeneration;
        volatile @Nullable List<PrizeEntry> customPrizes;
        final ConcurrentHashMap<String, List<PrizeEntry>> specialByLocale = new ConcurrentHashMap<>();
        final ConcurrentHashMap<String, List<PrizeEntry>> allByLocale = new ConcurrentHashMap<>();

        CacheSnapshot(@Nullable PluginConfig.Prize prizeConfig, long reloadGeneration) {
            this.prizeConfig = prizeConfig;
            this.reloadGeneration = reloadGeneration;
        }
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
