package com.gmail.necnionch.myplugin.p27sougen.bukkit.badge.stats;

import com.gmail.necnionch.myplugin.p27sougen.bukkit.SougenPlugin;
import com.gmail.necnionch.myplugin.statbadge.bukkit.stats.ActionType;
import com.gmail.necnionch.myplugin.statbadge.bukkit.stats.PlayerActionStats;
import com.gmail.necnionch.myplugin.statbadge.bukkit.stats.PlayerActionStatsProvider;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.plugin.Plugin;

import java.util.UUID;

public class ServerChangedActionStats extends PlayerActionStats {

    public static final ActionType TYPE = new ActionType(getPlugin(), "server_changed");
    private final String serverName;

    public ServerChangedActionStats(UUID playerId, long value, long targetValue, String serverName) {
        super(playerId, TYPE, value, targetValue);
        this.serverName = serverName;
    }

    @Override
    public KeyCondition getKeyCondition1() {
        return KeyCondition.match(serverName);
    }

    @Override
    public KeyCondition getKeyCondition2() {
        return KeyCondition.ANY;
    }

    @Override
    public KeyCondition getKeyCondition3() {
        return KeyCondition.ANY;
    }

    private static SougenPlugin getPlugin() {
        return SougenPlugin.getPlugin(SougenPlugin.class);
    }

    public static class Provider extends PlayerActionStatsProvider {

        public Provider(Plugin plugin) {
            super(plugin);
        }

        @Override
        public PlayerActionStats create(UUID uuid, ConfigurationSection config, long targetValue) throws ConfigurationError {
            String from = config.getString("from");
            if (from == null)
                throw new ConfigurationError("'from' value has not been set.", new NullPointerException());
            return new ServerChangedActionStats(uuid, 0, targetValue, from);
        }
    }

}
