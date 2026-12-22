package com.gmail.necnionch.myplugin.p27sougen.bukkit.badge.trigger;

import com.gmail.necnionch.myplugin.p27sougen.bukkit.util.BlockPosition;
import org.bukkit.configuration.ConfigurationSection;

@SuppressWarnings("unused")
public abstract class Trigger {

    protected final String name;
    protected final Type type;

    public Trigger(String name, Type type) {
        this.name = name;
        this.type = type;
    }

    public String getName() {
        return name;
    }

    public Type getType() {
        return type;
    }

    public abstract void save(ConfigurationSection config);


    public abstract static class Positioned extends Trigger {

        protected final BlockPosition position;

        public Positioned(String name, Type type, BlockPosition position) {
            super(name, type);
            this.position = position;
        }

        public BlockPosition getPosition() {
            return position;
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
