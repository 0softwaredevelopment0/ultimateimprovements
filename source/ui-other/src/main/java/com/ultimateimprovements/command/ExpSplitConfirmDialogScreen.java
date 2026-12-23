package com.ultimateimprovements.command;

import com.ultimateimprovements.config.MessagesManager;
import com.ultimateimprovements.util.ConsoleLogger;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.minecraft.core.Holder;
import net.minecraft.resources.Identifier;
import net.minecraft.server.dialog.ActionButton;
import net.minecraft.server.dialog.CommonButtonData;
import net.minecraft.server.dialog.CommonDialogData;
import net.minecraft.server.dialog.DialogAction;
import net.minecraft.server.dialog.MultiActionDialog;
import net.minecraft.server.dialog.action.CustomAll;
import net.minecraft.server.dialog.body.PlainMessage;
import net.minecraft.server.level.ServerPlayer;
import org.bukkit.craftbukkit.entity.CraftPlayer;
import org.bukkit.entity.Player;

import java.util.List;
import java.util.Optional;

/**
 * ExpSplitConfirmDialogScreen — confirmation dialog for
 * {@code /ui expsplit -t all}.
 * <p>
 * The mass target operation is always confirmed through this screen, with or
 * without the {@code -l} flag. The body states how many players will be
 * affected, the level cap (if any), and when the dialog expires.
 * <p>
 * Uses {@link DialogAction#CLOSE} (NOT {@code WAIT_FOR_RESPONSE}): the client
 * closes the window itself right after the click, so no «Waiting for server…»
 * screen appears. {@link #close(Player)} sends the clear-dialog packet as a
 * safety net (also used by the timeout).
 */
public final class ExpSplitConfirmDialogScreen {

    /** CustomAll action identifier — confirm the mass split. */
    public static final Identifier EXPSPLIT_CONFIRM_ALL_ID =
            Identifier.fromNamespaceAndPath("ultimateimprovements", "expsplit_confirm_all");
    /** CustomAll action identifier — abort the mass split. */
    public static final Identifier EXPSPLIT_CANCEL_ALL_ID =
            Identifier.fromNamespaceAndPath("ultimateimprovements", "expsplit_cancel_all");

    private static final MiniMessage MM = MiniMessage.miniMessage();

    private ExpSplitConfirmDialogScreen() {}

    /**
     * Opens the confirmation dialog.
     *
     * @param player         the executor
     * @param maxLevel       the {@code -l} value, or {@code null} when absent
     * @param timeoutSeconds how long the dialog stays valid
     */
    public static void open(Player player, Integer maxLevel, int timeoutSeconds) {
        if (!(player instanceof CraftPlayer craftPlayer)) {
            ConsoleLogger.warn("[ExpSplitDialog] Cannot open dialog for non-CraftPlayer: " + player.getName());
            return;
        }
        ServerPlayer serverPlayer = craftPlayer.getHandle();
        int online = org.bukkit.Bukkit.getOnlinePlayers().size();

        // ─── Titles ───
        net.minecraft.network.chat.Component title = toNative(MM.deserialize(
                MessagesManager.getString("expsplit.confirm_all_title",
                        "<gold>✦ Confirm Experience Split ✦</gold>")));
        net.minecraft.network.chat.Component externalTitle = toNative(MM.deserialize(
                MessagesManager.getString("expsplit.confirm_all_external_title",
                        "<gray>Split everyone's XP</gray>")));

        // ─── Body ───
        String bodyTemplate = maxLevel == null
                ? MessagesManager.getString("expsplit.confirm_all_body_no_level",
                        "<white>Split the experience of <yellow>%count%</yellow> online player(s) "
                                + "into their own inventories?</white>\n"
                                + "<dark_gray>This cannot be undone. Expires in <yellow>%seconds%</yellow> s.</dark_gray>")
                : MessagesManager.getString("expsplit.confirm_all_body",
                        "<white>Split the experience of <yellow>%count%</yellow> online player(s) "
                                + "into their own inventories?</white>\n"
                                + "<gray>Max level: <yellow>%level%</yellow> per player.</gray>\n"
                                + "<dark_gray>This cannot be undone. Expires in <yellow>%seconds%</yellow> s.</dark_gray>");
        String body = bodyTemplate
                .replace("%count%", String.valueOf(online))
                .replace("%level%", String.valueOf(maxLevel))
                .replace("%seconds%", String.valueOf(timeoutSeconds));
        net.minecraft.network.chat.Component bodyText = toNative(MM.deserialize(body));

        // ─── Buttons ───
        net.minecraft.network.chat.Component confirmLabel = toNative(MM.deserialize(
                MessagesManager.getString("expsplit.confirm_all_confirm_button",
                        "<green>✔ Split all</green>")));
        net.minecraft.network.chat.Component cancelLabel = toNative(MM.deserialize(
                MessagesManager.getString("expsplit.confirm_all_cancel_button",
                        "<red>❌ Cancel</red>")));

        ActionButton confirmBtn = new ActionButton(
                new CommonButtonData(confirmLabel, 150),
                Optional.of(new CustomAll(EXPSPLIT_CONFIRM_ALL_ID, Optional.empty())));
        ActionButton cancelBtn = new ActionButton(
                new CommonButtonData(cancelLabel, 150),
                Optional.of(new CustomAll(EXPSPLIT_CANCEL_ALL_ID, Optional.empty())));

        CommonDialogData data = new CommonDialogData(
                title,
                Optional.of(externalTitle),
                true,                            // canCloseWithEscape
                true,                            // pause
                DialogAction.CLOSE,              // client closes instantly (no "Waiting for server")
                List.of(new PlainMessage(bodyText, 310)),
                List.of());

        MultiActionDialog dialog = new MultiActionDialog(
                data,
                List.of(confirmBtn),
                Optional.of(cancelBtn),
                1);

        serverPlayer.openDialog(Holder.direct(dialog));
        ConsoleLogger.info("[ExpSplitDialog] Opened confirmation for " + player.getName()
                + " (-t all, maxLevel=" + maxLevel + ", timeout=" + timeoutSeconds + "s)");
    }

    /**
     * Closes the currently open dialog of a player (safety net). The primary
     * closing mechanism is {@link DialogAction#CLOSE}; this packet is sent for
     * state sync in case the client is still on a dialog screen.
     */
    public static void close(Player player) {
        if (!(player instanceof CraftPlayer craftPlayer)) return;
        if (craftPlayer.getHandle().connection == null) return;
        craftPlayer.getHandle().connection.send(
                net.minecraft.network.protocol.common.ClientboundClearDialogPacket.INSTANCE);
    }

    /** Converts an Adventure Component → Minecraft Component. */
    private static net.minecraft.network.chat.Component toNative(Component adv) {
        String legacy = net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer
                .legacySection().serialize(adv);
        return net.minecraft.network.chat.Component.literal(legacy);
    }
}
