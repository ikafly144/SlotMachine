package net.sabafly.slotmachine.presentation.listener;

import net.kyori.adventure.key.Key;
import net.kyori.adventure.sound.Sound;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.sabafly.slotmachine.application.MachineService;
import net.sabafly.slotmachine.application.MedalService;
import net.sabafly.slotmachine.application.PrizeService;
import net.sabafly.slotmachine.application.TicketService;
import net.sabafly.slotmachine.domain.slot.SettingSet;
import net.sabafly.slotmachine.domain.slot.WheelSet;
import net.sabafly.slotmachine.infrastructure.config.MessageService;
import net.sabafly.slotmachine.presentation.menu.ConfigMenu;
import net.sabafly.slotmachine.presentation.menu.ExchangeMenu;
import net.sabafly.slotmachine.presentation.menu.PrizeMenu;
import org.bukkit.entity.ItemFrame;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

public class MenuListener implements Listener {
    private final Plugin plugin;
    private final MachineService machineService;
    private final MedalService medalService;
    private final PrizeService prizeService;
    private final TicketService ticketService;
    private final MessageService messages;

    public MenuListener(
            Plugin plugin,
            MachineService machineService,
            MedalService medalService,
            PrizeService prizeService,
            TicketService ticketService,
            MessageService messages
    ) {
        this.plugin = plugin;
        this.machineService = machineService;
        this.medalService = medalService;
        this.prizeService = prizeService;
        this.ticketService = ticketService;
        this.messages = messages;
    }

    @EventHandler(ignoreCancelled = true)
    public void onInventoryClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) return;
        Inventory top = event.getInventory();

        if (top.getHolder(false) instanceof ConfigMenu configMenu) {
            handleConfigClick(event, player, configMenu);
        } else if (top.getHolder(false) instanceof PrizeMenu prizeMenu) {
            handlePrizeClick(event, player, prizeMenu);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onInventoryDrag(InventoryDragEvent event) {
        Inventory top = event.getInventory();
        if (top.getHolder(false) instanceof ConfigMenu || top.getHolder(false) instanceof PrizeMenu) {
            int topSize = top.getSize();
            for (int rawSlot : event.getRawSlots()) {
                if (rawSlot < topSize) {
                    event.setCancelled(true);
                    return;
                }
            }
        }
    }

    private void handleConfigClick(InventoryClickEvent event, Player player, ConfigMenu configMenu) {
        event.setCancelled(true);
        if (!player.hasPermission("slotmachine.admin")) return;

        Inventory clickedInv = event.getClickedInventory();
        if (clickedInv == null || !(clickedInv.getHolder(false) instanceof ConfigMenu)) return;

        ItemStack clicked = event.getCurrentItem();
        if (clicked == null || !clicked.hasItemMeta()) return;
        String action = clicked.getItemMeta().getPersistentDataContainer()
                .getOrDefault(configMenu.getActionKey(), PersistentDataType.STRING, "NONE");

        if ("CREATE".equals(action)) {
            ItemFrame frame = configMenu.getTargetFrame();
            if (frame != null && frame.isValid()) {
                if (machineService.createFromItemFrame(frame, WheelSet.JUGGLER, SettingSet.JUGGLER) != null) {
                    player.sendMessage(messages.get("slot.machine-created"));
                }
            }
            player.closeInventory();
            return;
        }

        MachineService.ManagedMachine machine = configMenu.getMachine();
        if (machine == null) return;

        switch (action) {
            case "CANCEL_GAME" -> machine.engine().cancelPlay();
            case "TOGGLE_FLAG" -> machine.engine().nextDebugFlag();
            case "TOGGLE_SETTING" -> machine.engine().nextSetting();
            case "TOGGLE_DEBUG" -> machine.engine().toggleDebug();
            case "RESET" -> machine.engine().resetRam();
            case "DESTROY" -> {
                machineService.destroyMachine(machine.id());
                player.sendMessage(messages.get("slot.machine-destroyed"));
                player.closeInventory();
                return;
            }
            default -> {
                return;
            }
        }
        configMenu.refresh();
        player.playSound(Sound.sound(Key.key("ui.button.click"), Sound.Source.MASTER, 1f, 1f));
    }

    private void handlePrizeClick(InventoryClickEvent event, Player player, PrizeMenu prizeMenu) {
        Inventory clickedInv = event.getClickedInventory();
        boolean isPlayerInv = clickedInv != null
                && clickedInv.getType() == InventoryType.PLAYER
                && (event.getClick() == ClickType.LEFT || event.getClick() == ClickType.RIGHT || event.getClick() == ClickType.MIDDLE);

        if (!isPlayerInv) {
            event.setCancelled(true);
        }
        if (isPlayerInv || !player.hasPermission("slotmachine.purchase")) return;

        ItemStack clicked = event.getCurrentItem();
        if (clicked == null || !clicked.hasItemMeta()) return;

        ItemMeta meta = clicked.getItemMeta();
        String action = meta.getPersistentDataContainer()
                .getOrDefault(prizeService.actionKey, PersistentDataType.STRING, "NONE");

        switch (action) {
            case "PREV_PAGE" -> {
                prizeMenu.switchPage(prizeMenu.getPage() - 1);
                player.playSound(Sound.sound(Key.key("ui.button.click"), Sound.Source.MASTER, 1f, 1f));
            }
            case "NEXT_PAGE" -> {
                prizeMenu.switchPage(prizeMenu.getPage() + 1);
                player.playSound(Sound.sound(Key.key("ui.button.click"), Sound.Source.MASTER, 1f, 1f));
            }
            case "PURCHASE" -> {
                Integer price = meta.getPersistentDataContainer().get(prizeService.priceKey, PersistentDataType.INTEGER);
                if (price == null) return;
                if (medalService.tryPurchase(player.getUniqueId(), player.getName(), price)) {
                    ItemStack reward = prizeMenu.stripMenuMetadata(clicked);
                    var leftovers = player.getInventory().addItem(reward);
                    leftovers.values().forEach(drop -> player.getWorld().dropItemNaturally(player.getLocation(), drop));
                    player.sendMessage(messages.get("menu.prize-purchased",
                            Placeholder.component("item", reward.displayName())));
                    prizeMenu.refresh();
                    player.playSound(Sound.sound(Key.key("ui.button.click"), Sound.Source.MASTER, 1f, 1f));
                } else {
                    player.sendMessage(messages.get("menu.prize-not-enough-medals"));
                }
            }
            case "ADD_MEDAL" -> {
                ItemStack cursor = event.getCursor();
                TicketService.TicketParseResult parsed = ticketService.parseTicket(cursor);
                if (parsed == null) return;
                if (!parsed.valid()) {
                    player.sendMessage(messages.get("menu.prize-ticket-expired"));
                    return;
                }
                int stackAmount = Math.max(1, cursor.getAmount());
                long totalCoins = parsed.coins() > Long.MAX_VALUE / stackAmount
                        ? Long.MAX_VALUE
                        : parsed.coins() * stackAmount;
                long nextBalance = medalService.addMedal(player.getUniqueId(), player.getName(), totalCoins);
                player.setItemOnCursor(null);
                prizeMenu.refresh();
                player.sendMessage(messages.get("menu.prize-ticket-added",
                        Placeholder.unparsed("amount", String.valueOf(totalCoins)),
                        Placeholder.unparsed("balance", String.valueOf(nextBalance))));
                player.playSound(Sound.sound(Key.key("ui.button.click"), Sound.Source.MASTER, 1f, 1f));
            }
            default -> {
            }
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onInventoryClose(InventoryCloseEvent event) {
        if (!(event.getPlayer() instanceof Player player)) return;
        Inventory inv = event.getInventory();
        if (inv.getHolder(false) instanceof ExchangeMenu exchangeMenu) {
            exchangeMenu.processClose();
        } else if (inv.getHolder(false) instanceof PrizeMenu prizeMenu && !prizeMenu.isSwitchingPage()) {
            long balance = medalService.getBalance(player.getUniqueId());
            player.sendMessage(messages.get("menu.prize-balance-closed",
                    Placeholder.unparsed("balance", String.valueOf(balance))));
        }
    }
}
