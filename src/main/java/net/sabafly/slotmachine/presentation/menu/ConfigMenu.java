package net.sabafly.slotmachine.presentation.menu;

import net.kyori.adventure.text.Component;
import net.sabafly.slotmachine.application.MachineService.ManagedMachine;
import net.sabafly.slotmachine.domain.slot.SlotRamData;
import net.sabafly.slotmachine.domain.slot.SlotStatus;
import net.sabafly.slotmachine.domain.slot.SlotStats;
import net.sabafly.slotmachine.infrastructure.config.MessageService;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.ItemFrame;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.Nullable;

import java.util.List;

public class ConfigMenu extends BaseMenu {
    public static final String KEY_ACTION = "config_action";

    private final NamespacedKey actionKey;
    private final @Nullable ItemFrame targetFrame;
    private final @Nullable ManagedMachine machine;

    public ConfigMenu(Plugin plugin, ItemFrame targetFrame, MessageService messages) {
        super(plugin, 9, messages.get("menu.config-create-title"));
        this.actionKey = new NamespacedKey(plugin, KEY_ACTION);
        this.targetFrame = targetFrame;
        this.machine = null;
        renderCreateMenu();
    }

    public ConfigMenu(Plugin plugin, ManagedMachine machine, MessageService messages) {
        super(plugin, 9, messages.get("menu.config-manage-title"));
        this.actionKey = new NamespacedKey(plugin, KEY_ACTION);
        this.targetFrame = null;
        this.machine = machine;
        refresh();
    }

    public NamespacedKey getActionKey() {
        return actionKey;
    }

    public @Nullable ItemFrame getTargetFrame() {
        return targetFrame;
    }

    public @Nullable ManagedMachine getMachine() {
        return machine;
    }

    private void renderCreateMenu() {
        ItemStack createItem = new ItemStack(Material.EMERALD_BLOCK);
        ItemMeta meta = createItem.getItemMeta();
        meta.displayName(Component.text("スロット台を作成 (JUGGLER)"));
        meta.getPersistentDataContainer().set(actionKey, PersistentDataType.STRING, "CREATE");
        createItem.setItemMeta(meta);
        getInventory().setItem(4, createItem);
    }

    public void refresh() {
        if (machine == null) return;
        Inventory inv = getInventory();
        var engine = machine.engine();
        SlotRamData ram = engine.getRamSnapshot();
        SlotStats stats = engine.getStatsSnapshot();

        inv.setItem(0, button(Material.REDSTONE_BLOCK, "ゲーム強制終了",
                (engine.getStatus().isPlaying() || engine.getStatus() == SlotStatus.WAITING) ? "CANCEL_GAME" : "NONE",
                List.of(Component.text("status: " + engine.getStatus()))));

        inv.setItem(1, button(Material.WHITE_BANNER, "成立フラグ切替 (デバッグ用)", "TOGGLE_FLAG",
                List.of(Component.text("flag: " + (ram.estOutcome != null ? ram.estOutcome.flag().name() : "null")))));

        inv.setItem(2, button(Material.CHEST, "設定変更 (1〜6)", "TOGGLE_SETTING",
                List.of(Component.text("setting: " + engine.getSettingId()))));

        inv.setItem(3, button(Material.COMMAND_BLOCK, "デバッグ表示切替", "TOGGLE_DEBUG",
                List.of(Component.text("debug: " + engine.isDebug()))));

        inv.setItem(4, button(Material.BARRIER, "RAMリセット", "RESET",
                List.of(Component.text("クレジット・ゲーム数を初期化"))));

        inv.setItem(7, button(Material.PAPER, "台情報", "NONE", List.of(
                Component.text("uuid: " + machine.id()),
                Component.text("setting: " + engine.getSettingId()),
                Component.text("debug: " + engine.isDebug()),
                Component.text("status: " + engine.getStatus()),
                Component.text("credit: " + ram.coin),
                Component.text("tray: " + ram.tray),
                Component.text("totalPayIn: " + stats.totalPayIn),
                Component.text("totalPayOut: " + stats.totalPayOut),
                Component.text("totalBonus: " + stats.totalBonusCount),
                Component.text("totalBigBonus: " + stats.totalBigBonusCount),
                Component.text("totalGameCount: " + stats.totalGameCount)
        )));

        inv.setItem(8, button(Material.TNT, "台を撤去", "DESTROY",
                List.of(Component.text("このスロット台を完全に削除します"))));
    }

    private ItemStack button(Material mat, String name, String action, List<Component> lore) {
        ItemStack item = new ItemStack(mat);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(Component.text(name));
        meta.lore(lore);
        meta.getPersistentDataContainer().set(actionKey, PersistentDataType.STRING, action);
        item.setItemMeta(meta);
        return item;
    }
}
