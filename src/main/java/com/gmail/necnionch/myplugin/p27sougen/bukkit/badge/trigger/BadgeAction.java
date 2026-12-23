package com.gmail.necnionch.myplugin.p27sougen.bukkit.badge.trigger;

import com.gmail.necnionch.myplugin.p27sougen.bukkit.badge.stats.TriggerActionStats;
import com.gmail.necnionch.myplugin.p27sougen.bukkit.sougen.SougenMap;
import com.gmail.necnionch.myplugin.p27sougen.bukkit.util.Badges;
import com.gmail.necnionch.myplugin.statbadge.bukkit.stats.PlayerAction;
import net.kyori.adventure.text.Component;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.time.Instant;

public class BadgeAction extends TriggerAction {

    public BadgeAction() {
        super(Type.BADGE);
    }

    @Override
    public @Nullable Component infoText() {
        return null;
    }

    @Override
    public void execute(Player player, Trigger trigger, SougenMap map) {
        if (!Badges.available()) return;
        PlayerAction action = new PlayerAction(player.getUniqueId(), TriggerActionStats.TYPE, Instant.now(), trigger.getName(), map.id(), null, 1);
        Badges.addAction(player, action);
    }

    @Override
    public void save(ConfigurationSection config) {}


    public static class Provider implements TriggerAction.Provider<BadgeAction> {

        @Override
        public BadgeAction load(ConfigurationSection config) {
            return new BadgeAction();
        }

        @Override
        public @NotNull BadgeAction create(Player player) {
            return new BadgeAction();
        }
    }

}
