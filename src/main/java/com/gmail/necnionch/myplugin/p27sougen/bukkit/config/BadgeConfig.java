package com.gmail.necnionch.myplugin.p27sougen.bukkit.config;

import com.gmail.necnionch.myplugin.p27sougen.bukkit.badge.trigger.Trigger;
import com.gmail.necnionch.myplugin.p27sougen.bukkit.badge.trigger.TriggerAction;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.Nullable;

import java.util.*;
import java.util.logging.Level;
import java.util.stream.IntStream;

public class BadgeConfig extends BukkitConfiguration {

    private final Map<String, Trigger> triggers = new HashMap<>();

    public BadgeConfig(Plugin plugin) {
        super(plugin, "badge.yml", "badge.yml");
    }

    @Override
    protected boolean onLoaded() {
        triggers.clear();

        ConfigurationSection triggers = config.getConfigurationSection("triggers");
        if (triggers != null) {
            loadTriggers(triggers);
        }
        return super.onLoaded();
    }

    @Override
    public boolean save() {
        triggers.forEach((key, value) -> {
            if (value.actions().isEmpty()) {
                config.set("triggers." + key + ".actions", null);
            } else {
                IntStream.range(0, value.actions().size()).forEach(index -> {
                    TriggerAction action = value.actions().get(index);
                    ConfigurationSection section = config.createSection("triggers." + key + ".actions." + index);
                    action.save(section);
                    section.set("type", action.getType().name().toLowerCase(Locale.ROOT));
                });
            }
        });
        return super.save();
    }

    private void loadTriggers(ConfigurationSection config) {
        for (String triggerName : config.getKeys(false)) {
            ConfigurationSection section = config.getConfigurationSection(triggerName);
            if (section == null) continue;
            String type = section.getString("type");
            if (type == null) continue;

            Trigger.Provider<?> provider;
            try {
                provider = Trigger.Type.valueOf(type.toUpperCase()).getProvider();
            } catch (IllegalArgumentException e) {
                log.warning("Unknown trigger type: " + type);
                continue;
            }

            Trigger trigger;
            try {
                trigger = provider.load(triggerName, section);
            } catch (Throwable e) {
                log.log(Level.WARNING, "Failed to load trigger " + triggerName, e);
                continue;
            }

            ConfigurationSection actionsSection = section.getConfigurationSection("actions");
            if (actionsSection != null) {
                actionsSection.getKeys(false).stream().map(actionsSection::getConfigurationSection).forEachOrdered(actionSection -> {
                    if (actionSection == null) return;
                    String actionType = actionSection.getString("type");
                    if (actionType == null) return;

                    TriggerAction.Provider<?> actionProvider;
                    try {
                        actionProvider = TriggerAction.Type.valueOf(actionType.toUpperCase()).getProvider();
                    } catch (IllegalArgumentException e) {
                        log.warning("Unknown trigger action type: " + actionType);
                        return;
                    }

                    TriggerAction action;
                    try {
                        action = actionProvider.load(actionSection);
                    } catch (Throwable e) {
                        log.log(Level.WARNING, "Failed to load trigger action " + actionType, e);
                        return;
                    }

                    trigger.actions().add(action);
                });
            }

            addTrigger(trigger);
        }
    }

    public @Nullable Trigger getTrigger(String name) {
        return triggers.get(name);
    }

    public Collection<Trigger> getTriggers() {
        return Collections.unmodifiableCollection(triggers.values());
    }

    public <T extends Trigger> List<T> getTriggers(Class<T> triggerClass) {
        return triggers.values().stream()
                .filter(triggerClass::isInstance)
                .map(triggerClass::cast)
                .toList();
    }

    public void addTrigger(Trigger trigger) {
        triggers.put(trigger.getName(), trigger);
    }

    public void addTriggerToConfig(Trigger trigger) {
        addTrigger(trigger);
        config.set("triggers." + trigger.getName(), null);
        ConfigurationSection section = config.createSection("triggers." + trigger.getName());
        section.set("type", trigger.getType().name().toLowerCase(Locale.ROOT));
        trigger.save(section);
        save();
    }

    public @Nullable Trigger removeTrigger(String name) {
        return triggers.remove(name);
    }

    public @Nullable Trigger removeTriggerFromConfig(String name) {
        Trigger removed = removeTrigger(name);
        if (config.contains("triggers." + name)) {
            config.set("triggers." + name, null);
            save();
        }
        return removed;
    }

}
