package com.gmail.necnionch.myplugin.p27sougen.bukkit.badge.trigger;

import com.gmail.necnionch.myplugin.p27sougen.bukkit.util.BlockPosition;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.Nullable;

public class BrokenBookTrigger extends Trigger.Positioned {

    private float rate = .05f;

    public BrokenBookTrigger(String name, @Nullable String badgeId, BlockPosition position) {
        super(name, Type.BROKEN_BOOK, badgeId, position);
    }

    public float getRate() {
        return rate;
    }

    public void setRate(float rate) {
        this.rate = rate;
    }

    @Override
    public void save(ConfigurationSection config) {
        super.save(config);
        config.set("rate", rate);
    }

    @Override
    public void playIncompleteEffect(Player player) {
    }

    public static class Provider implements Trigger.Provider<BrokenBookTrigger> {

        @Override
        public BrokenBookTrigger load(String name, ConfigurationSection config) throws IllegalArgumentException {
            BrokenBookTrigger trigger = new BrokenBookTrigger(name, deserializeBadgeId(config), deserializeBlockPosition(config));
            trigger.setRate((float) config.getDouble("rate", .05f));
            return trigger;
        }

    }

}
