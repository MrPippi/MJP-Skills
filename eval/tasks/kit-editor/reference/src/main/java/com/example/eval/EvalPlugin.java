package com.example.eval;

import org.bukkit.Material;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public class EvalPlugin extends JavaPlugin {

    /** Size of PlayerInventory#getContents(): 36 storage, 4 armor, 1 off hand. */
    private static final int SIZE = 41;
    private static final int OFF_HAND = 40;

    private InventoryLoan loans;
    private ItemStack[] defaultKit;
    private final Map<UUID, ItemStack[]> kits = new HashMap<>();
    private File kitFile;

    @Override
    public void onEnable() {
        defaultKit = new ItemStack[SIZE];
        defaultKit[0] = new ItemStack(Material.DIAMOND_SWORD);
        defaultKit[1] = new ItemStack(Material.GOLDEN_APPLE, 16);
        defaultKit[OFF_HAND] = new ItemStack(Material.SHIELD);

        getDataFolder().mkdirs();
        kitFile = new File(getDataFolder(), "kits.yml");
        loadKits();

        loans = new InventoryLoan(this);
        getServer().getPluginManager().registerEvents(loans, this);
        getServer().getPluginManager().registerEvents(new LoanGuard(loans), this);
        loans.endAll(getServer());
    }

    @Override
    public void onDisable() {
        if (loans != null) {
            loans.endAll(getServer());
        }
    }

    public void startEditing(Player player) {
        loans.begin(player, getKit(player.getUniqueId()));
    }

    public void stopEditing(Player player, boolean save) {
        if (!loans.isActive(player)) {
            return;
        }
        if (save) {
            ItemStack[] arranged = arrange(loans.borrowedItems(player), defaultKit);
            kits.put(player.getUniqueId(), arranged);
            saveKits();
        }
        loans.end(player);
    }

    public ItemStack[] getKit(UUID playerId) {
        return copy(kits.getOrDefault(playerId, defaultKit));
    }

    /** Only the items of {@code allowed}, placed where the player put them; missing items are added back. */
    static ItemStack[] arrange(ItemStack[] held, ItemStack[] allowed) {
        ItemStack[] result = new ItemStack[SIZE];
        for (ItemStack template : allowed) {
            if (template == null || template.isEmpty()) {
                continue;
            }
            int left = template.getAmount();
            for (int slot = 0; slot < held.length && slot < SIZE && left > 0; slot++) {
                if (held[slot] != null && result[slot] == null && held[slot].isSimilar(template)) {
                    int amount = Math.min(left, held[slot].getAmount());
                    result[slot] = template.asQuantity(amount);
                    left -= amount;
                }
            }
            for (int slot = 0; slot < 36 && left > 0; slot++) {
                if (result[slot] == null && (slot >= held.length || held[slot] == null || !isAllowed(held[slot], allowed))) {
                    result[slot] = template.asQuantity(left);
                    left = 0;
                }
            }
        }
        return result;
    }

    private static boolean isAllowed(ItemStack item, ItemStack[] allowed) {
        for (ItemStack other : allowed) {
            if (other != null && item.isSimilar(other)) {
                return true;
            }
        }
        return false;
    }

    private static ItemStack[] copy(ItemStack[] items) {
        ItemStack[] copy = new ItemStack[items.length];
        for (int i = 0; i < items.length; i++) {
            copy[i] = items[i] == null ? null : items[i].clone();
        }
        return copy;
    }

    private void loadKits() {
        if (!kitFile.exists()) {
            return;
        }
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(kitFile);
        for (String key : yaml.getKeys(false)) {
            try {
                UUID id = UUID.fromString(key);
                String data = yaml.getString(key);
                if (data == null) {
                    continue;
                }
                ItemStack[] items = ItemStack.deserializeItemsFromBytes(Base64.getDecoder().decode(data));
                kits.put(id, arrange(items, defaultKit));   // never trust the file: only default items survive
            } catch (RuntimeException e) {
                getLogger().warning("Ignoring unreadable kit " + key + ": " + e.getMessage());
            }
        }
    }

    private void saveKits() {
        YamlConfiguration yaml = new YamlConfiguration();
        for (Map.Entry<UUID, ItemStack[]> entry : kits.entrySet()) {
            yaml.set(entry.getKey().toString(),
                    Base64.getEncoder().encodeToString(ItemStack.serializeItemsAsBytes(entry.getValue())));
        }
        try {
            yaml.save(kitFile);
        } catch (IOException e) {
            getLogger().severe("Could not save kits: " + e.getMessage());
        }
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("Players only.");
            return true;
        }
        String sub = args.length > 0 ? args[0].toLowerCase() : "";
        switch (sub) {
            case "edit" -> startEditing(player);
            case "save" -> stopEditing(player, true);
            case "cancel" -> stopEditing(player, false);
            default -> player.sendMessage("Usage: /kit <edit|save|cancel>");
        }
        return true;
    }
}
