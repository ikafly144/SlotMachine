// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 ikafly144
package net.sabafly.slotmachine.listener;

import net.kyori.adventure.key.Key;
import net.kyori.adventure.sound.Sound;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.sabafly.slotmachine.config.MessageService;
import net.sabafly.slotmachine.service.AdminItemService;
import net.sabafly.slotmachine.service.MachineService;
import net.sabafly.slotmachine.slot.SlotMachineType;
import org.bukkit.GameMode;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;

public class AdminToolListener implements Listener {
    private final AdminItemService adminItemService;
    private final MachineService machineService;
    private final MessageService messages;

    public AdminToolListener(
            AdminItemService adminItemService,
            MachineService machineService,
            MessageService messages
    ) {
        this.adminItemService = adminItemService;
        this.machineService = machineService;
        this.messages = messages;
    }

    @EventHandler
    public void onPlayerInteract(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) return;
        Action action = event.getAction();
        if (action != Action.RIGHT_CLICK_AIR && action != Action.RIGHT_CLICK_BLOCK) return;

        ItemStack item = event.getItem();
        AdminItemService.AdminItemType type = adminItemService.getItemType(item);
        if (type == null || item == null) return;

        Player player = event.getPlayer();
        switch (type) {
            case SETTING_WAND -> {
                if (!player.isSneaking()) return;
                event.setCancelled(true);
                if (!player.hasPermission(AdminItemService.PERM_SETTING_WAND)) {
                    player.sendMessage(messages.get(player, "command.no-permission"));
                    return;
                }
                int nextMode = adminItemService.cycleSettingWand(item, player.locale());
                player.playSound(Sound.sound(Key.key("ui.button.click"), Sound.Source.MASTER, 1f, 1.2f));
                player.sendMessage(messages.get(player, "slot.setting-wand-cycled",
                        Placeholder.unparsed("setting", adminItemService.formatSettingLabelForDisplay(nextMode, player.locale()))));
            }
            case PLACER -> {
                if (player.isSneaking()) {
                    event.setCancelled(true);
                    if (!player.hasPermission(AdminItemService.PERM_PLACER)) {
                        player.sendMessage(messages.get(player, "command.no-permission"));
                        return;
                    }
                    SlotMachineType next = adminItemService.cyclePlacerMachineType(item, player.locale());
                    player.playSound(Sound.sound(Key.key("ui.button.click"), Sound.Source.MASTER, 1f, 1.2f));
                    player.sendMessage(messages.get(player, "slot.placer-type-cycled",
                            Placeholder.unparsed("type", next.displayName()),
                            Placeholder.unparsed("type_id", next.id().asString())));
                    return;
                }
                if (action != Action.RIGHT_CLICK_BLOCK) return;
                event.setCancelled(true);
                if (!player.hasPermission(AdminItemService.PERM_PLACER)) {
                    player.sendMessage(messages.get(player, "command.no-permission"));
                    return;
                }
                Block clicked = event.getClickedBlock();
                if (clicked == null) return;
                BlockFace face = event.getBlockFace();
                if (face.getModY() != 0) {
                    player.sendMessage(messages.get(player, "slot.placer-horizontal-only"));
                    return;
                }
                Block target = clicked.getRelative(face);
                Key machineTypeId = adminItemService.getPlacerMachineType(item);
                MachineService.ManagedMachine created = machineService.createAt(
                        target.getWorld().getName(),
                        target.getX(),
                        target.getY(),
                        target.getZ(),
                        face,
                        machineTypeId
                );
                if (created == null) {
                    player.sendMessage(messages.get(player, "slot.machine-already-exists"));
                    return;
                }
                if (player.getGameMode() != GameMode.CREATIVE) {
                    item.setAmount(item.getAmount() - 1);
                }
                player.playSound(Sound.sound(Key.key("block.wood.place"), Sound.Source.MASTER, 1f, 1f));
                player.sendMessage(messages.get(player, "slot.machine-created"));
            }
            case ADMIN_WAND -> {
                // Handled on virtual machine click in MachineService
            }
        }
    }
}
