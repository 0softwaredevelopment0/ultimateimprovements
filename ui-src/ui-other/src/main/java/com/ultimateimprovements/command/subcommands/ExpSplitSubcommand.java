package com.ultimateimprovements.command.subcommands;

import com.ultimateimprovements.command.CommandErrors;
import com.ultimateimprovements.command.ExpSplitDialogHandler;
import com.ultimateimprovements.core.Permissions;
import com.ultimateimprovements.core.hooks.CoreHooks;
import com.ultimateimprovements.util.MessageUtil;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * /ui expsplit [-l &lt;lvl&gt;] [-t &lt;player|all&gt;] — packs experience into a
 * bottle, and unpacks it again on right-click.
 * <p>
 * Without flags the WHOLE experience bar of the executing player is packed.
 * <ul>
 *   <li><b>-l &lt;lvl&gt;</b> — split at most {@code lvl} levels from the top,
 *       keeping the rest on the bar. A value that is {@code 0}, negative, NaN,
 *       infinite or not a number is rejected. When {@code lvl} is greater than
 *       or equal to the player's level, the whole bar is split and a warning is
 *       shown (the requested cap was meaningless).</li>
 *   <li><b>-t &lt;player|all&gt;</b> — the target player(s) split THEIR OWN
 *       experience exactly as if they had run the command themselves: the
 *       bottle is placed into the target's inventory, never the executor's.
 *       Every target is notified that the executor split their experience.
 *       {@code all} means every online player and is always confirmed through a
 *       dialog first (executor-side; the console skips the dialog).</li>
 * </ul>
 * <p>
 * The bottle is an ordinary {@link Material#EXPERIENCE_BOTTLE} (Bottle o'
 * Enchanting) carrying the exact stored amount in PDC
 * {@code ui:exp_split_amount} (int). Everything the player sees — item name,
 * lore and every chat line — comes from the config
 * ({@code messages_ru.expsplit.*} / {@code messages.expsplit.*}, routed to
 * {@code configs/UI-Other.toml} by {@code AddonCatalog}).
 * <p>
 * Right-clicking never throws the bottle: UI-Items installs
 * {@code ExpSplitBottleListener}, which denies the vanilla item use, cancels
 * any projectile launched from such a bottle and zeroes the vanilla XP drop of
 * {@code ExpBottleEvent}. Old GLASS_BOTTLE items from previous versions keep
 * working (they are recognised by the PDC tag, not by the material).
 * <p>
 * Permissions:
 * <ul>
 *   <li>{@code ui.command.expsplit} — base use (default: everyone);</li>
 *   <li>{@code ui.command.expsplit.maxlevel} — use with {@code -l} (default: everyone);</li>
 *   <li>{@code ui.command.expsplit.others} — {@code -t <player>} (default: OP);</li>
 *   <li>{@code ui.command.expsplit.others.all} — {@code -t all} (default: OP).</li>
 * </ul>
 */
public final class ExpSplitSubcommand {

    /** PDC key holding the amount of experience stored in the bottle (int). */
    private static final NamespacedKey EXP_SPLIT_KEY = new NamespacedKey("ui", "exp_split_amount");

    // ═══════════ default texts (used when the config key is missing) ═══════════

    private static final String DEF_USAGE =
            "<yellow>Usage:</yellow> <white>/ui expsplit [-l <lvl>] [-t <player|all>]</white>";
    private static final String DEF_NO_XP =
            "<red>❌ У вас нет опыта для разделения!</red>";
    private static final String DEF_INVENTORY_FULL =
            "<red>❌ Инвентарь полон! Освободите место.</red>";
    private static final String DEF_BOTTLE_NAME =
            "<i:false><gold>✦ Колба опыта ✦</gold>";
    private static final String DEF_LORE_CONTAINS =
            "<i:false><gray>Содержит: <yellow>%xp%</yellow> XP</gray>";
    private static final String DEF_LORE_HINT =
            "<i:false><gray>ПКМ — забрать опыт</gray>";
    private static final String DEF_SPLIT_SUCCESS =
            "<green>✔</green> <white>Весь опыт (<yellow>%xp%</yellow> XP) помещён в колбу!</white>";
    private static final String DEF_SPLIT_SUCCESS_PARTIAL =
            "<green>✔</green> <white><yellow>%levels%</yellow> ур. (<yellow>%xp%</yellow> XP) помещено в колбу!</white>";
    private static final String DEF_COLLECT_SUCCESS =
            "<green>✔</green> <white>Получено <yellow>%xp%</yellow> XP из колбы!</white>";
    private static final String DEF_BOTTLE_EMPTY =
            "<red>❌ В этой колбе нет опыта!</red>";
    private static final String DEF_INVALID_LEVEL =
            "<red>❌ Неверный максимальный уровень: <white>%value%</white> — нужно целое число больше 0.</red>";
    private static final String DEF_UNKNOWN_PLAYER =
            "<red>❌ Игрок <yellow>%player%</yellow> не в сети!</red>";
    private static final String DEF_MAX_LEVEL_CAPPED =
            "<yellow>⚠</yellow> <white>Указан максимум <yellow>%level%</yellow> ур., но у вас только <yellow>%current%</yellow> — разделён весь опыт.</white>";
    private static final String DEF_MAX_LEVEL_CAPPED_ALL =
            "<yellow>⚠</yellow> <white>Максимум <yellow>%level%</yellow> ур. не меньше уровня <yellow>%count%</yellow> игрок(ов) — у них разделён весь опыт.</white>";
    private static final String DEF_OTHER_SUCCESS =
            "<green>✔</green> <white>Опыт игрока <yellow>%target%</yellow> (<yellow>%xp%</yellow> XP) помещён в его инвентарь.</white>";
    private static final String DEF_OTHER_NO_XP =
            "<red>❌ У игрока <yellow>%target%</yellow> нет опыта для разделения.</red>";
    private static final String DEF_OTHER_INVENTORY_FULL =
            "<red>❌ У игрока <yellow>%target%</yellow> полный инвентарь — место для колбы не найдено.</red>";
    private static final String DEF_ALL_SUCCESS =
            "<green>✔</green> <white>Опыт <yellow>%count%</yellow> игрок(ов) разделён в их инвентари (всего <yellow>%xp%</yellow> XP).</white>";
    private static final String DEF_ALL_SKIPPED_NO_XP =
            "<gray>Пропущено <yellow>%count%</yellow> игрок(ов) без опыта.</gray>";
    private static final String DEF_ALL_SKIPPED_FULL =
            "<red>Пропущено <yellow>%count%</yellow> игрок(ов) с полным инвентарём.</red>";
    private static final String DEF_NOTIFIED_BY_OTHER =
            "<yellow>%executor%</yellow> <white>разделил ваш опыт в колбу (<yellow>%xp%</yellow> XP).</white>";

    private ExpSplitSubcommand() {}

    /**
     * Hook implementation installed into {@link CoreHooks} by UI-Other, so
     * UI-Items can recognise and unpack the bottle without depending on this addon.
     */
    public static CoreHooks.ExpBottleUser hook() {
        return new CoreHooks.ExpBottleUser() {
            @Override
            public boolean isBottle(ItemStack item) {
                return ExpSplitSubcommand.isBottle(item);
            }

            @Override
            public boolean useBottle(Player player, ItemStack item, EquipmentSlot hand) {
                return ExpSplitSubcommand.useBottle(player, item, hand);
            }

            @Override
            public int storedXp(ItemStack item) {
                return ExpSplitSubcommand.storedXp(item);
            }

            @Override
            public ItemStack createBottle(int xp) {
                return ExpSplitSubcommand.createBottle(xp);
            }
        };
    }

    // ═══════════ /ui expsplit ═══════════

    /** Result of splitting one player's experience. */
    private enum Status { SUCCESS, NO_XP, INVENTORY_FULL }

    /**
     * One split attempt.
     *
     * @param xp        experience packed into the bottle
     * @param capped    the {@code -l} value was &gt;= the player's level (all XP split)
     * @param partial   only part of the bar was split ({@code -l} was below the level)
     * @param levels    whole levels taken (or the full level when capped)
     * @param maxLevel  the requested {@code -l} value, or 0 when the flag was absent
     * @param before    the player's level before the split
     */
    private record SplitResult(Status status, int xp, boolean capped, boolean partial,
                               int levels, int maxLevel, int before) {}

    /**
     * Pure split plan: how much XP leaves the bar and what remains.
     *
     * @param amount         XP packed into the bottle (0 = nothing to split)
     * @param remainingLevel level left on the bar
     * @param remainingXp    total XP left on the bar
     * @param capped         the requested cap was &gt;= the level (everything split)
     * @param partial        only the top {@code levels} were split
     * @param levels         whole levels taken
     */
    record SplitPlan(int amount, int remainingLevel, int remainingXp,
                     boolean capped, boolean partial, int levels) {}

    /**
     * Computes the split without touching any player.
     *
     * @param level           the player's current level
     * @param progress        the player's current bar progress (0..1)
     * @param maxLevelOrZero  the {@code -l} value, or 0 when the flag was absent
     */
    static SplitPlan plan(int level, float progress, int maxLevelOrZero) {
        int totalXp = getXpFromLevels(level) + (int) (getXpForLevel(level) * progress);

        // No cap, or the cap covers the whole bar → take everything.
        if (maxLevelOrZero <= 0 || maxLevelOrZero >= level) {
            return new SplitPlan(totalXp, 0, 0, maxLevelOrZero > 0, false, level);
        }

        // Keep the lower levels and the same bar fraction, take the top N levels.
        int remainingLevel = level - maxLevelOrZero;
        int remainingXp = getXpFromLevels(remainingLevel)
                + (int) (getXpForLevel(remainingLevel) * progress);
        return new SplitPlan(totalXp - remainingXp, remainingLevel, remainingXp,
                false, true, maxLevelOrZero);
    }

    /**
     * /ui expsplit — packs experience into a bottle.
     * <p>
     * With no {@code -t} flag the executing player's own bar is used. With
     * {@code -t} the target acts on itself (their XP leaves their bar and the
     * bottle goes into their inventory), and every target is notified with the
     * executor's name.
     */
    public static boolean execute(CommandSender sender, String[] args) {
        Integer maxLevel = null;
        String targetArg = null;

        for (int i = 1; i < args.length; i++) {
            String arg = args[i];
            String lower = arg.toLowerCase(Locale.ROOT);

            if (lower.equals("-l") || (lower.startsWith("-l") && lower.length() > 2)) {
                String value;
                if (lower.length() > 2) {
                    value = arg.substring(2);
                } else {
                    if (i + 1 >= args.length) {
                        sendUsage(sender);
                        return true;
                    }
                    value = args[++i];
                }
                Integer parsed = parseMaxLevel(value);
                if (parsed == null) {
                    sender.sendMessage(MessageUtil.parse(
                            msg("invalid_level", DEF_INVALID_LEVEL).replace("%value%", value)));
                    return true;
                }
                maxLevel = parsed;
                continue;
            }

            if (lower.equals("-t") || (lower.startsWith("-t") && lower.length() > 2)) {
                if (lower.length() > 2) {
                    targetArg = arg.substring(2);
                } else {
                    if (i + 1 >= args.length) {
                        sendUsage(sender);
                        return true;
                    }
                    targetArg = args[++i];
                }
                continue;
            }

            sendUsage(sender);
            return true;
        }

        // ── Permissions ──
        if (!sender.hasPermission(Permissions.CMD_EXPSPLIT)) {
            CommandErrors.noPermission(sender, Permissions.CMD_EXPSPLIT);
            return true;
        }
        if (maxLevel != null && !sender.hasPermission(Permissions.CMD_EXPSPLIT_MAXLEVEL)) {
            CommandErrors.noPermission(sender, Permissions.CMD_EXPSPLIT_MAXLEVEL);
            return true;
        }

        Player self = sender instanceof Player p ? p : null;

        // ── No target — the sender splits their own bar ──
        if (targetArg == null) {
            if (self == null) {
                CommandErrors.playerOnly(sender);
                return true;
            }
            SplitResult result = apply(self, maxLevel);
            reportSelf(sender, result);
            return true;
        }

        // ── -t all — every online player (confirmed through a dialog for players) ──
        if (targetArg.equalsIgnoreCase("all")) {
            if (!sender.hasPermission(Permissions.CMD_EXPSPLIT_OTHERS_ALL)) {
                CommandErrors.noPermission(sender, Permissions.CMD_EXPSPLIT_OTHERS_ALL);
                return true;
            }

            if (self == null) {
                // The console has no client-side dialog; it is a trusted sender.
                runAll(sender, maxLevel);
            } else {
                // Always confirm, with or without -l. The pending request carries
                // the -l cap into the confirmed execution.
                ExpSplitDialogHandler.begin(self, maxLevel);
            }
            return true;
        }

        // ── -t <player> — exactly one target ──
        Player target = Bukkit.getPlayerExact(targetArg);
        if (target == null) {
            sender.sendMessage(MessageUtil.parse(
                    msg("unknown_player", DEF_UNKNOWN_PLAYER).replace("%player%", targetArg)));
            return true;
        }

        boolean isSelf = target == self;
        if (!isSelf && !sender.hasPermission(Permissions.CMD_EXPSPLIT_OTHERS)) {
            CommandErrors.noPermission(sender, Permissions.CMD_EXPSPLIT_OTHERS);
            return true;
        }

        SplitResult result = apply(target, maxLevel);

        if (isSelf) {
            reportSelf(sender, result);
            return true;
        }

        switch (result.status()) {
            case SUCCESS -> {
                sender.sendMessage(MessageUtil.parse(
                        msg("other_success", DEF_OTHER_SUCCESS)
                                .replace("%target%", target.getName())
                                .replace("%xp%", String.valueOf(result.xp()))));
                notifyTarget(target, sender, result.xp());
                if (result.capped()) {
                    sender.sendMessage(MessageUtil.parse(
                            msg("warn_max_level_capped", DEF_MAX_LEVEL_CAPPED)
                                    .replace("%level%", String.valueOf(result.maxLevel()))
                                    .replace("%current%", String.valueOf(result.before()))));
                }
            }
            case NO_XP -> sender.sendMessage(MessageUtil.parse(
                    msg("other_no_xp", DEF_OTHER_NO_XP).replace("%target%", target.getName())));
            case INVENTORY_FULL -> sender.sendMessage(MessageUtil.parse(
                    msg("other_inventory_full", DEF_OTHER_INVENTORY_FULL)
                            .replace("%target%", target.getName())));
        }
        return true;
    }

    /**
     * Executes a mass split for every online player — the confirmed body of
     * {@code /ui expsplit -t all}. Called directly for the console and from
     * {@link ExpSplitDialogHandler} after the player confirms the dialog.
     * <p>
     * Each target acts on its own bar: the bottle goes into the target's
     * inventory and the target is notified with the executor's nickname (the
     * executor is skipped to avoid a duplicate self-notification).
     *
     * @param sender   who executed the command (player or console)
     * @param maxLevel the {@code -l} value, or {@code null}
     */
    public static void runAll(CommandSender sender, Integer maxLevel) {
        Player self = sender instanceof Player p ? p : null;

        int success = 0;
        int xpTotal = 0;
        int noXp = 0;
        int full = 0;
        int capped = 0;

        for (Player target : Bukkit.getOnlinePlayers()) {
            SplitResult result = apply(target, maxLevel);
            switch (result.status()) {
                case SUCCESS -> {
                    success++;
                    xpTotal += result.xp();
                    if (result.capped()) capped++;
                    if (target != self) notifyTarget(target, sender, result.xp());
                }
                case NO_XP -> noXp++;
                case INVENTORY_FULL -> full++;
            }
        }

        if (success > 0) {
            sender.sendMessage(MessageUtil.parse(
                    msg("all_success", DEF_ALL_SUCCESS)
                            .replace("%count%", String.valueOf(success))
                            .replace("%xp%", String.valueOf(xpTotal))));
        } else {
            sender.sendMessage(MessageUtil.parse(msg("no_xp", DEF_NO_XP)));
        }
        if (capped > 0) {
            sender.sendMessage(MessageUtil.parse(
                    msg("warn_max_level_capped_all", DEF_MAX_LEVEL_CAPPED_ALL)
                            .replace("%level%", String.valueOf(maxLevel))
                            .replace("%count%", String.valueOf(capped))));
        }
        if (noXp > 0) {
            sender.sendMessage(MessageUtil.parse(
                    msg("all_skipped_no_xp", DEF_ALL_SKIPPED_NO_XP)
                            .replace("%count%", String.valueOf(noXp))));
        }
        if (full > 0) {
            sender.sendMessage(MessageUtil.parse(
                    msg("all_skipped_inventory_full", DEF_ALL_SKIPPED_FULL)
                            .replace("%count%", String.valueOf(full))));
        }
    }

    /** Reports a self-split result to the sender, including the {@code -l} cap warning. */
    private static void reportSelf(CommandSender sender, SplitResult result) {
        switch (result.status()) {
            case NO_XP -> sender.sendMessage(MessageUtil.parse(msg("no_xp", DEF_NO_XP)));
            case INVENTORY_FULL -> sender.sendMessage(MessageUtil.parse(
                    msg("inventory_full", DEF_INVENTORY_FULL)));
            case SUCCESS -> {
                if (result.capped()) {
                    sender.sendMessage(MessageUtil.parse(
                            msg("warn_max_level_capped", DEF_MAX_LEVEL_CAPPED)
                                    .replace("%level%", String.valueOf(result.maxLevel()))
                                    .replace("%current%", String.valueOf(result.before()))));
                }
                String template = result.partial()
                        ? msg("split_success_partial", DEF_SPLIT_SUCCESS_PARTIAL)
                        : msg("split_success", DEF_SPLIT_SUCCESS);
                sender.sendMessage(MessageUtil.parse(
                        template.replace("%xp%", String.valueOf(result.xp()))
                                .replace("%levels%", String.valueOf(result.levels()))));
            }
        }
    }

    /** Tells a target that somebody else split their experience. */
    private static void notifyTarget(Player target, CommandSender executor, int xp) {
        target.sendMessage(MessageUtil.parse(
                msg("notified_by_other", DEF_NOTIFIED_BY_OTHER)
                        .replace("%executor%", executor.getName())
                        .replace("%xp%", String.valueOf(xp)),
                target));
    }

    private static void sendUsage(CommandSender sender) {
        sender.sendMessage(MessageUtil.parse(msg("usage", DEF_USAGE)));
    }

    /**
     * Parses the {@code -l} value.
     *
     * @return the whole level count (fractions are floored), or {@code null}
     *         for 0, negative, NaN, infinite and non-numeric values (and for
     *         fractions whose whole part is below 1)
     */
    static Integer parseMaxLevel(String value) {
        try {
            double parsed = Double.parseDouble(value);
            if (Double.isNaN(parsed) || Double.isInfinite(parsed)) return null;
            int level = (int) Math.floor(parsed);
            return level < 1 ? null : level;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /**
     * Splits {@code player}'s experience into a bottle.
     * <p>
     * With no cap the whole bar is packed. With {@code -l <lvl>} at most
     * {@code lvl} whole levels are taken from the top of the bar and the
     * remaining level + progress stay untouched; a cap &gt;= the current level
     * packs everything (and is flagged as {@link SplitResult#capped()}).
     * <p>
     * The inventory room is checked BEFORE any experience is taken, and the
     * bottle is added only after the bar was reduced.
     */
    private static SplitResult apply(Player player, Integer maxLevel) {
        int before = player.getLevel();
        float progress = player.getExp();
        int cap = maxLevel == null ? 0 : maxLevel;

        SplitPlan plan = plan(before, progress, cap);
        if (plan.amount() <= 0) {
            return new SplitResult(Status.NO_XP, 0, false, false, 0, cap, before);
        }

        if (player.getInventory().firstEmpty() == -1) {
            return new SplitResult(Status.INVENTORY_FULL, 0, false, false, 0, cap, before);
        }

        player.setLevel(plan.remainingLevel());
        player.setExp(plan.partial() ? progress : 0f);
        player.setTotalExperience(plan.remainingXp());
        player.getInventory().addItem(createBottle(plan.amount()));

        return new SplitResult(Status.SUCCESS, plan.amount(), plan.capped(), plan.partial(),
                plan.levels(), cap, before);
    }

    // ═══════════ bottle creation ═══════════

    /**
     * Builds an exp-split bottle charged with {@code xp}.
     *
     * @param xp amount of experience to store (must be positive)
     * @return the finished item, or a plain bottle when item meta is unavailable
     */
    public static ItemStack createBottle(int xp) {
        ItemStack bottle = new ItemStack(Material.EXPERIENCE_BOTTLE);
        ItemMeta meta = bottle.getItemMeta();
        if (meta == null) return bottle;

        meta.displayName(MessageUtil.parse(msg("bottle_name", DEF_BOTTLE_NAME)));

        List<net.kyori.adventure.text.Component> lore = new ArrayList<>();
        lore.add(MessageUtil.parse(
                msg("bottle_lore_contains", DEF_LORE_CONTAINS).replace("%xp%", String.valueOf(xp))));
        lore.add(MessageUtil.parse(msg("bottle_lore_hint", DEF_LORE_HINT)));
        meta.lore(lore);

        meta.getPersistentDataContainer().set(EXP_SPLIT_KEY, PersistentDataType.INTEGER, xp);
        bottle.setItemMeta(meta);
        return bottle;
    }

    // ═══════════ right-click: unpack ═══════════

    /**
     * Unpacks the stored experience on right-click.
     * <p>
     * The bottle is consumed from the hand it was used from, so an off-hand use
     * never eats the main-hand stack.
     *
     * @return true only when the charge was applied
     */
    public static boolean useBottle(Player player, ItemStack item, EquipmentSlot hand) {
        if (!isBottle(item)) return false;

        // Work on the live inventory stack — the event's copy is not authoritative
        ItemStack handItem = player.getInventory().getItem(hand);
        if (!isBottle(handItem)) return false;

        int amount = storedXp(handItem);
        if (amount <= 0) {
            player.sendMessage(MessageUtil.parse(msg("bottle_empty", DEF_BOTTLE_EMPTY), player));
            return false;
        }

        // Give the experience first, consume only afterwards
        player.giveExp(amount);

        if (handItem.getAmount() > 1) {
            handItem.setAmount(handItem.getAmount() - 1);
            player.getInventory().setItem(hand, handItem);
        } else {
            player.getInventory().setItem(hand, null);
        }

        player.sendMessage(MessageUtil.parse(
                msg("collect_success", DEF_COLLECT_SUCCESS).replace("%xp%", String.valueOf(amount)),
                player));
        return true;
    }

    // ═══════════ item checks ═══════════

    /**
     * Returns true when the item is an exp-split bottle: an EXPERIENCE_BOTTLE
     * (or a legacy GLASS_BOTTLE) tagged with a stored amount.
     */
    public static boolean isBottle(ItemStack item) {
        if (item == null) return false;
        Material type = item.getType();
        if (type != Material.EXPERIENCE_BOTTLE && type != Material.GLASS_BOTTLE) return false;
        return hasStoredXp(item);
    }

    /** @return the stored amount, or 0 when the item carries no exp-split tag. */
    public static int storedXp(ItemStack item) {
        if (!hasStoredXp(item)) return 0;
        ItemMeta meta = item.getItemMeta();
        if (meta == null) return 0;
        Integer stored = meta.getPersistentDataContainer().get(EXP_SPLIT_KEY, PersistentDataType.INTEGER);
        return stored == null ? 0 : Math.max(0, stored);
    }

    private static boolean hasStoredXp(ItemStack item) {
        if (item == null || !item.hasItemMeta()) return false;
        ItemMeta meta = item.getItemMeta();
        return meta != null
                && meta.getPersistentDataContainer().has(EXP_SPLIT_KEY, PersistentDataType.INTEGER);
    }

    // ═══════════ config helper ═══════════

    /** Reads {@code messages.expsplit.<key>} for the active language. */
    private static String msg(String key, String def) {
        return MessageUtil.raw("expsplit." + key, def);
    }

    // ═══════════ XP CALCULATION (Minecraft formula) ═══════════

    public static int getXpForLevel(int level) {
        if (level <= 15) return 2 * level + 7;
        if (level <= 30) return 5 * level - 38;
        return 9 * level - 158;
    }

    public static int getXpFromLevels(int level) {
        int total = 0;
        for (int i = 0; i < level; i++) {
            total += getXpForLevel(i);
        }
        return total;
    }

    public static NamespacedKey getExpSplitKey() {
        return EXP_SPLIT_KEY;
    }

    // ═══════════ TAB-COMPLETE ═══════════

    /** Suggests {@code -l}/{@code -t} and, after {@code -t}, player names + {@code all}. */
    public static List<String> tabComplete(CommandSender sender, String[] args) {
        List<String> result = new ArrayList<>();
        if (args.length <= 1) return result;

        String last = args[args.length - 1];
        String previous = args.length >= 2
                ? args[args.length - 2].toLowerCase(Locale.ROOT)
                : "";

        if (previous.equals("-t")) {
            if (sender.hasPermission(Permissions.CMD_EXPSPLIT_OTHERS_ALL)) {
                addIfMatches(result, "all", last);
            }
            if (sender.hasPermission(Permissions.CMD_EXPSPLIT_OTHERS)) {
                for (Player player : Bukkit.getOnlinePlayers()) {
                    addIfMatches(result, player.getName(), last);
                }
            }
            return result;
        }
        if (previous.equals("-l")) return result;

        boolean hasLevel = false;
        boolean hasTarget = false;
        for (int i = 1; i < args.length - 1; i++) {
            String arg = args[i].toLowerCase(Locale.ROOT);
            if (arg.equals("-l")) hasLevel = true;
            if (arg.equals("-t")) hasTarget = true;
        }

        if (!hasLevel && sender.hasPermission(Permissions.CMD_EXPSPLIT_MAXLEVEL)) {
            addIfMatches(result, "-l", last);
        }
        if (!hasTarget && (sender.hasPermission(Permissions.CMD_EXPSPLIT_OTHERS)
                || sender.hasPermission(Permissions.CMD_EXPSPLIT_OTHERS_ALL))) {
            addIfMatches(result, "-t", last);
        }
        return result;
    }

    private static void addIfMatches(List<String> result, String candidate, String partial) {
        if (candidate.toLowerCase(Locale.ROOT).startsWith(partial.toLowerCase(Locale.ROOT))
                && !result.contains(candidate)) {
            result.add(candidate);
        }
    }
}
