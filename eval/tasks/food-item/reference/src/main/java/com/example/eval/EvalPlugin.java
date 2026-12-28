package com.example.eval;

import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.Consumable;
import io.papermc.paper.datacomponent.item.FoodProperties;
import io.papermc.paper.datacomponent.item.consumable.ItemUseAnimation;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

public class EvalPlugin extends JavaPlugin {

    /**
     * Creates a new Healing Apple. Every call returns a separate stack of one.
     */
    public ItemStack createHealingApple() {
        ItemStack item = ItemStack.of(Material.APPLE);
        item.setData(DataComponentTypes.ITEM_NAME, Component.text("Healing Apple"));
        item.setData(DataComponentTypes.FOOD, FoodProperties.food()
                .nutrition(4)
                .saturation(2.4f)
                .canAlwaysEat(true)
                .build());
        item.setData(DataComponentTypes.CONSUMABLE, Consumable.consumable()
                .consumeSeconds(0.8f)
                .animation(ItemUseAnimation.EAT)
                .build());
        item.editPersistentDataContainer(pdc -> pdc.set(healingAppleKey(), PersistentDataType.BOOLEAN, true));
        return item;
    }

    /**
     * Checks for the hidden marker set by {@link #createHealingApple()}. The name is not checked, because
     * players can change names in an anvil.
     */
    public boolean isHealingApple(ItemStack item) {
        return item != null
                && !item.isEmpty()
                && item.getPersistentDataContainer().has(healingAppleKey(), PersistentDataType.BOOLEAN);
    }

    private NamespacedKey healingAppleKey() {
        return new NamespacedKey(this, "healing_apple");
    }
}
