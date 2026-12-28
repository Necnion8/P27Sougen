package com.gmail.necnionch.myplugin.p27sougen.bukkit.badge.trigger;

import com.gmail.necnionch.myplugin.p27sougen.bukkit.util.BlockPosition;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.Nullable;

public class PointTrigger extends Trigger.Positioned {

    public PointTrigger(String name, @Nullable String badgeId, BlockPosition position) {
        super(name, Type.POINT, badgeId, position);
    }

    @Override
    public void playIncompleteEffect(Player player) {
        playIncompleteEffect(player, position);
    }

    public static class Provider implements Trigger.Provider<PointTrigger> {

        @Override
        public PointTrigger load(String name, ConfigurationSection config) throws IllegalArgumentException {
            return new PointTrigger(name, deserializeBadgeId(config), deserializeBlockPosition(config));
        }

    }

    public static boolean playIncompleteEffect(Player player, BlockPosition position) {
        Location location = position.toBukkitLocation(player.getWorld()).add(.5, .5, .5);
        if (256 < player.getLocation().distanceSquared(location)) return false;
        player.spawnParticle(Particle.FIREWORK, location, 5, .25, .1, .25, .02);
        return true;
    }

}
