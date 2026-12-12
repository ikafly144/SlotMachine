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
        super(plugin, 54, messages.get("menu.prize-title",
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
                "すべて",
                "TAB_ALL",
                category == PrizeService.PrizeCategory.ALL,
                prizeService.getPrizes(PrizeService.PrizeCategory.ALL).size()
        ));
        inv.setItem(1, createTabItem(
                Material.GOLD_NUGGET,
                "特殊景品",
                "TAB_SPECIAL",
                category == PrizeService.PrizeCategory.SPECIAL,
                prizeService.getPrizes(PrizeService.PrizeCategory.SPECIAL).size()
        ));
        inv.setItem(2, createTabItem(
                Material.NETHER_STAR,
                "カスタム景品",
                "TAB_CUSTOM",
                category == PrizeService.PrizeCategory.CUSTOM,
                prizeService.getPrizes(PrizeService.PrizeCategory.CUSTOM).size()
        ));

        // Slot 4: Balance summary panel
        inv.setItem(4, createBalancePanel(balance, ticketScan));

        // Slot 6: Deposit all valid tickets button (also accepts cursor ticket clicks)
        inv.setItem(6, createDepositTicketsButton(balance, ticketScan));

        // Slot 8: Close button
        inv.setItem(8, createActionItem(
                Material.BARRIER,
                Component.text("閉じる", NamedTextColor.RED, TextDecoration.BOLD).decoration(TextDecoration.ITALIC, false),
                List.of(Component.text("景品交換所を閉じます", NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, false)),
                "CLOSE",
                false
        ));

        // Middle catalog (slots 9..44)
        List<PrizeService.PrizeEntry> prizes = prizeService.getPrizes(category);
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
            meta.displayName(messages.get("menu.prize-prev-page",
                    Placeholder.unparsed("page", String.valueOf(page - 1)),
                    Placeholder.unparsed("max_page", String.valueOf(maxPage))));
            meta.getPersistentDataContainer().set(prizeService.actionKey, PersistentDataType.STRING, "PREV_PAGE");
            prev.setItemMeta(meta);
            inv.setItem(45, prev);
        }

        inv.setItem(49, createActionItem(
                Material.BOOK,
                Component.text("ページ " + page + " / " + maxPage, NamedTextColor.GOLD, TextDecoration.BOLD)
                        .decoration(TextDecoration.ITALIC, false),
                List.of(Component.text("表示中: " + prizes.size() + "件", NamedTextColor.GRAY)
                        .decoration(TextDecoration.ITALIC, false)),
                "NONE",
                false
        ));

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
                Component.text("対象景品: " + count + "種類", NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, false),
                Component.text(selected ? "現在表示中" : "クリックで切替", selected ? NamedTextColor.GREEN : NamedTextColor.YELLOW)
                        .decoration(TextDecoration.ITALIC, false)
        );
        return createActionItem(material, title, lore, action, selected);
    }

    private ItemStack createBalancePanel(long balance, TicketScan scan) {
        Component title = Component.text("貯メダル残高", NamedTextColor.GOLD, TextDecoration.BOLD)
                .decoration(TextDecoration.ITALIC, false);
        List<Component> lore = new ArrayList<>();
        lore.add(Component.text("残高: ", NamedTextColor.GRAY)
                .append(Component.text(String.format("%,d枚", balance), NamedTextColor.YELLOW, TextDecoration.BOLD))
                .decoration(TextDecoration.ITALIC, false));
        lore.add(Component.text("手持ち有効レシート: ", NamedTextColor.GRAY)
                .append(Component.text(scan.validStacks() + "枚 (+" + String.format("%,d", scan.totalCoins()) + "枚)",
                        scan.totalCoins() > 0 ? NamedTextColor.GREEN : NamedTextColor.DARK_GRAY))
                .decoration(TextDecoration.ITALIC, false));
        return createActionItem(Material.GOLD_INGOT, title, lore, "NONE", balance > 0);
    }

    private ItemStack createDepositTicketsButton(long balance, TicketScan scan) {
        boolean hasTickets = scan.totalCoins() > 0;
        Component title = Component.text(
                hasTickets ? "レシート一括投入 (+" + String.format("%,d", scan.totalCoins()) + "枚)" : "レシート投入",
                hasTickets ? NamedTextColor.GREEN : NamedTextColor.GOLD,
                TextDecoration.BOLD
        ).decoration(TextDecoration.ITALIC, false);
        List<Component> lore = new ArrayList<>();
        if (hasTickets) {
            lore.add(Component.text("クリックで手持ちの有効レシートを", NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, false));
            lore.add(Component.text("すべて貯メダルへ加算します", NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, false));
        } else {
            lore.add(Component.text("手持ちに有効なレシートがありません", NamedTextColor.DARK_GRAY).decoration(TextDecoration.ITALIC, false));
            lore.add(Component.text("カーソルに持ってクリックでも投入できます", NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, false));
        }
        lore.add(Component.text("現在残高: " + String.format("%,d枚", balance), NamedTextColor.YELLOW)
                .decoration(TextDecoration.ITALIC, false));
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
        lore.add(messages.get("menu.prize-item-price", Placeholder.unparsed("price", String.format("%,d", price))));
        lore.add(messages.get("menu.prize-item-balance", Placeholder.unparsed("balance", String.format("%,d", balance))));
        if (affordable) {
            lore.add(Component.text("✔ クリックで1個交換", NamedTextColor.GREEN, TextDecoration.BOLD)
                    .decoration(TextDecoration.ITALIC, false));
            if (maxBulk >= 2) {
                lore.add(Component.text("⚡ Shift+クリックで" + maxBulk + "個まとめ買い", NamedTextColor.AQUA)
                        .decoration(TextDecoration.ITALIC, false));
            }
        } else {
            long shortage = price - balance;
            lore.add(Component.text("✖ あと " + String.format("%,d", shortage) + "枚 不足", NamedTextColor.RED)
                    .decoration(TextDecoration.ITALIC, false));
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
