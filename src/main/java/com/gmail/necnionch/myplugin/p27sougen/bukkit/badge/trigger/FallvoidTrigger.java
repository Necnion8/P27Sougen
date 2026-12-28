package com.gmail.necnionch.myplugin.p27sougen.bukkit.badge.trigger;

import net.kyori.adventure.text.Component;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.Nullable;

public class FallvoidTrigger extends Trigger {

    public FallvoidTrigger(String name, @Nullable String badgeId) {
        super(name, Type.ADVANCEMENT, badgeId);
    }

    @Override
    public void playIncompleteEffect(Player player) {
    }


    @Override
    public @Nullable Component infoText() {
        return null;
    }

    public static class Provider implements Trigger.Provider<FallvoidTrigger> {

        @Override
        public FallvoidTrigger load(String name, ConfigurationSection config) throws IllegalArgumentException {
            return new FallvoidTrigger(name, deserializeBadgeId(config));
        }

    }

}
