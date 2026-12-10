package net.sabafly.slotmachine.presentation.menu;

import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.milkbowl.vault.economy.EconomyResponse;
import net.sabafly.slotmachine.application.PrizeService;
import net.sabafly.slotmachine.infrastructure.config.MessageService;
import net.sabafly.slotmachine.infrastructure.economy.EconomyService;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;

import java.util.ArrayList;
import java.util.List;

public class ExchangeMenu extends BaseMenu {
    private final Player player;
    private final PrizeService prizeService;
    private final EconomyService economy;
    private final MessageService messages;

    public ExchangeMenu(
            Plugin plugin,
            Player player,
            PrizeService prizeService,
            EconomyService economy,
            MessageService messages
    ) {
        super(plugin, 36, messages.get("menu.exchange-title"));
        this.player = player;
        this.prizeService = prizeService;
        this.economy = economy;
        this.messages = messages;
    }

    public void processClose() {
        Inventory inv = getInventory();
        int totalDeposit = 0;
        List<Integer> exchangedSlots = new ArrayList<>();
        List<ItemStack> leftovers = new ArrayList<>();

        for (int i = 0; i < inv.getSize(); i++) {
            ItemStack item = inv.getItem(i);
            if (item == null || item.getType().isAir()) continue;
            int value = prizeService.calculateExchangeValue(item);
            if (value > 0) {
                totalDeposit += value;
                exchangedSlots.add(i);
            } else {
                leftovers.add(item.clone());
                inv.setItem(i, null);
            }
        }

        if (totalDeposit > 0) {
            EconomyResponse response = economy.deposit(player, totalDeposit);
            if (response.transactionSuccess()) {
                for (int slot : exchangedSlots) {
                    inv.setItem(slot, null);
                }
                player.sendMessage(messages.get("menu.exchange-paid",
                        Placeholder.unparsed("amount", String.valueOf(totalDeposit)),
                        Placeholder.unparsed("currency", economy.currencyNamePlural())));
                plugin.getLogger().info(player.getName() + " exchanged prizes for " + totalDeposit + " " + economy.currencyNamePlural());
            } else {
                for (int slot : exchangedSlots) {
                    ItemStack item = inv.getItem(slot);
                    if (item != null && !item.getType().isAir()) {
                        leftovers.add(item.clone());
                        inv.setItem(slot, null);
                    }
                }
                player.sendMessage(messages.get("menu.exchange-failed"));
                plugin.getLogger().warning("Failed to deposit " + totalDeposit + " for " + player.getName() + ": " + response.errorMessage);
            }
        }

        if (!leftovers.isEmpty()) {
            for (ItemStack item : leftovers) {
                var unreturned = player.getInventory().addItem(item);
                unreturned.values().forEach(drop -> player.getWorld().dropItemNaturally(player.getLocation(), drop));
            }
            player.sendMessage(messages.get("menu.exchange-remaining-items"));
        }
    }
}
