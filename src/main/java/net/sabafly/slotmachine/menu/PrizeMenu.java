// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 ikafly144
package net.sabafly.slotmachine.menu;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.sabafly.slotmachine.config.MessageService;
import net.sabafly.slotmachine.service.BallService;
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
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.logging.Level;

public class PrizeMenu extends BaseMenu {
    public enum CurrencyMode {
        MEDAL,
        BALL
    }

    private static final int ITEMS_PER_PAGE = 36;

    private final Player player;
    private final MedalService medalService;
    private final BallService ballService;
    private final PrizeService prizeService;
    private final TicketService ticketService;
    private final MessageService messages;
    private final int ballsPerMedal;
    private final PrizeService.PrizeCategory category;
    private CurrencyMode currencyMode;
    private int page;
    private boolean switchingPage = false;
    private long cachedMedalBalance;
    private long cachedBallBalance;
    private long renderGeneration = 0L;
    private final Map<Integer, PrizeService.PrizeEntry> slotPrizes = new HashMap<>();

    public PrizeMenu(
            Plugin plugin,
            Player player,
            int page,
            PrizeService.PrizeCategory category,
            CurrencyMode currencyMode,
            MedalService medalService,
            BallService ballService,
            PrizeService prizeService,
            TicketService ticketService,
            MessageService messages,
            int ballsPerMedal,
            long initialMedalBalance,
            long initialBallBalance
    ) {
        this(
                plugin,
                player,
                resolvePageBounds(prizeService, category, page),
                currencyMode,
                medalService,
                ballService,
                prizeService,
                ticketService,
                messages,
                ballsPerMedal,
                initialMedalBalance,
                initialBallBalance
        );
    }

    private PrizeMenu(
            Plugin plugin,
            Player player,
            PageBounds bounds,
            CurrencyMode currencyMode,
            MedalService medalService,
            BallService ballService,
            PrizeService prizeService,
            TicketService ticketService,
            MessageService messages,
            int ballsPerMedal,
            long initialMedalBalance,
            long initialBallBalance
    ) {
        super(plugin, 54, messages.get(player, "menu.prize-title",
                Placeholder.unparsed("page", String.valueOf(bounds.page())),
                Placeholder.unparsed("max_page", String.valueOf(bounds.maxPage()))));
        this.player = player;
        this.medalService = medalService;
        this.ballService = ballService;
        this.prizeService = prizeService;
        this.ticketService = ticketService;
        this.messages = messages;
        this.ballsPerMedal = Math.max(1, ballsPerMedal);
        this.category = bounds.category();
        this.currencyMode = currencyMode != null ? currencyMode : CurrencyMode.MEDAL;
        this.page = bounds.page();
        render(initialMedalBalance, initialBallBalance);
    }

    public static void openAsync(
            Plugin plugin,
            Player player,
            int page,
            MedalService medalService,
            BallService ballService,
            PrizeService prizeService,
            TicketService ticketService,
            MessageService messages,
            int ballsPerMedal
    ) {
        openAsync(plugin, player, page, PrizeService.PrizeCategory.ALL, CurrencyMode.MEDAL,
                medalService, ballService, prizeService, ticketService, messages, ballsPerMedal);
    }

    public static void openAsync(
            Plugin plugin,
            Player player,
            int page,
            PrizeService.PrizeCategory category,
            CurrencyMode currencyMode,
            MedalService medalService,
            BallService ballService,
            PrizeService prizeService,
            TicketService ticketService,
            MessageService messages,
            int ballsPerMedal
    ) {
        UUID uuid = player.getUniqueId();
        CompletableFuture<Long> medalFuture = medalService.getBalanceAsync(uuid);
        CompletableFuture<Long> ballFuture = ballService.getBalanceAsync(uuid);
        medalFuture.thenCombine(ballFuture, BalanceSnapshot::new)
                .thenAccept(balances -> player.getScheduler().run(plugin, task -> {
                    if (!player.isOnline()) return;
                    PrizeMenu menu = new PrizeMenu(
                            plugin,
                            player,
                            page,
                            category,
                            currencyMode,
                            medalService,
                            ballService,
                            prizeService,
                            ticketService,
                            messages,
                            ballsPerMedal,
                            balances.medalBalance(),
                            balances.ballBalance()
                    );
                    player.openInventory(menu.getInventory());
                }, null))
                .exceptionally(ex -> {
                    plugin.getLogger().log(Level.WARNING, "Failed to load balances for prize menu for " + uuid, ex);
                    return null;
                });
    }

    private static PageBounds resolvePageBounds(PrizeService prizeService, @Nullable PrizeService.PrizeCategory category, int page) {
        PrizeService.PrizeCategory normalized = category != null ? category : PrizeService.PrizeCategory.ALL;
        int maxPage = calculateMaxPage(prizeService, normalized);
        int clampedPage = Math.max(1, Math.min(maxPage, page));
        return new PageBounds(normalized, clampedPage, maxPage);
    }

    private static int calculateMaxPage(PrizeService prizeService, @Nullable PrizeService.PrizeCategory category) {
        return calculateMaxPage(prizeService.getPrizeCount(category));
    }

    private static int calculateMaxPage(int itemCount) {
        return Math.max(1, (int) Math.ceil(itemCount / (double) ITEMS_PER_PAGE));
    }

    public int getPage() {
        return page;
    }

    public PrizeService.PrizeCategory getCategory() {
        return category;
    }

    public CurrencyMode getCurrencyMode() {
        return currencyMode;
    }

    public long getCachedMedalBalance() {
        return cachedMedalBalance;
    }

    public long getCachedBallBalance() {
        return cachedBallBalance;
    }

    public long getRequiredCost(int medalPrice) {
        if (medalPrice <= 0) return 0L;
        return currencyMode == CurrencyMode.BALL ? (long) medalPrice * ballsPerMedal : medalPrice;
    }

    public boolean isSwitchingPage() {
        return switchingPage;
    }

    public @Nullable PrizeService.PrizeEntry getPrizeAtSlot(int slot) {
        return slotPrizes.get(slot);
    }

    public void toggleCurrencyMode() {
        this.currencyMode = (this.currencyMode == CurrencyMode.MEDAL) ? CurrencyMode.BALL : CurrencyMode.MEDAL;
        render(cachedMedalBalance, cachedBallBalance);
        refreshAsync();
    }

    public void switchPage(int newPage) {
        int maxPage = calculateMaxPage(prizeService, category);
        int targetPage = Math.max(1, Math.min(maxPage, newPage));
        if (targetPage == this.page) return;
        this.switchingPage = true;
        PrizeMenu next = new PrizeMenu(plugin, player, targetPage, category, currencyMode,
                medalService, ballService, prizeService, ticketService, messages, ballsPerMedal,
                cachedMedalBalance, cachedBallBalance);
        player.openInventory(next.getInventory());
        next.refreshAsync();
    }

    public void switchCategory(PrizeService.PrizeCategory newCategory) {
        if (newCategory == this.category) return;
        this.switchingPage = true;
        PrizeMenu next = new PrizeMenu(plugin, player, 1, newCategory, currencyMode,
                medalService, ballService, prizeService, ticketService, messages, ballsPerMedal,
                cachedMedalBalance, cachedBallBalance);
        player.openInventory(next.getInventory());
        next.refreshAsync();
    }

    public void renderWithMedalBalance(long medalBalance) {
        render(medalBalance, cachedBallBalance);
    }

    public void renderWithBallBalance(long ballBalance) {
        render(cachedMedalBalance, ballBalance);
    }

    public void refreshAsync() {
        long expectedGen = this.renderGeneration;
        UUID uuid = player.getUniqueId();
        CompletableFuture<Long> medalFuture = medalService.getBalanceAsync(uuid);
        CompletableFuture<Long> ballFuture = ballService.getBalanceAsync(uuid);
        medalFuture.thenCombine(ballFuture, BalanceSnapshot::new)
                .thenAccept(balances -> player.getScheduler().run(plugin, task -> {
                    if (!player.isOnline()) return;
                    if (player.getOpenInventory().getTopInventory().getHolder(false) != this) return;
                    if (this.renderGeneration != expectedGen) return;
                    if (balances.medalBalance() == this.cachedMedalBalance
                            && balances.ballBalance() == this.cachedBallBalance) {
                        return;
                    }
                    render(balances.medalBalance(), balances.ballBalance());
                }, null))
                .exceptionally(ex -> {
                    plugin.getLogger().log(Level.WARNING, "Failed to refresh prize menu balances for " + uuid, ex);
                    return null;
                });
    }

    public void render(long medalBalance, long ballBalance) {
        this.cachedMedalBalance = medalBalance;
        this.cachedBallBalance = ballBalance;
        this.renderGeneration++;

        Inventory inv = getInventory();
        inv.clear();
        slotPrizes.clear();

        long activeBalance = currencyMode == CurrencyMode.BALL ? ballBalance : medalBalance;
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
                prizeService.getPrizeCount(PrizeService.PrizeCategory.ALL)
        ));
        inv.setItem(1, createTabItem(
                Material.GOLD_NUGGET,
                messages.getRaw(player, "menu.prize-tab-special"),
                "TAB_SPECIAL",
                category == PrizeService.PrizeCategory.SPECIAL,
                prizeService.getPrizeCount(PrizeService.PrizeCategory.SPECIAL)
        ));
        inv.setItem(2, createTabItem(
                Material.NETHER_STAR,
                messages.getRaw(player, "menu.prize-tab-custom"),
                "TAB_CUSTOM",
                category == PrizeService.PrizeCategory.CUSTOM,
                prizeService.getPrizeCount(PrizeService.PrizeCategory.CUSTOM)
        ));

        // Slot 3: Payment currency toggle (Saved Medals <-> Saved Balls)
        inv.setItem(3, createCurrencyToggleButton());

        // Slot 4: Balance summary panel
        inv.setItem(4, createBalancePanel(medalBalance, ballBalance, ticketScan));

        // Slot 6: Deposit all valid tickets button (routes medal/ball receipts automatically)
        inv.setItem(6, createDepositTicketsButton(medalBalance, ballBalance, ticketScan));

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
        int maxPage = calculateMaxPage(prizes.size());
        int start = (page - 1) * ITEMS_PER_PAGE;
        int end = Math.min(prizes.size(), start + ITEMS_PER_PAGE);

        for (int idx = start; idx < end; idx++) {
            PrizeService.PrizeEntry entry = prizes.get(idx);
            int slot = 9 + (idx - start);
            slotPrizes.put(slot, entry);
            inv.setItem(slot, decorateForMenu(entry, activeBalance));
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

    private ItemStack createCurrencyToggleButton() {
        boolean isBall = currencyMode == CurrencyMode.BALL;
        Component title = messages.get(player, isBall ? "menu.prize-currency-ball-name" : "menu.prize-currency-medal-name");
        List<Component> lore = messages.getList(player, isBall ? "menu.prize-currency-ball-lore" : "menu.prize-currency-medal-lore",
                Placeholder.unparsed("rate", String.valueOf(ballsPerMedal)));
        return createActionItem(isBall ? Material.SNOWBALL : Material.SUNFLOWER, title, lore, "TOGGLE_CURRENCY", true);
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

    private ItemStack createBalancePanel(long medalBalance, long ballBalance, TicketScan scan) {
        Component title = messages.get(player, "menu.prize-balance-name");
        List<Component> lore = new ArrayList<>();
        lore.add(messages.get(player, "menu.prize-balance-amount",
                Placeholder.unparsed("balance", String.format("%,d", medalBalance))));
        lore.add(messages.get(player, "menu.prize-balance-balls-amount",
                Placeholder.unparsed("balance", String.format("%,d", ballBalance))));
        lore.add(messages.get(player,
                scan.totalMedals() > 0 ? "menu.prize-balance-tickets" : "menu.prize-balance-tickets-empty",
                Placeholder.unparsed("stacks", String.valueOf(scan.medalStacks())),
                Placeholder.unparsed("coins", String.format("%,d", scan.totalMedals()))));
        lore.add(messages.get(player,
                scan.totalBalls() > 0 ? "menu.prize-balance-ball-tickets" : "menu.prize-balance-ball-tickets-empty",
                Placeholder.unparsed("stacks", String.valueOf(scan.ballStacks())),
                Placeholder.unparsed("coins", String.format("%,d", scan.totalBalls()))));
        return createActionItem(Material.GOLD_INGOT, title, lore, "NONE", medalBalance > 0 || ballBalance > 0);
    }

    private ItemStack createDepositTicketsButton(long medalBalance, long ballBalance, TicketScan scan) {
        boolean hasTickets = scan.totalMedals() > 0 || scan.totalBalls() > 0;
        Component title = hasTickets
                ? messages.get(player, "menu.prize-deposit-all-any-name",
                        Placeholder.unparsed("medals", String.format("%,d", scan.totalMedals())),
                        Placeholder.unparsed("balls", String.format("%,d", scan.totalBalls())))
                : messages.get(player, "menu.prize-deposit-empty-name");
        List<Component> lore = new ArrayList<>(messages.getList(
                player,
                hasTickets ? "menu.prize-deposit-all-lore" : "menu.prize-deposit-empty-lore"
        ));
        lore.add(messages.get(player, "menu.prize-deposit-balance",
                Placeholder.unparsed("balance", String.format("%,d", medalBalance))));
        lore.add(messages.get(player, "menu.prize-deposit-ball-balance",
                Placeholder.unparsed("balance", String.format("%,d", ballBalance))));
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

    private ItemStack decorateForMenu(PrizeService.PrizeEntry entry, long activeBalance) {
        ItemStack item = entry.cleanItem().clone();
        long price = getRequiredCost(entry.price());
        boolean affordable = activeBalance >= price;
        int maxBulk = price > 0 ? (int) Math.min(10L, activeBalance / price) : 1;
        boolean isBall = currencyMode == CurrencyMode.BALL;

        ItemMeta meta = item.getItemMeta();
        List<Component> lore = new ArrayList<>();
        lore.add(messages.get(player, isBall ? "menu.prize-item-price-ball" : "menu.prize-item-price",
                Placeholder.unparsed("price", String.format("%,d", price))));
        lore.add(messages.get(player, isBall ? "menu.prize-item-balance-ball" : "menu.prize-item-balance",
                Placeholder.unparsed("balance", String.format("%,d", activeBalance))));
        if (affordable) {
            lore.add(messages.get(player, "menu.prize-buy-one"));
            if (maxBulk >= 2) {
                lore.add(messages.get(player, "menu.prize-buy-bulk",
                        Placeholder.unparsed("count", String.valueOf(maxBulk))));
            }
        } else {
            long shortage = price - activeBalance;
            lore.add(messages.get(player, isBall ? "menu.prize-shortage-ball" : "menu.prize-shortage",
                    Placeholder.unparsed("shortage", String.format("%,d", shortage))));
        }

        if (meta.hasLore() && meta.lore() != null && !meta.lore().isEmpty()) {
            lore.add(Component.empty());
            lore.addAll(meta.lore());
        }
        meta.lore(lore);
        meta.getPersistentDataContainer().set(prizeService.priceKey, PersistentDataType.INTEGER, entry.price());
        meta.getPersistentDataContainer().set(prizeService.actionKey, PersistentDataType.STRING, "PURCHASE");
        item.setItemMeta(meta);
        return item;
    }

    private TicketScan scanPlayerTickets() {
        int medalStacks = 0;
        long totalMedals = 0L;
        int ballStacks = 0;
        long totalBalls = 0L;
        for (ItemStack item : player.getInventory().getStorageContents()) {
            if (item == null || item.getType().isAir()) continue;
            TicketService.TicketParseResult parsed = ticketService.parseTicket(item);
            if (parsed != null && parsed.valid() && parsed.coins() > 0) {
                int amt = Math.max(1, item.getAmount());
                long add = parsed.coins() > Long.MAX_VALUE / amt ? Long.MAX_VALUE : parsed.coins() * amt;
                if (parsed.currency() == TicketService.TicketCurrency.BALL) {
                    ballStacks += amt;
                    totalBalls = (totalBalls > Long.MAX_VALUE - add) ? Long.MAX_VALUE : totalBalls + add;
                } else {
                    medalStacks += amt;
                    totalMedals = (totalMedals > Long.MAX_VALUE - add) ? Long.MAX_VALUE : totalMedals + add;
                }
            }
        }
        return new TicketScan(medalStacks, totalMedals, ballStacks, totalBalls);
    }

    private record PageBounds(PrizeService.PrizeCategory category, int page, int maxPage) {}

    private record BalanceSnapshot(long medalBalance, long ballBalance) {}

    private record TicketScan(int medalStacks, long totalMedals, int ballStacks, long totalBalls) {}
}
