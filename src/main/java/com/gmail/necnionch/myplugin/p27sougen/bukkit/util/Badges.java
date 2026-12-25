package com.gmail.necnionch.myplugin.p27sougen.bukkit.util;

import com.gmail.necnionch.myplugin.p27sougen.bukkit.item.ItemManager;
import com.gmail.necnionch.myplugin.statbadge.bukkit.badge.Badge;
import com.gmail.necnionch.myplugin.statbadge.bukkit.event.PlayerBadgeCompleteEvent;
import com.gmail.necnionch.myplugin.statbadge.bukkit.plugin.StatBadgePluginInterface;
import com.gmail.necnionch.myplugin.statbadge.bukkit.plugin.StatManager;
import com.gmail.necnionch.myplugin.statbadge.bukkit.stats.ActionType;
import com.gmail.necnionch.myplugin.statbadge.bukkit.stats.PlayerAction;
import com.gmail.necnionch.myplugin.statbadge.bukkit.stats.PlayerActionStatsProvider;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.Optional;
import java.util.UUID;

public class Badges {

    private static boolean HAS_CLASS;
    private static StatManager STATS;

    static {
        HAS_CLASS = true;
        try {
            Class.forName("com.gmail.necnionch.myplugin.statbadge.bukkit.plugin.StatBadgePluginInterface");
        } catch (ClassNotFoundException e) {
            HAS_CLASS = false;
        }
    }

    private Badges() {
    }

    public static boolean available() {
        return HAS_CLASS && Bukkit.getServer().getPluginManager().isPluginEnabled("StatBadge");
    }

    public static Optional<Runnable> register(JavaPlugin plugin, ItemManager itemManager) {
        if (!available()) return Optional.empty();
        if (!(plugin.getServer().getPluginManager().getPlugin("StatBadge") instanceof StatBadgePluginInterface sb))
            return Optional.empty();

        STATS = sb.getStatManager();
        Listener listener = new Listener() {
            @EventHandler
            public void onBadge(PlayerBadgeCompleteEvent event) {
                // 切り替えアイテムの条件を再評価して更新する
                itemManager.updateToggleItemOrLocked(event.getPlayer());
            }
        };
        plugin.getServer().getPluginManager().registerEvents(listener, plugin);

        return Optional.of(() -> {
            HandlerList.unregisterAll(listener);
            STATS.removeProviders(plugin);
            STATS = null;
        });
    }

    public static void addAction(Player player, PlayerAction action) {
        if (!available() || STATS == null) throw new IllegalStateException("StatBadge not available");
        STATS.addAction(player, action);
    }

    public static void addPlayerActionStatsProvider(ActionType type, PlayerActionStatsProvider provider) {
        if (!available() || STATS == null) throw new IllegalStateException("StatBadge not available");
        STATS.addPlayerActionStatsProvider(type, provider);
    }

    public static void removePlayerActionStatsProvider(ActionType type) {
        if (!available() || STATS == null) return;
        STATS.removePlayerActionStatsProvider(type);
    }

    public static Optional<Boolean> isCompletedBadge(UUID playerId, String badgeId) {
        if (!available() || STATS == null) return Optional.empty();
        return STATS.getPlayerBadge(playerId, badgeId).map(Badge::isCompleted);
    }

}
