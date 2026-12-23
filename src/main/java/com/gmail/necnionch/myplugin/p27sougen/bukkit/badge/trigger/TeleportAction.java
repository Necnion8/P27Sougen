package com.gmail.necnionch.myplugin.p27sougen.bukkit.badge.trigger;

import com.gmail.necnionch.myplugin.p27sougen.bukkit.sougen.SougenMap;
import net.kyori.adventure.text.Component;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public class TeleportAction extends TriggerAction {

    private final Location destination;
    private boolean silent;

    public TeleportAction(Location destination) {
        super(Type.TELEPORT);
        this.destination = destination;
    }

    public Location getDestination() {
        return destination;
    }

    public boolean isSilent() {
        return silent;
    }

    public void setSilent(boolean silent) {
        this.silent = silent;
    }

    @Override
    public @Nullable Component infoText() {
        return Component.text(String.format("(%.1f, %.1f, %.1f, %.1f, %.1f)",
                destination.x(), destination.y(), destination.z(), destination.getYaw(), destination.getPitch()));
    }

    @Override
    public void execute(Player player, Trigger trigger, SougenMap map) {
        player.teleportAsync(destination).whenComplete((r, ex) -> {
            if (ex != null || silent) return;
            player.playSound(destination, Sound.ENTITY_PLAYER_TELEPORT, 1f, 1f);
        });
    }

    @Override
    public void save(ConfigurationSection config) {
        config.set("destination", destination);
        config.set("silent", false);
    }


    public static class Provider implements TriggerAction.Provider<TeleportAction> {

        @Override
        public TeleportAction load(ConfigurationSection config) {
            TeleportAction action = new TeleportAction(config.getSerializable("destination", Location.class));
            action.setSilent(config.getBoolean("silent", false));
            return action;
        }

        @Override
        public @NotNull TeleportAction create(Player player) {
            Location loc = player.getLocation();
            Location rounded = new Location(
                    loc.getWorld(),
                    Math.round(loc.getX() / .5d) * .5d,
                    Math.round(loc.getY() / .5d) * .5d,
                    Math.round(loc.getZ() / .5d) * .5d,
                    Math.round(loc.getYaw() / 45f) * 45f,
                    Math.round(loc.getPitch() / 45f) * 45f
            );
            return new TeleportAction(rounded);
        }
    }

}
