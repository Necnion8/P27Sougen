package com.gmail.necnionch.myplugin.p27sougen.bukkit;

import com.gmail.necnionch.myplugin.p27sougen.bukkit.badge.BadgeManager;
import com.gmail.necnionch.myplugin.p27sougen.bukkit.command.SougenCommand;
import com.gmail.necnionch.myplugin.p27sougen.bukkit.config.BadgeConfig;
import com.gmail.necnionch.myplugin.p27sougen.bukkit.config.SougenConfig;
import com.gmail.necnionch.myplugin.p27sougen.bukkit.item.ItemManager;
import com.gmail.necnionch.myplugin.p27sougen.bukkit.listener.PlayerEventListener;
import com.gmail.necnionch.myplugin.p27sougen.bukkit.listener.PlayerFloatingListener;
import com.gmail.necnionch.myplugin.p27sougen.bukkit.sougen.SougenManager;
import com.gmail.necnionch.myplugin.p27sougen.bukkit.util.*;
import org.bukkit.event.Listener;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.ArrayList;
import java.util.List;
import java.util.logging.Level;

public final class SougenPlugin extends JavaPlugin implements Listener {

    public static boolean isPaper() {
        try {
            Class.forName("io.papermc.paper.event.packet.PlayerChunkLoadEvent");
        } catch (ClassNotFoundException e) {
            return false;
        }
        return true;
    }

    private final SougenConfig sougenConfig = new SougenConfig(this);
    private final SougenManager sougenManager = new SougenManager(this, getLogger(), sougenConfig);
    private final BadgeConfig badgeConfig = new BadgeConfig(this);
    private final BadgeManager badgeManager = new BadgeManager(this, getLogger(), badgeConfig, sougenManager);
    private final ItemManager itemManager = new ItemManager(sougenConfig);
    private final List<Runnable> unregisters = new ArrayList<>();

    @Override
    public void onEnable() {
        if (!isPaper()) {
            getLogger().severe("This plugin requires a Paper server!");
            //noinspection UnstableApiUsage
            setEnabled(false);
            return;
        }

        // config
        sougenConfig.load();
        badgeConfig.load();

        // manager
        setupFirstHookPlugins();
        sougenManager.loadMaps();
        sougenManager.setup();
        badgeManager.activateTriggers();

        // command
        SougenCommand.register(this, "sougen", sougenManager, badgeManager, itemManager)
                .setHandleReload(this::reloadAll);

        // extra
        getServer().getPluginManager().registerEvents(new PlayerEventListener(sougenManager, itemManager), this);
        setupPlayerFloatings();
        setupSecondHookPlugins();
        sougenManager.loadOnlinePlayers();
    }

    @Override
    public void onDisable() {
        sougenManager.saveOnlinePlayers();
        badgeManager.deactivateTriggers();
        badgeManager.shutdown();
        sougenManager.shutdown();
        for (Runnable runnable : unregisters.reversed()) {
            try {
                runnable.run();
            } catch (Throwable e) {
                getLogger().log(Level.SEVERE, "Exception in cleanup", e);
            }
        }
        unregisters.clear();
    }

    private void setupPlayerFloatings() {
        if (getServer().getAllowFlight()) return;
        FloatingKickController controller;
        try {
            controller = FloatingKickController.getOrCreate();
        } catch (ReflectiveOperationException e) {
            getLogger().warning("Failed to initialize FloatingKickController. Floating kick protection is unavailable. You may need to enable 'allow-flight' in server.properties.");
            getLogger().warning("[Cause] " + e.getClass().getSimpleName() + ": " + e.getMessage());
            return;
        }
        unregisters.add(PlayerFloatingListener.register(this, sougenManager, controller));
    }

    private void setupFirstHookPlugins() {
        if (Holograms.available()) {
            getLogger().info("Hologram API Hooked!");
        }
        Portals.register(this).ifPresent(handler -> {
            getLogger().info("Portal API Hooked!");
            unregisters.add(handler);
        });
    }

    private void setupSecondHookPlugins() {
        Placeholders.register(this, sougenManager).ifPresent(handler -> {
            getLogger().info("Placeholder API Hooked!");
            unregisters.add(handler);
        });
        Menus.register(this).ifPresent(handler -> {
            getLogger().info("Menu API Hooked!");
            unregisters.add(handler);
        });
        Chairs.register(this, sougenManager, badgeManager).ifPresent(handler -> {
            getLogger().info("Chair API Hooked!");
            unregisters.add(handler);
        });
        Badges.register(this, itemManager).ifPresent(handler -> {
            getLogger().info("Badge API Hooked!");
            unregisters.add(handler);
            badgeManager.initBadgeProvider().ifPresent(unregisters::add);
        });
    }

    public boolean reloadAll() {
        badgeManager.restoreBooks();
        sougenManager.saveOnlinePlayers();
        sougenManager.clearAll();
        sougenConfig.load();
        badgeConfig.load();
        sougenManager.loadMaps();
        sougenManager.loadOnlinePlayers();
        return true;
    }

    @SuppressWarnings("unused")
    public SougenManager getSougenManager() {
        return sougenManager;
    }

    @SuppressWarnings("unused")
    public BadgeManager getBadgeManager() {
        return badgeManager;
    }

    @SuppressWarnings("unused")
    public ItemManager getItemManager() {
        return itemManager;
    }

}
