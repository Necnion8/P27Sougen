package com.gmail.necnionch.myplugin.p27sougen.bukkit.badge.trigger;

import com.gmail.necnionch.myplugin.p27sougen.bukkit.util.BlockPosition;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.Directional;
import org.bukkit.block.data.FaceAttachable;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.Nullable;

public class ButtonTrigger extends Trigger.Positioned {

    public ButtonTrigger(String name, @Nullable String badgeId, BlockPosition position) {
        super(name, Type.BUTTON, badgeId, position);
    }

    @Override
    public void playIncompleteEffect(Player player) {
        playIncompleteEffect(player, position);
    }

    public static class Provider implements Trigger.Provider<ButtonTrigger> {

        @Override
        public ButtonTrigger load(String name, ConfigurationSection config) throws IllegalArgumentException {
            return new ButtonTrigger(name, deserializeBadgeId(config), deserializeBlockPosition(config));
        }

    }

    public static boolean playIncompleteEffect(Player player, BlockPosition position) {
        Location location = position.toBukkitLocation(player.getWorld()).add(.5, .5, .5);
        if (256 < player.getLocation().distanceSquared(location)) return false;
        BlockData blockData = location.getBlock().getBlockData();
        if (blockData instanceof FaceAttachable faceAttachable) {
            switch (faceAttachable.getAttachedFace()) {
                case WALL -> {
                    if (blockData instanceof Directional directional) {
                        location = location.add(directional.getFacing().getOppositeFace().getDirection().multiply(.3));
                    }
                }
                case FLOOR -> location = location.add(.0, -.3, .0);
                case CEILING -> location = location.add(.0, .3, .0);
            }
        }
        player.spawnParticle(Particle.FIREWORK, location, 2, .0, .0, .0, .03);
        return true;
    }

}
