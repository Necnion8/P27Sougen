package com.gmail.necnionch.myplugin.p27sougen.bukkit.badge.trigger;

import com.gmail.necnionch.myplugin.p27sougen.bukkit.util.BlockPosition;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

@SuppressWarnings("unused")
public abstract class Trigger {

    protected final String name;
    protected final Type type;
    protected @Nullable String badgeId;
    private final List<TriggerAction> actions = new ArrayList<>();

    public Trigger(String name, Type type, @Nullable String badgeId) {
        this.name = name;
        this.type = type;
        this.badgeId = badgeId;
    }

    public String getName() {
        return name;
    }

    public Type getType() {
        return type;
    }

    public @Nullable String getBadgeId() {
        return badgeId;
    }

    public void setBadgeId(@Nullable String badgeId) {
        this.badgeId = badgeId;
    }

    public List<TriggerAction> actions() {
        return actions;
    }

    public void save(ConfigurationSection config) {
        config.set("type", type.name().toLowerCase());
        config.set("badge-id", badgeId);
    }

    public abstract void playIncompleteEffect(Player player);


    public abstract static class Positioned extends Trigger {

        protected final BlockPosition position;

        public Positioned(String name, Type type, @Nullable String badgeId, BlockPosition position) {
            super(name, type, badgeId);
            this.position = position;
        }

        public BlockPosition getPosition() {
            return position;
        }

        @Override
        public void save(ConfigurationSection config) {
            super.save(config);
            config.set("pos", getPosition().x() + "," + getPosition().y() + "," + getPosition().z());
        }


        public static BlockPosition deserializeBlockPosition(ConfigurationSection config) throws IllegalArgumentException {
            String tmp = config.getString("pos", "");
            BlockPosition position;
            try {
                return BlockPosition.serialize(tmp);
            } catch (NumberFormatException e) {
                throw new IllegalArgumentException("Invalid location coordinates: " + tmp, e);
            }
        }

        public static @Nullable String deserializeBadgeId(ConfigurationSection config) {
            return config.getString("badge-id");
        }

    }

    public interface Provider<T extends Trigger> {
        T load(String name, ConfigurationSection config);
    }

    public enum Type {

        BUTTON(new ButtonTrigger.Provider()),
        POINT(new PointTrigger.Provider());

        private final Provider<?> provider;

        Type(Trigger.Provider<?> provider) {
            this.provider = provider;
        }

        public Provider<?> getProvider() {
            return provider;
        }

    }

}
