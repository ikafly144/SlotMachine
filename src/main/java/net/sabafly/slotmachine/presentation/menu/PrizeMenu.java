package net.sabafly.slotmachine.presentation.menu;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.sabafly.slotmachine.application.MedalService;
import net.sabafly.slotmachine.application.PrizeService;
import net.sabafly.slotmachine.infrastructure.config.MessageService;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;

public class PrizeMenu extends BaseMenu {
    private static final int ITEMS_PER_PAGE = 36;

    private final Player player;
    private final MedalService medalService;
    private final PrizeService prizeService;
    private final MessageService messages;
    private int page;
    private boolean switchingPage = false;

    public PrizeMenu(
            Plugin plugin,
            Player player,
            int page,
            MedalService medalService,
            PrizeService prizeService,
            MessageService messages
    ) {
        super(plugin, 54, messages.get("menu.prize-title",
                Placeholder.unparsed("page", String.valueOf(Math.max(1, Math.min(calculateMaxPage(prizeService), page)))),
                Placeholder.unparsed("max_page", String.valueOf(calculateMaxPage(prizeService)))));
        this.player = player;
        this.medalService = medalService;
        this.prizeService = prizeService;
        this.messages = messages;
        this.page = Math.max(1, Math.min(calculateMaxPage(prizeService), page));
        refresh();
    }

    private static int calculateMaxPage(PrizeService prizeService) {
        return Math.max(1, (int) Math.ceil(prizeService.getAllPrizes().size() / (double) ITEMS_PER_PAGE));
    }

    public int getPage() {
        return page;
    }

    public boolean isSwitchingPage() {
        return switchingPage;
    }

    public void switchPage(int newPage) {
        int maxPage = calculateMaxPage(prizeService);
        int targetPage = Math.max(1, Math.min(maxPage, newPage));
        if (targetPage == this.page) return;
        this.switchingPage = true;
        PrizeMenu next = new PrizeMenu(plugin, player, targetPage, medalService, prizeService, messages);
        player.openInventory(next.getInventory());
    }

    public void setPage(int page) {
        switchPage(page);
    }

    public void refresh() {
        Inventory inv = getInventory();
        inv.clear();

        long balance = medalService.getBalance(player.getUniqueId());

        ItemStack ticketSlot = new ItemStack(Material.BLACK_STAINED_GLASS_PANE);
        ItemMeta glassMeta = ticketSlot.getItemMeta();
        glassMeta.displayName(messages.get("menu.prize-ticket-slot-name"));
        glassMeta.lore(messages.getList("menu.prize-ticket-slot-lore",
                Placeholder.unparsed("balance", String.valueOf(balance))));
        glassMeta.getPersistentDataContainer().set(prizeService.actionKey, PersistentDataType.STRING, "ADD_MEDAL");
        ticketSlot.setItemMeta(glassMeta);

        for (int i = 0; i < 9; i++) {
            inv.setItem(i, ticketSlot.clone());
            inv.setItem(45 + i, ticketSlot.clone());
        }

        List<PrizeService.PrizeEntry> allPrizes = prizeService.getAllPrizes();
        int maxPage = calculateMaxPage(prizeService);
        int start = (page - 1) * ITEMS_PER_PAGE;
        int end = Math.min(allPrizes.size(), start + ITEMS_PER_PAGE);

        for (int idx = start; idx < end; idx++) {
            PrizeService.PrizeEntry entry = allPrizes.get(idx);
            int slot = 9 + (idx - start);
            inv.setItem(slot, decorateForMenu(entry.cleanItem().clone(), entry.price(), balance));
        }

        if (page > 1) {
            ItemStack prev = new ItemStack(Material.ARROW);
            ItemMeta meta = prev.getItemMeta();
            meta.displayName(messages.get("menu.prize-prev-page",
                    Placeholder.unparsed("page", String.valueOf(page - 1)),
                    Placeholder.unparsed("max_page", String.valueOf(maxPage))));
            meta.getPersistentDataContainer().set(prizeService.actionKey, PersistentDataType.STRING, "PREV_PAGE");
            prev.setItemMeta(meta);
            inv.setItem(45, prev);
        }

        if (page < maxPage) {
            ItemStack next = new ItemStack(Material.ARROW);
            ItemMeta meta = next.getItemMeta();
            meta.displayName(messages.get("menu.prize-next-page",
                    Placeholder.unparsed("page", String.valueOf(page + 1)),
                    Placeholder.unparsed("max_page", String.valueOf(maxPage))));
            meta.getPersistentDataContainer().set(prizeService.actionKey, PersistentDataType.STRING, "NEXT_PAGE");
            next.setItemMeta(meta);
            inv.setItem(53, next);
        }
    }

    private ItemStack decorateForMenu(ItemStack item, int price, long balance) {
        ItemMeta meta = item.getItemMeta();
        List<Component> lore = new ArrayList<>();
        lore.add(messages.get("menu.prize-item-price", Placeholder.unparsed("price", String.valueOf(price))));
        lore.add(messages.get("menu.prize-item-balance", Placeholder.unparsed("balance", String.valueOf(balance))));
        lore.add(Component.empty());
        if (meta.hasLore() && meta.lore() != null) {
            lore.addAll(meta.lore());
        }
        meta.lore(lore);
        meta.getPersistentDataContainer().set(prizeService.priceKey, PersistentDataType.INTEGER, price);
        meta.getPersistentDataContainer().set(prizeService.actionKey, PersistentDataType.STRING, "PURCHASE");
        item.setItemMeta(meta);
        return item;
    }

    public @NotNull ItemStack stripMenuMetadata(ItemStack clicked) {
        ItemStack copy = clicked.clone();
        ItemMeta meta = copy.getItemMeta();
        if (meta != null) {
            List<Component> oldLore = meta.lore();
            if (oldLore != null && oldLore.size() > 3) {
                meta.lore(oldLore.subList(3, oldLore.size()));
            } else {
                meta.lore(null);
            }
            meta.getPersistentDataContainer().remove(prizeService.priceKey);
            meta.getPersistentDataContainer().remove(prizeService.actionKey);
            copy.setItemMeta(meta);
        }
        return copy;
    }
}
