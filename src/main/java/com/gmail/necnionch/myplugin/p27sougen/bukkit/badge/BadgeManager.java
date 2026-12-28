package com.gmail.necnionch.myplugin.p27sougen.bukkit.badge;

import com.gmail.necnionch.myplugin.p27sougen.bukkit.badge.stats.ServerChangedActionStats;
import com.gmail.necnionch.myplugin.p27sougen.bukkit.badge.stats.TriggerActionStats;
import com.gmail.necnionch.myplugin.p27sougen.bukkit.badge.trigger.AdvancementTrigger;
import com.gmail.necnionch.myplugin.p27sougen.bukkit.badge.trigger.ButtonTrigger;
import com.gmail.necnionch.myplugin.p27sougen.bukkit.badge.trigger.PointTrigger;
import com.gmail.necnionch.myplugin.p27sougen.bukkit.config.BadgeConfig;
import com.gmail.necnionch.myplugin.p27sougen.bukkit.event.PlayerTriggerEvent;
import com.gmail.necnionch.myplugin.p27sougen.bukkit.sougen.SougenManager;
import com.gmail.necnionch.myplugin.p27sougen.bukkit.sougen.SougenMap;
import com.gmail.necnionch.myplugin.p27sougen.bukkit.util.Badges;
import com.gmail.necnionch.myplugin.p27sougen.bukkit.util.BlockPosition;
import org.bukkit.Location;
import org.bukkit.Tag;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityInteractEvent;
import org.bukkit.event.player.PlayerAdvancementDoneEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;
import org.jetbrains.annotations.Nullable;

import java.util.*;
import java.util.logging.Logger;

public class BadgeManager implements Listener {

    private final JavaPlugin plugin;
    private final BadgeConfig config;
    private final Logger logger;
    private final Set<UUID> moveTracked = new HashSet<>();
    private final Map<UUID, BlockPosition> pressureTracked = new HashMap<>();
    private final SougenManager sougenManager;
    private @Nullable BukkitTask particleTask;

    public BadgeManager(JavaPlugin plugin, Logger logger, BadgeConfig config, SougenManager sougenManager) {
        this.plugin = plugin;
        this.logger = logger;
        this.config = config;
        this.sougenManager = sougenManager;
    }

    public Logger getLogger() {
        return logger;
    }

    public void activateTriggers() {
        moveTracked.clear();
        pressureTracked.clear();
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        if (particleTask != null) {
            particleTask.cancel();
        }
        if (Badges.available()) {
            particleTask = plugin.getServer().getScheduler().runTaskTimer(plugin, this::handleBadgeTriggerParticles, 0, 10);
        }
    }

    public void deactivateTriggers() {
        if (particleTask != null) {
            particleTask.cancel();
            particleTask = null;
        }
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

    private void handleBadgeTriggerParticles() {
        List<? extends Player> players = plugin.getServer().getOnlinePlayers().stream()
                .filter(sougenManager::containsPlayerInMapWorld)
                .toList();
        if (players.isEmpty()) return;

        config.getTriggers().stream()
                .filter(t -> t.getBadgeId() != null)
                .forEach(trigger -> {
                    for (Player player : players) {
                        Optional<Boolean> completed = Badges.isCompletedBadge(player.getUniqueId(), trigger.getBadgeId());
                        if (completed.isEmpty() || completed.get()) continue;
                        trigger.playIncompleteEffect(player);
                    }
                });
    }

    // Event Handling

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        Player player = event.getPlayer();
        moveTracked.remove(player.getUniqueId());
        pressureTracked.remove(player.getUniqueId());
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onEntityInteract(EntityInteractEvent event) {
        Block block = event.getBlock();
        if (!Tag.PRESSURE_PLATES.isTagged(block.getType()))
            return;

        if (!block.getWorld().getName().equals(sougenManager.getConfig().getWorld()))
            return;

        BlockPosition blockPosition = BlockPosition.of(block.getLocation());
        Optional<ButtonTrigger> nearPoint = config.getTriggers(ButtonTrigger.class).stream()
                .filter(t -> t.getPosition().equals(blockPosition))
                .findAny();

        if (nearPoint.isEmpty()) return;
        event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onInteract(PlayerInteractEvent event) {
        Block block = event.getClickedBlock();
        if (block == null)
            return;

        if (!( (Action.RIGHT_CLICK_BLOCK.equals(event.getAction()) && Tag.BUTTONS.isTagged(block.getType()))
                || (Action.PHYSICAL.equals(event.getAction()) && Tag.PRESSURE_PLATES.isTagged(block.getType()))
        )) return;

        if (!block.getWorld().getName().equals(sougenManager.getConfig().getWorld()))
            return;

        BlockPosition blockPosition = BlockPosition.of(block.getLocation());
        Optional<ButtonTrigger> nearPoint = config.getTriggers(ButtonTrigger.class).stream()
                .filter(t -> t.getPosition().equals(blockPosition))
                .findAny();

        Player player = event.getPlayer();
        if (nearPoint.isEmpty()) {
            pressureTracked.remove(player.getUniqueId());
            return;
        }

        event.setCancelled(true);
        SougenMap map = sougenManager.getPlayerMap(player);
        if (map == null || !player.getWorld().getUID().equals(map.destWorldId())) return;
        if (blockPosition.equals(pressureTracked.get(player.getUniqueId()))) return;
        pressureTracked.put(player.getUniqueId(), blockPosition);

        new PlayerTriggerEvent(player, nearPoint.get(), map).callEvent();
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onMove(PlayerMoveEvent event) {
        Player player = event.getPlayer();
        Location to = event.getTo();
        Location from = event.getFrom();

        if (!to.getWorld().equals(from.getWorld())) return;
        if (to.getBlockX() == from.getBlockX() && to.getBlockY() == from.getBlockY() && to.getBlockZ() == from.getBlockZ())
            return;

        SougenMap map = sougenManager.getPlayerMap(player);
        if (map == null || !player.getWorld().getUID().equals(map.destWorldId())) return;

        if (config.getTriggers(ButtonTrigger.class).stream()
                .anyMatch(t -> 25 < to.distanceSquared(t.getPosition().toBukkitLocation(to.getWorld()).add(.5, .0, .5)))) {
            pressureTracked.remove(player.getUniqueId());
        }

        Optional<PointTrigger> nearPoint = config.getTriggers(PointTrigger.class).stream()
                .filter(t -> 2 > to.distanceSquared(t.getPosition().toBukkitLocation(to.getWorld()).add(.5, .0, .5)))
                .findAny();

        if (nearPoint.isEmpty()) {
            moveTracked.remove(player.getUniqueId());
            return;
        }

        if (moveTracked.contains(player.getUniqueId())) return;
        moveTracked.add(player.getUniqueId());

        new PlayerTriggerEvent(player, nearPoint.get(), map).callEvent();
    }

    @EventHandler
    public void onAdvancementDone(PlayerAdvancementDoneEvent event) {
        Player player = event.getPlayer();
        SougenMap map = sougenManager.getPlayerMap(player);
        if (map == null || !player.getWorld().getUID().equals(map.destWorldId())) return;

        String advancementId = event.getAdvancement().getKey().toString();
        config.getTriggers(AdvancementTrigger.class).stream()
                .filter(t -> advancementId.equals(t.getAdvancementId()))
                .forEach(t -> new PlayerTriggerEvent(player, t, map).callEvent());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onTriggered(PlayerTriggerEvent event) {
        event.getTrigger().actions().forEach(a -> a.execute(event.getPlayer(), event.getTrigger(), event.getPlayerMap()));
    }

}
