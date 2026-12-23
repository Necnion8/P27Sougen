package com.gmail.necnionch.myplugin.p27sougen.bukkit.util;

import java.util.Map;
import java.util.stream.Collectors;

@SuppressWarnings("unused")
public record BlockPosition(int x, int y, int z) {

    public static BlockPosition of(com.comphenix.protocol.wrappers.BlockPosition bp) {
        return new BlockPosition(bp.getX(), bp.getY(), bp.getZ());
    }

    public com.comphenix.protocol.wrappers.BlockPosition toProtocolLib() {
        return new com.comphenix.protocol.wrappers.BlockPosition(x, y, z);
    }

    @SuppressWarnings("UnstableApiUsage")
    public static BlockPosition of(io.papermc.paper.math.Position p) {
        return new BlockPosition(p.blockX(), p.blockY(), p.blockZ());
    }

    @SuppressWarnings("UnstableApiUsage")
    public io.papermc.paper.math.BlockPosition toPaper() {
        return io.papermc.paper.math.Position.block(x, y, z);
    }

    public static BlockPosition of(org.bukkit.Location location) {
        return new BlockPosition(location.getBlockX(), location.getBlockY(), location.getBlockZ());
    }

    public org.bukkit.Location toBukkitLocation(org.bukkit.World world) {
        return new org.bukkit.Location(world, x, y, z);
    }

    @SuppressWarnings("UnstableApiUsage")
    public static <V> Map<io.papermc.paper.math.BlockPosition, V> mapToPaper(Map<BlockPosition, V> map) {
        return map
                .entrySet()
                .stream()
                .collect(Collectors.toMap(e -> e.getKey().toPaper(), Map.Entry::getValue));
    }


    public static BlockPosition serialize(String string) throws NumberFormatException {
        String[] split = string.split(",");
        if (3 <= split.length) {
            int x, y, z;
            x = Integer.parseInt(split[0].trim());
            y = Integer.parseInt(split[1].trim());
            z = Integer.parseInt(split[2].trim());
            return new BlockPosition(x, y, z);
        }
        throw new IllegalArgumentException("Invalid block position params: " + string);
    }

    public String deserialize() {
        return x + "," + y + "," + z;
    }

}
