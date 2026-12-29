package com.ultimateimprovements.mechanics.crafting;

import com.ultimateimprovements.core.RecipeBatch;
import com.ultimateimprovements.core.Keys;
import com.ultimateimprovements.core.Main;
import com.ultimateimprovements.mechanics.features.items.RemoteDetonatorItem;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.PrepareItemCraftEvent;
import org.bukkit.inventory.CraftingInventory;
import org.bukkit.inventory.Recipe;
import org.bukkit.inventory.ShapedRecipe;

/**
 * Recipe of the Remote Detonator.
 * <p>
 * Registered like every other custom item of this addon — through
 * {@link RecipeRegistry}, which makes the recipe Crafter-only.
 * <pre>
 *   G T G     G = gold ingot
 *   I R I     T = redstone torch
 *   I L I     R = redstone block
 *             L = lever
 *             I = iron ingot
 * </pre>
 */
public class RemoteDetonatorCraftListener implements Listener {

    private static NamespacedKey RECIPE_KEY;

    public static void init() {
        RECIPE_KEY = Keys.recipe("remote_detonator");
        registerRecipe();
    }

    private static void registerRecipe() {
        Main plugin = Main.getInstance();

        RecipeBatch.remove(RECIPE_KEY);

        ShapedRecipe recipe = new ShapedRecipe(RECIPE_KEY, RemoteDetonatorItem.createItem());
        recipe.setGroup(RECIPE_KEY.getKey());
        recipe.shape(
                "GTG",
                "IRI",
                "ILI"
        );
        recipe.setIngredient('G', Material.GOLD_INGOT);
        recipe.setIngredient('T', Material.REDSTONE_TORCH);
        recipe.setIngredient('I', Material.IRON_INGOT);
        recipe.setIngredient('R', Material.REDSTONE_BLOCK);
        recipe.setIngredient('L', Material.LEVER);

        RecipeBatch.add(recipe);
        // Crafter-only: RecipeRegistry.registerRecipe() below gates the result
        // outside InventoryType.CRAFTER (and blocks the final CraftItemEvent).
        RecipeRegistry.registerRecipe(RECIPE_KEY);
    }

    // =========================
    // OVERRIDE RESULT — put PDC / durability on the craft result
    // =========================
    @EventHandler
    public void onCraft(PrepareItemCraftEvent e) {
        Recipe recipe = e.getRecipe();
        if (!(recipe instanceof ShapedRecipe sr)) return;
        if (!sr.getKey().equals(RECIPE_KEY)) return;

        CraftingInventory inv = e.getInventory();
        inv.setResult(RemoteDetonatorItem.createItem());
    }
}
