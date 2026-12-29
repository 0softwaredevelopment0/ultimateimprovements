package com.ultimateimprovements.mechanics.crafting;

import com.ultimateimprovements.core.RecipeBatch;
import com.ultimateimprovements.core.Keys;
import com.ultimateimprovements.core.Main;
import com.ultimateimprovements.mechanics.features.items.WirelessBinderItem;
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
 * Recipe of the WR Binder (Wireless Redstone Binder).
 * <p>
 * Registered like every other custom item of this addon — through
 * {@link RecipeRegistry}, which makes the recipe Crafter-only.
 * <pre>
 *   I P I     I = iron ingot
 *   R B R     P = ender pearl
 *   I R I     R = redstone dust
 *             B = redstone block
 * </pre>
 * Average difficulty: four iron ingots, one ender pearl, four redstone dust
 * and a redstone block.
 */
public final class WirelessBinderCraftListener implements Listener {

    private static NamespacedKey recipeKey;

    public WirelessBinderCraftListener() {}

    public static void init() {
        recipeKey = Keys.recipe("wireless_binder");
        registerRecipe();
    }

    private static void registerRecipe() {
        Main plugin = Main.getInstance();
        RecipeBatch.remove(recipeKey);

        ShapedRecipe recipe = new ShapedRecipe(recipeKey, WirelessBinderItem.createItem());
        recipe.setGroup(recipeKey.getKey());
        recipe.shape(
                "IPI",
                "RBR",
                "IRI"
        );
        recipe.setIngredient('I', Material.IRON_INGOT);
        recipe.setIngredient('P', Material.ENDER_PEARL);
        recipe.setIngredient('R', Material.REDSTONE);
        recipe.setIngredient('B', Material.REDSTONE_BLOCK);

        RecipeBatch.add(recipe);
        RecipeRegistry.registerRecipe(recipeKey);
    }

    // =========================
    // OVERRIDE RESULT — put PDC / durability on the craft result
    // =========================
    @EventHandler
    public void onCraft(PrepareItemCraftEvent e) {
        Recipe recipe = e.getRecipe();
        if (!(recipe instanceof ShapedRecipe sr)) return;
        if (!sr.getKey().equals(recipeKey)) return;

        CraftingInventory inv = e.getInventory();
        inv.setResult(WirelessBinderItem.createItem());
    }
}
