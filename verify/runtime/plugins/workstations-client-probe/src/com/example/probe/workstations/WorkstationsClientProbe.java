package com.example.probe.workstations;

import com.example.probe.player.ClientProbe;
import com.example.workstations.PortableAnvil;
import com.example.workstations.StockedShop;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.Repairable;

import java.util.Arrays;
import java.util.List;
import java.util.Objects;

/** The anvil and shop of paper-menu-type-gui in the hands of a real client (verify/client, scenario workstations). */
public final class WorkstationsClientProbe extends ClientProbe {

    private static final int LEVELS = 100;
    /** Far above the 40 levels at which a vanilla anvil gives no result. */
    private static final int REPAIR_COST = 60;
    /** The highest price for which the client does not show "Too Expensive!". */
    private static final int SHOWN_AS_PRICE = 39;
    private static final int STOCK = 2;
    private static final int EMERALDS = 10;

    private final PortableAnvil fullPrice = new PortableAnvil(LEVELS, LEVELS);
    private final PortableAnvil capped = new PortableAnvil(LEVELS, SHOWN_AS_PRICE);
    private StockedShop shop;

    @Override
    protected void prepare() {
        shop = new StockedShop(this, Component.text("Bakery"),
                List.of(new StockedShop.Offer(ItemStack.of(Material.EMERALD), ItemStack.of(Material.BREAD, 4), STOCK)));
        getServer().getPluginManager().registerEvents(fullPrice, this);
        getServer().getPluginManager().registerEvents(capped, this);
        getServer().getPluginManager().registerEvents(shop, this);
    }

    @Override
    protected void open(Player player, String page) {
        switch (page) {
            case "anvil" -> openAnvil(player, fullPrice);
            case "anvil-capped" -> {
                judgeAnvil(player, "Excalibur", REPAIR_COST + 1);
                openAnvil(player, capped);
            }
            case "shop" -> {
                judgeAnvil(player, "Durendal", SHOWN_AS_PRICE);
                player.getInventory().clear();
                player.getInventory().setItem(0, ItemStack.of(Material.EMERALD, EMERALDS));
                shop.open(player);
            }
            case "restock" -> {
                check("the shop has nothing left after one shift-click", shop.remaining(0) == 0);
                shop.restock();
            }
            default -> throw new IllegalArgumentException("Unknown page: " + page);
        }
    }

    private static void openAnvil(Player player, PortableAnvil anvil) {
        player.getInventory().clear();
        player.setLevel(LEVELS);
        ItemStack sword = ItemStack.of(Material.DIAMOND_SWORD);
        sword.editMeta(Repairable.class, meta -> meta.setRepairCost(REPAIR_COST));
        player.getInventory().setItem(0, sword);
        anvil.open(player);
    }

    private void judgeAnvil(Player player, String name, int price) {
        List<ItemStack> items = items(player);
        log("after the anvil: level " + player.getLevel() + ", inventory " + items);
        check("the player got " + name, items.size() == 1 && name(items.getFirst()).equals(name));
        check("the player paid " + price + " levels", player.getLevel() == LEVELS - price);
    }

    @Override
    protected void judge(Player player) {
        log("after the shop: " + items(player) + ", stock " + shop.remaining(0));
        check("the player got exactly the stock and paid for it", count(player, Material.BREAD) == 4 * STOCK
                && count(player, Material.EMERALD) == EMERALDS - STOCK);
        check("the shop is full after the restock", shop.remaining(0) == STOCK);
    }

    private static List<ItemStack> items(Player player) {
        return Arrays.stream(player.getInventory().getContents()).filter(Objects::nonNull).toList();
    }

    private static int count(Player player, Material material) {
        return items(player).stream().filter(item -> item.getType() == material).mapToInt(ItemStack::getAmount).sum();
    }

    private static String name(ItemStack item) {
        ItemMeta meta = item.getItemMeta();
        return meta.hasCustomName() ? PlainTextComponentSerializer.plainText().serialize(Objects.requireNonNull(meta.customName())) : "";
    }
}
