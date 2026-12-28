package com.gmail.necnionch.myplugin.p27sougen.bukkit.badge.trigger;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.Nullable;

public class AdvancementTrigger extends Trigger {

    private final String advancementId;

    public AdvancementTrigger(String name, String advancementId) {
        super(name, Type.ADVANCEMENT, null);
        this.advancementId = advancementId;
    }

    @Override
    public void playIncompleteEffect(Player player) {
    }

    public String getAdvancementId() {
        return advancementId;
    }

    @Override
    public void save(ConfigurationSection config) {
        config.set("advancement", advancementId);
        super.save(config);
    }

    @Override
    public @Nullable Component infoText() {
        return Component.text("(" + advancementId + ")", NamedTextColor.GRAY);
    }

    public static class Provider implements Trigger.Provider<AdvancementTrigger> {

        @Override
        public AdvancementTrigger load(String name, ConfigurationSection config) throws IllegalArgumentException {
            AdvancementTrigger trigger = new AdvancementTrigger(name, config.getString("advancement"));
            trigger.setBadgeId(deserializeBadgeId(config));
            return trigger;
        }

    }

}
