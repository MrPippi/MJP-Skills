package com.example.probe.shop;

import com.example.probe.player.ClientProbe;
import com.example.shop.ShopPlugin;
import com.example.shop.gui.PagedListMenu;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * The paged shop menu of paper-chest-gui in the hands of a real client (verify/client, scenario shop-menu). The client
 * left-clicks, shift-clicks, presses 1 and F over the first entry, turns the page and closes the menu.
 */
public final class ShopClientProbe extends ClientProbe {

    private static final int PAGE = 45;
    /** The ways to take an item that the client tries, see Slots#tryToTake in verify/client. */
    private static final List<ClickType> WAYS_TO_TAKE =
            List.of(ClickType.LEFT, ClickType.SHIFT_LEFT, ClickType.NUMBER_KEY, ClickType.SWAP_OFFHAND);

    private final List<Material> picked = new ArrayList<>();
    private PagedListMenu<Material> menu;

    @Override
    protected void open(Player player, String page) {
        ShopPlugin shop = (ShopPlugin) getServer().getPluginManager().getPlugin("ShopGui");
        List<Material> entries = new ArrayList<>(Collections.nCopies(PAGE, Material.DIAMOND));
        entries.addAll(Collections.nCopies(PAGE, Material.EMERALD));
        menu = new PagedListMenu<>(shop.icons(), entries, ItemStack::of, (who, material) -> picked.add(material));
        player.getInventory().clear();
        player.getInventory().setItem(0, ItemStack.of(Material.DIRT, 5));
        player.openInventory(menu.getInventory());
    }

    @Override
    protected void judge(Player player) {
        List<ItemStack> items = Arrays.stream(player.getInventory().getContents()).filter(Objects::nonNull).toList();
        log("clicks " + clickTypes + ", picked " + picked + ", inventory " + items);
        check("the client tried every way to take an item", clickTypes.stream().limit(WAYS_TO_TAKE.size()).toList().equals(WAYS_TO_TAKE));
        check("every click on an entry reached the menu", picked.equals(Collections.nCopies(WAYS_TO_TAKE.size(), Material.DIAMOND)));
        check("the client turned the page", first() == Material.EMERALD);
        check("the client closed the menu", player.getOpenInventory().getTopInventory().getHolder() != menu);
        check("nothing was taken out of the menu", items.equals(List.of(ItemStack.of(Material.DIRT, 5))));
    }

    private Material first() {
        ItemStack item = menu.getInventory().getItem(0);
        return item == null ? Material.AIR : item.getType();
    }
}
