package net.sabafly.slotmachine.application;

import net.kyori.adventure.text.minimessage.MiniMessage;
import net.sabafly.slotmachine.domain.slot.SettingSet;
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

import java.util.List;

public class AdminItemService {
    public static final String PERM_ADMIN_WAND = "slotmachine.admin.wand";
    public static final String PERM_SETTING_WAND = "slotmachine.admin.setting";
    public static final String PERM_PLACER = "slotmachine.admin.place";
    public static final int SETTING_RANDOM = 0;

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

    private static final MiniMessage MM = MiniMessage.miniMessage();

    private final NamespacedKey itemTypeKey;
    private final NamespacedKey settingValueKey;

    public AdminItemService(Plugin plugin) {
        this.itemTypeKey = new NamespacedKey(plugin, "admin_item_type");
        this.settingValueKey = new NamespacedKey(plugin, "setting_value");
    }

    public ItemStack createItem(AdminItemType type) {
        return switch (type) {
            case ADMIN_WAND -> createAdminWand();
            case SETTING_WAND -> createSettingWand(1);
            case PLACER -> createPlacer();
        };
    }

    public ItemStack createAdminWand() {
        ItemStack item = new ItemStack(Material.BLAZE_ROD);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(MM.deserialize("<gold><bold>SlotMachine 管理ステッキ</bold></gold>"));
        meta.lore(List.of(
                MM.deserialize("<gray>スロット台を右クリックして</gray>"),
                MM.deserialize("<gray>管理メニューを開きます</gray>")
        ));
        meta.addEnchant(Enchantment.INFINITY, 1, true);
        meta.addItemFlags(ItemFlag.HIDE_ENCHANTS);
        meta.getPersistentDataContainer().set(itemTypeKey, PersistentDataType.STRING, AdminItemType.ADMIN_WAND.id());
        item.setItemMeta(meta);
        return item;
    }

    public ItemStack createSettingWand(int settingValue) {
        ItemStack item = new ItemStack(Material.AMETHYST_SHARD);
        applySettingWandMeta(item, normalizeSettingValue(settingValue));
        return item;
    }

    public ItemStack createPlacer() {
        ItemStack item = new ItemStack(Material.JUKEBOX);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(MM.deserialize("<green><bold>スロット台設置アイテム (JUGGLER)</bold></green>"));
        meta.lore(List.of(
                MM.deserialize("<gray>ブロックの側面を右クリックして</gray>"),
                MM.deserialize("<gray>スロット台を直接設置します</gray>")
        ));
        meta.addEnchant(Enchantment.INFINITY, 1, true);
        meta.addItemFlags(ItemFlag.HIDE_ENCHANTS);
        meta.getPersistentDataContainer().set(itemTypeKey, PersistentDataType.STRING, AdminItemType.PLACER.id());
        item.setItemMeta(meta);
        return item;
    }

    public @Nullable AdminItemType getItemType(@Nullable ItemStack item) {
        if (item == null || item.getType().isAir() || !item.hasItemMeta()) {
            return null;
        }
        String raw = item.getItemMeta().getPersistentDataContainer().get(itemTypeKey, PersistentDataType.STRING);
        return AdminItemType.fromId(raw);
    }

    public int getSettingWandValue(@Nullable ItemStack item) {
        if (getItemType(item) != AdminItemType.SETTING_WAND) {
            return 1;
        }
        Integer val = item.getItemMeta().getPersistentDataContainer().get(settingValueKey, PersistentDataType.INTEGER);
        return val != null ? normalizeSettingValue(val) : 1;
    }

    public int cycleSettingWand(ItemStack item) {
        int current = getSettingWandValue(item);
        int next = nextSettingMode(current);
        applySettingWandMeta(item, next);
        return next;
    }

    public static int nextSettingMode(int current) {
        if (current <= SETTING_RANDOM || current > SettingSet.MAX_SETTING) {
            return 1;
        }
        return current == SettingSet.MAX_SETTING ? SETTING_RANDOM : current + 1;
    }

    public static int normalizeSettingValue(int value) {
        if (value == SETTING_RANDOM) {
            return SETTING_RANDOM;
        }
        return Math.max(1, Math.min(SettingSet.MAX_SETTING, value));
    }

    public static String formatSettingLabel(int settingValue) {
        return settingValue == SETTING_RANDOM ? "ランダム" : String.valueOf(settingValue);
    }

    private void applySettingWandMeta(ItemStack item, int settingValue) {
        ItemMeta meta = item.getItemMeta();
        String label = formatSettingLabel(settingValue);
        meta.displayName(MM.deserialize("<aqua><bold>設定変更ステッキ</bold></aqua> <gray>[設定: <yellow>" + label + "</yellow>]</gray>"));
        meta.lore(List.of(
                MM.deserialize("<gray>Shift+右クリック: 設定切替 (1〜6 / ランダム)</gray>"),
                MM.deserialize("<gray>スロット台を右クリック: 選択中の設定を適用</gray>")
        ));
        meta.addEnchant(Enchantment.INFINITY, 1, true);
        meta.addItemFlags(ItemFlag.HIDE_ENCHANTS);
        PersistentDataContainer pdc = meta.getPersistentDataContainer();
        pdc.set(itemTypeKey, PersistentDataType.STRING, AdminItemType.SETTING_WAND.id());
        pdc.set(settingValueKey, PersistentDataType.INTEGER, settingValue);
        item.setItemMeta(meta);
    }
}
