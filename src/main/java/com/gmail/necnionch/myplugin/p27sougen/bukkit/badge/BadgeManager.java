package com.gmail.necnionch.myplugin.p27sougen.bukkit.badge;

import com.gmail.necnionch.myplugin.p27sougen.bukkit.badge.stats.ServerChangedActionStats;
import com.gmail.necnionch.myplugin.p27sougen.bukkit.badge.stats.TriggerActionStats;
import com.gmail.necnionch.myplugin.p27sougen.bukkit.badge.trigger.PointTrigger;
import com.gmail.necnionch.myplugin.p27sougen.bukkit.config.BadgeConfig;
import com.gmail.necnionch.myplugin.p27sougen.bukkit.sougen.SougenManager;
import com.gmail.necnionch.myplugin.p27sougen.bukkit.sougen.SougenMap;
import com.gmail.necnionch.myplugin.p27sougen.bukkit.util.Badges;
import com.gmail.necnionch.myplugin.statbadge.bukkit.stats.PlayerAction;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.plugin.java.JavaPlugin;

import java.time.Instant;
import java.util.HashSet;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.logging.Logger;

public class BadgeManager implements Listener {

    private final JavaPlugin plugin;
    private final BadgeConfig config;
    private final Logger logger;
    private final Set<UUID> moveTracked = new HashSet<>();
    private final SougenManager sougenManager;

    public BadgeManager(JavaPlugin plugin, Logger logger, SougenManager sougenManager, BadgeConfig config) {
        this.plugin = plugin;
        this.logger = logger;
        this.sougenManager = sougenManager;
        this.config = config;
    }

    public Logger getLogger() {
        return logger;
    }

    public void activateTriggers() {
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
    }

    public void deactivateTriggers() {
        HandlerList.unregisterAll(this);
    }

    public Optional<Runnable> initBadgeProvider() {
        if (!Badges.available()) {
            getLogger().warning("Unable to init badges: Badge API not available");
            return Optional.empty();
        }

        Optional<Runnable> serverChangedCleanup = ServerChangedActionListener.register(plugin, Badges::addAction).map(handler -> {
            Badges.addPlayerActionStatsProvider(ServerChangedActionStats.TYPE, new ServerChangedActionStats.Provider(plugin));
            return () -> {
                handler.run();
                Badges.removePlayerActionStatsProvider(ServerChangedActionStats.TYPE);
            };
        });

        Badges.addPlayerActionStatsProvider(TriggerActionStats.TYPE, new TriggerActionStats.Provider(plugin));
        return Optional.of(() -> {
            Badges.removePlayerActionStatsProvider(ServerChangedActionStats.TYPE);
            serverChangedCleanup.ifPresent(Runnable::run);
        });
    }

    public BadgeConfig getConfig() {
        return config;
    }

    // Event Handling

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPress(PlayerInteractEvent event) {
        getLogger().info("interact");
        getLogger().info("  entity: " + event.getPlayer());
        getLogger().info("  block: " + event.getClickedBlock());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onMove(PlayerMoveEvent event) {
        Player player = event.getPlayer();
        Location to = event.getTo();
        Location from = event.getFrom();

        if (to.getBlockX() == from.getBlockX() && to.getBlockY() == from.getBlockY() && to.getBlockZ() == from.getBlockZ())
            return;
        if (!to.getWorld().equals(from.getWorld())) return;

        SougenMap map = sougenManager.getPlayerMap(player);
        if (map == null || !player.getWorld().getUID().equals(map.destWorldId())) return;

        Optional<PointTrigger> nearPoint = config.getTriggers(PointTrigger.class).stream()
                .filter(t -> 1.5 > to.distanceSquared(t.getPosition().toBukkitLocation(to.getWorld()).add(.5, .0, .5)))
                .findAny();

        if (nearPoint.isEmpty()) {
            moveTracked.remove(player.getUniqueId());
            return;
        }

        if (moveTracked.contains(player.getUniqueId())) return;
        moveTracked.add(player.getUniqueId());

        PointTrigger trigger = nearPoint.get();
        PlayerAction action = new PlayerAction(player.getUniqueId(), TriggerActionStats.TYPE, Instant.now(), trigger.getName(), map.id(), null, 1);
        Badges.addAction(player, action);
    }

}
