// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 ikafly144
package net.sabafly.slotmachine.menu;

import net.kyori.adventure.text.Component;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.NotNull;

public abstract class BaseMenu implements InventoryHolder {
    protected final Plugin plugin;
    private final Inventory inventory;

    protected BaseMenu(Plugin plugin, int size, Component title) {
        this.plugin = plugin;
        this.inventory = plugin.getServer().createInventory(this, size, title);
    }

    @Override
    public @NotNull Inventory getInventory() {
        return inventory;
    }
}
