package com.gmail.necnionch.myplugin.p27sougen.bukkit.badge;

import com.gmail.necnionch.myplugin.p27sougen.bukkit.badge.stats.ServerChangedActionStats;
import com.gmail.necnionch.myplugin.p27sougen.bukkit.badge.stats.TriggerActionStats;
import com.gmail.necnionch.myplugin.p27sougen.bukkit.badge.trigger.*;
import com.gmail.necnionch.myplugin.p27sougen.bukkit.config.BadgeConfig;
import com.gmail.necnionch.myplugin.p27sougen.bukkit.event.PlayerTriggerEvent;
import com.gmail.necnionch.myplugin.p27sougen.bukkit.sougen.SougenManager;
import com.gmail.necnionch.myplugin.p27sougen.bukkit.sougen.SougenMap;
import com.gmail.necnionch.myplugin.p27sougen.bukkit.util.Badges;
import com.gmail.necnionch.myplugin.p27sougen.bukkit.util.BlockPosition;
import com.google.common.collect.Sets;
import io.papermc.paper.event.player.PlayerLecternPageChangeEvent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Location;
import org.bukkit.Tag;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.Lectern;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.entity.EntityInteractEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.player.*;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.LecternInventory;
import org.bukkit.inventory.meta.BookMeta;
import org.bukkit.inventory.view.LecternView;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;
import org.jetbrains.annotations.Nullable;

import java.util.*;
import java.util.concurrent.ThreadLocalRandom;
import java.util.logging.Logger;

public class BadgeManager implements Listener {

    private final JavaPlugin plugin;
    private final BadgeConfig config;
    private final Logger logger;
    private final Set<UUID> moveTracked = new HashSet<>();
    private final Set<UUID> voidTracked = new HashSet<>();
    private final Map<UUID, BlockPosition> pressureTracked = new HashMap<>();
    private final Map<BlockPosition, ItemStack> lecternOriginalBooks = new HashMap<>();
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

    public void shutdown() {
        moveTracked.clear();
        voidTracked.clear();
        pressureTracked.clear();
        restoreBooks();
        lecternOriginalBooks.clear();
    }

    public void restoreBooks() {
        if (lecternOriginalBooks.isEmpty()) return;
        World world = Optional.ofNullable(sougenManager.getConfig().getWorld())
                .map(n -> plugin.getServer().getWorld(n))
                .orElse(null);
        if (world == null) {
            getLogger().warning("Unable to restore books: World is not set: " + sougenManager.getConfig().getWorld());
            return;
        }

        lecternOriginalBooks.forEach((position, book) -> {
            Block block = position.toBukkitLocation(world).getBlock();
            if (!(block.getState() instanceof Lectern lectern)) return;

            lectern.getInventory().setItem(0, book);
        });
        lecternOriginalBooks.clear();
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

        if (to.getBlockY() <= 0) {
            if (!voidTracked.contains(player.getUniqueId())) {
                voidTracked.add(player.getUniqueId());
                config.getTriggers(FallvoidTrigger.class).forEach(t -> new PlayerTriggerEvent(player, t, map).callEvent());
            }
        } else {
            voidTracked.remove(player.getUniqueId());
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

    @EventHandler
    public void onLecternOpen(InventoryOpenEvent event) {
        if (!(event.getInventory() instanceof LecternInventory inv) || inv.getHolder() == null) return;
        if (!(event.getPlayer() instanceof Player player)) return;
        SougenMap map = sougenManager.getPlayerMap(player);
        if (map == null || !player.getWorld().getUID().equals(map.destWorldId())) return;

        Location location = inv.getHolder().getLocation();
        BlockPosition pos = BlockPosition.of(location);
        Optional<BrokenBookTrigger> trigger = config.getTriggers(BrokenBookTrigger.class).stream()
                .filter(t -> t.getPosition().equals(pos)).findAny();
        if (trigger.isEmpty()) return;

        ItemStack book = inv.getBook();
        if (inv.getViewers().size() != 1 || book == null) return;
        if (event.getView() instanceof LecternView lecternView) {
            lecternView.setPage(0);
        }

        if (ThreadLocalRandom.current().nextFloat() >= trigger.get().getRate()) return;

        if (!lecternOriginalBooks.containsKey(pos)) {
            lecternOriginalBooks.put(pos, book.clone());

            book.editMeta(BookMeta.class, meta -> {
                List<Component> pages = magicPages(meta.pages());
                pages.add(Component.empty());
                pages.add(Component.empty());
                meta.pages(pages);
            });
            inv.setBook(book);
        }

    }

    @EventHandler
    public void onLecternPage(PlayerLecternPageChangeEvent event) {
        Player player = event.getPlayer();
        SougenMap map = sougenManager.getPlayerMap(player);
        if (map == null || !player.getWorld().getUID().equals(map.destWorldId())) return;

        Lectern lectern = event.getLectern();
        BlockPosition pos = BlockPosition.of(lectern.getLocation());
        Optional<BrokenBookTrigger> trigger = config.getTriggers(BrokenBookTrigger.class).stream()
                .filter(t -> t.getPosition().equals(pos)).findAny();
        if (trigger.isEmpty()) return;

        Optional<Integer> pageCount = Optional.ofNullable(event.getBook().getItemMeta())
                .filter(BookMeta.class::isInstance)
                .map(BookMeta.class::cast)
                .map(BookMeta::pages)
                .map(List::size);
        if (pageCount.isEmpty() || pageCount.get() != event.getNewPage() + 1) return;

        Sets.newHashSet(lectern.getInventory().getViewers()).forEach(viewer -> {
            new PlayerTriggerEvent((Player) viewer, trigger.get(), map).callEvent();
            viewer.closeInventory();
        });
    }

    @EventHandler
    public void onLecternClose(InventoryCloseEvent event) {
        if (!(event.getInventory() instanceof LecternInventory inv) || inv.getHolder() == null) return;
        if (!(event.getPlayer() instanceof Player player)) return;
        SougenMap map = sougenManager.getPlayerMap(player);
        if (map == null || !player.getWorld().getUID().equals(map.destWorldId())) return;
        if (inv.getViewers().size() != 1) return;

        Location location = inv.getHolder().getLocation();
        BlockPosition pos = BlockPosition.of(location);

        ItemStack originalBook = lecternOriginalBooks.remove(pos);
        if (originalBook == null) return;
        inv.setBook(originalBook);
    }

    @EventHandler
    public void onLecternBreak(BlockBreakEvent event) {
        Block block = event.getBlock();
        if (!block.getWorld().getName().equals(sougenManager.getConfig().getWorld())) return;

        BlockPosition pos = BlockPosition.of(block.getLocation());
        ItemStack originalBook = lecternOriginalBooks.remove(pos);
        if (originalBook == null) return;
        if (!(block.getState() instanceof Lectern lectern)) return;
        lectern.getInventory().setItem(0, originalBook);
    }

    @EventHandler
    public void onLecternEject(PlayerTakeLecternBookEvent event) {
        Lectern lectern = event.getLectern();
        if (!lectern.getWorld().getName().equals(sougenManager.getConfig().getWorld())) return;

        BlockPosition pos = BlockPosition.of(lectern.getLocation());
        ItemStack originalBook = lecternOriginalBooks.remove(pos);
        if (originalBook == null) return;
        lectern.getInventory().setItem(0, originalBook);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onTriggered(PlayerTriggerEvent event) {
        event.getTrigger().actions().forEach(a -> a.execute(event.getPlayer(), event.getTrigger(), event.getPlayerMap()));
    }


    private static List<Component> magicPages(List<Component> pages) {
        List<Component> modifiedPages = new ArrayList<>();
        Random random = new Random();

        for (Component page : pages) {
            String content = PlainTextComponentSerializer.plainText().serialize(page);

            int length = content.length();
            if (length == 0) {
                modifiedPages.add(page);
                continue;
            }

            double rate = 0.2 + random.nextDouble() * 0.2;
            int count = Math.max(1, (int) Math.ceil(length * rate));

            List<Integer> positions = new ArrayList<>();
            for (int i = 0; i < length; i++) {
                positions.add(i);
            }
            Collections.shuffle(positions, random);
            Set<Integer> magicPositions = new HashSet<>(positions.subList(0, count));

            TextComponent.Builder builder = Component.text();
            for (int i = 0; i < length; i++) {
                builder.append(Component.text(String.valueOf(content.charAt(i)))
                        .decoration(TextDecoration.OBFUSCATED, magicPositions.contains(i)));
            }
            modifiedPages.add(builder.build());
        }

        return modifiedPages;
    }

}
