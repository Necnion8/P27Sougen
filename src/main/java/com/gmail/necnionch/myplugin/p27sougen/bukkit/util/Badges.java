package com.gmail.necnionch.myplugin.p27sougen.bukkit.util;

import com.gmail.necnionch.myplugin.p27sougen.bukkit.badge.ServerChangedActionStats;
import com.gmail.necnionch.myplugin.p27sougen.bukkit.config.BadgeConfig;
import com.gmail.necnionch.myplugin.serverswitchedevent.bukkit.event.PlayerServerSwitchedEvent;
import com.gmail.necnionch.myplugin.statbadge.bukkit.plugin.StatBadgePluginInterface;
import com.gmail.necnionch.myplugin.statbadge.bukkit.plugin.StatManager;
import com.gmail.necnionch.myplugin.statbadge.bukkit.stats.PlayerAction;
import org.bukkit.Bukkit;
import org.bukkit.event.EventHandler;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.plugin.java.JavaPlugin;

import java.time.Instant;
import java.util.Optional;
import java.util.function.Consumer;

public class Badges {

    private static boolean HAS_CLASS;
    private static boolean HAS_CLASS_SERVER_SWITCH_EVENT;
    private static Context context;

    static {
        HAS_CLASS = true;
        try {
            Class.forName("com.gmail.necnionch.myplugin.statbadge.bukkit.plugin.StatBadgePluginInterface");
        } catch (ClassNotFoundException e) {
            HAS_CLASS = false;
        }
        HAS_CLASS_SERVER_SWITCH_EVENT = true;
        try {
            Class.forName("com.gmail.necnionch.myplugin.serverswitchedevent.bukkit.event.PlayerServerSwitchedEvent");
        } catch (ClassNotFoundException e) {
            HAS_CLASS_SERVER_SWITCH_EVENT = false;
        }
    }

    private Badges() {
    }

    public static boolean available() {
        return HAS_CLASS && Bukkit.getServer().getPluginManager().isPluginEnabled("StatBadge");
    }

    public static Optional<Runnable> register(JavaPlugin plugin, BadgeConfig config) {
        if (!available()) return Optional.empty();
        if (!(plugin.getServer().getPluginManager().getPlugin("StatBadge") instanceof StatBadgePluginInterface sb))
            return Optional.empty();

        context = new Context(plugin, config, sb.getStatManager());

        Listener listener = HAS_CLASS_SERVER_SWITCH_EVENT ? createServerSwitchEventListener(event -> {
            PlayerAction action = new PlayerAction(event.getPlayer().getUniqueId(), ServerChangedActionStats.TYPE, Instant.now(), event.getFromServer(), null, null, 1);
            context.stats.addAction(event.getPlayer(), action);
        }) : null;

        if (listener != null) {
            plugin.getServer().getPluginManager().registerEvents(listener, plugin);
            context.stats.addPlayerActionStatsProvider(ServerChangedActionStats.TYPE, new ServerChangedActionStats.Provider(plugin));
        }

        return Optional.of(() -> {
            if (listener != null) {
                HandlerList.unregisterAll(listener);
            }
            context.stats.removeProviders(plugin);
            context = null;
        });
    }

    private static boolean notRegistered() {
        return !available() || context == null;
    }

    public static void reloadBadges(BadgeConfig config) {
        if (notRegistered()) return;
//        context.stats.removeProviders(context.plugin);  // ServerChangedを忘れない

    }


    private static Listener createServerSwitchEventListener(Consumer<PlayerServerSwitchedEvent> handler) {
        return new Listener() {
            @EventHandler
            public void onSwitched(PlayerServerSwitchedEvent event) {
                handler.accept(event);
            }
        };
    }

    public static class Context {

        private final JavaPlugin plugin;
        private final BadgeConfig config;
        private final StatManager stats;

        public Context(JavaPlugin plugin, BadgeConfig config, StatManager stats) {
            this.plugin = plugin;
            this.config = config;
            this.stats = stats;
        }

    }

}
