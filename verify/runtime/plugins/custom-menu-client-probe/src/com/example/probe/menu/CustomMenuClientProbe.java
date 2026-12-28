package com.example.probe.menu;

import com.example.gui.CustomMenu;
import com.example.gui.CustomMenuHolder;
import com.example.gui.CustomMenuListener;
import com.example.probe.player.ClientProbe;
import net.minecraft.network.chat.Component;
import net.minecraft.world.SimpleMenuProvider;
import org.bukkit.Material;
import org.bukkit.craftbukkit.entity.CraftPlayer;
import org.bukkit.entity.HumanEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/** The NMS menu of nms-custom-menu in the hands of a real client (verify/client, scenario custom-menu). */
@SuppressWarnings("UnstableApiUsage")
public final class CustomMenuClientProbe extends ClientProbe {

    private static final int FILLED = 9;
    /** The ways to take an item that the client tries, see Slots#tryToTake in verify/client. */
    private static final List<ClickType> WAYS_TO_TAKE =
            List.of(ClickType.LEFT, ClickType.SHIFT_LEFT, ClickType.NUMBER_KEY, ClickType.SWAP_OFFHAND);

    private final List<Integer> clicks = new ArrayList<>();
    private int closed;

    private final CustomMenuHolder holder = new CustomMenuHolder() {
        @Override
        public void handleSlotClick(int slot, HumanEntity who) {
            clicks.add(slot);
        }

        @Override
        public void onClose(HumanEntity who) {
            closed++;
        }
    };

    @Override
    protected void prepare() {
        getServer().getPluginManager().registerEvents(new CustomMenuListener(), this);
    }

    @Override
    protected void open(Player player, String page) {
        switch (page) {
            case "menu" -> {
                player.getInventory().clear();
                player.getInventory().setItem(0, ItemStack.of(Material.DIRT, 5));
                ((CraftPlayer) player).getHandle().openMenu(new SimpleMenuProvider(
                        (id, inventory, who) -> new CustomMenu(id, inventory, holder), Component.literal("Custom menu")));
                for (int slot = 0; slot < FILLED; slot++) {
                    holder.getInventory().setItem(slot, ItemStack.of(Material.DIAMOND));
                }
            }
            case "cursor" -> player.setItemOnCursor(ItemStack.of(Material.DIRT, 3));
            default -> throw new IllegalArgumentException("Unknown page: " + page);
        }
    }

    @Override
    protected void judge(Player player) {
        List<ItemStack> items = Arrays.stream(player.getInventory().getContents()).filter(Objects::nonNull).toList();
        List<ItemStack> menu = Arrays.stream(holder.getInventory().getContents()).filter(Objects::nonNull).toList();
        log("clicks " + clickTypes + " on " + clicks + ", closed " + closed + ", inventory " + items + ", menu " + menu);
        check("the client tried every way to take an item", clickTypes.equals(WAYS_TO_TAKE));
        check("every click reached the holder", clicks.equals(Collections.nCopies(WAYS_TO_TAKE.size(), 0)));
        check("the holder is told once that the menu closed", closed == 1);
        check("the menu still has its items and no others",
                menu.size() == FILLED && menu.stream().allMatch(item -> item.getType() == Material.DIAMOND));
        check("the player keeps the dragged items and got nothing else",
                items.stream().allMatch(item -> item.getType() == Material.DIRT) && items.stream().mapToInt(ItemStack::getAmount).sum() == 8);
    }
}
