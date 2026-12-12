package com.ultimateimprovements.mechanics.features.items;

import com.ultimateimprovements.core.Main;
import com.ultimateimprovements.util.ConsoleLogger;
import io.netty.channel.Channel;
import io.netty.channel.ChannelDuplexHandler;
import io.netty.channel.ChannelHandlerContext;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;

import java.lang.reflect.Method;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Drops the vanilla spear ATTACK packet while the player holds a WR Binder.
 * <p>
 * {@link WirelessBinderItem} already removes the piercing/kinetic weapon
 * components from the stack, but a client still sends
 * {@code ServerboundInteractPacket(ATTACK)} when the player left-clicks. The
 * binder is a menu item, so that attack must never reach the server: the packet
 * is intercepted in the Netty pipeline (before game logic) and silently
 * discarded. Swings and right-clicks are left alone — the Shift+RMB menu is
 * driven by {@code PlayerInteractEvent}.
 * <p>
 * Injection uses reflection, mirroring the anti-cheat's packet handler, so the
 * class compiles against any Paper server build without pinned NMS internals.
 */
public final class WirelessBinderPacketGuard implements Listener {

    private static final String HANDLER_NAME = "ui_items_wireless_binder";
    private static final String INTERACT_PACKET =
            "net.minecraft.network.protocol.game.ServerboundInteractPacket";

    private static final Map<UUID, Boolean> INJECTED = new ConcurrentHashMap<>();
    private static boolean enabled = true;

    private static Class<?> interactClass;
    private static Method interactAction;

    static {
        initReflection();
    }

    private WirelessBinderPacketGuard() {}

    private static void initReflection() {
        try {
            interactClass = Class.forName(INTERACT_PACKET);
            interactAction = interactClass.getMethod("getAction");
        } catch (Exception e) {
            interactClass = null;
            interactAction = null;
        }
    }

    public static void init(Main plugin) {
        reloadConfig(plugin);
        plugin.getServer().getPluginManager().registerEvents(new WirelessBinderPacketGuard(), plugin);
        if (!enabled) return;
        for (Player player : Bukkit.getOnlinePlayers()) {
            inject(player);
        }
    }

    /** Re-reads {@code wireless_binder.enabled} and injects/removes accordingly. */
    public static void reloadConfig(Main plugin) {
        boolean was = enabled;
        enabled = plugin.getConfig().getBoolean("wireless_binder.enabled", true);
        if (enabled && !was) {
            for (Player player : Bukkit.getOnlinePlayers()) inject(player);
        } else if (!enabled && was) {
            for (Player player : Bukkit.getOnlinePlayers()) remove(player);
            INJECTED.clear();
        }
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        if (enabled) inject(e.getPlayer());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        remove(e.getPlayer());
    }

    public static void shutdown() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            remove(player);
        }
        INJECTED.clear();
    }

    // =========================
    // INJECTION / REMOVAL
    // =========================

    private static void inject(Player player) {
        if (interactClass == null || player == null) return;
        if (INJECTED.putIfAbsent(player.getUniqueId(), true) != null) return;
        try {
            Channel channel = channelOf(player);
            if (channel == null) {
                INJECTED.remove(player.getUniqueId());
                return;
            }
            if (channel.pipeline().get(HANDLER_NAME) != null) return;

            String decoder = findHandlerName(channel, "PacketDecoder");
            if (decoder != null) {
                channel.pipeline().addAfter(decoder, HANDLER_NAME, new Handler(player.getUniqueId()));
            } else {
                channel.pipeline().addFirst(HANDLER_NAME, new Handler(player.getUniqueId()));
            }
        } catch (Exception e) {
            INJECTED.remove(player.getUniqueId());
            ConsoleLogger.warn("[WRBinder] Failed to inject packet guard for "
                    + player.getName() + ": " + e.getMessage());
        }
    }

    private static void remove(Player player) {
        if (player == null) return;
        INJECTED.remove(player.getUniqueId());
        try {
            Channel channel = channelOf(player);
            if (channel != null && channel.pipeline().get(HANDLER_NAME) != null) {
                channel.pipeline().remove(HANDLER_NAME);
            }
        } catch (Exception ignored) {
        }
    }

    // =========================
    // PACKET HANDLER
    // =========================

    private static final class Handler extends ChannelDuplexHandler {

        private final UUID playerId;

        private Handler(UUID playerId) {
            this.playerId = playerId;
        }

        @Override
        public void channelRead(ChannelHandlerContext ctx, Object msg) throws Exception {
            if (isBinderAttack(msg)) {
                Player player = Bukkit.getPlayer(playerId);
                if (player != null && player.isOnline()
                        && WirelessBinderItem.isBinder(
                                player.getInventory().getItemInMainHand())) {
                    // Swallow the attack packet entirely — the spear must not
                    // stab, damage or knock back anything while held as a binder.
                    return;
                }
            }
            super.channelRead(ctx, msg);
        }

        private static boolean isBinderAttack(Object packet) {
            if (interactClass == null || !interactClass.isInstance(packet)) return false;
            try {
                Object action = interactAction.invoke(packet);
                return action != null && "ATTACK".equals(action.toString());
            } catch (Exception e) {
                return false;
            }
        }
    }

    // =========================
    // NETTY CHANNEL ACCESS (reflection)
    // =========================

    private static Channel channelOf(Player player) {
        try {
            Class<?> craftPlayerClass = Class.forName("org.bukkit.craftbukkit.entity.CraftPlayer");
            Object serverPlayer = craftPlayerClass.getMethod("getHandle").invoke(player);
            Object listener = serverPlayer.getClass().getField("connection").get(serverPlayer);
            Object connection = listener.getClass().getField("connection").get(listener);
            try {
                return (Channel) connection.getClass().getField("channel").get(connection);
            } catch (NoSuchFieldException e) {
                return (Channel) connection.getClass().getMethod("channel").invoke(connection);
            }
        } catch (Exception e) {
            return null;
        }
    }

    private static String findHandlerName(Channel channel, String classNamePart) {
        for (String name : channel.pipeline().names()) {
            Object handler = channel.pipeline().get(name);
            if (handler != null && handler.getClass().getSimpleName().contains(classNamePart)) {
                return name;
            }
        }
        return null;
    }
}
