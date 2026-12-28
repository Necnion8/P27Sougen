package com.gmail.necnionch.myplugin.p27sougen.bukkit.badge.trigger;

import com.gmail.necnionch.myplugin.p27sougen.bukkit.util.BlockPosition;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.Nullable;

public class ChairReplaceTrigger extends Trigger.Positioned {

    public ChairReplaceTrigger(String name, @Nullable String badgeId, BlockPosition position) {
        super(name, Type.CHAIR_REPLACE, badgeId, position);
    }

    @Override
    public void playIncompleteEffect(Player player) {
    }

    public static class Provider implements Trigger.Provider<ChairReplaceTrigger> {

        @Override
        public ChairReplaceTrigger load(String name, ConfigurationSection config) throws IllegalArgumentException {
            return new ChairReplaceTrigger(name, deserializeBadgeId(config), deserializeBlockPosition(config));
        }

    }

}
