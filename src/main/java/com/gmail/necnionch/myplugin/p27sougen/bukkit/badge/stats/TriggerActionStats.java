package com.gmail.necnionch.myplugin.p27sougen.bukkit.badge.stats;

import com.gmail.necnionch.myplugin.p27sougen.bukkit.SougenPlugin;
import com.gmail.necnionch.myplugin.statbadge.bukkit.stats.ActionType;
import com.gmail.necnionch.myplugin.statbadge.bukkit.stats.PlayerActionStats;
import com.gmail.necnionch.myplugin.statbadge.bukkit.stats.PlayerActionStatsProvider;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.Nullable;

import java.util.Optional;
import java.util.UUID;

public class TriggerActionStats extends PlayerActionStats {

    public static final ActionType TYPE = new ActionType(getPlugin(), "trigger");
    private final String name;
    private final @Nullable String mapId;

    public TriggerActionStats(UUID playerId, long value, long targetValue, String triggerName, @Nullable String mapId) {
        super(playerId, TYPE, value, targetValue);
        this.name = triggerName;
        this.mapId = mapId;
    }

    @Override
    public KeyCondition getKeyCondition1() {
        return KeyCondition.match(name);
    }

    @Override
    public KeyCondition getKeyCondition2() {
        return mapId != null ? KeyCondition.match(mapId) : KeyCondition.ANY;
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
            String triggerName = Optional.ofNullable(config.getString("trigger")).orElse("");
            String map = config.getString("map");
            return new TriggerActionStats(uuid, 0, targetValue, triggerName, map);
        }
    }

}
