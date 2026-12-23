package com.gmail.necnionch.myplugin.p27sougen.bukkit.badge.trigger;

import com.gmail.necnionch.myplugin.p27sougen.bukkit.sougen.SougenMap;
import net.kyori.adventure.text.Component;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.Nullable;

public abstract class TriggerAction {

    protected final Type type;

    public TriggerAction(Type type) {
        this.type = type;
    }

    public Type getType() {
        return type;
    }

    public abstract @Nullable Component infoText();

    public abstract void execute(Player player, Trigger trigger, SougenMap map);

    public abstract void save(ConfigurationSection config);


    public interface Provider<T extends TriggerAction> {
        T load(ConfigurationSection config);
        @Nullable T create(Player player);
    }

    public enum Type {

        BADGE(new BadgeAction.Provider()),
        TELEPORT(new TeleportAction.Provider());

        private final Provider<?> provider;

        Type(Provider<?> provider) {
            this.provider = provider;
        }

        public Provider<?> getProvider() {
            return provider;
        }

    }

}
