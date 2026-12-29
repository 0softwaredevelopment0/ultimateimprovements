package com.ultimateimprovements.display.hologram;

import com.ultimateimprovements.command.CommandErrors;
import com.ultimateimprovements.command.SubCommand;
import com.ultimateimprovements.core.Permissions;
import com.ultimateimprovements.util.MessageUtil;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * {@code /ui holograms} — hologram manager (Display addon).
 *
 * <pre>
 * /ui holograms create "&lt;name&gt;"                                  (MiniMessage allowed)
 * /ui holograms list [-p &lt;page&gt;]                               (5 per page, clickable tp)
 * /ui holograms remove "&lt;name&gt;"                                (exact symbol match)
 * /ui holograms modify &lt;name&gt; lines list [-p &lt;page&gt;]
 * /ui holograms modify &lt;name&gt; lines add &lt;number&gt; "&lt;text&gt;"
 * /ui holograms modify &lt;name&gt; lines change &lt;number&gt; "&lt;text&gt;"
 * /ui holograms modify &lt;name&gt; lines delete &lt;number&gt;
 * /ui holograms modify &lt;name&gt; parameters &lt;parameter&gt; set &lt;value&gt;
 * /ui holograms modify &lt;name&gt; parameters &lt;parameter&gt; reset
 * /ui holograms modify &lt;name&gt; move &lt;x&gt; &lt;y&gt; &lt;z&gt; [world]
 * </pre>
 *
 * Every command is OP-only by default (separate {@code ui.command.holograms.*} nodes).
 */
public final class HologramsSubcommand implements SubCommand {

    public HologramsSubcommand() {}

    @Override
    public String getName() {
        return "holograms";
    }

    @Override
    public boolean execute(CommandSender sender, String[] args) {
        if (args.length < 2) {
            usage(sender);
            return true;
        }
        String sub = args[1].toLowerCase(Locale.ROOT);
        return switch (sub) {
            case "create" -> create(sender, args);
            case "list" -> list(sender, args);
            case "remove", "delete" -> remove(sender, args);
            case "modify", "edit" -> modify(sender, args);
            case "help" -> {
                usage(sender);
                yield true;
            }
            default -> false;
        };
    }

    // =========================
    // CREATE
    // =========================

    private static boolean create(CommandSender sender, String[] args) {
        if (!require(sender, Permissions.CMD_HOLOGRAMS_CREATE)) return true;
        if (!(sender instanceof Player player)) {
            CommandErrors.playerOnly(sender);
            return true;
        }
        if (args.length < 3) {
            send(sender, "<red>❌ Usage: </red><white>/ui holograms create \"&lt;name&gt;\"</white>");
            return true;
        }
        String raw = args.length == 3
                ? args[2]
                : String.join(" ", Arrays.copyOfRange(args, 2, args.length));
        String name = unquote(raw);
        if (name.isEmpty()) {
            send(sender, "<red>❌ Hologram name cannot be empty.</red>");
            return true;
        }
        if (name.length() > 512) {
            send(sender, "<red>❌ Hologram name is too long (max 512 characters including MiniMessage tags).</red>");
            return true;
        }
        if (name.indexOf('\n') >= 0 || name.indexOf('\r') >= 0) {
            send(sender, "<red>❌ Hologram name cannot contain line breaks.</red>");
            return true;
        }
        if (!HologramManager.isValidMiniMessage(name)) {
            send(sender, "<red>❌ Invalid MiniMessage in the hologram name.</red>");
            return true;
        }
        if (HologramManager.existsExact(name)) {
            reply(sender, "<red>❌ A hologram named </red>", name,
                    " <red>already exists.</red>");
            return true;
        }

        Location location = player.getLocation();
        Hologram hologram = HologramManager.create(name, location);
        if (hologram == null) {
            send(sender, "<red>❌ Could not create the hologram (database or world error).</red>");
            return true;
        }
        reply(sender, "<green>✔</green> <white>Created hologram </white>", name,
                " <white>at </white><yellow>" + location.getWorld().getName() + " "
                        + num(location.getX()) + " " + num(location.getY()) + " "
                        + num(location.getZ()) + "</yellow><white>.</white>");
        return true;
    }

    // =========================
    // LIST
    // =========================

    private static boolean list(CommandSender sender, String[] args) {
        if (!require(sender, Permissions.CMD_HOLOGRAMS_LIST)) return true;

        int requestedPage = 1;
        if (args.length == 3) {
            if (args[2].equalsIgnoreCase("-p")) {
                send(sender, "<red>❌ Usage: </red><white>/ui holograms list [-p &lt;page&gt;]</white>");
                return true;
            }
            try {
                requestedPage = Integer.parseInt(args[2]);
            } catch (NumberFormatException e) {
                send(sender, "<red>❌ Usage: </red><white>/ui holograms list [-p &lt;page&gt;]</white>");
                return true;
            }
        } else if (args.length >= 4) {
            if (!args[2].equalsIgnoreCase("-p") || args.length > 4) {
                send(sender, "<red>❌ Usage: </red><white>/ui holograms list [-p &lt;page&gt;]</white>");
                return true;
            }
            try {
                requestedPage = Integer.parseInt(args[3]);
            } catch (NumberFormatException e) {
                send(sender, "<red>❌ Invalid page number: </red><yellow>" + args[3] + "</yellow>");
                return true;
            }
        }

        List<Hologram> all = HologramManager.listSorted();
        int totalPages = Math.max(1, (all.size() + HologramManager.PER_PAGE - 1) / HologramManager.PER_PAGE);
        int page = Math.max(1, Math.min(requestedPage, totalPages));
        int fromIndex = (page - 1) * HologramManager.PER_PAGE;
        int toIndex = Math.min(fromIndex + HologramManager.PER_PAGE, all.size());
        List<Hologram> pageHolograms = all.subList(fromIndex, toIndex);

        send(sender, "<dark_gray>┏━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━┓");
        send(sender, "<dark_gray>┃  <gold>✦ <white>Holograms <gray>— <yellow>"
                + all.size() + "</yellow> <dark_gray>(page " + page + "/" + totalPages + ")");
        send(sender, "<dark_gray>┣━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━┫");

        if (pageHolograms.isEmpty()) {
            send(sender, "<dark_gray>┃  <gray>No holograms created yet.");
        } else {
            for (int i = 0; i < pageHolograms.size(); i++) {
                Hologram hologram = pageHolograms.get(i);
                String tpCommand = tpCommand(hologram);
                HoverEvent<Component> tpHover = HoverEvent.showText(
                        MessageUtil.parse("<gray>Teleport to this hologram</gray>"));

                Component namePart = Component.text()
                        .append(HologramManager.safeParse(hologram.getName()))
                        .clickEvent(ClickEvent.runCommand(tpCommand))
                        .hoverEvent(tpHover)
                        .build();

                Component coordsPart = Component.text(
                                num(hologram.getX()) + ", " + num(hologram.getY()) + ", " + num(hologram.getZ()))
                        .color(NamedTextColor.WHITE)
                        .clickEvent(ClickEvent.runCommand(tpCommand))
                        .hoverEvent(tpHover);

                Component worldPart = Component.text(hologram.getWorldName())
                        .color(NamedTextColor.WHITE)
                        .clickEvent(ClickEvent.runCommand(tpCommand))
                        .hoverEvent(tpHover);

                Component line = Component.text("┃  ").color(NamedTextColor.DARK_GRAY)
                        .append(Component.text("#" + (fromIndex + i + 1) + " ").color(NamedTextColor.YELLOW))
                        .append(namePart)
                        .append(MessageUtil.parse(" <dark_gray>· <gray>World: </gray>"))
                        .append(worldPart)
                        .append(MessageUtil.parse(" <dark_gray>· </dark_gray>"))
                        .append(coordsPart)
                        .append(MessageUtil.parse(" <dark_gray>(" + hologram.getLines().size() + " lines)</dark_gray>"));
                sender.sendMessage(line);
            }
        }

        send(sender, "<dark_gray>┣━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━┫");

        Component footer = MessageUtil.parse("<dark_gray>┃  <gray>Page <yellow>" + page
                + "<gray>/" + totalPages + "   ");
        footer = footer.append(page > 1
                ? pageButton("[<]", "/ui holograms list -p " + (page - 1), "Previous page", NamedTextColor.YELLOW)
                : MessageUtil.parse("<dark_gray>[<]"));
        footer = footer.append(MessageUtil.parse("  "));
        footer = footer.append(page < totalPages
                ? pageButton("[>]", "/ui holograms list -p " + (page + 1), "Next page", NamedTextColor.YELLOW)
                : MessageUtil.parse("<dark_gray>[>]"));
        sender.sendMessage(footer);
        send(sender, "<dark_gray>┗━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━┛");
        return true;
    }

    private static Component pageButton(String label, String command, String hover, NamedTextColor color) {
        return Component.text(label)
                .color(color)
                .clickEvent(ClickEvent.runCommand(command))
                .hoverEvent(HoverEvent.showText(MessageUtil.parse("<gray>" + hover + "</gray>")));
    }

    private static String tpCommand(Hologram hologram) {
        return "/execute in " + dimensionKey(hologram) + " run tp @s "
                + num(hologram.getX()) + " " + num(hologram.getY()) + " " + num(hologram.getZ());
    }

    private static String dimensionKey(Hologram hologram) {
        World world = hologram.getWorld();
        if (world != null) {
            NamespacedKey key = world.getKey();
            if (key != null) return key.getNamespace() + ":" + key.getKey();
        }
        String name = hologram.getWorldName();
        if (name.equalsIgnoreCase("world")) return "minecraft:overworld";
        if (name.equalsIgnoreCase("world_nether")) return "minecraft:the_nether";
        if (name.equalsIgnoreCase("world_the_end")) return "minecraft:the_end";
        return name.contains(":") ? name : "minecraft:" + name;
    }

    // =========================
    // REMOVE
    // =========================

    private static boolean remove(CommandSender sender, String[] args) {
        if (!require(sender, Permissions.CMD_HOLOGRAMS_REMOVE)) return true;
        if (args.length < 3) {
            send(sender, "<red>❌ Usage: </red><white>/ui holograms remove \"&lt;name&gt;\"</white>");
            return true;
        }
        // Exact raw name: joined from args and unquoted, NOT parsed as MiniMessage.
        String joined = String.join(" ", Arrays.copyOfRange(args, 2, args.length));
        String name = unquote(joined);
        Hologram hologram = HologramManager.byNameExact(name);
        if (hologram == null) {
            notFound(sender, name);
            return true;
        }
        HologramManager.remove(name);
        reply(sender, "<green>✔</green> <white>Removed hologram </white>", name, "<white>.</white>");
        return true;
    }

    // =========================
    // MODIFY
    // =========================

    private static boolean modify(CommandSender sender, String[] args) {
        if (!require(sender, Permissions.CMD_HOLOGRAMS_MODIFY)) return true;
        if (args.length < 4) {
            sendModifyUsage(sender);
            return true;
        }
        String name = unquote(args[2]);
        Hologram hologram = HologramManager.byNameExact(name);
        if (hologram == null) {
            notFound(sender, name);
            return true;
        }
        String section = args[3].toLowerCase(Locale.ROOT);
        return switch (section) {
            case "lines" -> modifyLine(sender, hologram, args);
            case "parameters", "parameter", "params", "param" -> modifyParameters(sender, hologram, args);
            case "move", "teleport" -> modifyMove(sender, hologram, args);
            default -> {
                sendModifyUsage(sender);
                yield true;
            }
        };
    }

    // ── lines ──

    private static boolean modifyLine(CommandSender sender, Hologram hologram, String[] args) {
        if (args.length < 5) {
            sendLineUsage(sender, hologram);
            return true;
        }
        String action = args[4].toLowerCase(Locale.ROOT);
        return switch (action) {
            case "list" -> lineList(sender, hologram, args);
            case "add", "insert" -> lineAdd(sender, hologram, args);
            case "change", "set", "replace" -> lineChange(sender, hologram, args);
            case "delete", "remove" -> lineDelete(sender, hologram, args);
            default -> {
                sendLineUsage(sender, hologram);
                yield true;
            }
        };
    }

    private static boolean lineList(CommandSender sender, Hologram hologram, String[] args) {
        int requestedPage = 1;
        if (args.length == 6) {
            if (args[5].equalsIgnoreCase("-p")) {
                send(sender, "<red>❌ Usage: </red><white>/ui holograms modify \"&lt;name&gt;\" lines list [-p &lt;page&gt;]</white>");
                return true;
            }
            try {
                requestedPage = Integer.parseInt(args[5]);
            } catch (NumberFormatException e) {
                send(sender, "<red>❌ Usage: </red><white>/ui holograms modify \"&lt;name&gt;\" lines list [-p &lt;page&gt;]</white>");
                return true;
            }
        } else if (args.length >= 7) {
            if (!args[5].equalsIgnoreCase("-p") || args.length > 7) {
                send(sender, "<red>❌ Usage: </red><white>/ui holograms modify \"&lt;name&gt;\" lines list [-p &lt;page&gt;]</white>");
                return true;
            }
            try {
                requestedPage = Integer.parseInt(args[6]);
            } catch (NumberFormatException e) {
                send(sender, "<red>❌ Invalid page number: </red><yellow>" + args[6] + "</yellow>");
                return true;
            }
        }

        List<String> lines = hologram.getLines();
        int perPage = HologramManager.PER_PAGE;
        int totalPages = Math.max(1, (lines.size() + perPage - 1) / perPage);
        int page = Math.max(1, Math.min(requestedPage, totalPages));
        int fromIndex = (page - 1) * perPage;
        int toIndex = Math.min(fromIndex + perPage, lines.size());
        String quotedName = quoteForCommand(hologram.getName());

        send(sender, "<dark_gray>┏━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━┓");
        Component header = MessageUtil.parse("<dark_gray>┃  <gold>✦ <white>Lines of </white>")
                .append(HologramManager.safeParse(hologram.getName()))
                .append(MessageUtil.parse(" <dark_gray>(page " + page + "/" + totalPages + ")"));
        sender.sendMessage(header);
        send(sender, "<dark_gray>┣━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━┫");

        if (lines.isEmpty()) {
            send(sender, "<dark_gray>┃  <gray>No lines yet.");
        } else {
            for (int i = fromIndex; i < toIndex; i++) {
                int number = i + 1;
                String raw = lines.get(i);
                String editCommand = "/ui holograms modify " + quotedName
                        + " lines change " + number + " \"" + raw + "\"";
                String removeCommand = "/ui holograms modify " + quotedName
                        + " lines delete " + number;

                Component editButton = Component.text("[edit]")
                        .color(NamedTextColor.GREEN)
                        .clickEvent(ClickEvent.suggestCommand(editCommand))
                        .hoverEvent(HoverEvent.showText(MessageUtil.parse(
                                "<gray>Click to suggest the edit command</gray>")));
                Component removeButton = Component.text("[remove]")
                        .color(NamedTextColor.RED)
                        .clickEvent(ClickEvent.suggestCommand(removeCommand))
                        .hoverEvent(HoverEvent.showText(MessageUtil.parse(
                                "<gray>Click to suggest the remove command</gray>")));

                Component row = MessageUtil.parse("<dark_gray>┃  <yellow>#" + number
                                + "</yellow> <dark_gray>·</dark_gray> ")
                        .append(HologramManager.safeParse(raw))
                        .append(MessageUtil.parse("  "))
                        .append(editButton)
                        .append(MessageUtil.parse(" "))
                        .append(removeButton);
                sender.sendMessage(row);
            }
        }

        if (page == totalPages) {
            String createCommand = "/ui holograms modify " + quotedName
                    + " lines add " + (lines.size() + 1) + " \"\"";
            Component createButton = Component.text("[+ Create new line]")
                    .color(NamedTextColor.GREEN)
                    .clickEvent(ClickEvent.suggestCommand(createCommand))
                    .hoverEvent(HoverEvent.showText(MessageUtil.parse(
                            "<gray>Click to suggest the create line command</gray>")));
            sender.sendMessage(MessageUtil.parse("<dark_gray>┃  ").append(createButton));
        }

        send(sender, "<dark_gray>┣━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━┫");

        Component footer = MessageUtil.parse("<dark_gray>┃  <gray>Page <yellow>" + page
                + "<gray>/" + totalPages + "   ");
        footer = footer.append(page > 1
                ? pageButton("[<]", "/ui holograms modify " + quotedName + " lines list -p " + (page - 1),
                        "Previous page", NamedTextColor.YELLOW)
                : MessageUtil.parse("<dark_gray>[<]"));
        footer = footer.append(MessageUtil.parse("  "));
        footer = footer.append(page < totalPages
                ? pageButton("[>]", "/ui holograms modify " + quotedName + " lines list -p " + (page + 1),
                        "Next page", NamedTextColor.YELLOW)
                : MessageUtil.parse("<dark_gray>[>]"));
        sender.sendMessage(footer);
        send(sender, "<dark_gray>┗━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━┛");
        return true;
    }

    private static boolean lineAdd(CommandSender sender, Hologram hologram, String[] args) {
        if (args.length < 7) {
            send(sender, "<red>❌ Usage: </red><white>/ui holograms modify \"&lt;name&gt;\" lines add &lt;number&gt; \"&lt;text&gt;\"</white>");
            return true;
        }
        Integer number = parsePositiveInt(args[5]);
        if (number == null) {
            send(sender, "<red>❌ Invalid line number: </red><yellow>" + args[5] + "</yellow>");
            return true;
        }
        int size = hologram.getLines().size();
        if (number < 1 || number > size + 1) {
            send(sender, "<red>❌ Line number must be between 1 and </red><yellow>" + (size + 1)
                    + "</yellow><red>.</red>");
            return true;
        }
        String text = joinText(args, 6);
        if (!validateText(sender, text)) return true;
        hologram.getLines().add(number - 1, text);
        HologramManager.persistAndRefresh(hologram);
        reply(sender, "<green>✔</green> <white>Added line </white><yellow>" + number
                + "</yellow><white> to </white>", hologram.getName(), "<white>.</white>");
        showLines(sender, hologram);
        return true;
    }

    private static boolean lineChange(CommandSender sender, Hologram hologram, String[] args) {
        if (args.length < 7) {
            send(sender, "<red>❌ Usage: </red><white>/ui holograms modify \"&lt;name&gt;\" lines change &lt;number&gt; \"&lt;text&gt;\"</white>");
            return true;
        }
        Integer number = parsePositiveInt(args[5]);
        if (number == null) {
            send(sender, "<red>❌ Invalid line number: </red><yellow>" + args[5] + "</yellow>");
            return true;
        }
        int size = hologram.getLines().size();
        if (number < 1 || number > size) {
            send(sender, "<red>❌ Line number must be between 1 and </red><yellow>" + size
                    + "</yellow><red>.</red>");
            return true;
        }
        String text = joinText(args, 6);
        if (!validateText(sender, text)) return true;
        hologram.getLines().set(number - 1, text);
        HologramManager.persistAndRefresh(hologram);
        reply(sender, "<green>✔</green> <white>Changed line </white><yellow>" + number
                + "</yellow><white> of </white>", hologram.getName(), "<white>.</white>");
        showLines(sender, hologram);
        return true;
    }

    private static boolean lineDelete(CommandSender sender, Hologram hologram, String[] args) {
        if (args.length < 6) {
            send(sender, "<red>❌ Usage: </red><white>/ui holograms modify \"&lt;name&gt;\" lines delete &lt;number&gt;</white>");
            return true;
        }
        Integer number = parsePositiveInt(args[5]);
        if (number == null) {
            send(sender, "<red>❌ Invalid line number: </red><yellow>" + args[5] + "</yellow>");
            return true;
        }
        int size = hologram.getLines().size();
        if (number < 1 || number > size) {
            send(sender, "<red>❌ Line number must be between 1 and </red><yellow>" + size
                    + "</yellow><red>.</red>");
            return true;
        }
        hologram.getLines().remove(number - 1);
        HologramManager.persistAndRefresh(hologram);
        reply(sender, "<green>✔</green> <white>Deleted line </white><yellow>" + number
                + "</yellow><white> from </white>", hologram.getName(),
                "<white> (remaining lines renumbered).</white>");
        showLines(sender, hologram);
        return true;
    }

    private static boolean validateText(CommandSender sender, String text) {
        if (text.indexOf('\n') >= 0 || text.indexOf('\r') >= 0) {
            send(sender, "<red>❌ A line cannot contain line breaks — use separate lines instead.</red>");
            return false;
        }
        if (!HologramManager.isValidMiniMessage(text)) {
            send(sender, "<red>❌ Invalid MiniMessage text.</red>");
            return false;
        }
        return true;
    }

    private static void showLines(CommandSender sender, Hologram hologram) {
        List<String> lines = hologram.getLines();
        if (lines.isEmpty()) {
            send(sender, "<gray>Lines: <dark_gray>(none — the hologram is empty)</dark_gray>");
            return;
        }
        send(sender, "<gray>Lines of " + lines.size() + ":");
        for (int i = 0; i < lines.size(); i++) {
            Component line = Component.text("  " + (i + 1) + ". ").color(NamedTextColor.DARK_GRAY)
                    .append(HologramManager.safeParse(lines.get(i)));
            sender.sendMessage(line);
        }
    }

    // ── parameters ──

    private static boolean modifyParameters(CommandSender sender, Hologram hologram, String[] args) {
        if (args.length < 5) {
            showParameters(sender, hologram);
            return true;
        }
        HologramParameter parameter = HologramParameter.byKey(args[4]);
        if (parameter == null) {
            send(sender, "<red>❌ Unknown parameter: </red><yellow>" + args[4]
                    + "</yellow><red>. Available: </red><white>" + HologramParameter.allKeysText() + "</white>");
            return true;
        }
        if (args.length < 6) {
            send(sender, "<red>❌ Usage: </red><white>/ui holograms modify \"&lt;name&gt;\" parameters "
                    + parameter.key() + " &lt;set|reset&gt; [value]</white>");
            return true;
        }
        String mode = args[5].toLowerCase(Locale.ROOT);
        if (mode.equals("reset")) {
            boolean hadOverride = hologram.getParameters().remove(parameter.key()) != null;
            HologramManager.persistAndRefresh(hologram);
            String defaultText = parameter.defaultValue() == null ? "vanilla" : parameter.defaultValue();
            reply(sender, "<green>✔</green> <white>Reset </white><yellow>" + parameter.key()
                    + "</yellow><white> of </white>", hologram.getName(),
                    "<white> to default </white><yellow>" + defaultText + "</yellow><white>"
                            + (hadOverride ? "." : " (was already default).") + "</white>");
            return true;
        }
        if (mode.equals("set")) {
            if (args.length < 7) {
                send(sender, "<red>❌ Usage: </red><white>/ui holograms modify \"&lt;name&gt;\" parameters "
                        + parameter.key() + " set &lt;value&gt;</white>");
                return true;
            }
            String rawValue = unquote(String.join(" ", Arrays.copyOfRange(args, 6, args.length)));
            String canonical = parameter.validate(rawValue);
            if (canonical == null) {
                send(sender, "<red>❌ Invalid value for </red><yellow>" + parameter.key()
                        + "</yellow><red>: </red><yellow>" + rawValue + "</yellow>");
                send(sender, "<gray>Expected: </gray><white>" + parameter.description() + "</white>");
                return true;
            }
            hologram.getParameters().put(parameter.key(), canonical);
            HologramManager.persistAndRefresh(hologram);
            reply(sender, "<green>✔</green> <white>Set </white><yellow>" + parameter.key()
                    + "</yellow><white> = </white><yellow>" + canonical + "</yellow><white> on </white>",
                    hologram.getName(), "<white>.</white>");
            return true;
        }
        send(sender, "<red>❌ Usage: </red><white>/ui holograms modify \"&lt;name&gt;\" parameters "
                + parameter.key() + " &lt;set|reset&gt; [value]</white>");
        return true;
    }

    private static void showParameters(CommandSender sender, Hologram hologram) {
        send(sender, "<dark_gray>────────── <white>Parameters of </white>"
                + hologram.getName() + " <dark_gray>──────────");
        for (HologramParameter parameter : HologramParameter.values()) {
            String effective = parameter.effective(hologram.getParameters());
            boolean custom = hologram.getParameters().containsKey(parameter.key());
            Component line = MessageUtil.parse("<dark_gray>  • <yellow>" + parameter.key()
                            + "</yellow> <gray>= </gray>")
                    .append(Component.text(effective == null ? "vanilla" : effective)
                            .color(NamedTextColor.WHITE))
                    .append(MessageUtil.parse(custom
                            ? " <green>(custom)</green>"
                            : " <dark_gray>(default)</dark_gray>"))
                    .append(MessageUtil.parse(" <dark_gray>— <gray>" + parameter.description() + "</gray>"));
            sender.sendMessage(line);
        }
        send(sender, "<gray>Change: </gray><white>/ui holograms modify \"&lt;name&gt;\" parameters "
                + "&lt;parameter&gt; set &lt;value&gt; | reset</white>");
    }

    // ── move ──

    private static boolean modifyMove(CommandSender sender, Hologram hologram, String[] args) {
        if (args.length < 7) {
            sendMoveUsage(sender);
            return true;
        }
        Player player = sender instanceof Player p ? p : null;
        Double x = parseCoordinate(sender, args[4], player != null ? player.getX() : 0, player != null);
        if (x == null) return true;
        Double y = parseCoordinate(sender, args[5], player != null ? player.getY() : 0, player != null);
        if (y == null) return true;
        Double z = parseCoordinate(sender, args[6], player != null ? player.getZ() : 0, player != null);
        if (z == null) return true;

        World world;
        if (args.length >= 8) {
            String worldArg = unquote(String.join(" ", Arrays.copyOfRange(args, 7, args.length)));
            world = resolveWorld(worldArg);
            if (world == null) {
                List<String> names = new ArrayList<>();
                for (World w : Bukkit.getWorlds()) names.add(w.getName());
                send(sender, "<red>❌ Unknown world: </red><yellow>" + worldArg
                        + "</yellow><gray>. Available: " + String.join(", ", names) + "</gray>");
                return true;
            }
        } else if (player != null) {
            world = player.getWorld();
        } else {
            send(sender, "<red>❌ Console must specify the world: </red><white>/ui holograms modify \"&lt;name&gt;\" "
                    + "move &lt;x&gt; &lt;y&gt; &lt;z&gt; &lt;world&gt;</white>");
            return true;
        }

        HologramManager.move(hologram, world.getName(), x, y, z);
        reply(sender, "<green>✔</green> <white>Moved hologram </white>", hologram.getName(),
                " <white>to </white><yellow>" + world.getName() + " " + num(x) + " " + num(y) + " "
                        + num(z) + "</yellow><white>.</white>");
        return true;
    }

    private static Double parseCoordinate(CommandSender sender, String token, double base, boolean playerAvailable) {
        try {
            double value;
            if (token.startsWith("~")) {
                if (!playerAvailable) {
                    send(sender, "<red>❌ Relative coordinates (~) require a player sender.</red>");
                    return null;
                }
                if (token.length() == 1) {
                    value = base;
                } else {
                    value = base + Double.parseDouble(token.substring(1));
                }
            } else {
                value = Double.parseDouble(token);
            }
            if (Double.isNaN(value) || Double.isInfinite(value)) {
                send(sender, "<red>❌ Invalid coordinate: </red><yellow>" + token + "</yellow>");
                return null;
            }
            return value;
        } catch (NumberFormatException e) {
            send(sender, "<red>❌ Invalid coordinate: </red><yellow>" + token + "</yellow>");
            return null;
        }
    }

    private static World resolveWorld(String token) {
        if (token == null || token.isBlank()) return null;
        for (World world : Bukkit.getWorlds()) {
            if (world.getName().equalsIgnoreCase(token)) return world;
        }
        for (World world : Bukkit.getWorlds()) {
            NamespacedKey key = world.getKey();
            if (key != null && (key.toString().equalsIgnoreCase(token)
                    || (key.getNamespace() + ":" + key.getKey()).equalsIgnoreCase(token))) {
                return world;
            }
        }
        return null;
    }

    // =========================
    // TAB COMPLETE
    // =========================

    @Override
    public List<String> tabComplete(CommandSender sender, String[] args) {
        if (args.length == 2) {
            List<String> out = new ArrayList<>();
            if (can(sender, Permissions.CMD_HOLOGRAMS_CREATE)) out.add("create");
            if (can(sender, Permissions.CMD_HOLOGRAMS_LIST)) out.add("list");
            if (can(sender, Permissions.CMD_HOLOGRAMS_REMOVE)) out.add("remove");
            if (can(sender, Permissions.CMD_HOLOGRAMS_MODIFY)) out.add("modify");
            out.add("help");
            return out;
        }

        String sub = args[1].toLowerCase(Locale.ROOT);
        if (args.length == 3) {
            if (sub.equals("remove") || sub.equals("delete")) return quotedNames();
            if (sub.equals("modify") || sub.equals("edit")) return quotedNames();
            if (sub.equals("list")) return List.of("-p");
            return List.of("");
        }

        if (sub.equals("list")) {
            if (args.length == 4 && args[2].equalsIgnoreCase("-p")) {
                List<Hologram> all = HologramManager.listSorted();
                int totalPages = Math.max(1,
                        (all.size() + HologramManager.PER_PAGE - 1) / HologramManager.PER_PAGE);
                List<String> pages = new ArrayList<>();
                for (int i = 1; i <= totalPages; i++) pages.add(String.valueOf(i));
                return pages;
            }
            return List.of("");
        }

        if (!sub.equals("modify") && !sub.equals("edit")) return List.of("");

        Hologram hologram = HologramManager.byNameExact(unquote(args[2]));
        if (args.length == 4) {
            return new ArrayList<>(List.of("lines", "parameters", "move"));
        }
        String section = args[3].toLowerCase(Locale.ROOT);

        if (section.equals("lines")) {
            if (args.length == 5) return new ArrayList<>(List.of("list", "add", "change", "delete"));
            if (args.length == 6) {
                String action = args[4].toLowerCase(Locale.ROOT);
                if (action.equals("list")) return List.of("-p");
                if (hologram != null && isLineAction(action)) return lineNumbers(hologram, action);
                return List.of("");
            }
            if (args.length == 7 && args[4].equalsIgnoreCase("list")
                    && args[5].equalsIgnoreCase("-p") && hologram != null) {
                int totalPages = Math.max(1,
                        (hologram.getLines().size() + HologramManager.PER_PAGE - 1) / HologramManager.PER_PAGE);
                List<String> pages = new ArrayList<>();
                for (int i = 1; i <= totalPages; i++) pages.add(String.valueOf(i));
                return pages;
            }
            return List.of("");
        }

        if (section.equals("parameters") || section.equals("parameter")
                || section.equals("params") || section.equals("param")) {
            if (args.length == 5) return HologramParameter.keys();
            if (args.length == 6) {
                if (HologramParameter.byKey(args[4]) == null) return List.of("");
                return new ArrayList<>(List.of("set", "reset"));
            }
            if (args.length == 7) {
                HologramParameter parameter = HologramParameter.byKey(args[4]);
                if (parameter == null) return List.of("");
                if (args[5].equalsIgnoreCase("set")) return new ArrayList<>(parameter.suggestions());
                return List.of("");
            }
            return List.of("");
        }

        if (section.equals("move") || section.equals("teleport")) {
            if (args.length == 5 || args.length == 6 || args.length == 7) {
                return sender instanceof Player ? List.of("~") : List.of("");
            }
            if (args.length == 8) {
                List<String> worlds = new ArrayList<>();
                for (World world : Bukkit.getWorlds()) worlds.add(world.getName());
                return worlds.isEmpty() ? List.of("") : worlds;
            }
            return List.of("");
        }

        return List.of("");
    }

    private static boolean isLineAction(String action) {
        return action.equals("add") || action.equals("insert")
                || action.equals("change") || action.equals("set") || action.equals("replace")
                || action.equals("delete") || action.equals("remove");
    }

    private static List<String> lineNumbers(Hologram hologram, String action) {
        int max;
        if (action.equals("add") || action.equals("insert")) {
            max = hologram.getLines().size() + 1;
        } else if (action.equals("delete") || action.equals("remove")) {
            max = hologram.getLines().size();
        } else {
            max = hologram.getLines().size();
        }
        if (max <= 0) return List.of("");
        List<String> out = new ArrayList<>(max);
        for (int i = 1; i <= max; i++) out.add(String.valueOf(i));
        return out;
    }

    private static List<String> quotedNames() {
        List<String> names = HologramManager.namesSorted();
        if (names.isEmpty()) return List.of("");
        List<String> out = new ArrayList<>(names.size());
        for (String name : names) out.add(quoteForCommand(name));
        return out;
    }

    // =========================
    // USAGE / HELPERS
    // =========================

    private static boolean can(CommandSender sender, String specific) {
        return sender.hasPermission(Permissions.CMD_HOLOGRAMS) || sender.hasPermission(specific);
    }

    private static boolean require(CommandSender sender, String specific) {
        if (can(sender, specific)) return true;
        CommandErrors.noPermission(sender, specific);
        return false;
    }

    private static void send(CommandSender sender, String miniMessage) {
        sender.sendMessage(MessageUtil.parse(MessageUtil.PREFIX + miniMessage));
    }

    private static void reply(CommandSender sender, String prefixMini, String rawHologramName, String suffixMini) {
        Component message = MessageUtil.parse(MessageUtil.PREFIX + prefixMini)
                .append(HologramManager.safeParse(rawHologramName))
                .append(MessageUtil.parse(suffixMini));
        sender.sendMessage(message);
    }

    private static void notFound(CommandSender sender, String name) {
        sender.sendMessage(MessageUtil.parse(MessageUtil.PREFIX
                + "<red>❌ No hologram named </red>")
                .append(Component.text(name).color(NamedTextColor.YELLOW))
                .append(MessageUtil.parse("<red> was found (exact symbol match required).</red>")));
    }

    private static void usage(CommandSender sender) {
        send(sender, "<dark_gray>────────── <white>Holograms</white> <dark_gray>──────────");
        send(sender, "<gray>/ui holograms </gray><yellow>create</yellow><gray> \"&lt;name&gt;\"</gray>");
        send(sender, "<gray>/ui holograms </gray><yellow>list</yellow><gray> [-p &lt;page&gt;]</gray>");
        send(sender, "<gray>/ui holograms </gray><yellow>remove</yellow><gray> \"&lt;name&gt;\"</gray>");
        send(sender, "<gray>/ui holograms </gray><yellow>modify</yellow><gray> &lt;name&gt; lines &lt;list|add|change|delete&gt; ...</gray>");
        send(sender, "<gray>/ui holograms </gray><yellow>modify</yellow><gray> &lt;name&gt; parameters &lt;parameter&gt; &lt;set|reset&gt; [value]</gray>");
        send(sender, "<gray>/ui holograms </gray><yellow>modify</yellow><gray> &lt;name&gt; move &lt;x&gt; &lt;y&gt; &lt;z&gt; [world]</gray>");
        send(sender, "<dark_gray>Parameters: </dark_gray><white>" + HologramParameter.allKeysText() + "</white>");
        send(sender, "<dark_gray>Lines are 1-based and renumber automatically. Use quotes for names/text with spaces.</dark_gray>");
    }

    private static void sendModifyUsage(CommandSender sender) {
        send(sender, "<red>❌ Usage: </red><white>/ui holograms modify \"&lt;name&gt;\" "
                + "&lt;lines|parameters|move&gt; ...</white>");
    }

    private static void sendLineUsage(CommandSender sender, Hologram hologram) {
        send(sender, "<gray>/ui holograms modify \"&lt;name&gt;\" lines </gray><yellow>list|add|change|delete</yellow>"
                + "<gray> &lt;number&gt; [text]</gray> <dark_gray>(lines: "
                + hologram.getLines().size() + ")</dark_gray>");
    }

    private static void sendMoveUsage(CommandSender sender) {
        send(sender, "<red>❌ Usage: </red><white>/ui holograms modify \"&lt;name&gt;\" "
                + "move &lt;x&gt; &lt;y&gt; &lt;z&gt; [world]</white>");
    }

    private static String unquote(String value) {
        if (value == null) return "";
        String trimmed = value.trim();
        if (trimmed.length() >= 2 && trimmed.startsWith("\"") && trimmed.endsWith("\"")) {
            return trimmed.substring(1, trimmed.length() - 1);
        }
        return trimmed;
    }

    private static String quoteForCommand(String value) {
        if (value == null) return "\"\"";
        return value.indexOf(' ') >= 0 ? "\"" + value + "\"" : value;
    }

    private static String joinText(String[] args, int from) {
        String joined = String.join(" ", Arrays.copyOfRange(args, from, args.length));
        return unquote(joined);
    }

    private static Integer parsePositiveInt(String raw) {
        try {
            return Integer.parseInt(raw);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static String num(double value) {
        String text = String.format(Locale.ROOT, "%.3f", value);
        if (text.contains(".")) {
            text = text.replaceAll("0+$", "");
            if (text.endsWith(".")) text = text.substring(0, text.length() - 1);
        }
        return text;
    }
}
