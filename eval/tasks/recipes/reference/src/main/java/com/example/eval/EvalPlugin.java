package com.example.eval;

import io.papermc.paper.event.server.ServerResourcesReloadedEvent;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.ItemType;
import org.bukkit.inventory.Recipe;
import org.bukkit.inventory.RecipeChoice;
import org.bukkit.inventory.ShapedRecipe;
import org.bukkit.inventory.ShapelessRecipe;
import org.bukkit.inventory.recipe.CraftingBookCategory;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.ArrayList;
import java.util.List;

public final class EvalPlugin extends JavaPlugin implements Listener {

    private NamespacedKey tridentKey;
    private NamespacedKey infusedBreadKey;

    @Override
    public void onEnable() {
        tridentKey = new NamespacedKey(this, "trident");
        infusedBreadKey = new NamespacedKey(this, "infused_bread");

        registerRecipes();
        getServer().getPluginManager().registerEvents(this, this);

        for (Player player : getServer().getOnlinePlayers()) {
            discoverRecipes(player);
        }
    }

    @Override
    public void onDisable() {
        if (tridentKey != null && infusedBreadKey != null) {
            Bukkit.removeRecipes(List.of(tridentKey, infusedBreadKey));
        }
    }

    /** /minecraft:reload rebuilds the recipe list from data packs and drops plugin recipes, so add them back. */
    @EventHandler
    public void onResourcesReloaded(ServerResourcesReloadedEvent event) {
        registerRecipes();
        for (Player player : getServer().getOnlinePlayers()) {
            discoverRecipes(player);
        }
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        discoverRecipes(event.getPlayer());
    }

    /** Adds whichever of the two recipes is not currently registered. */
    private void registerRecipes() {
        List<Recipe> missing = new ArrayList<>();
        if (Bukkit.getRecipe(tridentKey) == null) {
            missing.add(createTridentRecipe());
        }
        if (Bukkit.getRecipe(infusedBreadKey) == null) {
            missing.add(createInfusedBreadRecipe());
        }
        if (!missing.isEmpty()) {
            Bukkit.addRecipes(missing);
        }
    }

    private ShapedRecipe createTridentRecipe() {
        ShapedRecipe recipe = new ShapedRecipe(tridentKey, ItemStack.of(Material.TRIDENT));
        recipe.shape(
                " PP",
                " BP",
                "B  ");
        recipe.setIngredient('P', RecipeChoice.itemType(ItemType.PRISMARINE_SHARD));
        recipe.setIngredient('B', RecipeChoice.itemType(ItemType.BLAZE_ROD));
        recipe.setCategory(CraftingBookCategory.EQUIPMENT);
        return recipe;
    }

    private ShapelessRecipe createInfusedBreadRecipe() {
        ShapelessRecipe recipe = new ShapelessRecipe(infusedBreadKey, ItemStack.of(Material.BREAD, 2));
        recipe.addIngredient(RecipeChoice.itemType(ItemType.GLOW_BERRIES));
        recipe.addIngredient(RecipeChoice.itemType(ItemType.WHEAT));
        recipe.setCategory(CraftingBookCategory.MISC);
        return recipe;
    }

    private void discoverRecipes(Player player) {
        player.discoverRecipes(List.of(tridentKey, infusedBreadKey));
    }
}
