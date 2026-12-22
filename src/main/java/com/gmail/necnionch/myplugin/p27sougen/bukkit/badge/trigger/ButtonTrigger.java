package com.gmail.necnionch.myplugin.p27sougen.bukkit.badge.trigger;

import com.gmail.necnionch.myplugin.p27sougen.bukkit.util.BlockPosition;
import org.bukkit.configuration.ConfigurationSection;

public class ButtonTrigger extends Trigger.Positioned {

    public ButtonTrigger(String name, BlockPosition position) {
        super(name, Type.BUTTON, position);
    }

    @Override
    public void save(ConfigurationSection config) {
        config.set("pos", getPosition().x() + "," + getPosition().y() + "," + getPosition().z());
    }


    public static class Provider implements Trigger.Provider<ButtonTrigger> {

        @Override
        public ButtonTrigger load(String name, ConfigurationSection config) throws IllegalArgumentException {
            String tmp = config.getString("pos", "");
            BlockPosition position;
            try {
                position = BlockPosition.serialize(tmp);
            } catch (NumberFormatException e) {
                throw new IllegalArgumentException("Invalid location coordinates: " + tmp, e);
            }
            return new ButtonTrigger(name, position);
        }

    }

}
