package net.sabafly.slotmachine.menu;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.sabafly.slotmachine.config.MessageService;
import net.sabafly.slotmachine.service.MedalService;
import net.sabafly.slotmachine.service.PrizeService;
import net.sabafly.slotmachine.service.TicketService;
import org.bukkit.Material;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class PrizeMenu extends BaseMenu {
    private static final int ITEMS_PER_PAGE = 36;

    private final Player player;
    private final MedalService medalService;
    private final PrizeService prizeService;
    private final TicketService ticketService;
    private final MessageService messages;
    private final PrizeService.PrizeCategory category;
    private int page;
    private boolean switchingPage = false;
    private final Map<Integer, PrizeService.PrizeEntry> slotPrizes = new HashMap<>();

    public PrizeMenu(
            Plugin plugin,
            Player player,
            int page,
            MedalService medalService,
            PrizeService prizeService,
            TicketService ticketService,
            MessageService messages
    ) {
        this(plugin, player, page, PrizeService.PrizeCategory.ALL, medalService, prizeService, ticketService, messages);
    }

    public PrizeMenu(
            Plugin plugin,
            Player player,
            int page,
            PrizeService.PrizeCategory category,
            MedalService medalService,
            PrizeService prizeService,
            TicketService ticketService,
            MessageService messages
    ) {
        super(plugin, 54, messages.get(player, "menu.prize-title",
                Placeholder.unparsed("page", String.valueOf(Math.max(1, Math.min(calculateMaxPage(prizeService, category), page)))),
                Placeholder.unparsed("max_page", String.valueOf(calculateMaxPage(prizeService, category)))));
        this.player = player;
        this.medalService = medalService;
        this.prizeService = prizeService;
        this.ticketService = ticketService;
        this.messages = messages;
        this.category = category != null ? category : PrizeService.PrizeCategory.ALL;
        this.page = Math.max(1, Math.min(calculateMaxPage(prizeService, this.category), page));
        refresh();
    }

    private static int calculateMaxPage(PrizeService prizeService, PrizeService.PrizeCategory category) {
        return Math.max(1, (int) Math.ceil(prizeService.getPrizes(category).size() / (double) ITEMS_PER_PAGE));
    }

    public int getPage() {
        return page;
    }

    public PrizeService.PrizeCategory getCategory() {
        return category;
    }

    public boolean isSwitchingPage() {
        return switchingPage;
    }

    public @Nullable PrizeService.PrizeEntry getPrizeAtSlot(int slot) {
        return slotPrizes.get(slot);
    }

    public void switchPage(int newPage) {
        int maxPage = calculateMaxPage(prizeService, category);
        int targetPage = Math.max(1, Math.min(maxPage, newPage));
        if (targetPage == this.page) return;
        this.switchingPage = true;
        PrizeMenu next = new PrizeMenu(plugin, player, targetPage, category, medalService, prizeService, ticketService, messages);
        player.openInventory(next.getInventory());
    }

    public void switchCategory(PrizeService.PrizeCategory newCategory) {
        if (newCategory == this.category) return;
        this.switchingPage = true;
        PrizeMenu next = new PrizeMenu(plugin, player, 1, newCategory, medalService, prizeService, ticketService, messages);
        player.openInventory(next.getInventory());
    }

    public void refresh() {
        Inventory inv = getInventory();
        inv.clear();
        slotPrizes.clear();

        long balance = medalService.getBalance(player.getUniqueId());
        TicketScan ticketScan = scanPlayerTickets();

        ItemStack filler = createFiller();
        for (int i = 0; i < 9; i++) {
            inv.setItem(i, filler);
            inv.setItem(45 + i, filler);
        }

        // Top bar: Category tabs (slots 0..2)
        inv.setItem(0, createTabItem(
                Material.CHEST,
                messages.getRaw(player, "menu.prize-tab-all"),
                "TAB_ALL",
                category == PrizeService.PrizeCategory.ALL,
                prizeService.getPrizes(PrizeService.PrizeCategory.ALL, player.locale()).size()
        ));
        inv.setItem(1, createTabItem(
                Material.GOLD_NUGGET,
                messages.getRaw(player, "menu.prize-tab-special"),
                "TAB_SPECIAL",
                category == PrizeService.PrizeCategory.SPECIAL,
                prizeService.getPrizes(PrizeService.PrizeCategory.SPECIAL, player.locale()).size()
        ));
        inv.setItem(2, createTabItem(
                Material.NETHER_STAR,
                messages.getRaw(player, "menu.prize-tab-custom"),
                "TAB_CUSTOM",
                category == PrizeService.PrizeCategory.CUSTOM,
                prizeService.getPrizes(PrizeService.PrizeCategory.CUSTOM, player.locale()).size()
        ));

        // Slot 4: Balance summary panel
        inv.setItem(4, createBalancePanel(balance, ticketScan));

        // Slot 6: Deposit all valid tickets button (also accepts cursor ticket clicks)
        inv.setItem(6, createDepositTicketsButton(balance, ticketScan));

        // Slot 8: Close button
        inv.setItem(8, createActionItem(
                Material.BARRIER,
                messages.get(player, "menu.prize-close-name"),
                messages.getList(player, "menu.prize-close-lore"),
                "CLOSE",
                false
        ));

        // Middle catalog (slots 9..44)
        List<PrizeService.PrizeEntry> prizes = prizeService.getPrizes(category, player.locale());
        int maxPage = calculateMaxPage(prizeService, category);
        int start = (page - 1) * ITEMS_PER_PAGE;
        int end = Math.min(prizes.size(), start + ITEMS_PER_PAGE);

        for (int idx = start; idx < end; idx++) {
            PrizeService.PrizeEntry entry = prizes.get(idx);
            int slot = 9 + (idx - start);
            slotPrizes.put(slot, entry);
            inv.setItem(slot, decorateForMenu(entry, balance));
        }

        // Bottom navigation bar
        if (page > 1) {
            ItemStack prev = new ItemStack(Material.ARROW);
            ItemMeta meta = prev.getItemMeta();
            meta.displayName(messages.get(player, "menu.prize-prev-page",
                    Placeholder.unparsed("page", String.valueOf(page - 1)),
                    Placeholder.unparsed("max_page", String.valueOf(maxPage))));
            meta.getPersistentDataContainer().set(prizeService.actionKey, PersistentDataType.STRING, "PREV_PAGE");
            prev.setItemMeta(meta);
            inv.setItem(45, prev);
        }

        inv.setItem(49, createActionItem(
                Material.BOOK,
                messages.get(player, "menu.prize-page-info-name",
                        Placeholder.unparsed("page", String.valueOf(page)),
                        Placeholder.unparsed("max_page", String.valueOf(maxPage))),
                messages.getList(player, "menu.prize-page-info-lore",
                        Placeholder.unparsed("count", String.valueOf(prizes.size()))),
                "NONE",
                false
        ));

        if (page < maxPage) {
            ItemStack next = new ItemStack(Material.ARROW);
            ItemMeta meta = next.getItemMeta();
            meta.displayName(messages.get(player, "menu.prize-next-page",
                    Placeholder.unparsed("page", String.valueOf(page + 1)),
                    Placeholder.unparsed("max_page", String.valueOf(maxPage))));
            meta.getPersistentDataContainer().set(prizeService.actionKey, PersistentDataType.STRING, "NEXT_PAGE");
            next.setItemMeta(meta);
            inv.setItem(53, next);
        }
    }

    private ItemStack createFiller() {
        ItemStack glass = new ItemStack(Material.GRAY_STAINED_GLASS_PANE);
        ItemMeta meta = glass.getItemMeta();
        meta.displayName(Component.empty());
        meta.getPersistentDataContainer().set(prizeService.actionKey, PersistentDataType.STRING, "NONE");
        glass.setItemMeta(meta);
        return glass;
    }

    private ItemStack createTabItem(Material material, String label, String action, boolean selected, int count) {
        NamedTextColor color = selected ? NamedTextColor.GOLD : NamedTextColor.WHITE;
        Component title = Component.text((selected ? "▶ " : "") + label, color, TextDecoration.BOLD)
                .decoration(TextDecoration.ITALIC, false);
        List<Component> lore = List.of(
                messages.get(player, "menu.prize-tab-count",
                        Placeholder.unparsed("count", String.valueOf(count))),
                messages.get(player, selected ? "menu.prize-tab-selected" : "menu.prize-tab-switch")
        );
        return createActionItem(material, title, lore, action, selected);
    }

    private ItemStack createBalancePanel(long balance, TicketScan scan) {
        Component title = messages.get(player, "menu.prize-balance-name");
        List<Component> lore = new ArrayList<>();
        lore.add(messages.get(player, "menu.prize-balance-amount",
                Placeholder.unparsed("balance", String.format("%,d", balance))));
        lore.add(messages.get(player,
                scan.totalCoins() > 0 ? "menu.prize-balance-tickets" : "menu.prize-balance-tickets-empty",
                Placeholder.unparsed("stacks", String.valueOf(scan.validStacks())),
                Placeholder.unparsed("coins", String.format("%,d", scan.totalCoins()))));
        return createActionItem(Material.GOLD_INGOT, title, lore, "NONE", balance > 0);
    }

    private ItemStack createDepositTicketsButton(long balance, TicketScan scan) {
        boolean hasTickets = scan.totalCoins() > 0;
        Component title = hasTickets
                ? messages.get(player, "menu.prize-deposit-all-name",
                        Placeholder.unparsed("coins", String.format("%,d", scan.totalCoins())))
                : messages.get(player, "menu.prize-deposit-empty-name");
        List<Component> lore = new ArrayList<>(messages.getList(
                player,
                hasTickets ? "menu.prize-deposit-all-lore" : "menu.prize-deposit-empty-lore"
        ));
        lore.add(messages.get(player, "menu.prize-deposit-balance",
                Placeholder.unparsed("balance", String.format("%,d", balance))));
        return createActionItem(Material.PAPER, title, lore, "DEPOSIT_TICKETS", hasTickets);
    }

    private ItemStack createActionItem(Material material, Component name, List<Component> lore, String action, boolean glow) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(name);
        meta.lore(lore);
        if (glow) {
            meta.addEnchant(Enchantment.INFINITY, 1, true);
            meta.addItemFlags(ItemFlag.HIDE_ENCHANTS);
        }
        meta.getPersistentDataContainer().set(prizeService.actionKey, PersistentDataType.STRING, action);
        item.setItemMeta(meta);
        return item;
    }

    private ItemStack decorateForMenu(PrizeService.PrizeEntry entry, long balance) {
        ItemStack item = entry.cleanItem().clone();
        int price = entry.price();
        boolean affordable = balance >= price;
        int maxBulk = price > 0 ? (int) Math.min(10L, balance / price) : 1;

        ItemMeta meta = item.getItemMeta();
        List<Component> lore = new ArrayList<>();
        lore.add(messages.get(player, "menu.prize-item-price", Placeholder.unparsed("price", String.format("%,d", price))));
        lore.add(messages.get(player, "menu.prize-item-balance", Placeholder.unparsed("balance", String.format("%,d", balance))));
        if (affordable) {
            lore.add(messages.get(player, "menu.prize-buy-one"));
            if (maxBulk >= 2) {
                lore.add(messages.get(player, "menu.prize-buy-bulk",
                        Placeholder.unparsed("count", String.valueOf(maxBulk))));
            }
        } else {
            long shortage = price - balance;
            lore.add(messages.get(player, "menu.prize-shortage",
                    Placeholder.unparsed("shortage", String.format("%,d", shortage))));
        }

        if (meta.hasLore() && meta.lore() != null && !meta.lore().isEmpty()) {
            lore.add(Component.empty());
            lore.addAll(meta.lore());
        }
        meta.lore(lore);
        meta.getPersistentDataContainer().set(prizeService.priceKey, PersistentDataType.INTEGER, price);
        meta.getPersistentDataContainer().set(prizeService.actionKey, PersistentDataType.STRING, "PURCHASE");
        item.setItemMeta(meta);
        return item;
    }

    private TicketScan scanPlayerTickets() {
        int validStacks = 0;
        long totalCoins = 0L;
        for (ItemStack item : player.getInventory().getStorageContents()) {
            if (item == null || item.getType().isAir()) continue;
            TicketService.TicketParseResult parsed = ticketService.parseTicket(item);
            if (parsed != null && parsed.valid() && parsed.coins() > 0) {
                int amt = Math.max(1, item.getAmount());
                validStacks += amt;
                long add = parsed.coins() > Long.MAX_VALUE / amt ? Long.MAX_VALUE : parsed.coins() * amt;
                totalCoins = (totalCoins > Long.MAX_VALUE - add) ? Long.MAX_VALUE : totalCoins + add;
            }
        }
        return new TicketScan(validStacks, totalCoins);
    }

    private record TicketScan(int validStacks, long totalCoins) {}
}
