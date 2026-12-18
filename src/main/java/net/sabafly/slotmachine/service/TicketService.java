// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 ikafly144
package net.sabafly.slotmachine.service;

import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.sabafly.slotmachine.config.MessageService;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.Nullable;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.UUID;

public class TicketService {
    public enum TicketCurrency {
        MEDAL,
        BALL
    }

    private static final long TICKET_VALIDITY_MS = 3L * 60 * 60 * 1000;

    private final NamespacedKey typeKey;
    private final NamespacedKey coinKey;
    private final NamespacedKey dateKey;
    private final NamespacedKey unixTimeKey;
    private final NamespacedKey ticketIdKey;
    private final NamespacedKey currencyKey;
    private final MessageService messages;

    public TicketService(Plugin plugin, MessageService messages) {
        this.typeKey = new NamespacedKey(plugin, "type");
        this.coinKey = new NamespacedKey(plugin, "coin");
        this.dateKey = new NamespacedKey(plugin, "date");
        this.unixTimeKey = new NamespacedKey(plugin, "unixtime");
        this.ticketIdKey = new NamespacedKey(plugin, "ticket_id");
        this.currencyKey = new NamespacedKey(plugin, "currency");
        this.messages = messages;
    }

    public ItemStack createTicket(Player player, long coins) {
        return createTicket(player, coins, TicketCurrency.MEDAL);
    }

    public ItemStack createTicket(Player player, long coins, TicketCurrency currency) {
        TicketCurrency effectiveCurrency = currency != null ? currency : TicketCurrency.MEDAL;
        ItemStack item = new ItemStack(Material.PAPER);
        ItemMeta meta = item.getItemMeta();
        String today = LocalDate.now().format(DateTimeFormatter.ISO_DATE);
        boolean isBall = effectiveCurrency == TicketCurrency.BALL;
        meta.displayName(messages.get(player, isBall ? "item.ball-ticket-name" : "item.ticket-name"));
        meta.lore(messages.getList(player, isBall ? "item.ball-ticket-lore" : "item.ticket-lore",
                Placeholder.unparsed("date", today),
                Placeholder.unparsed("coins", String.valueOf(coins)),
                Placeholder.component("player", player.displayName())));
        PersistentDataContainer pdc = meta.getPersistentDataContainer();
        pdc.set(typeKey, PersistentDataType.STRING, "TICKET");
        pdc.set(coinKey, PersistentDataType.LONG, coins);
        pdc.set(dateKey, PersistentDataType.STRING, today);
        pdc.set(unixTimeKey, PersistentDataType.LONG, System.currentTimeMillis());
        pdc.set(ticketIdKey, PersistentDataType.STRING, UUID.randomUUID().toString());
        pdc.set(currencyKey, PersistentDataType.STRING, effectiveCurrency.name());
        item.setItemMeta(meta);
        return item;
    }

    public @Nullable TicketParseResult parseTicket(@Nullable ItemStack item) {
        if (item == null || !item.hasItemMeta()) return null;
        PersistentDataContainer pdc = item.getItemMeta().getPersistentDataContainer();
        String type = pdc.get(typeKey, PersistentDataType.STRING);
        if (!"TICKET".equals(type)) return null;

        Long coins = pdc.get(coinKey, PersistentDataType.LONG);
        if (coins == null || coins <= 0) return null;

        String rawCurrency = pdc.get(currencyKey, PersistentDataType.STRING);
        TicketCurrency currency = "BALL".equalsIgnoreCase(rawCurrency)
                ? TicketCurrency.BALL
                : TicketCurrency.MEDAL;

        String date = pdc.get(dateKey, PersistentDataType.STRING);
        Long issuedAtMs = pdc.get(unixTimeKey, PersistentDataType.LONG);
        String today = LocalDate.now().format(DateTimeFormatter.ISO_DATE);

        boolean validDate = today.equals(date);
        boolean validGrace = issuedAtMs != null && (System.currentTimeMillis() - issuedAtMs) <= TICKET_VALIDITY_MS;
        if (!validDate && !validGrace) {
            return new TicketParseResult(coins, false, currency);
        }
        return new TicketParseResult(coins, true, currency);
    }

    public record TicketParseResult(long coins, boolean valid, TicketCurrency currency) {
        public TicketParseResult(long coins, boolean valid) {
            this(coins, valid, TicketCurrency.MEDAL);
        }
    }
}
