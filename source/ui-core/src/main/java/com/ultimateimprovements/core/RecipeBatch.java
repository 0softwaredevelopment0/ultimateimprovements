package com.ultimateimprovements.core;

import com.ultimateimprovements.util.ConsoleLogger;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.dedicated.DedicatedServer;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import org.bukkit.Bukkit;
import org.bukkit.Keyed;
import org.bukkit.NamespacedKey;
import org.bukkit.craftbukkit.CraftServer;
import org.bukkit.craftbukkit.inventory.CraftRecipe;
import org.bukkit.craftbukkit.util.CraftNamespacedKey;
import org.bukkit.inventory.Recipe;
import org.bukkit.plugin.Plugin;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Batches runtime recipe changes so they do not trigger one full server
 * resource refresh per recipe.
 * <p>
 * Paper's {@code Bukkit.addRecipe}/{@code removeRecipe} and its batch variants
 * all call {@code RecipeManager.finalizeRecipeLoading()}, which reloads every
 * online player's advancement data, tags and recipes. Registering ~40 recipes
 * one by one therefore froze the main thread for tens of seconds (every add
 * and remove was a separate refresh).
 * <p>
 * This class queues removals and additions and applies them in one transaction
 * on the main thread, calling {@code finalizeRecipeLoading()} exactly once.
 * Outside an explicit {@link #beginBatch()}/{@link #endBatch()} scope the queue
 * is flushed on the next tick, so all addons enabled during server startup are
 * collected into a single refresh.
 */
public final class RecipeBatch {

    private static final Object LOCK = new Object();
    private static final Set<NamespacedKey> REMOVALS = new LinkedHashSet<>();
    private static final Map<NamespacedKey, Recipe> ADDITIONS = new LinkedHashMap<>();

    private static int batchDepth = 0;
    private static boolean flushScheduled = false;
    private static boolean flushing = false;

    private RecipeBatch() {}

    /** Starts an explicit batch; nested scopes are supported. */
    public static void beginBatch() {
        synchronized (LOCK) {
            batchDepth++;
        }
    }

    /** Ends a batch and flushes it if this was the outermost scope. */
    public static void endBatch() {
        boolean shouldFlush;
        synchronized (LOCK) {
            if (batchDepth > 0) batchDepth--;
            shouldFlush = batchDepth == 0 && hasPending();
        }
        if (shouldFlush) flush();
    }

    /** Queues a recipe key for removal. */
    public static void remove(NamespacedKey key) {
        if (key == null) return;
        synchronized (LOCK) {
            ADDITIONS.remove(key);
            REMOVALS.add(key);
        }
        scheduleFlushIfNeeded();
    }

    /** Queues a recipe for registration (replaces a queued recipe with the same key). */
    public static void add(Recipe recipe) {
        if (recipe == null) return;
        if (!(recipe instanceof Keyed keyed)) {
            // All Bukkit recipe implementations are keyed; keep a safe fallback.
            Bukkit.addRecipe(recipe);
            return;
        }
        synchronized (LOCK) {
            ADDITIONS.put(keyed.getKey(), recipe);
        }
        scheduleFlushIfNeeded();
    }

    /** Whether there are queued recipe mutations not yet applied. */
    public static boolean hasPending() {
        synchronized (LOCK) {
            return !REMOVALS.isEmpty() || !ADDITIONS.isEmpty();
        }
    }

    private static void scheduleFlushIfNeeded() {
        synchronized (LOCK) {
            if (batchDepth > 0 || flushScheduled || flushing || !hasPending()) return;
            flushScheduled = true;
        }
        Plugin plugin = Main.getInstance();
        if (plugin == null || !plugin.isEnabled()) {
            flush();
            return;
        }
        Bukkit.getScheduler().runTask(plugin, RecipeBatch::flush);
    }

    /**
     * Applies all queued recipe mutations in one transaction and performs a
     * single recipe/resource refresh. Must run on the main thread.
     */
    public static void flush() {
        if (!Bukkit.isPrimaryThread()) {
            scheduleFlushIfNeeded();
            return;
        }

        List<NamespacedKey> removals;
        List<Recipe> additions;
        synchronized (LOCK) {
            flushScheduled = false;
            if (batchDepth > 0 || flushing || !hasPending()) return;
            removals = new ArrayList<>(REMOVALS);
            additions = new ArrayList<>(ADDITIONS.values());
            REMOVALS.clear();
            ADDITIONS.clear();
            flushing = true;
        }

        long t0 = System.nanoTime();
        try {
            if (!(Bukkit.getServer() instanceof CraftServer craftServer)) {
                throw new IllegalStateException("Unsupported server implementation: "
                        + Bukkit.getServer().getClass().getName());
            }
            DedicatedServer server = craftServer.getServer();
            RecipeManager recipeManager = server.getRecipeManager();

            for (NamespacedKey key : removals) {
                recipeManager.recipes.removeRecipe(
                        CraftNamespacedKey.toResourceKey(Registries.RECIPE, key));
            }

            int added = 0;
            for (Recipe recipe : additions) {
                try {
                    CraftRecipe craftRecipe = CraftRecipe.fromBukkitRecipe(recipe);
                    if (craftRecipe == null) continue;
                    RecipeHolder<?> holder = craftRecipe.toMinecraftRecipe();
                    recipeManager.recipes.addRecipe(holder);
                    added++;
                } catch (Throwable t) {
                    ConsoleLogger.warn("[Recipes] Failed to queue " + recipe + ": " + t.getMessage());
                }
            }

            recipeManager.finalizeRecipeLoading();

            long ms = (System.nanoTime() - t0) / 1_000_000L;
            ConsoleLogger.info("[Recipes] Applied " + added + " recipe(s), removed "
                    + removals.size() + " in " + ms + "ms (single refresh).");
        } catch (Throwable t) {
            ConsoleLogger.error("[Recipes] Batch flush failed: " + t.getMessage());
            t.printStackTrace();
        } finally {
            synchronized (LOCK) {
                flushing = false;
            }
            // Pick up anything queued by another thread while the flush ran.
            boolean more;
            synchronized (LOCK) {
                more = batchDepth == 0 && hasPending();
            }
            if (more) scheduleFlushIfNeeded();
        }
    }
}
