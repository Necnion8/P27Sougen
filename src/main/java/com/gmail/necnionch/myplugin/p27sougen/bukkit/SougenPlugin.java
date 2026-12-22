package com.gmail.necnionch.myplugin.p27sougen.bukkit;

import com.gmail.necnionch.myplugin.p27sougen.bukkit.badge.BadgeManager;
import com.gmail.necnionch.myplugin.p27sougen.bukkit.badge.ServerChangedActionListener;
import com.gmail.necnionch.myplugin.p27sougen.bukkit.badge.stats.ServerChangedActionStats;
import com.gmail.necnionch.myplugin.p27sougen.bukkit.command.BukkitCommand;
import com.gmail.necnionch.myplugin.p27sougen.bukkit.command.SougenCommand;
import com.gmail.necnionch.myplugin.p27sougen.bukkit.config.BadgeConfig;
import com.gmail.necnionch.myplugin.p27sougen.bukkit.config.SougenConfig;
import com.gmail.necnionch.myplugin.p27sougen.bukkit.listener.PlayerFloatingListener;
import com.gmail.necnionch.myplugin.p27sougen.bukkit.sougen.SougenItem;
import com.gmail.necnionch.myplugin.p27sougen.bukkit.sougen.SougenManager;
import com.gmail.necnionch.myplugin.p27sougen.bukkit.sougen.SougenMap;
import com.gmail.necnionch.myplugin.p27sougen.bukkit.util.*;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerInteractAtEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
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
    private final BadgeManager badgeManager = new BadgeManager(this, getLogger(), badgeConfig);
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
        badgeManager.init();

        // command
        BukkitCommand.register(this, new SougenCommand("sougen", this, sougenManager));

        // extra
        getServer().getPluginManager().registerEvents(this, this);
        setupPlayerFloatings();
        setupSecondHookPlugins();
    }

    @Override
    public void onDisable() {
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
        Chairs.register(this, sougenConfig, sougenManager).ifPresent(handler -> {
            getLogger().info("Chair API Hooked!");
            unregisters.add(handler);
        });
        Badges.register(this, badgeConfig).ifPresent(handler -> {
            getLogger().info("Badge API Hooked!");
            badgeManager.initBadgeProvider();
            unregisters.add(handler);

            // register server changed action
            ServerChangedActionListener.register(this, Badges::addAction).ifPresent(handler2 -> {
                unregisters.add(handler2);
                Badges.addPlayerActionStatsProvider(ServerChangedActionStats.TYPE, new ServerChangedActionStats.Provider(this));
                unregisters.add(() -> Badges.removePlayerActionStatsProvider(ServerChangedActionStats.TYPE));
            });
        });
    }

    @SuppressWarnings("unused")
    public SougenManager getSougenManager() {
        return sougenManager;
    }

    @SuppressWarnings("unused")
    public BadgeManager getBadgeManager() {
        return badgeManager;
    }

    @EventHandler
    public void onInteract(PlayerInteractEvent event) {
        if (!event.getAction().isRightClick() || !EquipmentSlot.HAND.equals(event.getHand()))
            return;

        if (!SougenItem.Type.TOGGLE.hasTag(event.getItem()))
            return;

        event.setCancelled(true);
        Player player = event.getPlayer();
        if (!sougenManager.containsPlayerInMapWorld(player))
            return;

        List<String> ids = sougenConfig.getToggleList();
        if (ids.isEmpty())
            return;

        String mapId;
        SougenMap currentMap = sougenManager.getPlayerMap(player);
        int index = ids.indexOf(currentMap != null ? currentMap.id() : null) + 1;
        mapId = ids.get(index % ids.size());

        if (mapId != null) {
            sougenManager.addPlayer(player, mapId, true);
        } else {
            sougenManager.removePlayer(player, true);
        }
    }

    @EventHandler
    public void onInteract(PlayerInteractAtEntityEvent event) {
        if (!EquipmentSlot.HAND.equals(event.getHand()))
            return;

        Player player = event.getPlayer();

        if (!SougenItem.Type.ENTITY_MARKER.hasTag(player.getInventory().getItemInMainHand()))
            return;

        event.setCancelled(true);
        Entity targetEntity = event.getRightClicked();

        String entityMapId = sougenManager.getSougenEntityMapId(targetEntity);
        if (entityMapId != null) {
            sougenManager.removeSougenEntity(targetEntity.getWorld(), targetEntity);
            player.sendMessage("Tag Removed: " + entityMapId);
        } else {
            SougenMap map = sougenManager.getPlayerMap(player);
            if (map != null) {
                String mapId = map.id();
                sougenManager.addSougenEntity(targetEntity.getWorld(), targetEntity, mapId);
                player.sendMessage("Tag Added: " + mapId);
            } else {
                player.sendMessage("Not on the map");
            }
        }
    }

}
