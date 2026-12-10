package net.sabafly.slotmachine.application;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.Nullable;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.UUID;

public class TicketService {
    private static final long TICKET_VALIDITY_MS = 3L * 60 * 60 * 1000;

    private final NamespacedKey typeKey;
    private final NamespacedKey coinKey;
    private final NamespacedKey dateKey;
    private final NamespacedKey unixTimeKey;
    private final NamespacedKey ticketIdKey;

    public TicketService(Plugin plugin) {
        this.typeKey = new NamespacedKey(plugin, "type");
        this.coinKey = new NamespacedKey(plugin, "coin");
        this.dateKey = new NamespacedKey(plugin, "date");
        this.unixTimeKey = new NamespacedKey(plugin, "unixtime");
        this.ticketIdKey = new NamespacedKey(plugin, "ticket_id");
    }

    public ItemStack createTicket(long coins) {
        ItemStack item = new ItemStack(Material.PAPER);
        ItemMeta meta = item.getItemMeta();
        String today = LocalDate.now().format(DateTimeFormatter.ISO_DATE);
        meta.displayName(MiniMessage.miniMessage().deserialize("<gold>引き換え用レシート</gold>"));
        meta.lore(List.of(
                MiniMessage.miniMessage().deserialize("<gray>" + today + "</gray>"),
                MiniMessage.miniMessage().deserialize("<gray>メダル <white><bold>" + coins + "</bold></white>枚</gray>"),
                Component.empty(),
                MiniMessage.miniMessage().deserialize("<gray>景品交換所で利用できます</gray>"),
                MiniMessage.miniMessage().deserialize("<gray>当日または発行から3時間有効</gray>")
        ));
        PersistentDataContainer pdc = meta.getPersistentDataContainer();
        pdc.set(typeKey, PersistentDataType.STRING, "TICKET");
        pdc.set(coinKey, PersistentDataType.LONG, coins);
        pdc.set(dateKey, PersistentDataType.STRING, today);
        pdc.set(unixTimeKey, PersistentDataType.LONG, System.currentTimeMillis());
        pdc.set(ticketIdKey, PersistentDataType.STRING, UUID.randomUUID().toString());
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

        String date = pdc.get(dateKey, PersistentDataType.STRING);
        Long issuedAtMs = pdc.get(unixTimeKey, PersistentDataType.LONG);
        String today = LocalDate.now().format(DateTimeFormatter.ISO_DATE);

        boolean validDate = today.equals(date);
        boolean validGrace = issuedAtMs != null && (System.currentTimeMillis() - issuedAtMs) <= TICKET_VALIDITY_MS;
        if (!validDate && !validGrace) {
            return new TicketParseResult(coins, false);
        }
        return new TicketParseResult(coins, true);
    }

    public record TicketParseResult(long coins, boolean valid) {}
}
