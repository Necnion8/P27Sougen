package com.gmail.necnionch.myplugin.p27sougen.bukkit.sougen;

import com.comphenix.protocol.PacketType;
import com.comphenix.protocol.ProtocolLibrary;
import com.comphenix.protocol.events.*;
import com.comphenix.protocol.wrappers.WrappedBlockData;
import com.gmail.necnionch.myplugin.p27sougen.bukkit.config.SougenConfig;
import com.gmail.necnionch.myplugin.p27sougen.bukkit.event.PlayerAddSougenEvent;
import com.gmail.necnionch.myplugin.p27sougen.bukkit.event.PlayerEnterSougenEvent;
import com.gmail.necnionch.myplugin.p27sougen.bukkit.event.PlayerLeaveSougenEvent;
import com.gmail.necnionch.myplugin.p27sougen.bukkit.event.PlayerRemoveSougenEvent;
import com.gmail.necnionch.myplugin.p27sougen.bukkit.util.BlockPosition;
import com.gmail.necnionch.myplugin.p27sougen.bukkit.util.Holograms;
import com.google.common.collect.ArrayListMultimap;
import com.google.common.collect.Multimap;
import io.papermc.paper.event.packet.PlayerChunkLoadEvent;
import org.bukkit.*;
import org.bukkit.block.BlockState;
import org.bukkit.block.TileState;
import org.bukkit.block.data.Ageable;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.player.*;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.nio.file.Files;
import java.util.*;
import java.util.function.Function;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.stream.Collectors;

public class SougenManager implements Listener {

    private static final float DEFAULT_THICKNESS = 2.0f;
    public static NamespacedKey PDC_ENTITY_MAP_ID;
    public static NamespacedKey PDC_WORLD_ENTITY_LIST_ID;

    private final JavaPlugin plugin;
    private final Logger logger;
    private final SougenConfig config;
    private final Map<String, SougenMap> maps = new HashMap<>();
    private final Map<SougenSchematic, Map<BlockPosition, Integer>> schematicPositionIndexes = new IdentityHashMap<>();
    private final Map<Player, String> players = new HashMap<>();
    private final Multimap<Player, BlockPosition> berriedPositions = ArrayListMultimap.create();
    private final SougenAnimationController animationController;
    private final PortalProximityController portalController;
    private @Nullable PacketListener packetListener;

    public SougenManager(JavaPlugin plugin, Logger logger, SougenConfig config) {
        this.plugin = plugin;
        this.logger = logger;
        this.config = config;
        this.animationController = new SougenAnimationController(plugin, this::updateEntityVisibility);
        this.portalController = new PortalProximityController(
                plugin,
                maps::values,
                this::getPlayerMap,
                config::getAllPortalIds,
                () -> Optional.ofNullable(config.getWorld())
                        .map(name -> plugin.getServer().getWorld(name))
                        .orElse(null)
        );
        PDC_ENTITY_MAP_ID = new NamespacedKey(plugin, "map_id");
        PDC_WORLD_ENTITY_LIST_ID = new NamespacedKey(plugin, "entities");
    }

    public Logger getLogger() {
        return logger;
    }

    public Map<String, SougenMap> getMaps() {
        return Collections.unmodifiableMap(maps);
    }

    public void addMap(String id, SougenSchematic schematic, UUID destWorldId, BlockPosition destPosition, SougenMap.Config config) {
        List<BlockPosition> positionList = schematic.positionList().stream()
                .map(bp -> new BlockPosition(destPosition.x() + bp.x(), destPosition.y() + bp.y(), destPosition.z() + bp.z()))
                .toList();
        SougenSchematic fixed = new SougenSchematic(positionList, schematic.blockDataList(), schematic.packetBlockDataList());
        SougenMap map = new SougenMap(id, fixed, destWorldId, destPosition, config);
        maps.put(id, map);
    }

    public void addPlayer(Player player, String mapId, boolean animate) {
        String prevMapId = players.put(player, mapId);
        SougenMap prevMap = (prevMapId != null && !prevMapId.equals(mapId)) ? maps.get(prevMapId) : null;
        SougenMap map = maps.get(mapId);

        plugin.getServer().getPluginManager().callEvent(new PlayerAddSougenEvent(player, mapId, map));
        if (map != null) {
            plugin.getServer().getPluginManager().callEvent(new PlayerEnterSougenEvent(player, map));
        }
        berriedPositions.removeAll(player);

        if (!animate) {
            if (prevMap != null) {
                revertExclusiveBlocks(player, prevMap, map);
            }
            sendMap(player);
            if (map != null) {
                World mapWorld = plugin.getServer().getWorld(map.destWorldId());
                if (mapWorld != null) {
                    List<Entity> taggedEntities = loadTaggedEntitiesIdFrom(mapWorld).stream()
                            .map(mapWorld::getEntity)
                            .filter(Objects::nonNull)
                            .toList();
                    updateEntityVisibility(player, mapId, taggedEntities, true);
                }
            }
        } else if (map != null) {
            playMapApplyAnimation(player, map, prevMap, DEFAULT_THICKNESS);
        }

        updateHologramsAndPortals(player);
    }

    private void revertExclusiveBlocks(Player player, SougenMap prevMap, @Nullable SougenMap nextMap) {
        if (!player.isOnline()) return;

        World world = player.getWorld();
        if (!world.getUID().equals(prevMap.destWorldId())) return;

        Set<BlockPosition> nextPositions = (nextMap != null)
                ? new HashSet<>(nextMap.schematic().positionList())
                : Collections.emptySet();

        Map<BlockPosition, BlockState> statesToRevert = new LinkedHashMap<>();
        for (BlockPosition bp : prevMap.schematic().positionList()) {
            if (!nextPositions.contains(bp)) {
                statesToRevert.put(bp, world.getBlockState(bp.x(), bp.y(), bp.z()));
            }
        }

        if (statesToRevert.isEmpty()) return;

        Map<BlockPosition, BlockData> blocksToRevert = statesToRevert.entrySet().stream()
                .collect(Collectors.toMap(Map.Entry::getKey, e -> e.getValue().getBlockData()));

        //noinspection UnstableApiUsage
        player.sendMultiBlockChange(BlockPosition.mapToPaper(blocksToRevert));

        for (Map.Entry<BlockPosition, BlockState> e : statesToRevert.entrySet()) {
            if (e.getValue() instanceof TileState tileState) {
                BlockPosition pos = e.getKey();
                //noinspection UnstableApiUsage
                player.sendBlockUpdate(new Location(world, pos.x(), pos.y(), pos.z()), tileState);
            }
        }
    }

    public void sendMap(Player player) {
        sendMap(player, map -> buildSchematicBlockDataMap(map.schematic()));
    }

    public void sendMap(Player player, SougenMap.ChunkKey chunk) {
        sendMap(player, map -> {
            SougenSchematic schematic = map.schematic();
            List<BlockData> blockData = schematic.blockDataList();
            Map<BlockPosition, Integer> positionIndex =
                    getSchematicPositionIndex(schematic);

            Map<BlockPosition, BlockData> result = new LinkedHashMap<>();
            for (BlockPosition bp : map.chunkCache().get(chunk)) {
                Integer index = positionIndex.get(bp);
                if (index != null && index < blockData.size()) {
                    result.put(bp, blockData.get(index));
                }
            }
            return result;
        });
    }

    private Map<BlockPosition, BlockData> buildSchematicBlockDataMap(
            SougenSchematic schematic
    ) {
        List<BlockPosition> positions = schematic.positionList();
        List<BlockData> blockData = schematic.blockDataList();
        Map<BlockPosition, BlockData> result = new LinkedHashMap<>();

        int size = Math.min(positions.size(), blockData.size());
        for (int i = 0; i < size; i++) {
            result.putIfAbsent(positions.get(i), blockData.get(i));
        }
        return result;
    }

    private Map<BlockPosition, Integer> getSchematicPositionIndex(
            SougenSchematic schematic
    ) {
        return schematicPositionIndexes.computeIfAbsent(schematic, source -> {
            List<BlockPosition> positions = source.positionList();
            Map<BlockPosition, Integer> index = new HashMap<>(
                    Math.max(16, (int) (positions.size() / 0.75f) + 1)
            );

            for (int i = 0; i < positions.size(); i++) {
                // indexOf と同じく、重複位置があれば最初のインデックスを採用する。
                index.putIfAbsent(positions.get(i), i);
            }
            return index;
        });
    }

    private void sendMap(Player player, Function<SougenMap, Map<BlockPosition, BlockData>> blocks) {
        if (!player.isOnline()) return;

        String mapId = players.get(player);
        if (mapId == null) return;

        SougenMap map = maps.get(mapId);
        if (map == null) return;

        World world = player.getWorld();
        if (!world.getUID().equals(map.destWorldId())) return;

        Map<BlockPosition, BlockData> blockMap = blocks.apply(map);
        berriedPositions.values().removeAll(blockMap.keySet());

        //noinspection UnstableApiUsage
        player.sendMultiBlockChange(BlockPosition.mapToPaper(blockMap));
    }

    public void removePlayer(Player player, boolean animate) {
        berriedPositions.removeAll(player);
        String mapId = players.remove(player);
        if (mapId == null) return;

        SougenMap map = maps.get(mapId);
        plugin.getServer().getPluginManager().callEvent(new PlayerRemoveSougenEvent(player, mapId, map));
        if (map == null) return;

        plugin.getServer().getPluginManager().callEvent(new PlayerLeaveSougenEvent(player, map));
        if (!player.isOnline()) return;

        if (!animate) {
            World mapWorld = plugin.getServer().getWorld(map.destWorldId());
            if (mapWorld != null) {
                List<Entity> taggedEntities = loadTaggedEntitiesIdFrom(mapWorld).stream()
                        .map(mapWorld::getEntity)
                        .filter(Objects::nonNull)
                        .toList();
                updateEntityVisibility(player, null, taggedEntities, true);
            }
        }
        updateHologramsAndPortals(player);

        World world = player.getWorld();
        if (!world.getUID().equals(map.destWorldId())) return;

        if (animate) {
            playMapRevertAnimation(player, map, DEFAULT_THICKNESS);
        } else {
            cancelAllAnimations(player);
            player.sendBlockChanges(map.schematic().positionList().stream()
                    .map(bp -> world.getBlockState(bp.x(), bp.y(), bp.z()))
                    .toList());
        }
    }

    public @Nullable SougenMap getPlayerMap(Player player) {
        String mapId = players.get(player);
        return mapId != null ? maps.get(mapId) : null;
    }

    public boolean containsPlayer(Player player) {
        return players.containsKey(player);
    }

    public boolean containsPlayerInMap(Player player) {
        SougenMap map = getPlayerMap(player);
        if (map == null) return false;
        return player.getWorld().getUID().equals(map.destWorldId());
    }

    public boolean containsPlayerInMapWorld(Player player) {
        return player.getWorld().getName().equals(config.getWorld());
    }

    public boolean containsBlock(Player player, World world, BlockPosition blockPosition) {
        String mapId = players.get(player);
        if (mapId == null) return false;

        SougenMap map = maps.get(mapId);
        if (map == null) return false;

        if (!world.getUID().equals(map.destWorldId())) return false;
        return map.schematic().positionList().contains(blockPosition);
    }

    public @Nullable BlockData getBlockDataInMap(Player player, BlockPosition blockPosition) {
        String mapId = players.get(player);
        if (mapId == null) return null;

        SougenMap map = maps.get(mapId);
        if (map == null) return null;

        SougenSchematic schematic = map.schematic();
        Integer index = getSchematicPositionIndex(schematic).get(blockPosition);
        if (index == null || index >= schematic.blockDataList().size()) {
            return null;
        }
        return schematic.blockDataList().get(index);
    }

    public void savePlayerMapId(Player player) {
        String mapId = players.get(player);
        PersistentDataContainer pdc = player.getPersistentDataContainer();
        if (mapId != null) {
            pdc.set(PDC_ENTITY_MAP_ID, PersistentDataType.STRING, mapId);
        } else {
            pdc.remove(PDC_ENTITY_MAP_ID);
        }
    }

    public void loadPlayerMapId(Player player) {
        PersistentDataContainer pdc = player.getPersistentDataContainer();
        String mapId = pdc.get(PDC_ENTITY_MAP_ID, PersistentDataType.STRING);
        if (mapId != null && maps.containsKey(mapId)) {
            players.put(player, mapId);
        }
    }

    public SougenConfig getConfig() {
        return config;
    }

    // --- Lifecycle / Events ---

    public void setup() {
        plugin.getServer().getPluginManager().registerEvents(this, plugin);

        if (packetListener == null) {
            packetListener = new PacketAdapter(plugin, ListenerPriority.HIGH, PacketType.Play.Server.BLOCK_CHANGE) {
                @Override
                public void onPacketSending(PacketEvent event) {
                    SougenManager.this.onBlockChangeSending(event);
                }
            };
        }
        ProtocolLibrary.getProtocolManager().addPacketListener(packetListener);
        startPortalProximityTask();
    }

    public void shutdown() {
        HandlerList.unregisterAll(this);
        if (packetListener != null) {
            ProtocolLibrary.getProtocolManager().removePacketListener(packetListener);
        }
        clearAll();
    }

    public void clearAll() {
        stopPortalProximityTasks();
        for (Player player : plugin.getServer().getOnlinePlayers()) {
            String mapId = players.get(player);
            if (mapId != null) {
                SougenMap map = maps.get(mapId);
                plugin.getServer().getPluginManager().callEvent(new PlayerRemoveSougenEvent(player, mapId, map));
                if (map != null) {
                    plugin.getServer().getPluginManager().callEvent(new PlayerLeaveSougenEvent(player, map));
                }
            }

            cancelAllAnimations(player);
            clearHologramsAndPortals(player);
        }

        for (SougenMap map : maps.values()) {
            World world = plugin.getServer().getWorld(map.destWorldId());
            if (world == null) continue;
            if (world.getPlayers().isEmpty()) continue;

            for (Player player : world.getPlayers()) {
                player.sendBlockChanges(map.schematic().positionList().stream()
                        .map(bp -> world.getBlockState(bp.x(), bp.y(), bp.z()))
                        .toList());
            }
            loadTaggedEntitiesFrom(world).forEach(entity -> world.getPlayers().forEach(p -> p.showEntity(plugin, entity)));
        }

        players.clear();
        maps.clear();
        schematicPositionIndexes.clear();
        berriedPositions.clear();
    }

    public void loadMaps() {
        clearAll();

        World world = Optional.ofNullable(config.getWorld())
                .map(name -> plugin.getServer().getWorld(name))
                .orElse(null);
        if (world == null) {
            getLogger().severe("World " + config.getWorld() + " not loaded!");
            return;
        }

        for (Map.Entry<String, SougenMap.Config> e : config.getMaps().entrySet()) {
            String mapId = e.getKey();
            SougenMap.Config mapConfig = e.getValue();

            if (!Files.isRegularFile(mapConfig.filePath())) {
                getLogger().warning("Schematic file not exists: " + mapConfig.filePath());
                continue;
            }
            SougenSchematic schematic;
            try {
                schematic = SougenSchematic.fromSchematicFile(mapConfig.filePath());
            } catch (IOException ex) {
                getLogger().log(Level.WARNING, "Failed to load schematic: " + mapConfig.filePath(), ex);
                continue;
            }

            addMap(mapId, schematic, world.getUID(), config.getCenter(), mapConfig);
        }

        List<Entity> taggedEntities = loadTaggedEntitiesFrom(world);
        for (Player player : world.getPlayers()) {
            updateEntityVisibility(player, players.get(player), taggedEntities, true);
            updateHologramsAndPortals(player);
        }
    }

    public void loadOnlinePlayers() {
        for (Player player : plugin.getServer().getOnlinePlayers()) {
            loadPlayerMapId(player);
            handlePlayerChangedWorld(player);
        }
    }

    public void saveOnlinePlayers() {
        plugin.getServer().getOnlinePlayers().forEach(this::savePlayerMapId);
    }

    private void onBlockChangeSending(PacketEvent event) {
        Player player = event.getPlayer();
        SougenMap map = maps.get(players.get(player));
        if (map == null) return;

        if (!map.destWorldId().equals(player.getWorld().getUID())) return;

        PacketContainer packet = event.getPacket();
        BlockPosition bp = BlockPosition.of(packet.getBlockPositionModifier().read(0));
        SougenSchematic schematic = map.schematic();

        Integer idx = getSchematicPositionIndex(schematic).get(bp);
        if (idx == null || idx >= schematic.packetBlockDataList().size()) return;

        if (berriedPositions.containsEntry(player, bp)) {
            if (schematic.blockDataList().get(idx) instanceof Ageable ageable) {
                Ageable berryBush = (Ageable) ageable.clone();
                berryBush.setAge(1);
                packet.getBlockData().write(0, WrappedBlockData.createData(berryBush));
                return;
            }
        }

        WrappedBlockData blockData = schematic.packetBlockDataList().get(idx);
        packet.getBlockData().write(0, blockData);
    }

    @EventHandler
    public void onPlayerJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        loadPlayerMapId(player);
        handlePlayerChangedWorld(player);
    }

    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        Player player = event.getPlayer();
        savePlayerMapId(player);
        cancelAllAnimations(player);
        clearTemporaryPortalsForPlayer(player);
        removePlayer(player, false);
        clearBerries(player);
    }

    @EventHandler(ignoreCancelled = true)
    public void onDestroy(BlockBreakEvent event) {
        if (containsBlock(event.getPlayer(), event.getBlock().getWorld(), BlockPosition.of(event.getBlock().getLocation()))) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onPlayerWorldChange(PlayerChangedWorldEvent event) {
        clearTemporaryPortalsForPlayer(event.getPlayer());
        handlePlayerChangedWorld(event.getPlayer());
    }

    @EventHandler
    public void onPlayerChunkLoad(PlayerChunkLoadEvent event) {
        Player player = event.getPlayer();
        SougenMap map = maps.get(players.get(player));
        if (map == null) return;

        if (!map.destWorldId().equals(player.getWorld().getUID())) return;

        Chunk chunk = event.getChunk();
        plugin.getServer().getScheduler().runTaskLater(plugin, () -> sendMap(player, new SougenMap.ChunkKey(chunk.getX(), chunk.getZ())), 1L);
    }

    private void handlePlayerChangedWorld(Player player) {
        cancelAllAnimations(player);
        World world = player.getWorld();

        String mapId = players.get(player);
        if (mapId == null) {
            mapId = config.getAutoMapId();
            if (mapId != null) {
                players.put(player, mapId);
            }
        }

        SougenMap map = mapId != null ? maps.get(mapId) : null;
        plugin.getServer().getPluginManager().callEvent(new PlayerAddSougenEvent(player, mapId, map));
        if (mapId != null) {
            if (map != null) {
                plugin.getServer().getPluginManager().callEvent(new PlayerEnterSougenEvent(player, map));
            }
        }

        sendMap(player);
        updateHologramsAndPortals(player);
        if (mapId == null) {
            // sougenなし
            List<Entity> taggedEntities = loadTaggedEntitiesIdFrom(world).stream()
                    .map(world::getEntity)
                    .filter(Objects::nonNull)
                    .toList();
            updateEntityVisibility(player, null, taggedEntities, true);
            return;
        }

        if (map == null) return;
        if (!map.destWorldId().equals(player.getWorld().getUID())) return;

        List<Entity> taggedEntities = loadTaggedEntitiesFrom(world);
        updateEntityVisibility(player, mapId, taggedEntities, true);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPlayerTeleport(PlayerTeleportEvent event) {
        if (event.getTo().getWorld().equals(event.getFrom().getWorld())) return;
        if (!containsPlayerInMapWorld(event.getPlayer())) return;
        clearBerries(event.getPlayer());
    }

    @EventHandler
    public void onPlayerInteract(PlayerInteractEvent event) {
        if (!event.getAction().isRightClick() || !EquipmentSlot.HAND.equals(event.getHand())) return;
        ItemStack item = event.getItem();
        if (event.getClickedBlock() == null || (item != null && !SougenItem.Type.BERRY.hasTag(item))) return;

        Player player = event.getPlayer();
        if (!containsPlayerInMapWorld(player)) return;

        SougenMap map = getPlayerMap(player);
        if (map == null || !map.config().allowBerries()) return;

        //noinspection UnstableApiUsage
        BlockPosition clickPos = BlockPosition.of(event.getClickedBlock().getLocation().toBlock());
        if (berriedPositions.containsEntry(player, clickPos)) return;

        BlockData clickBlockData = getBlockDataInMap(player, clickPos);
        if (clickBlockData == null || !Material.SWEET_BERRY_BUSH.equals(clickBlockData.getMaterial())) return;
        if (!(clickBlockData instanceof Ageable ageable)) return;
        if (ageable.getAge() < 2) return;

        event.setCancelled(true);

        player.getInventory().addItem(SougenItem.createBerry());
        player.playSound(player, Sound.BLOCK_SWEET_BERRY_BUSH_PICK_BERRIES, SoundCategory.BLOCKS, .75f, 1f);
        berriedPositions.put(player, clickPos);
    }

    // --- Animation Controller Delegation ---

    public void playMapApplyAnimation(Player player, SougenMap map, @Nullable SougenMap prevMap, double thickness) {
        animationController.playMapApplyAnimation(player, map, prevMap, thickness);
    }

    public void playMapRevertAnimation(Player player, SougenMap map, double thickness) {
        animationController.playMapRevertAnimation(player, map, thickness);
    }

    private void updateEntityVisibility(
            Player player,
            @Nullable String mapId,
            List<Entity> entities,
            boolean apply
    ) {
        String targetMapId = mapId != null ? mapId : "";

        for (Entity entity : entities) {
            PersistentDataContainer pdc = entity.getPersistentDataContainer();
            String entityMapId = pdc.getOrDefault(
                    PDC_ENTITY_MAP_ID,
                    PersistentDataType.STRING,
                    ""
            );

            boolean matchesMap = targetMapId.equals(entityMapId);

            if (apply) {
                if (entityMapId.isEmpty() || matchesMap) {
                    player.showEntity(plugin, entity);
                } else {
                    player.hideEntity(plugin, entity);
                }
            } else {
                if (matchesMap) {
                    player.hideEntity(plugin, entity);
                } else {
                    player.showEntity(plugin, entity);
                }
            }
        }
    }

    private void cancelAllAnimations(Player player) {
        animationController.cancelAllAnimations(player);
    }

    // --- Entity Tag ---

    public void addSougenEntity(World world, Entity entity, String mapId) {
        List<UUID> list = loadTaggedEntitiesIdFrom(world);
        if (!list.contains(entity.getUniqueId())) {
            list.add(entity.getUniqueId());
        }
        PersistentDataContainer pdc = entity.getPersistentDataContainer();
        pdc.set(PDC_ENTITY_MAP_ID, PersistentDataType.STRING, mapId);
        saveTaggedEntitiesIdTo(world, list);
    }

    public void removeSougenEntity(World world, Entity entity) {
        PersistentDataContainer pdc = entity.getPersistentDataContainer();
        pdc.remove(PDC_ENTITY_MAP_ID);

        List<UUID> list = loadTaggedEntitiesIdFrom(world);
        while (list.contains(entity.getUniqueId())) {
            list.remove(entity.getUniqueId());
        }
        saveTaggedEntitiesIdTo(world, list);
    }

    public @Nullable String getSougenEntityMapId(Entity entity) {
        PersistentDataContainer pdc = entity.getPersistentDataContainer();
        return pdc.has(PDC_ENTITY_MAP_ID, PersistentDataType.STRING) ? pdc.get(PDC_ENTITY_MAP_ID, PersistentDataType.STRING) : null;
    }

    public List<Entity> loadTaggedEntitiesFrom(World world) {
        return loadTaggedEntitiesIdFrom(world).stream()
                .map(world::getEntity)
                .filter(Objects::nonNull)
                .filter(e -> e.getType() != EntityType.PLAYER)
                .toList();
    }

    public List<UUID> loadTaggedEntitiesIdFrom(World world) {
        PersistentDataContainer pdc = world.getPersistentDataContainer();
        List<UUID> uuidList = new ArrayList<>();

        long[] longArray = pdc.get(PDC_WORLD_ENTITY_LIST_ID, PersistentDataType.LONG_ARRAY);
        if (longArray == null) {
            return uuidList;
        }

        for (int i = 0; i < longArray.length; i += 2) {
            if (i + 1 < longArray.length) {
                long most = longArray[i];
                long least = longArray[i + 1];
                uuidList.add(new UUID(most, least));
            }
        }

        return uuidList;
    }

    public void saveTaggedEntitiesIdTo(World world, List<UUID> uuidList) {
        PersistentDataContainer pdc = world.getPersistentDataContainer();

        if (uuidList == null || uuidList.isEmpty()) {
            pdc.remove(PDC_WORLD_ENTITY_LIST_ID);
            return;
        }

        long[] longArray = new long[uuidList.size() * 2];

        for (int i = 0; i < uuidList.size(); i++) {
            UUID uuid = uuidList.get(i);
            longArray[i * 2] = uuid.getMostSignificantBits();
            longArray[i * 2 + 1] = uuid.getLeastSignificantBits();
        }

        pdc.set(PDC_WORLD_ENTITY_LIST_ID, PersistentDataType.LONG_ARRAY, longArray);
    }

    // --- Hologram & Portal ---

    /**
     * 指定されたプレイヤーの map 設定状態に基づいて、ホログラムとポータルの有効性を変更します。
     */
    private void updateHologramsAndPortals(Player player) {
        SougenMap map = Optional.ofNullable(players.get(player)).map(maps::get).orElse(null);

        if (Holograms.available()) {
            for (String hologramId : config.getAllHologramIds()) {
                if (map != null && map.config().hologramIds().contains(hologramId)) {
                    Holograms.showHologram(player, hologramId);
                } else {
                    Holograms.hideHologram(player, hologramId);
                }
            }
        }

        portalController.syncPlayerPortalBlocks(player);
    }

    /**
     * 指定されたプレイヤーに基づく、ホログラムとポータルの有効性変更をリセットします。
     */
    private void clearHologramsAndPortals(Player player) {
        // 元の処理と同様、ここでは同期せず一時状態だけを破棄します。
        portalController.clearTemporaryPortalOverridesForPlayer(player);

        if (Holograms.available()) {
            config.getAllHologramIds().forEach(hologramId -> Holograms.showHologram(player, hologramId));
        }

        portalController.clearBlockedPortalsForPlayer(player);
    }

    private void clearTemporaryPortalsForPlayer(Player player) {
        portalController.clearTemporaryPortalsForPlayer(player);
    }

    public void startPortalProximityTask() {
        portalController.startPortalProximityTask();
    }

    private void stopPortalProximityTasks() {
        portalController.stopPortalProximityTasks();
    }

    // --- Fun Utility ---

    public int clearBerries(Player player) {
        int count = 0;
        for (ItemStack itemStack : player.getInventory()) {
            if (SougenItem.Type.BERRY.hasTag(itemStack)) {
                count += itemStack.getAmount();
                itemStack.setAmount(0);
            }
        }
        return count;
    }

}