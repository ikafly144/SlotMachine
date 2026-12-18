// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 ikafly144
package net.sabafly.slotmachine.service;

import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.sabafly.slotmachine.Permissions;
import net.sabafly.slotmachine.config.MessageService;
import net.sabafly.slotmachine.slot.SlotMachineRegistry;
import net.sabafly.slotmachine.slot.SlotMachineType;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.Nullable;

import java.util.Locale;

public class AdminItemService {
    public static final String PERM_ADMIN_WAND = Permissions.WAND;
    public static final String PERM_SETTING_WAND = Permissions.SETTING;
    public static final String PERM_PLACER = Permissions.PLACE;
    public static final int SETTING_RANDOM = 0;
    public static final int MAX_SETTING = 6;

    public enum AdminItemType {
        ADMIN_WAND("admin_wand", PERM_ADMIN_WAND),
        SETTING_WAND("setting_wand", PERM_SETTING_WAND),
        PLACER("placer", PERM_PLACER);

        private final String id;
        private final String permission;

        AdminItemType(String id, String permission) {
            this.id = id;
            this.permission = permission;
        }

        public String id() {
            return id;
        }

        public String permission() {
            return permission;
        }

        public static @Nullable AdminItemType fromId(String id) {
            if (id == null) return null;
            for (AdminItemType type : values()) {
                if (type.id.equalsIgnoreCase(id)) {
                    return type;
                }
            }
            return null;
        }
    }

    private final NamespacedKey itemTypeKey;
    private final NamespacedKey settingValueKey;
    private final NamespacedKey machineTypeKey;
    private final MessageService messages;
    private final SlotMachineRegistry registry;

    public AdminItemService(Plugin plugin, MessageService messages, SlotMachineRegistry registry) {
        this.itemTypeKey = new NamespacedKey(plugin, "admin_item_type");
        this.settingValueKey = new NamespacedKey(plugin, "setting_value");
        this.machineTypeKey = new NamespacedKey(plugin, "machine_type");
        this.messages = messages;
        this.registry = registry;
    }

    public ItemStack createItem(AdminItemType type) {
        return createItem(type, null);
    }

    public ItemStack createItem(AdminItemType type, @Nullable Locale locale) {
        return switch (type) {
            case ADMIN_WAND -> createAdminWand(locale);
            case SETTING_WAND -> createSettingWand(1, locale);
            case PLACER -> createPlacer(locale);
        };
    }

    public ItemStack createAdminWand() {
        return createAdminWand(null);
    }

    public ItemStack createAdminWand(@Nullable Locale locale) {
        ItemStack item = new ItemStack(Material.BLAZE_ROD);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(messages.get(locale, "item.admin-wand-name"));
        meta.lore(messages.getList(locale, "item.admin-wand-lore"));
        meta.addEnchant(Enchantment.INFINITY, 1, true);
        meta.addItemFlags(ItemFlag.HIDE_ENCHANTS);
        meta.getPersistentDataContainer().set(itemTypeKey, PersistentDataType.STRING, AdminItemType.ADMIN_WAND.id());
        item.setItemMeta(meta);
        return item;
    }

    public ItemStack createSettingWand(int settingValue) {
        return createSettingWand(settingValue, null);
    }

    public ItemStack createSettingWand(int settingValue, @Nullable Locale locale) {
        ItemStack item = new ItemStack(Material.AMETHYST_SHARD);
        applySettingWandMeta(item, normalizeSettingValue(settingValue), locale);
        return item;
    }

    public ItemStack createPlacer() {
        return createPlacer(registry.getDefault(), null);
    }

    public ItemStack createPlacer(@Nullable Locale locale) {
        return createPlacer(registry.getDefault(), locale);
    }

    public ItemStack createPlacer(SlotMachineType machineType) {
        return createPlacer(machineType, null);
    }

    public ItemStack createPlacer(SlotMachineType machineType, @Nullable Locale locale) {
        ItemStack item = new ItemStack(Material.JUKEBOX);
        applyPlacerMeta(item, machineType, locale);
        return item;
    }

    public @Nullable AdminItemType getItemType(@Nullable ItemStack item) {
        if (item == null || item.getType().isAir() || !item.hasItemMeta()) {
            return null;
        }
        String raw = item.getItemMeta().getPersistentDataContainer().get(itemTypeKey, PersistentDataType.STRING);
        return AdminItemType.fromId(raw);
    }

    public Key getPlacerMachineType(@Nullable ItemStack item) {
        if (getItemType(item) != AdminItemType.PLACER) {
            return registry.getDefault().id();
        }
        String raw = item.getItemMeta().getPersistentDataContainer().get(machineTypeKey, PersistentDataType.STRING);
        Key parsed = SlotMachineRegistry.parseKey(raw);
        if (parsed != null && registry.get(parsed) != null) {
            return parsed;
        }
        return registry.getDefault().id();
    }

    public SlotMachineType cyclePlacerMachineType(ItemStack item) {
        return cyclePlacerMachineType(item, null);
    }

    public SlotMachineType cyclePlacerMachineType(ItemStack item, @Nullable Locale locale) {
        Key current = getPlacerMachineType(item);
        SlotMachineType next = registry.nextType(current);
        if (next == null) {
            next = registry.getDefault();
        }
        applyPlacerMeta(item, next, locale);
        return next;
    }

    public int getSettingWandValue(@Nullable ItemStack item) {
        if (getItemType(item) != AdminItemType.SETTING_WAND) {
            return 1;
        }
        Integer val = item.getItemMeta().getPersistentDataContainer().get(settingValueKey, PersistentDataType.INTEGER);
        return val != null ? normalizeSettingValue(val) : 1;
    }

    public int cycleSettingWand(ItemStack item) {
        return cycleSettingWand(item, null);
    }

    public int cycleSettingWand(ItemStack item, @Nullable Locale locale) {
        int current = getSettingWandValue(item);
        int next = nextSettingMode(current);
        applySettingWandMeta(item, next, locale);
        return next;
    }

    public String formatSettingLabelForDisplay(int settingValue) {
        return formatSettingLabelForDisplay(settingValue, null);
    }

    public String formatSettingLabelForDisplay(int settingValue, @Nullable Locale locale) {
        return settingValue == SETTING_RANDOM
                ? messages.getRaw(locale, "item.setting-wand-random-label")
                : String.valueOf(settingValue);
    }

    public static int nextSettingMode(int current) {
        if (current <= SETTING_RANDOM || current > MAX_SETTING) {
            return 1;
        }
        return current == MAX_SETTING ? SETTING_RANDOM : current + 1;
    }

    public static int normalizeSettingValue(int value) {
        if (value == SETTING_RANDOM) {
            return SETTING_RANDOM;
        }
        return Math.max(1, Math.min(MAX_SETTING, value));
    }

    public static String formatSettingLabel(int settingValue) {
        return settingValue == SETTING_RANDOM ? "RANDOM" : String.valueOf(settingValue);
    }

    private void applyPlacerMeta(ItemStack item, SlotMachineType machineType, @Nullable Locale locale) {
        ItemMeta meta = item.getItemMeta();
        meta.displayName(messages.get(locale, "item.placer-name",
                Placeholder.unparsed("type", machineType.displayName()),
                Placeholder.unparsed("type_id", machineType.id().asString())));
        meta.lore(messages.getList(locale, "item.placer-lore",
                Placeholder.unparsed("type", machineType.displayName()),
                Placeholder.unparsed("type_id", machineType.id().asString())));
        meta.addEnchant(Enchantment.INFINITY, 1, true);
        meta.addItemFlags(ItemFlag.HIDE_ENCHANTS);
        PersistentDataContainer pdc = meta.getPersistentDataContainer();
        pdc.set(itemTypeKey, PersistentDataType.STRING, AdminItemType.PLACER.id());
        pdc.set(machineTypeKey, PersistentDataType.STRING, machineType.id().asString());
        item.setItemMeta(meta);
    }

    private void applySettingWandMeta(ItemStack item, int settingValue, @Nullable Locale locale) {
        ItemMeta meta = item.getItemMeta();
        String label = formatSettingLabelForDisplay(settingValue, locale);
        meta.displayName(messages.get(locale, "item.setting-wand-name", Placeholder.unparsed("setting", label)));
        meta.lore(messages.getList(locale, "item.setting-wand-lore", Placeholder.unparsed("setting", label)));
        meta.addEnchant(Enchantment.INFINITY, 1, true);
        meta.addItemFlags(ItemFlag.HIDE_ENCHANTS);
        PersistentDataContainer pdc = meta.getPersistentDataContainer();
        pdc.set(itemTypeKey, PersistentDataType.STRING, AdminItemType.SETTING_WAND.id());
        pdc.set(settingValueKey, PersistentDataType.INTEGER, settingValue);
        item.setItemMeta(meta);
    }
}
