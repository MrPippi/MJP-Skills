package com.example.eval;

import org.bukkit.NamespacedKey;
import org.bukkit.Server;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.CraftingInventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

/** Real items wait in the player's own PDC, saved in the same file as the inventory. Main thread only. */
public final class InventoryLoan implements Listener {

    private final NamespacedKey realItems;

    public InventoryLoan(Plugin plugin) {
        this.realItems = new NamespacedKey(plugin, "real_items");
    }

    public boolean isActive(Player player) {
        return player.getPersistentDataContainer().has(realItems, PersistentDataType.BYTE_ARRAY);
    }

    public boolean begin(Player player, ItemStack[] borrowed) {
        if (isActive(player) || player.isDead()) {
            return false;
        }
        player.closeInventory();
        byte[] real = ItemStack.serializeItemsAsBytes(player.getInventory().getContents());
        player.getPersistentDataContainer().set(realItems, PersistentDataType.BYTE_ARRAY, real);
        player.getInventory().setContents(borrowed);
        return true;
    }

    public ItemStack[] borrowedItems(Player player) {
        player.closeInventory();
        return player.getInventory().getContents();
    }

    public void end(Player player) {
        ItemStack[] real = take(player);
        if (real == null) {
            return;
        }
        clearLooseItems(player);
        player.getInventory().setContents(real);
    }

    public void endAll(Server server) {
        server.getOnlinePlayers().forEach(this::end);
    }

    private ItemStack[] take(Player player) {
        byte[] real = player.getPersistentDataContainer().get(realItems, PersistentDataType.BYTE_ARRAY);
        if (real == null) {
            return null;
        }
        ItemStack[] items = ItemStack.deserializeItemsFromBytes(real);
        player.getPersistentDataContainer().remove(realItems);
        return items;
    }

    private static void clearLooseItems(Player player) {
        player.setItemOnCursor(null);
        if (player.getOpenInventory().getTopInventory() instanceof CraftingInventory grid) {
            grid.clear();
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onJoin(PlayerJoinEvent event) {
        end(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onQuit(PlayerQuitEvent event) {
        end(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onDeath(PlayerDeathEvent event) {
        ItemStack[] real = take(event.getPlayer());
        if (real == null) {
            return;
        }
        clearLooseItems(event.getPlayer());
        event.getPlayer().getInventory().setContents(real);
        event.getDrops().clear();
        if (!event.getKeepInventory()) {
            for (ItemStack item : real) {
                if (item != null && !item.isEmpty()) {
                    event.getDrops().add(item);
                }
            }
        }
    }
}
