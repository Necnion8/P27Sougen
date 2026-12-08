package com.gmail.necnionch.myplugin.p27sougen.bukkit.sougen;

import com.gmail.necnionch.myplugin.p27sougen.bukkit.util.BlockPosition;
import com.gmail.necnionch.myplugin.p27sougen.bukkit.util.Portals;
import org.bukkit.*;
import org.bukkit.block.BlockState;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;
import org.jetbrains.annotations.Nullable;

import java.util.*;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.Collectors;

/**
 * プレイヤー接近によるポータルプレビュー、復元予約、一時的なポータル有効/無効化を管理する。
 *
 * SougenManager から必要なデータを Supplier / Function 経由で受け取る。
 * Bukkit API とスケジューラの操作は従来どおりメインスレッドで行う。
 */
final class PortalProximityController {

    private static final BlockData AIR_BLOCK_DATA = Bukkit.createBlockData(Material.AIR);

    private final JavaPlugin plugin;
    private final Supplier<Collection<SougenMap>> mapsSupplier;
    private final Function<Player, @Nullable SougenMap> playerMapProvider;
    private final Supplier<Set<String>> portalIdsSupplier;
    private final Supplier<@Nullable World> worldSupplier;
    private final Map<Player, Set<String>> temporarilyEnabledPortalsByPlayer = new HashMap<>();
    private final Map<Player, Set<String>> temporarilyDisabledPortalsByPlayer = new HashMap<>();
    private final Map<SougenSchematic, Map<BlockPosition, BlockData>> schematicBlockMapCache = new IdentityHashMap<>();

    private @Nullable BukkitTask portalRevealTask;
    private final Map<String, PortalRuntimeState> portalStates = new HashMap<>();

    PortalProximityController(
            JavaPlugin plugin,
            Supplier<Collection<SougenMap>> mapsSupplier,
            Function<Player, @Nullable SougenMap> playerMapProvider,
            Supplier<Set<String>> portalIdsSupplier,
            Supplier<@Nullable World> worldSupplier
    ) {
        this.plugin = Objects.requireNonNull(plugin);
        this.mapsSupplier = Objects.requireNonNull(mapsSupplier);
        this.playerMapProvider = Objects.requireNonNull(playerMapProvider);
        this.portalIdsSupplier = Objects.requireNonNull(portalIdsSupplier);
        this.worldSupplier = Objects.requireNonNull(worldSupplier);
    }

    private Set<String> collectAllPortalIds() {
        return new HashSet<>(portalIdsSupplier.get());
    }

    public void syncPlayerPortalBlocks(Player player) {
        if (!Portals.available()) return;

        SougenMap map = playerMapProvider.apply(player);
        Set<String> blockedPortals = collectAllPortalIds();
        if (map != null) {
            blockedPortals.removeAll(map.config().portals().keySet());
        }

        Set<String> tempEnabled = temporarilyEnabledPortalsByPlayer.get(player);
        if (tempEnabled != null && !tempEnabled.isEmpty()) {
            blockedPortals.removeAll(tempEnabled);
        }

        Set<String> tempDisabled = temporarilyDisabledPortalsByPlayer.get(player);
        if (tempDisabled != null && !tempDisabled.isEmpty()) {
            blockedPortals.addAll(tempDisabled);
        }

        Portals.blockedNames().replaceValues(player, blockedPortals);
    }

    private void setTemporaryPortalEnabled(Player player, String portalId, boolean enabled) {
        boolean changed;
        if (enabled) {
            changed = temporarilyEnabledPortalsByPlayer
                    .computeIfAbsent(player, _ -> new HashSet<>())
                    .add(portalId);
        } else {
            Set<String> set = temporarilyEnabledPortalsByPlayer.get(player);
            if (set == null) {
                changed = false;
            } else {
                changed = set.remove(portalId);
                if (set.isEmpty()) {
                    temporarilyEnabledPortalsByPlayer.remove(player);
                }
            }
        }

        if (changed) {
            syncPlayerPortalBlocks(player);
        }
    }

    private void setTemporaryPortalDisabled(Player player, String portalId, boolean disabled) {
        boolean changed;
        if (disabled) {
            changed = temporarilyDisabledPortalsByPlayer
                    .computeIfAbsent(player, _ -> new HashSet<>())
                    .add(portalId);
        } else {
            Set<String> set = temporarilyDisabledPortalsByPlayer.get(player);
            if (set == null) {
                changed = false;
            } else {
                changed = set.remove(portalId);
                if (set.isEmpty()) {
                    temporarilyDisabledPortalsByPlayer.remove(player);
                }
            }
        }

        if (changed) {
            syncPlayerPortalBlocks(player);
        }
    }

    public void clearTemporaryPortalsForPlayer(Player player) {
        boolean hadEnabled = temporarilyEnabledPortalsByPlayer.remove(player) != null;
        boolean hadDisabled = temporarilyDisabledPortalsByPlayer.remove(player) != null;
        if (hadEnabled || hadDisabled) {
            syncPlayerPortalBlocks(player);
        }
    }


    void clearTemporaryPortalOverridesForPlayer(Player player) {
        temporarilyEnabledPortalsByPlayer.remove(player);
        temporarilyDisabledPortalsByPlayer.remove(player);
    }

    public void clearBlockedPortalsForPlayer(Player player) {
        if (Portals.available()) {
            Portals.blockedNames().removeAll(player);
        }
    }

    // --- Portal Proximity Reveal via Active Player ---

    // 距離に応じて広がる地面の最大半径
    private static final double GROUND_MAX_RADIUS = 4.0;

    private static final double PORTAL_REVEAL_MAX_DIST = 2.0;
    private static final double PORTAL_REVEAL_MIN_DIST = 1.0;
    private static final double PORTAL_ACTIVE_MAX_DIST = 1.0;
    private static final double Y_DISTANCE_WEIGHT = 1.0 / 2.0;

    // 徐々に離れた場合の遅延（tick）
    private static final long PORTAL_REVERT_DELAY_TICKS = 10L;
    private static final long PORTAL_REVERT_TOTAL_TICKS = 10L;

    // 1 tick あたりの移動量がこの値以上なら「一気に離れた（ワープ等）」とみなす
    private static final double ABRUPT_MOVE_DISTANCE_THRESHOLD = 3.5;

    // 一気に離れた場合の遅延（tick）
    private static final long ABRUPT_REVERT_DELAY_TICKS = 20 * 2L;
    private static final long ABRUPT_REVERT_TOTAL_TICKS = 10L;


    private static final class PortalRuntimeState {
        final Set<BlockPosition> portalBlockPositions = new HashSet<>();
        final Map<Player, Map<BlockPosition, BlockData>> revealedBlocksByViewer = new HashMap<>();
        final Map<Player, Map<BlockPosition, BukkitTask>> pendingRevertTasksByViewer = new HashMap<>();
        final Map<UUID, Location> lastActorLocations = new HashMap<>();
        final Map<UUID, Double> lastActorProgress = new HashMap<>();
        final Set<UUID> previousVisibleActorIds = new HashSet<>();
    }

    private record PortalTarget(SougenMap sourceMap, SougenMap.Portal portal) {
    }

    private record ApproachEvaluation(double maxProgress, boolean departedAbruptly) {
    }

    private PortalRuntimeState getPortalState(String portalId) {
        return portalStates.computeIfAbsent(portalId, _ -> new PortalRuntimeState());
    }

    /**
     * 現在プレビュー演出が進行中のポータルを取得する。
     * <p>
     * targets の順序を維持し、最初に進行中と判定されたものを優先する。
     */
    private @Nullable String findActivePreviewPortalId(
            List<PortalTarget> targets
    ) {
        for (PortalTarget target : targets) {
            String portalId = target.portal().id();
            PortalRuntimeState state = portalStates.get(portalId);

            if (state != null && isPreviewAnimationActive(state)) {
                return portalId;
            }
        }

        return null;
    }

    /**
     * 表示ブロックまたは復元予約が残っていれば演出中と判定する。
     */
    private boolean isPreviewAnimationActive(PortalRuntimeState state) {
        boolean hasRevealedBlocks = state.revealedBlocksByViewer.values()
                .stream()
                .anyMatch(blocks -> !blocks.isEmpty());

        if (hasRevealedBlocks) {
            return true;
        }

        return state.pendingRevertTasksByViewer.values()
                .stream()
                .anyMatch(tasks -> !tasks.isEmpty());
    }

    public void startPortalProximityTask() {
        stopPortalProximityTasks();

        portalRevealTask = plugin.getServer().getScheduler().runTaskTimer(plugin, () -> {
            World world = worldSupplier.get();
            if (world == null) {
                stopAllPortalStates();
                return;
            }

            List<Player> worldPlayers = world.getPlayers().stream()
                    .filter(Player::isOnline)
                    .toList();

            if (worldPlayers.isEmpty()) {
                stopAllPortalStates();
                return;
            }

            List<PortalTarget> targets = collectTargetPortals(world);

            Set<String> activePortalIds = targets.stream()
                    .map(t -> t.portal().id())
                    .collect(Collectors.toSet());

            for (String stalePortalId : new ArrayList<>(portalStates.keySet())) {
                if (!activePortalIds.contains(stalePortalId)) {
                    stopPortalState(stalePortalId);
                }
            }

            if (targets.isEmpty()) {
                return;
            }

            // 表示・復元演出が進行中のポータルを優先して、各ポータルのプレビュー表示状態を更新する
            String activePortalId = findActivePreviewPortalId(targets);

            if (activePortalId != null) {
                // 既存の演出が終了するまで、そのポータルだけ更新する
                for (PortalTarget target : targets) {
                    if (target.portal().id().equals(activePortalId)) {
                        updatePortalPreview(world, worldPlayers, target);
                        break;
                    }
                }
            } else {
                // 演出中のポータルがなければ、最初に演出を開始したものを採用する
                for (PortalTarget target : targets) {
                    updatePortalPreview(world, worldPlayers, target);

                    PortalRuntimeState state = portalStates.get(target.portal().id());
                    if (state != null && isPreviewAnimationActive(state)) {
                        break;
                    }
                }
            }

            // 各プレイヤーについて、表示中のプレビューと重なる本来ポータルを無効化する
            for (Player viewer : worldPlayers) {
                updateOverriddenPortalsForViewer(viewer, targets);
            }
        }, 3L, 3L);
    }

    private void updatePortalPreview(World world, List<Player> worldPlayers, PortalTarget target) {
        SougenMap portalSourceMap = target.sourceMap();
        SougenMap.Portal portal = target.portal();
        String portalId = portal.id();
        PortalRuntimeState state = getPortalState(portalId);

        BlockPosition portalMin = portal.min();
        BlockPosition portalMax = portal.max();
        int groundY = portalMin.y();

        List<BlockPosition> portalBlocks = collectBlockPositions(portalMin, portalMax);
        state.portalBlockPositions.clear();
        state.portalBlockPositions.addAll(portalBlocks);

        double portalCenterX = (portalMin.x() + portalMax.x() + 1) / 2.0;
        double portalCenterY = (portalMin.y() + portalMax.y() + 1) / 2.0;
        double portalCenterZ = (portalMin.z() + portalMax.z() + 1) / 2.0;
        Location portalCenter = new Location(world, portalCenterX, portalCenterY, portalCenterZ);

        // 1. ポータル可視側プレイヤーの接近状況（最大進行度と、一気に離れたか）を評価
        ApproachEvaluation approach = evaluateActorApproach(state, world, worldPlayers, portalId, portalBlocks);
        double progress = approach.maxProgress();
        boolean departedAbruptly = approach.departedAbruptly();

        // 2. ポータル本体 + 距離に応じた地面（y = groundY）の BlockData マップを構築
        Map<BlockPosition, BlockData> targetBlockDataMap = buildTargetBlockDataMap(
                portalSourceMap,
                world,
                portalMin,
                portalMax,
                groundY,
                portalCenterX,
                portalCenterZ,
                progress
        );

        List<BlockPosition> sortedTargets = getPositionsSortedByCenter(targetBlockDataMap.keySet(), portalCenter);

        // 3. ポータルが見えていない側（他マップなど）に反映し、表示中の距離に応じてポータル機能を一時有効化
        for (Player viewer : worldPlayers) {
            if (isPortalVisibleToPlayer(viewer, portalId)) {
                setTemporaryPortalEnabled(viewer, portalId, false);
                resetPortalPreview(state, viewer, world, false, departedAbruptly);
                continue;
            }
            updatePortalPreviewForViewer(
                    state,
                    viewer,
                    world,
                    sortedTargets,
                    portalCenter,
                    targetBlockDataMap,
                    progress,
                    departedAbruptly
            );

            Map<BlockPosition, BlockData> revealedForViewer = state.revealedBlocksByViewer.get(viewer);
            boolean hasRevealedPortal = revealedForViewer != null && !revealedForViewer.isEmpty();
            double viewerDist = calculateNearestPortalDistance(viewer.getLocation(), portalBlocks);
            boolean withinActiveDist = viewerDist <= PORTAL_ACTIVE_MAX_DIST;
            setTemporaryPortalEnabled(viewer, portalId, hasRevealedPortal && withinActiveDist);
        }
    }

    private void updateOverriddenPortalsForViewer(Player viewer, List<PortalTarget> allTargets) {
        SougenMap viewerMap = playerMapProvider.apply(viewer);
        if (viewerMap == null || viewerMap.config().portals().isEmpty()) {
            for (PortalTarget target : allTargets) {
                setTemporaryPortalDisabled(viewer, target.portal().id(), false);
            }
            return;
        }

        Set<BlockPosition> revealedPositions = new HashSet<>();
        for (PortalRuntimeState state : portalStates.values()) {
            Map<BlockPosition, BlockData> revealed = state.revealedBlocksByViewer.get(viewer);
            if (revealed != null && !revealed.isEmpty()) {
                revealedPositions.addAll(revealed.keySet());
            }
        }

        for (SougenMap.Portal nativePortal : viewerMap.config().portals().values()) {
            boolean overlappedByPreview = false;
            if (!revealedPositions.isEmpty()) {
                for (BlockPosition bp : collectBlockPositions(nativePortal.min(), nativePortal.max())) {
                    if (revealedPositions.contains(bp)) {
                        overlappedByPreview = true;
                        break;
                    }
                }
            }
            setTemporaryPortalDisabled(viewer, nativePortal.id(), overlappedByPreview);
        }
    }

    private List<PortalTarget> collectTargetPortals(World world) {
        Map<String, PortalTarget> byId = new LinkedHashMap<>();
        for (SougenMap map : mapsSupplier.get()) {
            if (!map.destWorldId().equals(world.getUID())) continue;
            for (SougenMap.Portal portal : map.config().portals().values()) {
                byId.putIfAbsent(portal.id(), new PortalTarget(map, portal));
            }
        }
        return new ArrayList<>(byId.values());
    }

    private void stopAllPortalStates() {
        for (String portalId : new ArrayList<>(portalStates.keySet())) {
            stopPortalState(portalId);
        }
    }

    public void stopPortalProximityTasks() {
        if (portalRevealTask != null) {
            portalRevealTask.cancel();
            portalRevealTask = null;
        }

        for (String portalId : new ArrayList<>(portalStates.keySet())) {
            stopPortalState(portalId);
        }
        portalStates.clear();

        Set<Player> affectedPlayers = new HashSet<>();
        affectedPlayers.addAll(temporarilyEnabledPortalsByPlayer.keySet());
        affectedPlayers.addAll(temporarilyDisabledPortalsByPlayer.keySet());
        for (Player player : affectedPlayers) {
            clearTemporaryPortalsForPlayer(player);
        }
        schematicBlockMapCache.clear();
    }

    private void stopPortalState(String portalId) {
        PortalRuntimeState state = portalStates.remove(portalId);
        if (state == null) return;

        World expectedWorld = worldSupplier.get();

        for (Player viewer : new ArrayList<>(state.revealedBlocksByViewer.keySet())) {
            setTemporaryPortalEnabled(viewer, portalId, false);

            if (expectedWorld != null
                    && viewer.isOnline()
                    && viewer.getWorld().getUID().equals(expectedWorld.getUID())) {
                resetPortalPreview(state, viewer, expectedWorld, true, true);
            } else {
                // 別ワールドへの復元パケット送信を避け、予約と表示状態だけ破棄する
                cancelAllPendingRevertsForViewer(state, viewer);
                state.revealedBlocksByViewer.remove(viewer);
            }
        }

        state.revealedBlocksByViewer.clear();
        state.portalBlockPositions.clear();

        cancelAllPendingReverts(state);

        state.lastActorLocations.clear();
        state.lastActorProgress.clear();
        state.previousVisibleActorIds.clear();
    }

    private ApproachEvaluation evaluateActorApproach(
            PortalRuntimeState state,
            World world,
            List<Player> worldPlayers,
            String portalId,
            List<BlockPosition> portalBlocks
    ) {
        double maxProgress = 0.0;
        boolean departedAbruptly = false;
        Set<UUID> currentVisibleActorIds = new HashSet<>();

        for (Player actor : worldPlayers) {
            if (!isPortalVisibleToPlayer(actor, portalId)) continue;

            UUID uuid = actor.getUniqueId();
            currentVisibleActorIds.add(uuid);

            Location currLoc = actor.getLocation();
            double dist = calculateNearestPortalDistance(currLoc, portalBlocks);
            double currProgress = calculateRevealProgress(dist);
            maxProgress = Math.max(maxProgress, currProgress);

            Location prevLoc = state.lastActorLocations.get(uuid);
            double prevProgress = state.lastActorProgress.getOrDefault(uuid, 0.0);

            if (prevLoc != null && prevProgress > 0.15 && currProgress < prevProgress) {
                if (prevLoc.getWorld() == null || !prevLoc.getWorld().getUID().equals(world.getUID())) {
                    departedAbruptly = true;
                } else if (prevLoc.distance(currLoc) >= ABRUPT_MOVE_DISTANCE_THRESHOLD) {
                    departedAbruptly = true;
                }
            }

            state.lastActorLocations.put(uuid, currLoc.clone());
            state.lastActorProgress.put(uuid, currProgress);
        }

        for (UUID prevId : state.previousVisibleActorIds) {
            if (!currentVisibleActorIds.contains(prevId)) {
                double prevProgress = state.lastActorProgress.getOrDefault(prevId, 0.0);
                if (prevProgress > 0.15) {
                    departedAbruptly = true;
                }
            }
        }

        state.previousVisibleActorIds.clear();
        state.previousVisibleActorIds.addAll(currentVisibleActorIds);
        state.lastActorLocations.keySet().retainAll(currentVisibleActorIds);
        state.lastActorProgress.keySet().retainAll(currentVisibleActorIds);

        return new ApproachEvaluation(maxProgress, departedAbruptly);
    }

    private void updatePortalPreviewForViewer(
            PortalRuntimeState state,
            Player viewer,
            World world,
            List<BlockPosition> sortedTargetsFromCenter,
            Location portalCenter,
            Map<BlockPosition, BlockData> portalBlockDataMap,
            double progress,
            boolean departedAbruptly
    ) {
        int targetCount = (int) Math.round(sortedTargetsFromCenter.size() * progress);
        Set<BlockPosition> desiredPositions = new HashSet<>(
                sortedTargetsFromCenter.subList(0, Math.min(targetCount, sortedTargetsFromCenter.size()))
        );
        Map<BlockPosition, BlockData> previousRevealed = state.revealedBlocksByViewer.computeIfAbsent(viewer, _ -> new HashMap<>());

        Map<BlockPosition, BlockData> toShow = new HashMap<>();
        for (BlockPosition bp : desiredPositions) {
            cancelPendingRevert(state, viewer, bp);

            if (!previousRevealed.containsKey(bp)) {
                BlockData data = portalBlockDataMap.get(bp);
                if (data != null) {
                    toShow.put(bp, data);
                    previousRevealed.put(bp, data);
                }
            }
        }

        if (!toShow.isEmpty()) {
            //noinspection UnstableApiUsage
            viewer.sendMultiBlockChange(BlockPosition.mapToPaper(toShow));

            viewer.playSound(
                    portalCenter,
                    Sound.BLOCK_AMETHYST_BLOCK_STEP,
                    1.0f,
                    2.0f
            );
        }

        List<BlockPosition> removedPositions = previousRevealed.keySet().stream()
                .filter(bp -> !desiredPositions.contains(bp))
                .sorted(Comparator
                        .comparingInt(BlockPosition::y).reversed()
                        .thenComparing(Comparator.comparingDouble((BlockPosition bp) -> distanceSqToCenter(bp, portalCenter)).reversed()))
                .toList();

        long baseDelay = departedAbruptly ? ABRUPT_REVERT_DELAY_TICKS : PORTAL_REVERT_DELAY_TICKS;
        long totalTicks = departedAbruptly ? ABRUPT_REVERT_TOTAL_TICKS : PORTAL_REVERT_TOTAL_TICKS;

        int count = removedPositions.size();
        for (int i = 0; i < count; i++) {
            BlockPosition pos = removedPositions.get(i);
            long spreadTicks = (count <= 1)
                    ? 0L
                    : Math.round((totalTicks * i) / (double) (count - 1));
            BlockData shownData = previousRevealed.get(pos);
            boolean isPortalBlock = state.portalBlockPositions.contains(pos);
            scheduleRevertBlock(state, viewer, world, pos, shownData, isPortalBlock, baseDelay + spreadTicks);
        }
    }

    private void scheduleRevertBlock(
            PortalRuntimeState state,
            Player viewer,
            World world,
            BlockPosition pos,
            @Nullable BlockData previousShownData,
            boolean isPortalBlock,
            long delayTicks
    ) {
        Map<BlockPosition, BukkitTask> tasks = state.pendingRevertTasksByViewer.computeIfAbsent(viewer, _ -> new HashMap<>());
        if (tasks.containsKey(pos)) {
            return;
        }

        BukkitTask task = plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
            Map<BlockPosition, BukkitTask> viewerTasks = state.pendingRevertTasksByViewer.get(viewer);
            if (viewerTasks != null) {
                viewerTasks.remove(pos);
                if (viewerTasks.isEmpty()) {
                    state.pendingRevertTasksByViewer.remove(viewer);
                }
            }

            Map<BlockPosition, BlockData> currentRevealed = state.revealedBlocksByViewer.get(viewer);
            if (currentRevealed != null) {
                currentRevealed.remove(pos);
                if (currentRevealed.isEmpty()) {
                    state.revealedBlocksByViewer.remove(viewer);
                }
            }

            if (!viewer.isOnline() || !viewer.getWorld().getUID().equals(world.getUID())) {
                return;
            }

            // 他のポータルが現在このブロックを表示中なら上書きしない
            if (isBlockActivelyRevealedByOtherPortal(viewer, pos)) {
                return;
            }

            BlockData viewerMapData = getViewerMapBlockData(viewer, world, pos);
            BlockData revertedToData;
            if (viewerMapData != null) {
                //noinspection UnstableApiUsage
                viewer.sendMultiBlockChange(BlockPosition.mapToPaper(Map.of(pos, viewerMapData)));
                revertedToData = viewerMapData;
            } else {
                BlockState blockState = world.getBlockState(pos.x(), pos.y(), pos.z());
                viewer.sendBlockChanges(List.of(blockState));
                revertedToData = blockState.getBlockData();
            }

            Location particleLocation = new Location(viewer.getWorld(), pos.x() + 0.5, pos.y() + 0.5, pos.z() + 0.5);

            if (isPortalBlock
                    && revertedToData.getMaterial().isAir()
                    && previousShownData != null
                    && !previousShownData.getMaterial().isAir()) {
                viewer.spawnParticle(
                        Particle.BLOCK,
                        particleLocation,
                        12,
                        0.25,
                        0.25,
                        0.25,
                        0.05,
                        previousShownData
                );
            }

            if (isPortalBlock
                    && previousShownData != null
                    && !previousShownData.getMaterial().isAir()) {
                viewer.playSound(
                        particleLocation,
                        Sound.BLOCK_AMETHYST_BLOCK_CHIME,
                        1.0f,
                        1.0f
                );
                if (viewerTasks == null || viewerTasks.size() % 3 == 0) {
                    viewer.playSound(
                            particleLocation,
                            Sound.BLOCK_AMETHYST_BLOCK_BREAK,
                            0.5f,
                            0.0f
                    );
                }
            }
        }, Math.max(0L, delayTicks));

        tasks.put(pos, task);
    }

    private boolean isBlockActivelyRevealedByOtherPortal(Player viewer, BlockPosition pos) {
        for (PortalRuntimeState otherState : portalStates.values()) {
            Map<BlockPosition, BlockData> revealed = otherState.revealedBlocksByViewer.get(viewer);
            if (revealed != null && revealed.containsKey(pos)) {
                return true;
            }
        }
        return false;
    }

    private void resetPortalPreview(
            PortalRuntimeState state,
            Player viewer,
            World world,
            boolean immediate,
            boolean departedAbruptly
    ) {
        cancelAllPendingRevertsForViewer(state, viewer);

        Map<BlockPosition, BlockData> previousRevealed = state.revealedBlocksByViewer.remove(viewer);
        if (previousRevealed == null || previousRevealed.isEmpty()) return;
        if (!viewer.isOnline() || !viewer.getWorld().getUID().equals(world.getUID())) return;

        if (immediate) {
            Map<BlockPosition, BlockData> mapBlocksToRestore = new HashMap<>();
            List<BlockState> worldBlocksToRestore = new ArrayList<>();

            for (BlockPosition bp : previousRevealed.keySet()) {
                if (isBlockActivelyRevealedByOtherPortal(viewer, bp)) {
                    continue;
                }
                BlockData viewerMapData = getViewerMapBlockData(viewer, world, bp);
                if (viewerMapData != null) {
                    mapBlocksToRestore.put(bp, viewerMapData);
                } else {
                    worldBlocksToRestore.add(world.getBlockState(bp.x(), bp.y(), bp.z()));
                }
            }

            if (!mapBlocksToRestore.isEmpty()) {
                //noinspection UnstableApiUsage
                viewer.sendMultiBlockChange(BlockPosition.mapToPaper(mapBlocksToRestore));
            }
            if (!worldBlocksToRestore.isEmpty()) {
                viewer.sendBlockChanges(worldBlocksToRestore);
            }
        } else {
            long baseDelay = departedAbruptly ? ABRUPT_REVERT_DELAY_TICKS : PORTAL_REVERT_DELAY_TICKS;
            for (Map.Entry<BlockPosition, BlockData> entry : previousRevealed.entrySet()) {
                BlockPosition pos = entry.getKey();
                boolean isPortalBlock = state.portalBlockPositions.contains(pos);
                scheduleRevertBlock(state, viewer, world, pos, entry.getValue(), isPortalBlock, baseDelay);
            }
        }
    }

    private void cancelAllPendingReverts(PortalRuntimeState state) {
        for (Map<BlockPosition, BukkitTask> tasks : state.pendingRevertTasksByViewer.values()) {
            for (BukkitTask task : tasks.values()) {
                if (task != null) {
                    task.cancel();
                }
            }
        }
        state.pendingRevertTasksByViewer.clear();
    }

    private void cancelPendingRevert(PortalRuntimeState state, Player viewer, BlockPosition pos) {
        Map<BlockPosition, BukkitTask> tasks = state.pendingRevertTasksByViewer.get(viewer);
        if (tasks == null) return;
        BukkitTask task = tasks.remove(pos);
        if (task != null) {
            task.cancel();
        }
        if (tasks.isEmpty()) {
            state.pendingRevertTasksByViewer.remove(viewer);
        }
    }

    private void cancelAllPendingRevertsForViewer(PortalRuntimeState state, Player viewer) {
        Map<BlockPosition, BukkitTask> tasks = state.pendingRevertTasksByViewer.remove(viewer);
        if (tasks == null) return;
        for (BukkitTask task : tasks.values()) {
            if (task != null) {
                task.cancel();
            }
        }
    }

    private Map<BlockPosition, BlockData> buildTargetBlockDataMap(
            SougenMap sourceMap,
            World world,
            BlockPosition portalMin,
            BlockPosition portalMax,
            int groundY,
            double portalCenterX,
            double portalCenterZ,
            double progress
    ) {
        Map<BlockPosition, BlockData> schematicIndexMap = buildSchematicBlockMap(sourceMap.schematic());

        Set<BlockPosition> portalPositionSet = new LinkedHashSet<>(collectBlockPositions(portalMin, portalMax));
        Set<BlockPosition> candidatePositions = new LinkedHashSet<>(portalPositionSet);

        double currentGroundRadius = GROUND_MAX_RADIUS * progress;
        if (currentGroundRadius > 0.0) {
            int ceilR = (int) Math.ceil(currentGroundRadius);
            int baseX = (int) Math.floor(portalCenterX);
            int baseZ = (int) Math.floor(portalCenterZ);
            double radiusSq = currentGroundRadius * currentGroundRadius;

            for (int x = baseX - ceilR; x <= baseX + ceilR; x++) {
                for (int z = baseZ - ceilR; z <= baseZ + ceilR; z++) {
                    double dx = (x + 0.5) - portalCenterX;
                    double dz = (z + 0.5) - portalCenterZ;
                    if (dx * dx + dz * dz <= radiusSq) {
                        candidatePositions.add(new BlockPosition(x, groundY, z));
                    }
                }
            }
        }

        Map<BlockPosition, BlockData> result = new LinkedHashMap<>();
        for (BlockPosition bp : candidatePositions) {
            BlockData schematicData = schematicIndexMap.get(bp);
            if (portalPositionSet.contains(bp)) {
                // ポータル立体領域内: schematic に無ければマップ上は AIR とみなす
                result.put(bp, schematicData != null ? schematicData : AIR_BLOCK_DATA);
            } else {
                // 地面領域: schematic の非 AIR、なければワールドの非 AIR を反映
                if (schematicData != null && !schematicData.getMaterial().isAir()) {
                    result.put(bp, schematicData);
                } else {
                    BlockData worldData = world.getBlockData(bp.x(), bp.y(), bp.z());
                    if (!worldData.getMaterial().isAir()) {
                        result.put(bp, worldData);
                    }
                }
            }
        }
        return result;
    }

    private Map<BlockPosition, BlockData> buildSchematicBlockMap(SougenSchematic schematic) {
        return schematicBlockMapCache.computeIfAbsent(schematic, source -> {
            List<BlockPosition> posList = source.positionList();
            List<BlockData> dataList = source.blockDataList();
            Map<BlockPosition, BlockData> indexMap = new HashMap<>(
                    Math.max(16, (int) (posList.size() / 0.75f) + 1)
            );

            int size = Math.min(posList.size(), dataList.size());
            for (int i = 0; i < size; i++) {
                // 従来の positionList().indexOf() と同じく、重複位置は先頭を採用する。
                indexMap.putIfAbsent(posList.get(i), dataList.get(i));
            }
            return indexMap;
        });
    }

    private @Nullable BlockData getViewerMapBlockData(Player viewer, World world, BlockPosition pos) {
        SougenMap viewerMap = playerMapProvider.apply(viewer);
        if (viewerMap == null || !viewerMap.destWorldId().equals(world.getUID())) {
            return null;
        }
        Map<BlockPosition, BlockData> viewerMapBlocks = buildSchematicBlockMap(viewerMap.schematic());
        return viewerMapBlocks.get(pos);
    }

    private double calculateNearestPortalDistance(Location playerLoc, List<BlockPosition> portalBlocks) {
        double minDistSq = Double.MAX_VALUE;
        double px = playerLoc.getX();
        double py = playerLoc.getY();
        double pz = playerLoc.getZ();

        for (BlockPosition bp : portalBlocks) {
            double dx = px - (bp.x() + 0.5);
            double dy = (py - (bp.y() + 0.5)) * Y_DISTANCE_WEIGHT;
            double dz = pz - (bp.z() + 0.5);
            double distSq = dx * dx + dy * dy + dz * dz;
            if (distSq < minDistSq) {
                minDistSq = distSq;
            }
        }
        return minDistSq == Double.MAX_VALUE ? Double.MAX_VALUE : Math.sqrt(minDistSq);
    }

    private List<BlockPosition> collectBlockPositions(BlockPosition min, BlockPosition max) {
        int minX = Math.min(min.x(), max.x());
        int maxX = Math.max(min.x(), max.x());
        int minY = Math.min(min.y(), max.y());
        int maxY = Math.max(min.y(), max.y());
        int minZ = Math.min(min.z(), max.z());
        int maxZ = Math.max(min.z(), max.z());

        List<BlockPosition> list = new ArrayList<>();
        for (int x = minX; x <= maxX; x++) {
            for (int y = minY; y <= maxY; y++) {
                for (int z = minZ; z <= maxZ; z++) {
                    list.add(new BlockPosition(x, y, z));
                }
            }
        }
        return list;
    }

    private boolean isPortalVisibleToPlayer(Player player, String portalId) {
        SougenMap currentMap = playerMapProvider.apply(player);
        return currentMap != null && currentMap.config().portals().containsKey(portalId);
    }

    private double calculateRevealProgress(double distance) {
        if (distance >= PORTAL_REVEAL_MAX_DIST) return 0.0;
        if (distance <= PORTAL_REVEAL_MIN_DIST) return 1.0;
        return (PORTAL_REVEAL_MAX_DIST - distance) / (PORTAL_REVEAL_MAX_DIST - PORTAL_REVEAL_MIN_DIST);
    }

    private double distanceSqToCenter(BlockPosition bp, Location center) {
        double dx = bp.x() + 0.5 - center.getX();
        double dy = bp.y() + 0.5 - center.getY();
        double dz = bp.z() + 0.5 - center.getZ();
        return dx * dx + dy * dy + dz * dz;
    }

    private List<BlockPosition> getPositionsSortedByCenter(Set<BlockPosition> candidates, Location portalCenter) {
        List<BlockPosition> list = new ArrayList<>(candidates);
        list.sort(Comparator.comparingDouble(bp -> distanceSqToCenter(bp, portalCenter)));
        return list;
    }

}
