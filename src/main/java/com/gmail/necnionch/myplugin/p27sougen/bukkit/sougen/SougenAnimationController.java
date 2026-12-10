package com.gmail.necnionch.myplugin.p27sougen.bukkit.sougen;

import com.gmail.necnionch.myplugin.p27sougen.bukkit.util.BlockPosition;
import com.google.common.collect.ArrayListMultimap;
import com.google.common.collect.ListMultimap;
import org.bukkit.*;
import org.bukkit.block.BlockState;
import org.bukkit.block.TileState;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitScheduler;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.BoundingBox;
import org.jetbrains.annotations.Nullable;

import java.util.*;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Predicate;
import java.util.stream.Collectors;

final class SougenAnimationController {

    private static final int STONE_LAG = 6;

    private static final BlockData STONE_BLOCK_DATA =
            Bukkit.createBlockData(Material.STONE);

    private static final BlockData AIR_BLOCK_DATA =
            Bukkit.createBlockData(Material.AIR);

    private static final Set<Material> HEAD_MATERIALS =
            Arrays.stream(Material.values())
                    .filter(m -> m.name().endsWith("_HEAD")
                            || m.name().endsWith("_SKULL")
                            || m.name().endsWith("_CARPET"))
                    .collect(Collectors.toSet());

    private static final Predicate<Material> IS_BLOCK_PREVIEW =
            type -> type.isCollidable()
                    && Material.LILY_PAD != type
                    && Material.BARRIER != type
                    && Material.LIGHT != type
                    && !HEAD_MATERIALS.contains(type);

    private final JavaPlugin plugin;
    private final EntityVisibilityHandler entityVisibilityHandler;

    private final ListMultimap<Player, Integer> playerAnimationTasks =
            ArrayListMultimap.create();

    SougenAnimationController(
            JavaPlugin plugin,
            EntityVisibilityHandler entityVisibilityHandler
    ) {
        this.plugin = Objects.requireNonNull(plugin, "plugin");
        this.entityVisibilityHandler = Objects.requireNonNull(
                entityVisibilityHandler,
                "entityVisibilityHandler"
        );
    }

    void playMapApplyAnimation(
            Player player,
            SougenMap map,
            @Nullable SougenMap prevMap,
            double thickness
    ) {
        if (!player.isOnline()) return;

        World world = player.getWorld();
        List<BlockPosition> nextPosList = map.schematic().positionList();
        List<BlockData> nextDataList = map.schematic().blockDataList();
        Set<BlockPosition> nextPosSet = new HashSet<>(nextPosList);

        List<BlockPosition> positions = new ArrayList<>(nextPosList);

        if (prevMap != null
                && world.getUID().equals(prevMap.destWorldId())) {
            for (BlockPosition bp : prevMap.schematic().positionList()) {
                if (!nextPosSet.contains(bp)) {
                    positions.add(bp);
                }
            }
        }

        int nextSize = nextPosList.size();

        BlockEntryResolver resolver = (index, bp) -> {
            if (index < nextSize) {
                return SougenBlockEntry.ofSchematic(
                        nextDataList.get(index), true
                );
            }

            return SougenBlockEntry.fromWorld(
                    world, bp, true, false
            );
        };

        playBlockAnimation(
                player, world, map, positions,
                resolver, thickness, true
        );
    }

    void playMapRevertAnimation(
            Player player,
            SougenMap map,
            double thickness
    ) {
        if (!player.isOnline()) return;

        World world = player.getWorld();
        List<BlockPosition> positions =
                new ArrayList<>(map.schematic().positionList());

        BlockEntryResolver resolver =
                (_, bp) -> SougenBlockEntry.fromWorld(
                        world, bp, true, true
                );

        playBlockAnimation(
                player, world, map, positions,
                resolver, thickness, false
        );
    }

    private void playBlockAnimation(
            Player player,
            World world,
            SougenMap map,
            List<BlockPosition> positions,
            BlockEntryResolver resolver,
            double thickness,
            boolean showEntitiesOnApply
    ) {
        if (!Double.isFinite(thickness) || thickness <= 0.0) {
            throw new IllegalArgumentException(
                    "thickness must be a finite positive number: " + thickness
            );
        }

        Location centerLoc = player.getLocation().toBlockLocation();

        List<AnimationWave> waves = buildAnimationWaves(
                world, centerLoc, positions, resolver, thickness
        );

        if (waves.isEmpty()) {
            return;
        }

        AnimationTask task = new AnimationTask(
                player,
                waves,
                wave -> {
                    if (!wave.previewBlocks().isEmpty()) {
                        //noinspection UnstableApiUsage
                        player.sendMultiBlockChange(
                                BlockPosition.mapToPaper(wave.previewBlocks())
                        );
                    }
                },
                (wave, tick) -> {
                    if (!wave.commitBlocks().isEmpty()) {
                        //noinspection UnstableApiUsage
                        player.sendMultiBlockChange(
                                BlockPosition.mapToPaper(wave.commitBlocks())
                        );
                    }

                    // sendMultiBlockChange の直後に TileState を同期
                    for (Map.Entry<BlockPosition, SougenBlockEntry> e
                            : wave.entries().entrySet()) {

                        TileState tileState = e.getValue().tileState();

                        if (tileState != null) {
                            BlockPosition pos = e.getKey();

                            //noinspection UnstableApiUsage
                            player.sendBlockUpdate(
                                    new Location(
                                            world,
                                            pos.x(),
                                            pos.y(),
                                            pos.z()
                                    ),
                                    tileState
                            );
                        }
                    }

                    if (!wave.entities().isEmpty()) {
                        entityVisibilityHandler.update(
                                player,
                                map.id(),
                                wave.entities(),
                                showEntitiesOnApply
                        );
                    }

                    Map<BlockPosition, BlockData> effectBlocks =
                            wave.entries().entrySet().stream()
                                    .filter(e -> e.getValue().playEffects())
                                    .collect(Collectors.toMap(
                                            Map.Entry::getKey,
                                            e -> e.getValue().blockData()
                                    ));

                    if (!effectBlocks.isEmpty()) {
                        playBlockParticle(player, map, effectBlocks);

                        if (tick % 3 == 0) {
                            playBlockSound(
                                    player,
                                    effectBlocks,
                                    wave.radius()
                            );
                        }
                    }
                }
        );

        BukkitTask scheduled =
                task.runTaskTimer(plugin, 0L, 1L);

        playerAnimationTasks.put(
                player,
                scheduled.getTaskId()
        );
    }

    private void playBlockSound(
            Player player,
            Map<BlockPosition, BlockData> blocks,
            double radius
    ) {
        if (blocks.isEmpty()) return;

        List<BlockData> values = new ArrayList<>(blocks.values());

        SoundGroup soundGroup = values.get(
                ThreadLocalRandom.current().nextInt(values.size())
        ).getSoundGroup();

        player.playSound(
                player.getLocation(),
                soundGroup.getPlaceSound(),
                (float) (
                        soundGroup.getVolume()
                                * Math.min(
                                1.0,
                                4.0 / Math.max(0.1, radius)
                        )
                ),
                soundGroup.getPitch()
        );
    }

    private void playBlockParticle(
            Player player,
            SougenMap map,
            Map<BlockPosition, BlockData> blocks
    ) {
        List<BlockPosition> nonAirBlocks =
                blocks.entrySet().stream()
                        .filter(e ->
                                map.destPosition().y() - 2
                                        <= e.getKey().y()
                        )
                        .filter(e ->
                                !e.getValue().getMaterial().isAir()
                        )
                        .map(Map.Entry::getKey)
                        .toList();

        if (nonAirBlocks.isEmpty()) return;

        for (int i = 0; i < nonAirBlocks.size() / 20; i++) {
            int index = ThreadLocalRandom.current()
                    .nextInt(nonAirBlocks.size());

            BlockPosition blockPosition =
                    nonAirBlocks.get(index);

            player.spawnParticle(
                    i % 2 == 0
                            ? Particle.FIREWORK
                            : Particle.HAPPY_VILLAGER,
                    blockPosition.x() + 0.5,
                    blockPosition.y() + 1,
                    blockPosition.z() + 0.5,
                    1, 5, .5, 5, 0.1
            );
        }
    }

    private List<AnimationWave> buildAnimationWaves(
            World world,
            Location centerLocation,
            List<BlockPosition> posList,
            BlockEntryResolver resolver,
            double thickness
    ) {
        Map<Double, Map<BlockPosition, SougenBlockEntry>> distanceGroups =
                new TreeMap<>();

        for (int i = 0; i < posList.size(); i++) {
            BlockPosition bp = posList.get(i);

            double dx = bp.x() - centerLocation.x();
            double dy = bp.y() - centerLocation.y();
            double dz = bp.z() - centerLocation.z();
            double distance = Math.sqrt(dx * dx + dy * dy + dz * dz);
            double roundedDistance =
                    Math.round(distance / thickness) * thickness;

            distanceGroups
                    .computeIfAbsent(
                            roundedDistance,
                            _ -> new HashMap<>()
                    )
                    .put(bp, resolver.resolve(i, bp));
        }

        if (distanceGroups.isEmpty()) {
            return Collections.emptyList();
        }

        // すべての wave を包含する範囲で Entity を一度だけ検索する。
        double maxOuterRadius = distanceGroups.keySet().stream()
                .mapToDouble(radius -> radius + thickness)
                .max()
                .orElse(0.0);

        BoundingBox scanBox = new BoundingBox(
                centerLocation.getX() - maxOuterRadius,
                centerLocation.getY() - maxOuterRadius,
                centerLocation.getZ() - maxOuterRadius,
                centerLocation.getX() + maxOuterRadius,
                centerLocation.getY() + maxOuterRadius,
                centerLocation.getZ() + maxOuterRadius
        );

        Map<Entity, Double> nearbyEntityDistances = new LinkedHashMap<>();
        for (Entity entity : world.getNearbyEntities(scanBox)) {
            if (entity.getType() == EntityType.PLAYER) {
                continue;
            }
            nearbyEntityDistances.put(
                    entity,
                    entity.getLocation().distanceSquared(centerLocation)
            );
        }

        List<AnimationWave> waves = new ArrayList<>(distanceGroups.size());

        for (Map.Entry<Double, Map<BlockPosition, SougenBlockEntry>> entry
                : distanceGroups.entrySet()) {

            double currentRadius = entry.getKey();
            double outerRadius = currentRadius + thickness;
            double innerRadius = Math.max(0.0, currentRadius - thickness);
            double outerRadiusSq = outerRadius * outerRadius;
            double innerRadiusSq = innerRadius * innerRadius;

            List<Entity> matchedEntities = new ArrayList<>();
            for (Map.Entry<Entity, Double> entityEntry
                    : nearbyEntityDistances.entrySet()) {
                double distSq = entityEntry.getValue();
                if (distSq >= innerRadiusSq && distSq <= outerRadiusSq) {
                    matchedEntities.add(entityEntry.getKey());
                }
            }

            waves.add(
                    AnimationWave.of(
                            entry.getValue(),
                            matchedEntities,
                            currentRadius
                    )
            );
        }

        return waves;
    }

    void cancelAllAnimations(Player player) {
        BukkitScheduler scheduler =
                plugin.getServer().getScheduler();

        for (Integer taskId : playerAnimationTasks.removeAll(player)) {
            scheduler.cancelTask(taskId);
        }
    }

    private class AnimationTask extends BukkitRunnable {

        private final Player player;
        private final List<AnimationWave> waves;
        private final PreviewExecutor onPreview;
        private final CommitExecutor onCommit;
        private final int totalWaves;
        private int tick = 0;

        @FunctionalInterface
        private interface PreviewExecutor {
            void execute(AnimationWave wave);
        }

        @FunctionalInterface
        private interface CommitExecutor {
            void execute(AnimationWave wave, int tick);
        }

        private AnimationTask(
                Player player,
                List<AnimationWave> waves,
                PreviewExecutor onPreview,
                CommitExecutor onCommit
        ) {
            this.player = player;
            this.waves = waves;
            this.onPreview = onPreview;
            this.onCommit = onCommit;
            this.totalWaves = waves.size();
        }

        @Override
        public void run() {
            if (!player.isOnline() || tick >= totalWaves + STONE_LAG) {
                cancel();
                playerAnimationTasks.remove(player, getTaskId());
                return;
            }

            int finalIndex = tick - STONE_LAG;

            if (finalIndex >= 0 && finalIndex < totalWaves) {
                onCommit.execute(waves.get(finalIndex), tick);
            }

            if (tick < totalWaves) {
                onPreview.execute(waves.get(tick));
            }

            if (tick == 0) {
                player.playSound(
                        player.getLocation(),
                        Sound.BLOCK_BEACON_DEACTIVATE,
                        .75f,
                        2f
                );
            }

            tick++;
        }
    }

    private record SougenBlockEntry(
            BlockData blockData,
            @Nullable TileState tileState,
            boolean revertFromWorld,
            boolean playEffects
    ) {
        private BlockData previewBlockData() {
            return IS_BLOCK_PREVIEW.test(blockData.getMaterial())
                    ? STONE_BLOCK_DATA
                    : AIR_BLOCK_DATA;
        }

        private static SougenBlockEntry ofSchematic(
                BlockData blockData,
                boolean playEffects
        ) {
            return new SougenBlockEntry(
                    blockData,
                    null,
                    false,
                    playEffects
            );
        }

        private static SougenBlockEntry fromWorld(
                World world,
                BlockPosition pos,
                boolean revertFromWorld,
                boolean playEffects
        ) {
            BlockState state =
                    world.getBlockState(pos.x(), pos.y(), pos.z());

            TileState tile =
                    (state instanceof TileState ts) ? ts : null;

            return new SougenBlockEntry(
                    state.getBlockData(),
                    tile,
                    revertFromWorld,
                    playEffects
            );
        }
    }

    @FunctionalInterface
    private interface BlockEntryResolver {
        SougenBlockEntry resolve(int index, BlockPosition pos);
    }

    private record AnimationWave(
            Map<BlockPosition, SougenBlockEntry> entries,
            Map<BlockPosition, BlockData> previewBlocks,
            Map<BlockPosition, BlockData> commitBlocks,
            List<Entity> entities,
            double radius
    ) {
        private static AnimationWave of(
                Map<BlockPosition, SougenBlockEntry> entries,
                List<Entity> entities,
                double radius
        ) {
            Map<BlockPosition, BlockData> preview =
                    new HashMap<>(entries.size());

            Map<BlockPosition, BlockData> commit =
                    new HashMap<>(entries.size());

            for (Map.Entry<BlockPosition, SougenBlockEntry> e
                    : entries.entrySet()) {

                BlockPosition pos = e.getKey();
                SougenBlockEntry entry = e.getValue();

                preview.put(pos, entry.previewBlockData());
                commit.put(pos, entry.blockData());
            }

            return new AnimationWave(
                    entries,
                    preview,
                    commit,
                    entities,
                    radius
            );
        }
    }

    @FunctionalInterface
    interface EntityVisibilityHandler {
        void update(
                Player player,
                @Nullable String mapId,
                List<Entity> entities,
                boolean apply
        );
    }
}