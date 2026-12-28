package com.gmail.necnionch.myplugin.p27sougen.bukkit.badge.trigger;

import com.gmail.necnionch.myplugin.p27sougen.bukkit.util.BlockPosition;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.NamedTextColor;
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

    public abstract @Nullable Component infoText();


    public static @Nullable String deserializeBadgeId(ConfigurationSection config) {
        return config.getString("badge-id");
    }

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

        @Override
        public @Nullable Component infoText() {
            return Component.text("(" + position.x() + ", " + position.y() + ", " + position.z() + ")", NamedTextColor.GRAY)
                    .clickEvent(ClickEvent.runCommand(String.format("/tp @s %.1f %d %.1f ~ 90", position.x() + .5, position.y(), position.z() + .5)));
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

    }

    public interface Provider<T extends Trigger> {
        T load(String name, ConfigurationSection config);
    }

    public enum Type {

        BUTTON(new ButtonTrigger.Provider()),
        POINT(new PointTrigger.Provider()),
        ADVANCEMENT(new AdvancementTrigger.Provider()),
        FALL_VOID(new FallvoidTrigger.Provider()),
        BROKEN_BOOK(new BrokenBookTrigger.Provider()),
        CHAIR_REPLACE(new ChairReplaceTrigger.Provider());

        private final Provider<?> provider;

        Type(Trigger.Provider<?> provider) {
            this.provider = provider;
        }

        public Provider<?> getProvider() {
            return provider;
        }

    }

}
