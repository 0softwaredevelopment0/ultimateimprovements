package com.ultimateimprovements.mechanics.crafting;

import com.ultimateimprovements.core.RecipeBatch;
import com.ultimateimprovements.core.Keys;
import com.ultimateimprovements.core.Main;
import com.ultimateimprovements.util.ConsoleLogger;
import org.bukkit.Bukkit;
import org.bukkit.Keyed;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Tag;
import org.bukkit.inventory.BlastingRecipe;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.Recipe;
import org.bukkit.inventory.RecipeChoice;
import org.bukkit.inventory.ShapedRecipe;
import org.bukkit.inventory.ShapelessRecipe;

import java.util.LinkedHashSet;
import java.util.Set;

/**
 * BasicRecipes — the single place where the bundled plain-item recipe
 * definitions live.
 * <p>
 * These are recipes for ordinary vanilla items (and vanilla recipe overrides),
 * not CustomItem recipes backed by persistent data. Recipe definitions used to
 * ship as datapack JSON files under {@code data/ui/recipe/} and
 * {@code data/minecraft/recipe/}. They are now registered through the
 * Bukkit/Paper recipe API at runtime, which gives the full Java API for
 * ingredients, results and metadata without JSON round-trips.
 * <p>
 * <b>Adding or editing a recipe:</b> copy a block in {@link #extraRecipes()}
 * (namespace {@code ui:}) or {@link #vanillaOverrides()} (namespace
 * {@code minecraft:}), adjust the result, pattern and ingredients, then call
 * {@link #register(Recipe)}. The helpers below keep each recipe short:
 * <ul>
 *   <li>{@link #shaped(String, Material, int, String...)} — shaped {@code ui:} recipe</li>
 *   <li>{@link #shapeless(String, Material, int, Material...)} — shapeless {@code ui:} recipe</li>
 *   <li>{@link #vanillaShaped(String, Material, int, String...)} — replacement for a vanilla shaped recipe</li>
 *   <li>{@link #vanillaShapeless(String, Material, int, Material...)} — replacement for a vanilla shapeless recipe</li>
 * </ul>
 * Vanilla overrides reuse the vanilla key (for example {@code minecraft:book}),
 * so {@link #register(Recipe)} removes the original recipe and installs the new
 * definition in its place.
 * <p>
 * Both groups can be switched off in {@code UI-Items.toml} under
 * {@code [crafting]}: {@code custom_recipes} and {@code vanilla_overrides}.
 * The toggles are read at startup; changing them requires a server restart.
 */
public final class BasicRecipes {

    /** Keys registered by the current run — used for diagnostics and safe re-registration. */
    private static final Set<NamespacedKey> REGISTERED = new LinkedHashSet<>();

    private BasicRecipes() {}

    // =========================
    // REGISTRATION
    // =========================

    /**
     * Registers every enabled recipe. Safe to call again on an in-place reload:
     * each key is removed before it is added back.
     */
    public static void registerAll() {
        boolean custom = Main.getInstance().getConfig().getBoolean("crafting.custom_recipes", true);
        boolean vanilla = Main.getInstance().getConfig().getBoolean("crafting.vanilla_overrides", true);

        // Drop the previous ui: copy first, so a soft reload cannot leave stale
        // keys. Give the minecraft: overrides a miss instead: a vanilla recipe
        // cannot be restored at runtime (its original definition is not exposed
        // to plugins), so removing one that is now disabled would leave the
        // item uncraftable until the next restart. The documented restart takes
        // care of the final state.
        for (NamespacedKey key : REGISTERED) {
            if ("ui".equals(key.getNamespace())) {
                RecipeBatch.remove(key);
            }
        }
        REGISTERED.clear();

        if (custom) extraRecipes();
        if (vanilla) vanillaOverrides();

        ConsoleLogger.info("[Crafting] Registered " + REGISTERED.size()
                + " plugin recipe(s) (custom=" + custom + ", vanilla_overrides=" + vanilla + ").");
    }

    // =========================
    // EXTRA RECIPES (ui: namespace)
    // =========================

    private static void extraRecipes() {
        // ── Vanilla item sources ──

        ShapedRecipe blazeRod = shaped("blaze_rod", Material.BLAZE_ROD, 1, "HRG", "RGR", "GRH");
        blazeRod.setIngredient('H', Material.HONEYCOMB_BLOCK);
        blazeRod.setIngredient('R', Material.RESIN_BRICK);
        blazeRod.setIngredient('G', Material.GOLD_BLOCK);
        register(blazeRod);

        ShapedRecipe blazeRodNatural = shaped("blaze_rod_natual", Material.BLAZE_ROD, 1, "BB");
        blazeRodNatural.setIngredient('B', Material.BLAZE_POWDER);
        register(blazeRodNatural);

        ShapedRecipe bone = shaped("bone", Material.BONE, 1, "BBB");
        bone.setIngredient('B', Material.BONE_MEAL);
        register(bone);

        ShapedRecipe cobweb = shaped("cobweb", Material.COBWEB, 1, "SFS", "FSF", "SFS");
        cobweb.setIngredient('S', Material.STRING);
        cobweb.setIngredient('F', Material.FEATHER);
        register(cobweb);

        ShapedRecipe experienceBottle = shaped("experience_bottle", Material.EXPERIENCE_BOTTLE, 1,
                "LLL", "LBL", "LLL");
        experienceBottle.setIngredient('L', Material.LAPIS_LAZULI);
        experienceBottle.setIngredient('B', Material.GLASS_BOTTLE);
        register(experienceBottle);

        ShapedRecipe ghastTear = shaped("ghast_tear", Material.GHAST_TEAR, 1,
                "DDD", "DWD", "DDD");
        ghastTear.setIngredient('D', Material.DRIED_GHAST);
        ghastTear.setIngredient('W', Material.WATER_BUCKET);
        register(ghastTear);

        ShapedRecipe glowstoneDust = shaped("glowstone_dust", Material.GLOWSTONE_DUST, 1,
                "SGB", "R  ");
        glowstoneDust.setIngredient('S', Material.SUGAR);
        glowstoneDust.setIngredient('G', Material.GUNPOWDER);
        glowstoneDust.setIngredient('B', Material.BLAZE_POWDER);
        glowstoneDust.setIngredient('R', Material.REDSTONE);
        register(glowstoneDust);

        ShapedRecipe quartz = shaped("quartz", Material.QUARTZ, 1, "BFS", "PDC");
        quartz.setIngredient('B', Material.BONE);
        quartz.setIngredient('F', Material.FEATHER);
        quartz.setIngredient('S', Material.STRING);
        quartz.setIngredient('P', Material.PAPER);
        quartz.setIngredient('D', Material.DIORITE);
        quartz.setIngredient('C', Material.SUGAR);
        register(quartz);

        ShapedRecipe netherWart = shaped("nether_wart", Material.NETHER_WART, 1, "FRN");
        netherWart.setIngredient('F', Material.FERMENTED_SPIDER_EYE);
        netherWart.setIngredient('R', Material.REDSTONE);
        netherWart.setIngredient('N', Material.NETHERRACK);
        register(netherWart);

        ShapedRecipe netherStar = shaped("nether_star", Material.NETHER_STAR, 1,
                "IRI", "RHR", "IRI");
        netherStar.setIngredient('I', Material.GHAST_TEAR);
        netherStar.setIngredient('R', Material.BREEZE_ROD);
        netherStar.setIngredient('H', Material.HEART_OF_THE_SEA);
        register(netherStar);

        ShapedRecipe totemOfUndying = shaped("totem_of_undying", Material.TOTEM_OF_UNDYING, 1,
                "GGG", "EGE", " N ");
        totemOfUndying.setIngredient('G', Material.GOLD_BLOCK);
        totemOfUndying.setIngredient('E', Material.EMERALD_BLOCK);
        totemOfUndying.setIngredient('N', Material.NETHERITE_INGOT);
        register(totemOfUndying);

        ShapedRecipe trident = shaped("trident", Material.TRIDENT, 1, "HSH", " R ", " R ");
        trident.setIngredient('H', Material.ECHO_SHARD);
        trident.setIngredient('S', Material.NETHER_STAR);
        trident.setIngredient('R', Material.BREEZE_ROD);
        register(trident);

        ShapedRecipe buddingAmethyst = shaped("budding_amethyst", Material.BUDDING_AMETHYST, 1,
                "AAA", "AAA", "AAA");
        buddingAmethyst.setIngredient('A', Material.AMETHYST_BLOCK);
        register(buddingAmethyst);

        ShapedRecipe reinforcedDeepslate = shaped("reinforced_deepslate", Material.REINFORCED_DEEPSLATE, 1,
                "OOO", "OCO", "OOO");
        reinforcedDeepslate.setIngredient('O', Material.OBSIDIAN);
        reinforcedDeepslate.setIngredient('C', Material.COBBLED_DEEPSLATE);
        register(reinforcedDeepslate);

        ShapedRecipe soulSand = shaped("soul_sand", Material.SOUL_SAND, 1,
                "PPP", "DDD", "NNN");
        soulSand.setIngredient('P', Material.PODZOL);
        soulSand.setIngredient('D', Material.DIRT);
        soulSand.setIngredient('N', Material.NETHERRACK);
        register(soulSand);

        // ── Honey ──

        // Unofficial counterpart of the 9-honeycomb block recipe: one block
        // breaks back into exactly the nine combs it costs, so crafting and
        // uncrafting are lossless in both directions.
        register(shapeless("honeycomb_block_uncraft", Material.HONEYCOMB, 9,
                Material.HONEYCOMB_BLOCK));

        // Glass bottle + honeycomb → honey bottle. Shapeless because the
        // honeycomb may sit in any of the eight slots around/next to the
        // bottle; a fixed shaped pattern would only allow one position.
        register(shapeless("honey_bottle_from_bottle_honeycomb", Material.HONEY_BOTTLE, 1,
                Material.GLASS_BOTTLE, Material.HONEYCOMB));

        // Reverse conversion for the honey-block economy: a honey bottle can
        // be reduced back to a single honeycomb. The glass bottle is consumed.
        register(shapeless("honeycomb_from_honey_bottle", Material.HONEYCOMB, 1,
                Material.HONEY_BOTTLE));

        // ── Uncrating / uncrafting ──

        register(shapeless("amethyst_uncraft", Material.AMETHYST_SHARD, 4, Material.AMETHYST_BLOCK));
        // Bookshelves cost 6 books + 3 logs (BBB/BBB/LLL), so the uncraft must
        // return exactly 6 books — 9 would turn 6 books into 9 every cycle.
        register(shapeless("bookshelf_uncrafting", Material.BOOK, 6, Material.BOOKSHELF));
        register(shapeless("melon_uncraft", Material.MELON_SLICE, 4, Material.MELON));

        // ── Chainmail armor from iron chains ──

        ShapedRecipe chainmailHelmet = shaped("chainmail_helmet", Material.CHAINMAIL_HELMET, 1,
                "XXX", "X X");
        chainmailHelmet.setIngredient('X', Material.IRON_CHAIN);
        register(chainmailHelmet);

        ShapedRecipe chainmailChestplate = shaped("chainmail_chestplate", Material.CHAINMAIL_CHESTPLATE, 1,
                "X X", "XXX", "XXX");
        chainmailChestplate.setIngredient('X', Material.IRON_CHAIN);
        register(chainmailChestplate);

        ShapedRecipe chainmailLeggings = shaped("chainmail_leggings", Material.CHAINMAIL_LEGGINGS, 1,
                "XXX", "X X", "X X");
        chainmailLeggings.setIngredient('X', Material.IRON_CHAIN);
        register(chainmailLeggings);

        ShapedRecipe chainmailBoots = shaped("chainmail_boots", Material.CHAINMAIL_BOOTS, 1,
                "X X", "X X");
        chainmailBoots.setIngredient('X', Material.IRON_CHAIN);
        register(chainmailBoots);

        // ── Netherite ──

        ShapedRecipe upgradeDuplicating = shaped("netherite_upgrdate_duplicating",
                Material.NETHERITE_UPGRADE_SMITHING_TEMPLATE, 2, "NSN", "NUN", "NNN");
        upgradeDuplicating.setIngredient('N', Material.NETHERRACK);
        upgradeDuplicating.setIngredient('S', Material.NETHERITE_SCRAP);
        upgradeDuplicating.setIngredient('U', Material.NETHERITE_UPGRADE_SMITHING_TEMPLATE);
        register(upgradeDuplicating);
    }

    // =========================
    // VANILLA OVERRIDES (minecraft: namespace)
    // =========================

    private static void vanillaOverrides() {
        // ── Basic materials ──

        ShapedRecipe book = vanillaShaped("book", Material.BOOK, 1,
                "LLL", "PPP", "PPP");
        book.setIngredient('L', Material.LEATHER);
        book.setIngredient('P', Material.PAPER);
        register(book);

        // Bookshelf: the first two rows are books and the third row is any log
        // (minecraft:logs tag, so every wood type is accepted).
        ShapedRecipe bookshelf = vanillaShaped("bookshelf", Material.BOOKSHELF, 1,
                "BBB", "BBB", "LLL");
        bookshelf.setIngredient('B', Material.BOOK);
        bookshelf.setIngredient('L', new RecipeChoice.MaterialChoice(Tag.LOGS));
        register(bookshelf);

        ShapedRecipe ironChain = vanillaShaped("iron_chain", Material.IRON_CHAIN, 1,
                " N ", " N ", " N ");
        ironChain.setIngredient('N', Material.IRON_NUGGET);
        register(ironChain);

        ShapedRecipe enderEye = vanillaShaped("ender_eye", Material.ENDER_EYE, 1,
                "BBB", "BPB", "BBB");
        enderEye.setIngredient('B', Material.BLAZE_POWDER);
        enderEye.setIngredient('P', Material.ENDER_PEARL);
        register(enderEye);

        ShapedRecipe goldenCarrot = vanillaShaped("golden_carrot", Material.GOLDEN_CARROT, 1,
                "GGG", "GCG", "GGG");
        goldenCarrot.setIngredient('G', Material.GOLD_INGOT);
        goldenCarrot.setIngredient('C', Material.CARROT);
        register(goldenCarrot);

        ShapedRecipe enchantedGoldenApple = vanillaShaped("enchanted_golden_apple", Material.ENCHANTED_GOLDEN_APPLE, 1,
                "GGG", "GAG", "GGG");
        enchantedGoldenApple.setIngredient('G', Material.GOLD_BLOCK);
        enchantedGoldenApple.setIngredient('A', Material.APPLE);
        register(enchantedGoldenApple);

        ShapedRecipe melon = vanillaShaped("melon", Material.MELON, 1,
                "   ", "SS ", "SS ");
        melon.setIngredient('S', Material.MELON_SLICE);
        register(melon);

        ShapedRecipe shulkerBox = vanillaShaped("shulker_box", Material.SHULKER_BOX, 1,
                "SSS", "SCS", "SSS");
        shulkerBox.setIngredient('S', Material.SHULKER_SHELL);
        shulkerBox.setIngredient('C', Material.BARREL);
        register(shulkerBox);

        // ── Honey ──

        // 9 honeycomb instead of the vanilla 2×2 (4) layout. The matching
        // ui:honeycomb_block_uncraft recipe returns the same nine combs.
        ShapedRecipe honeycombBlock = vanillaShaped("honeycomb_block", Material.HONEYCOMB_BLOCK, 1,
                "HHH", "HHH", "HHH");
        honeycombBlock.setIngredient('H', Material.HONEYCOMB);
        register(honeycombBlock);

        // 9 honey bottles instead of the vanilla 2×2 (4) layout.
        ShapedRecipe honeyBlock = vanillaShaped("honey_block", Material.HONEY_BLOCK, 1,
                "HHH", "HHH", "HHH");
        honeyBlock.setIngredient('H', Material.HONEY_BOTTLE);
        register(honeyBlock);

        // 1 honey block → 9 honey bottles. Replaces the vanilla shapeless
        // recipe (1 honey block + 4 glass bottles → 4 honey bottles), so a
        // block is now an exactly reversible 9-bottle storage form.
        register(vanillaShapeless("honey_bottle", Material.HONEY_BOTTLE, 9,
                Material.HONEY_BLOCK));

        // 6 logs + 3 honeycomb blocks. The log slot uses the minecraft:logs
        // item tag, so every current wood type (including crimson/warped
        // stems) is accepted without listing materials by hand.
        ShapedRecipe beehive = vanillaShaped("beehive", Material.BEEHIVE, 1,
                "LLL", "HHH", "LLL");
        beehive.setIngredient('L', new RecipeChoice.MaterialChoice(Tag.LOGS));
        beehive.setIngredient('H', Material.HONEYCOMB_BLOCK);
        register(beehive);

        // ── Advanced crafting stations ──

        ShapedRecipe enchantingTable = vanillaShaped("enchanting_table", Material.ENCHANTING_TABLE, 1,
                " B ", "DOD", "OOO");
        enchantingTable.setIngredient('B', Material.BOOKSHELF);
        enchantingTable.setIngredient('D', Material.DIAMOND_BLOCK);
        enchantingTable.setIngredient('O', Material.OBSIDIAN);
        register(enchantingTable);

        ShapedRecipe enderChest = vanillaShaped("ender_chest", Material.ENDER_CHEST, 1,
                "ONO", "NSN", "ONO");
        enderChest.setIngredient('O', Material.OBSIDIAN);
        enderChest.setIngredient('N', Material.NETHERITE_INGOT);
        enderChest.setIngredient('S', Material.BLACK_SHULKER_BOX);
        register(enderChest);

        // ── Netherite ──

        ShapedRecipe netheriteIngot = vanillaShaped("netherite_ingot", Material.NETHERITE_INGOT, 1,
                "GNG", "NUN", "GNG");
        netheriteIngot.setIngredient('G', Material.GOLD_BLOCK);
        netheriteIngot.setIngredient('N', Material.NETHERITE_SCRAP);
        netheriteIngot.setIngredient('U', Material.NETHERITE_UPGRADE_SMITHING_TEMPLATE);
        register(netheriteIngot);

        ShapedRecipe upgradeTemplate = vanillaShaped("netherite_upgrade_smithing_template",
                Material.NETHERITE_UPGRADE_SMITHING_TEMPLATE, 1, "XAX", "XBX", "XXX");
        upgradeTemplate.setIngredient('X', Material.NETHERRACK);
        upgradeTemplate.setIngredient('A', Material.NETHERITE_SCRAP);
        upgradeTemplate.setIngredient('B', Material.DIAMOND_BLOCK);
        register(upgradeTemplate);

        // ── Combat gear ──

        ShapedRecipe mace = vanillaShaped("mace", Material.MACE, 1,
                " H ", " R ", " R ");
        mace.setIngredient('H', Material.HEAVY_CORE);
        mace.setIngredient('R', Material.BREEZE_ROD);
        register(mace);

        // ── Minecart ──

        ShapedRecipe minecart = vanillaShaped("minecart", Material.MINECART, 1,
                "   ", "I I", "III");
        minecart.setIngredient('I', Material.IRON_BLOCK);
        register(minecart);

        // ── Projectiles ──

        // Replaces the vanilla fire-charge recipe (blaze powder + coal + gunpowder).
        // Not a custom-item recipe, so it is not gated to the Crafter: like the
        // vanilla definition it stays craftable in an ordinary crafting table.
        ShapedRecipe fireCharge = vanillaShaped("fire_charge", Material.FIRE_CHARGE, 1,
                "CHF", "GRL", "DSE");
        fireCharge.setIngredient('C', Material.COAL);
        fireCharge.setIngredient('H', Material.CHARCOAL);
        fireCharge.setIngredient('F', Material.FLINT);
        fireCharge.setIngredient('G', Material.GUNPOWDER);
        fireCharge.setIngredient('R', Material.REDSTONE);
        fireCharge.setIngredient('L', Material.LEATHER);
        fireCharge.setIngredient('D', Material.COBBLED_DEEPSLATE);
        fireCharge.setIngredient('S', Material.STRING);
        fireCharge.setIngredient('E', Material.FEATHER);
        register(fireCharge);

        // ── Smelting ──

        // Ancient debris → netherite scrap is blast-furnace-only. Vanilla also
        // defines a furnace smelting recipe under this key; drop it so the
        // item cannot be produced in a regular furnace. The BlastingRecipe
        // below is registered after the removal and keeps the old
        // 320-tick / 1 XP tuning from the former datapack definition.
        RecipeBatch.remove(NamespacedKey.minecraft("netherite_scrap"));

        register(new BlastingRecipe(NamespacedKey.minecraft("netherite_scrap_from_blasting"),
                new ItemStack(Material.NETHERITE_SCRAP),
                Material.ANCIENT_DEBRIS, 1.0f, 900));
    }

    // =========================
    // HELPERS
    // =========================

    /** Builds a shaped recipe in the {@code ui:} namespace. */
    private static ShapedRecipe shaped(String key, Material result, int count, String... pattern) {
        return shaped(ui(key), result, count, pattern);
    }

    /** Builds a shaped recipe that replaces the vanilla recipe with the same key. */
    private static ShapedRecipe vanillaShaped(String key, Material result, int count, String... pattern) {
        return shaped(NamespacedKey.minecraft(key), result, count, pattern);
    }

    /** Builds a shapeless recipe that replaces the vanilla recipe with the same key. */
    private static ShapelessRecipe vanillaShapeless(String key, Material result, int count,
                                                    Material... ingredients) {
        return shapeless(NamespacedKey.minecraft(key), result, count, ingredients);
    }

    private static ShapedRecipe shaped(NamespacedKey key, Material result, int count, String... pattern) {
        ShapedRecipe recipe = new ShapedRecipe(key, new ItemStack(result, count));
        recipe.setGroup(key.getKey());
        recipe.shape(pattern);
        return recipe;
    }

    /** Builds a shapeless recipe in the {@code ui:} namespace. */
    private static ShapelessRecipe shapeless(String key, Material result, int count, Material... ingredients) {
        return shapeless(ui(key), result, count, ingredients);
    }

    private static ShapelessRecipe shapeless(NamespacedKey key, Material result, int count,
                                             Material... ingredients) {
        ShapelessRecipe recipe = new ShapelessRecipe(key, new ItemStack(result, count));
        recipe.setGroup(key.getKey());
        for (Material ingredient : ingredients) {
            recipe.addIngredient(ingredient);
        }
        return recipe;
    }

    /**
     * Installs a recipe. The key is removed first so vanilla overrides replace
     * the original recipe and a reload cannot create duplicates.
     */
    private static void register(Recipe recipe) {
        NamespacedKey key = ((Keyed) recipe).getKey();
        RecipeBatch.remove(key);
        RecipeBatch.add(recipe);
        REGISTERED.add(key);
    }

    private static NamespacedKey ui(String key) {
        return Keys.recipe(key);
    }
}
