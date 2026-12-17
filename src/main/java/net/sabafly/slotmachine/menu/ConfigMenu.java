// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 ikafly144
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
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

import java.util.List;

public class ConfigMenu extends BaseMenu {
    public static final String KEY_ACTION = "config_action";

    private final NamespacedKey actionKey;
    private final Player player;
    private final ManagedMachine machine;
    private final MessageService messages;

    public ConfigMenu(Plugin plugin, Player player, ManagedMachine machine, MessageService messages) {
        super(plugin, 9, messages.get(player, "menu.config-manage-title"));
        this.actionKey = new NamespacedKey(plugin, KEY_ACTION);
        this.player = player;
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
                messages.get(player, "menu.config-cancel-name"),
                (engine.getStatus().isPlaying() || engine.getStatus() == SlotStatus.WAITING) ? "CANCEL_GAME" : "NONE",
                messages.getList(player, "menu.config-cancel-lore",
                        Placeholder.unparsed("status", engine.getStatus().name()))
        ));

        inv.setItem(1, button(
                Material.WHITE_BANNER,
                messages.get(player, "menu.config-flag-name"),
                "TOGGLE_FLAG",
                messages.getList(player, "menu.config-flag-lore",
                        Placeholder.unparsed("flag", flagName != null ? flagName : "null"))
        ));

        inv.setItem(2, button(
                Material.CHEST,
                messages.get(player, "menu.config-setting-name"),
                "TOGGLE_SETTING",
                messages.getList(player, "menu.config-setting-lore",
                        Placeholder.unparsed("setting", String.valueOf(engine.getSettingId())))
        ));

        inv.setItem(3, button(
                Material.COMMAND_BLOCK,
                messages.get(player, "menu.config-debug-name"),
                "TOGGLE_DEBUG",
                messages.getList(player, "menu.config-debug-lore",
                        Placeholder.unparsed("debug", String.valueOf(engine.isDebug())))
        ));

        inv.setItem(4, button(
                Material.BARRIER,
                messages.get(player, "menu.config-reset-name"),
                "RESET",
                messages.getList(player, "menu.config-reset-lore")
        ));

        if (machine.type().supportsTallMode()) {
            inv.setItem(5, button(
                    Material.PAINTING,
                    messages.get(player, "menu.config-tall-name"),
                    "TOGGLE_TALL_MODE",
                    messages.getList(player, "menu.config-tall-lore",
                            Placeholder.unparsed("enabled", machine.isTallMode() ? "ON" : "OFF"))
            ));
        }

        inv.setItem(6, button(
                Material.CLOCK,
                messages.get(player, "menu.config-reset-stats-name"),
                "RESET_STATS",
                messages.getList(player, "menu.config-reset-stats-lore")
        ));

        inv.setItem(7, button(
                Material.PAPER,
                messages.get(player, "menu.config-info-name"),
                "NONE",
                messages.getList(player, "menu.config-info-lore",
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
                messages.get(player, "menu.config-destroy-name"),
                "DESTROY",
                messages.getList(player, "menu.config-destroy-lore")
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
