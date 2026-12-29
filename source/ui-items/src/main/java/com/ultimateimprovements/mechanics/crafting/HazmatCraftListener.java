package com.ultimateimprovements.mechanics.crafting;

import com.ultimateimprovements.core.RecipeBatch;
import com.ultimateimprovements.core.Keys;
import com.ultimateimprovements.core.Main;
import com.ultimateimprovements.mechanics.environment.radiation.HazmatManager;
import com.ultimateimprovements.util.ConsoleLogger;
import com.ultimateimprovements.util.Registries;
import io.papermc.paper.datacomponent.DataComponentTypes;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.PrepareSmithingEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.RecipeChoice;
import org.bukkit.inventory.ShapedRecipe;
import org.bukkit.inventory.SmithingInventory;
import org.bukkit.inventory.SmithingTrimRecipe;
import org.bukkit.inventory.meta.ArmorMeta;
import org.bukkit.inventory.meta.trim.ArmorTrim;
import org.bukkit.inventory.meta.trim.TrimMaterial;
import org.bukkit.inventory.meta.trim.TrimPattern;

/**
 * ☢ Hazmat armor trim recipes.
 * <p>
 * <b>Template craft (Crafter only)</b> — 7 diamonds, 1 Lead Ingot (center) and
 * 1 iron block produce the custom Hazmat smithing template:
 * <pre>
 *   D D D
 *   D L D
 *   D I D      D = diamond, L = Lead Ingot, I = iron block
 * </pre>
 * Registered through {@link RecipeRegistry}, so it is only craftable in a
 * Crafter block.
 * <p>
 * <b>Trim application (smithing table)</b> — template + any trimmable armor +
 * Lead Ingot applies the custom {@code ui:hazmat} pattern AND material. Vanilla
 * trim recipes keep working normally.
 */
public class HazmatCraftListener implements Listener {

    private static NamespacedKey TEMPLATE_RECIPE_KEY;
    private static NamespacedKey TRIM_RECIPE_KEY;

    // =========================
    // INIT
    // =========================
    public static void init() {
        Main plugin = Main.getInstance();

        TEMPLATE_RECIPE_KEY = Keys.recipe("hazmat_armor_trim_smithing_template");
        TRIM_RECIPE_KEY = Keys.recipe("hazmat_armor_trim");

        registerTemplateRecipe();
        registerTrimRecipe();

        Bukkit.getPluginManager().registerEvents(new HazmatCraftListener(), plugin);
        ConsoleLogger.info("[HazmatCraft] ✔ Hazmat trim template (Crafter only) + smithing recipe registered.");
    }

    private static void registerTemplateRecipe() {
        try {
            RecipeBatch.remove(TEMPLATE_RECIPE_KEY);
        } catch (Exception ignored) { }

        ShapedRecipe recipe = new ShapedRecipe(TEMPLATE_RECIPE_KEY, HazmatManager.createTemplate());
        recipe.setGroup(TEMPLATE_RECIPE_KEY.getKey());
        recipe.shape(
                "DDD",
                "DLD",
                "DID"
        );
        recipe.setIngredient('D', Material.DIAMOND);
        recipe.setIngredient('L', RecipeChoice.predicateChoice(
                LeadIngotCraftListener::isLeadIngot,
                LeadIngotCraftListener.createLeadIngotStack()));
        recipe.setIngredient('I', Material.IRON_BLOCK);

        RecipeBatch.add(recipe);
        RecipeRegistry.registerRecipe(TEMPLATE_RECIPE_KEY);
    }

    private static void registerTrimRecipe() {
        TrimPattern pattern = Registries.trimPattern().get(HazmatManager.HAZMAT_TRIM_KEY);
        if (pattern == null) {
            ConsoleLogger.warn("[HazmatCraft] Trim pattern ui:hazmat is not registered — smithing recipe skipped.");
            return;
        }
        try {
            RecipeBatch.remove(TRIM_RECIPE_KEY);
        } catch (Exception ignored) { }

        RecipeChoice template = RecipeChoice.exactChoice(HazmatManager.createTemplate());
        RecipeChoice base = RecipeChoice.predicateChoice(
                stack -> stack != null && stack.getItemMeta() instanceof ArmorMeta,
                new ItemStack(Material.IRON_CHESTPLATE));
        // Accept both new lead ingots (with provides_trim_material) and legacy
        // ones (only PDC); the PrepareSmithingEvent handler upgrades legacy ones.
        RecipeChoice addition = RecipeChoice.predicateChoice(
                LeadIngotCraftListener::isLeadIngot,
                LeadIngotCraftListener.createLeadIngotStack());

        SmithingTrimRecipe recipe = new SmithingTrimRecipe(
                TRIM_RECIPE_KEY, template, base, addition, pattern);
        RecipeBatch.add(recipe);
    }

    /**
     * Upgrades legacy Lead Ingots (crafted before the trim component existed)
     * in the addition slot so the smithing table can apply the trim with them.
     */
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onPrepareSmithing(PrepareSmithingEvent e) {
        SmithingInventory inv = e.getInventory();
        ItemStack mineral = inv.getInputMineral();
        if (mineral == null || mineral.getType().isAir()) return;
        if (!LeadIngotCraftListener.isLeadIngot(mineral)) return;
        if (mineral.hasData(DataComponentTypes.PROVIDES_TRIM_MATERIAL)) return;

        ItemStack patched = LeadIngotCraftListener.createLeadIngotStack();
        patched.setAmount(mineral.getAmount());
        inv.setItem(2, patched);

        // The result was computed from the legacy stack (no trim material
        // component -> empty), so compute it ourselves for our template.
        ItemStack template = inv.getInputTemplate();
        ItemStack base = inv.getInputEquipment();
        if (!HazmatManager.isHazmatTemplate(template) || base == null) return;
        if (!(base.getItemMeta() instanceof ArmorMeta baseMeta)) return;

        TrimMaterial material = Registries.trimMaterial().get(HazmatManager.HAZMAT_TRIM_KEY);
        TrimPattern pattern = Registries.trimPattern().get(HazmatManager.HAZMAT_TRIM_KEY);
        if (material == null || pattern == null) return;

        ArmorTrim trim = new ArmorTrim(material, pattern);
        if (trim.equals(baseMeta.getTrim())) {
            e.setResult(null);
            return;
        }
        ItemStack result = base.clone();
        result.setAmount(1);
        ArmorMeta resultMeta = (ArmorMeta) result.getItemMeta();
        if (resultMeta == null) return;
        resultMeta.setTrim(trim);
        result.setItemMeta(resultMeta);
        e.setResult(result);
    }
}
