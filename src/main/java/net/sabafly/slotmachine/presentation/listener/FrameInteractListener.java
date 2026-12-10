package net.sabafly.slotmachine.presentation.listener;

import net.sabafly.slotmachine.infrastructure.config.MessageService;
import net.sabafly.slotmachine.presentation.menu.ConfigMenu;
import org.bukkit.Material;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemFrame;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.plugin.Plugin;

public class FrameInteractListener implements Listener {
    private final Plugin plugin;
    private final MessageService messages;

    public FrameInteractListener(Plugin plugin, MessageService messages) {
        this.plugin = plugin;
        this.messages = messages;
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onPlayerInteractEntity(PlayerInteractEntityEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) return;
        Player player = event.getPlayer();
        if (!player.hasPermission("slotmachine.admin")) return;
        if (player.getInventory().getItemInMainHand().getType() != Material.BLAZE_ROD) return;

        Entity entity = event.getRightClicked();
        if (!(entity instanceof ItemFrame itemFrame)) return;
        if (!itemFrame.getItem().isEmpty()) return;
        if (itemFrame.getFacing().getModY() != 0) return;

        event.setCancelled(true);
        ConfigMenu menu = new ConfigMenu(plugin, itemFrame, messages);
        player.openInventory(menu.getInventory());
    }
}
