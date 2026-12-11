package net.sabafly.slotmachine.menu;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.sabafly.slotmachine.config.MessageService;
import net.sabafly.slotmachine.service.MachineService.ManagedMachine;
import net.sabafly.slotmachine.slot.SlotMachineEngine;
import net.sabafly.slotmachine.slot.SlotStats;
import net.sabafly.slotmachine.slot.SlotStatus;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

import java.util.List;

public class ConfigMenu extends BaseMenu {
    public static final String KEY_ACTION = "config_action";

    private final NamespacedKey actionKey;
    private final ManagedMachine machine;
    private final MessageService messages;

    public ConfigMenu(Plugin plugin, ManagedMachine machine, MessageService messages) {
        super(plugin, 9, messages.get("menu.config-manage-title"));
        this.actionKey = new NamespacedKey(plugin, KEY_ACTION);
        this.machine = machine;
        this.messages = messages;
        refresh();
    }

    public NamespacedKey getActionKey() {
        return actionKey;
    }

    public ManagedMachine getMachine() {
        return machine;
    }

    public void refresh() {
        Inventory inv = getInventory();
        SlotMachineEngine engine = machine.engine();
        SlotStats stats = engine.getStatsSnapshot();
        String flagName = engine.getDebugFlagName();

        inv.setItem(0, button(
                Material.REDSTONE_BLOCK,
                messages.get("menu.config-cancel-name"),
                (engine.getStatus().isPlaying() || engine.getStatus() == SlotStatus.WAITING) ? "CANCEL_GAME" : "NONE",
                messages.getList("menu.config-cancel-lore",
                        Placeholder.unparsed("status", engine.getStatus().name()))
        ));

        inv.setItem(1, button(
                Material.WHITE_BANNER,
                messages.get("menu.config-flag-name"),
                "TOGGLE_FLAG",
                messages.getList("menu.config-flag-lore",
                        Placeholder.unparsed("flag", flagName != null ? flagName : "null"))
        ));

        inv.setItem(2, button(
                Material.CHEST,
                messages.get("menu.config-setting-name"),
                "TOGGLE_SETTING",
                messages.getList("menu.config-setting-lore",
                        Placeholder.unparsed("setting", String.valueOf(engine.getSettingId())))
        ));

        inv.setItem(3, button(
                Material.COMMAND_BLOCK,
                messages.get("menu.config-debug-name"),
                "TOGGLE_DEBUG",
                messages.getList("menu.config-debug-lore",
                        Placeholder.unparsed("debug", String.valueOf(engine.isDebug())))
        ));

        inv.setItem(4, button(
                Material.BARRIER,
                messages.get("menu.config-reset-name"),
                "RESET",
                messages.getList("menu.config-reset-lore")
        ));

        inv.setItem(7, button(
                Material.PAPER,
                messages.get("menu.config-info-name"),
                "NONE",
                messages.getList("menu.config-info-lore",
                        Placeholder.unparsed("uuid", machine.id().toString()),
                        Placeholder.unparsed("type", machine.type().id().asString()),
                        Placeholder.unparsed("setting", String.valueOf(engine.getSettingId())),
                        Placeholder.unparsed("debug", String.valueOf(engine.isDebug())),
                        Placeholder.unparsed("status", engine.getStatus().name()),
                        Placeholder.unparsed("credit", String.valueOf(engine.getCredit())),
                        Placeholder.unparsed("tray", String.valueOf(engine.getTray())),
                        Placeholder.unparsed("total_pay_in", String.valueOf(stats.totalPayIn)),
                        Placeholder.unparsed("total_pay_out", String.valueOf(stats.totalPayOut)),
                        Placeholder.unparsed("total_bonus", String.valueOf(stats.totalBonusCount)),
                        Placeholder.unparsed("total_big_bonus", String.valueOf(stats.totalBigBonusCount)),
                        Placeholder.unparsed("total_game_count", String.valueOf(stats.totalGameCount)))
        ));

        inv.setItem(8, button(
                Material.TNT,
                messages.get("menu.config-destroy-name"),
                "DESTROY",
                messages.getList("menu.config-destroy-lore")
        ));
    }

    private ItemStack button(Material mat, Component name, String action, List<Component> lore) {
        ItemStack item = new ItemStack(mat);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(name);
        meta.lore(lore);
        meta.getPersistentDataContainer().set(actionKey, PersistentDataType.STRING, action);
        item.setItemMeta(meta);
        return item;
    }
}
