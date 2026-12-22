package com.gmail.necnionch.myplugin.p27sougen.bukkit.badge;

import com.gmail.necnionch.myplugin.p27sougen.bukkit.config.BadgeConfig;
import com.gmail.necnionch.myplugin.p27sougen.bukkit.util.Badges;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.logging.Logger;

public class BadgeManager {

    private final JavaPlugin plugin;
    private final BadgeConfig config;
    private final Logger logger;

    public BadgeManager(JavaPlugin plugin, Logger logger, BadgeConfig config) {
        this.plugin = plugin;
        this.logger = logger;
        this.config = config;
    }

    public Logger getLogger() {
        return logger;
    }

    public void init() {

    }

    public void initBadgeProvider() {
        if (!Badges.available()) {
            getLogger().warning("Unable to init badges: Badge API not available");
            return;
        }

    }

}
