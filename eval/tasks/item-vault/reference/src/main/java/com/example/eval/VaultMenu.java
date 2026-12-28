package com.example.eval;

import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;

import java.util.UUID;

/** The one live inventory of a vault. Everyone who looks at the vault gets this instance. */
final class VaultMenu implements InventoryHolder {

    static final int SIZE = 27;

    private final UUID id;
    private final Inventory inventory;

    VaultMenu(UUID id, ItemStack[] contents) {
        if (contents.length > SIZE) {
            // never cut off stored items
            throw new IllegalArgumentException("Vault " + id + " has " + contents.length + " stored slots");
        }
        this.id = id;
        this.inventory = Bukkit.createInventory(this, SIZE, Component.text("Vault"));
        for (int slot = 0; slot < contents.length; slot++) {
            inventory.setItem(slot, contents[slot]);
        }
    }

    UUID id() {
        return id;
    }

    @Override
    public Inventory getInventory() {
        return inventory;
    }
}
