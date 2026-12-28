package com.example.probe.shop;

import com.example.probe.Probe;
import com.example.shop.ShopPlugin;
import com.example.shop.gui.PagedListMenu;
import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * The paged shop menu of paper-chest-gui in the hands of a real client (verify/client, scenario shop-menu). The client
 * left-clicks, shift-clicks, presses 1 and F over the first entry, turns the page, closes the menu and says "done".
 */
public final class ShopClientProbe extends Probe implements Listener {

    private static final int PAGE = 45;
    private static final int CLICKS_ON_ENTRY = 4;
    /** Starting the game takes a while, the first time also downloading it; the runner stops waiting later than this. */
    private static final long JOIN_TIMEOUT = 4 * 60 * 20L;

    private final List<Material> picked = new ArrayList<>();
    private PagedListMenu<Material> menu;

    @Override
    protected void start() {
        getServer().getPluginManager().registerEvents(this, this);
        later(JOIN_TIMEOUT, () -> {
            check("a client joined and finished in time", false);
            finish();
        });
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        later(20L, () -> open(event.getPlayer()));
    }

    private void open(Player player) {
        ShopPlugin shop = (ShopPlugin) getServer().getPluginManager().getPlugin("ShopGui");
        List<Material> entries = new ArrayList<>(Collections.nCopies(PAGE, Material.DIAMOND));
        entries.addAll(Collections.nCopies(PAGE, Material.EMERALD));
        menu = new PagedListMenu<>(shop.icons(), entries, ItemStack::of, (who, material) -> picked.add(material));
        player.getInventory().clear();
        player.getInventory().setItem(0, ItemStack.of(Material.DIRT, 5));
        player.openInventory(menu.getInventory());
        log("menu opened for " + player.getName());
    }

    @EventHandler
    public void onChat(AsyncChatEvent event) {
        if (PlainTextComponentSerializer.plainText().serialize(event.message()).equals("done")) {
            later(1L, () -> judge(event.getPlayer()));
        }
    }

    private void judge(Player player) {
        ItemStack[] items = player.getInventory().getContents();
        log("picked " + picked + ", inventory " + Arrays.stream(items).filter(i -> i != null).toList());
        check("every click on an entry reached the menu", picked.equals(Collections.nCopies(CLICKS_ON_ENTRY, Material.DIAMOND)));
        check("the client turned the page", first() == Material.EMERALD);
        check("the client closed the menu", player.getOpenInventory().getTopInventory().getHolder() != menu);
        check("nothing was taken out of the menu", Arrays.stream(items).filter(i -> i != null).toList().equals(List.of(ItemStack.of(Material.DIRT, 5))));
        finish();
    }

    private Material first() {
        ItemStack item = menu.getInventory().getItem(0);
        return item == null ? Material.AIR : item.getType();
    }
}
