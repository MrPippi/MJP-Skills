package com.example.eval;

import com.example.eval.store.ItemCodec;
import com.example.eval.store.ItemDataException;
import com.example.eval.store.StoredItems;
import com.example.eval.store.VaultSaver;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.entity.HumanEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;

import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.logging.Level;

/** Opens vaults and saves them. Main thread only; reading and writing happen in {@link VaultSaver}. */
public final class VaultService implements Listener {

    private final Plugin plugin;
    private final VaultSaver saver;
    /** Vaults somebody is looking at. */
    private final Map<UUID, VaultMenu> open = new HashMap<>();
    /** Vaults being loaded, with the players waiting for them. */
    private final Map<UUID, Set<UUID>> loading = new HashMap<>();
    private boolean closed;

    VaultService(Plugin plugin, VaultSaver saver) {
        this.plugin = plugin;
        this.saver = saver;
    }

    void open(Player viewer, UUID owner) {
        if (closed) {
            return;
        }
        VaultMenu menu = open.get(owner);
        if (menu != null) {
            show(viewer, menu); // shared instance: two copies would duplicate items
            return;
        }
        Set<UUID> waiting = loading.get(owner);
        if (waiting != null) {
            waiting.add(viewer.getUniqueId());
            return;
        }
        loading.put(owner, new LinkedHashSet<>(List.of(viewer.getUniqueId())));
        saver.load(owner).whenComplete((stored, error) -> {
            if (plugin.isEnabled()) {
                Bukkit.getScheduler().runTask(plugin, () -> loaded(owner, stored, error));
            }
        });
    }

    private void loaded(UUID owner, Optional<StoredItems> stored, Throwable error) {
        Set<UUID> waiting = loading.remove(owner);
        if (closed || waiting == null) {
            return;
        }
        List<Player> viewers = waiting.stream().map(Bukkit::getPlayer).filter(Objects::nonNull).toList();
        if (viewers.isEmpty()) {
            return;
        }
        try {
            if (error != null) {
                throw new ItemDataException("Failed to load", error);
            }
            ItemStack[] contents = stored.isPresent() ? ItemCodec.decode(stored.get()) : new ItemStack[0];
            VaultMenu menu = new VaultMenu(owner, contents);
            viewers.forEach(viewer -> show(viewer, menu));
        } catch (ItemDataException | IllegalArgumentException e) {
            // Never open an empty vault instead: closing it would overwrite the stored items
            plugin.getLogger().log(Level.SEVERE, "Vault " + owner + " stays closed, its data is untouched", e);
            viewers.forEach(viewer -> viewer.sendMessage(
                    Component.text("This vault cannot be opened. Please tell an admin.", NamedTextColor.RED)));
        }
    }

    private void show(Player viewer, VaultMenu menu) {
        if (!viewer.isOnline() || viewer.isDead()) {
            return;
        }
        if (viewer.getOpenInventory().getTopInventory().getHolder(false) == menu) {
            return; // opening it again would close it first
        }
        // Registered before opening, every time: an open cancelled for one viewer must not leave the next one untracked
        open.put(menu.id(), menu);
        viewer.openInventory(menu.getInventory());
        if (menu.getInventory().getViewers().isEmpty()) {
            open.remove(menu.id(), menu); // InventoryOpenEvent was cancelled
        }
    }

    // MONITOR: save after other plugins are done with the inventory
    @EventHandler(priority = EventPriority.MONITOR)
    public void onClose(InventoryCloseEvent event) {
        if (!(event.getInventory().getHolder(false) instanceof VaultMenu menu) || open.get(menu.id()) != menu) {
            return;
        }
        HumanEntity viewer = event.getPlayer();
        save(menu);
        // the closing player is still in the list during this event
        if (menu.getInventory().getViewers().stream().allMatch(other -> other.equals(viewer))) {
            open.remove(menu.id());
        }
        // next tick: the item on the cursor is returned to the player only after this event
        Bukkit.getScheduler().runTask(plugin, () -> savePlayer(viewer));
    }

    /** Autosave for vaults that stay open, and retry of failed writes. */
    void saveOpen() {
        for (VaultMenu menu : open.values()) {
            save(menu);
            menu.getInventory().getViewers().forEach(VaultService::savePlayer);
        }
        saver.retryFailed();
    }

    /** Call from onDisable. The plugin gets no InventoryCloseEvent any more at that point, so everything is saved here. */
    void close(long timeoutSeconds) {
        closed = true;
        for (VaultMenu menu : List.copyOf(open.values())) {
            try {
                List<HumanEntity> viewers = List.copyOf(menu.getInventory().getViewers());
                save(menu);
                open.remove(menu.id());
                viewers.forEach(HumanEntity::closeInventory);
            } catch (RuntimeException e) {
                plugin.getLogger().log(Level.SEVERE, "Failed to close vault " + menu.id(), e);
            }
        }
        saver.close(timeoutSeconds);
    }

    private void save(VaultMenu menu) {
        saver.save(menu.id(), ItemCodec.encode(menu.getInventory().getContents()));
    }

    /**
     * Writes the player file right after the vault. Otherwise a crash restores an older inventory next to a newer vault:
     * an item put into the vault would exist twice, an item taken out would be gone.
     */
    private static void savePlayer(HumanEntity viewer) {
        if (viewer instanceof Player player && player.isOnline()) {
            player.saveData();
        }
    }
}
