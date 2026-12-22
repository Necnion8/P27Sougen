package com.gmail.necnionch.myplugin.p27sougen.bukkit.badge;

import com.gmail.necnionch.myplugin.p27sougen.bukkit.badge.stats.ServerChangedActionStats;
import com.gmail.necnionch.myplugin.serverswitchedevent.bukkit.event.PlayerServerSwitchedEvent;
import com.gmail.necnionch.myplugin.statbadge.bukkit.stats.PlayerAction;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.plugin.java.JavaPlugin;

import java.time.Instant;
import java.util.Optional;
import java.util.function.BiConsumer;

public class ServerChangedActionListener {

    private static boolean HAS_CLASS;

    static {
        HAS_CLASS = true;
        try {
            Class.forName("com.gmail.necnionch.myplugin.serverswitchedevent.bukkit.event.PlayerServerSwitchedEvent");
        } catch (ClassNotFoundException e) {
            HAS_CLASS = false;
        }
    }

    public static boolean available() {
        return HAS_CLASS && Bukkit.getPluginManager().isPluginEnabled("ServerSwitchedEvent");
    }

    public static Optional<Runnable> register(JavaPlugin plugin, BiConsumer<Player, PlayerAction> handleServerSwitch) {
        if (!available()) return Optional.empty();

        Listener listener = new Listener() {
            @EventHandler
            public void onSwitched(PlayerServerSwitchedEvent event) {
                PlayerAction action = new PlayerAction(event.getPlayer().getUniqueId(), ServerChangedActionStats.TYPE, Instant.now(), event.getFromServer(), null, null, 1);
                handleServerSwitch.accept(event.getPlayer(), action);
            }
        };

        plugin.getServer().getPluginManager().registerEvents(listener, plugin);
        return Optional.of(() -> HandlerList.unregisterAll(listener));
    }

}
