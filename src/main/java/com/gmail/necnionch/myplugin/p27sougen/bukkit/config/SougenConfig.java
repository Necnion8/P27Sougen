package com.gmail.necnionch.myplugin.p27sougen.bukkit.config;

import com.gmail.necnionch.myplugin.p27sougen.bukkit.sougen.SougenMap;
import com.gmail.necnionch.myplugin.p27sougen.bukkit.util.BlockPosition;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.stream.Collectors;

public class SougenConfig extends BukkitConfiguration {

    private @Nullable String world;
    private @Nullable BlockPosition center;
    private @Nullable String autoMapId;
    private boolean chairs;
    private final List<@Nullable String> toggleList = new ArrayList<>();
    private final Map<String, SougenMap.Config> maps = new LinkedHashMap<>();
    private final Set<String> hologramIds = new HashSet<>();
    private final Set<String> portalIds = new HashSet<>();
    private final ToggleItem toggleItem = new ToggleItem();
    private final Lobby lobby = new Lobby();

    public SougenConfig(Plugin plugin) {
        super(plugin, "sougen.yml", "sougen.yml");
    }

    @Override
    protected boolean onLoaded() {
        toggleList.clear();
        maps.clear();
        hologramIds.clear();
        portalIds.clear();

        Path mapsPath = dataFolder.resolve("maps");
        try {
            Files.createDirectories(mapsPath);
        } catch (IOException ignored) {
        }

        String tmp = config.getString("location", "0,60,0,lobby");
        String[] split = tmp.split(",", 4);
        int centerX = 0, centerY = 60, centerZ = 0;
        world = (4 <= split.length) ? split[3] : "lobby";
        if (3 <= split.length) {
            try {
                centerX = Integer.parseInt(split[0].trim());
                centerY = Integer.parseInt(split[1].trim());
                centerZ = Integer.parseInt(split[2].trim());
            } catch (NumberFormatException e) {
                log.severe("Invalid location coordinates: " + tmp);
            }
        }
        center = new BlockPosition(centerX, centerY, centerZ);
        autoMapId = config.getString("auto-map");
        chairs = config.getBoolean("chairs", true);

        List<?> rawToggleList = config.getList("toggle-list");
        if (rawToggleList != null) {
            for (Object entry : rawToggleList) {
                toggleList.add(entry != null ? String.valueOf(entry) : null);
            }
        }

        ConfigurationSection mapsSection = config.getConfigurationSection("maps");
        if (mapsSection != null) {
            for (String mapId : mapsSection.getKeys(false)) {
                ConfigurationSection section = mapsSection.getConfigurationSection(mapId);
                if (section == null || maps.containsKey(mapId)) continue;

                String name = section.getString("name");
                List<String> holograms = section.getStringList("holograms");
                Map<String, SougenMap.Portal> portals = parsePortals(section.getConfigurationSection("portals"));

                String file = section.getString("file");
                if (file == null || file.isEmpty()) {
                    file = mapId + ".schem";
                }
                Path schematicFile = mapsPath.resolve(file);

                boolean allowBerries = section.getBoolean("allow-berries", true);

                maps.put(mapId, new SougenMap.Config(mapId, name, schematicFile, holograms, portals, allowBerries));
                hologramIds.addAll(holograms);
                portalIds.addAll(portals.keySet());
            }
        }
        return true;
    }

    private Map<String, SougenMap.Portal> parsePortals(@Nullable ConfigurationSection portalsSection) {
        Map<String, SougenMap.Portal> result = new LinkedHashMap<>();
        if (portalsSection == null) {
            return result;
        }

        for (String portalId : portalsSection.getKeys(false)) {
            String rawRange = portalsSection.getString(portalId);
            if (rawRange == null) continue;

            String[] coords = rawRange.split(",", 6);
            if (coords.length < 6) {
                log.severe("Invalid portal range for '" + portalId + "': " + rawRange);
                continue;
            }

            try {
                int x1 = Integer.parseInt(coords[0].trim());
                int y1 = Integer.parseInt(coords[1].trim());
                int z1 = Integer.parseInt(coords[2].trim());
                int x2 = Integer.parseInt(coords[3].trim());
                int y2 = Integer.parseInt(coords[4].trim());
                int z2 = Integer.parseInt(coords[5].trim());

                BlockPosition min = new BlockPosition(
                        Math.min(x1, x2),
                        Math.min(y1, y2),
                        Math.min(z1, z2)
                );
                BlockPosition max = new BlockPosition(
                        Math.max(x1, x2),
                        Math.max(y1, y2),
                        Math.max(z1, z2)
                );

                result.put(portalId, new SougenMap.Portal(portalId, min, max));
            } catch (NumberFormatException e) {
                log.severe("Invalid portal coordinates for '" + portalId + "': " + rawRange);
            }
        }
        return result;
    }

    public @Nullable String getWorld() {
        return world;
    }

    public BlockPosition getCenter() {
        return center != null ? center : new BlockPosition(0, 60, 0);
    }

    public @Nullable String getAutoMapId() {
        return autoMapId;
    }

    public boolean isChairs() {
        return chairs;
    }

    public List<@Nullable String> getToggleList() {
        return Collections.unmodifiableList(toggleList);
    }

    public Map<String, SougenMap.Config> getMaps() {
        return Collections.unmodifiableMap(maps);
    }

    public Set<String> getAllHologramIds() {
        return Collections.unmodifiableSet(hologramIds);
    }

    public Set<String> getAllPortalIds() {
        return Collections.unmodifiableSet(portalIds);
    }

    public ToggleItem getToggleItem() {
        return toggleItem;
    }

    public Lobby getLobby() {
        return lobby;
    }

    public void setItemCommandKey(String key, boolean save) {
        config.set("item-command-key", key);
        if (save) save();
    }

    public @Nullable String getItemCommandKey() {
        String key = config.getString("item-command-key");
        if (key == null || key.isBlank()) return null;
        return key;
    }


    public class ToggleItem {

        private ConfigurationSection get() {
            return Optional.ofNullable(config.getConfigurationSection("toggle-item"))
                    .orElseGet(() -> config.createSection("toggle-item"));
        }

        public int getCoolTime() {
            return get().getInt("cool-time", 30);
        }

        public @Nullable String getRequiresPlaceholderCondition() {
            return get().getString("requires.placeholder", null);
        }

        public String getRequiresPlaceholderValue() {
            return get().getString("requires.value", "達成済み");
        }

    }

    public class Lobby {

        private ConfigurationSection get() {
            return Optional.ofNullable(config.getConfigurationSection("lobby"))
                    .orElseGet(() -> config.createSection("lobby"));
        }

        public boolean isClearInventory() {
            return get().getBoolean("clear-inventory", false);
        }

        public Map<Integer, ItemStack> getItems() {
            ConfigurationSection config = get().getConfigurationSection("items");
            if (config == null) return Collections.emptyMap();

            return config.getKeys(false).stream()
                    .map(slot -> {
                        int slotNum;
                        try {
                            slotNum = Integer.parseInt(slot);
                        } catch (NumberFormatException e) {
                            return null;
                        }
                        ItemStack itemStack = config.getItemStack(slot);
                        if (itemStack == null) return null;
                        return Map.entry(slotNum, itemStack);
                    })
                    .filter(Objects::nonNull)
                    .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));
        }

        public void setItems(Map<Integer, ItemStack> items, boolean save) {
            Optional.ofNullable(get().getConfigurationSection("items")).ifPresent(c ->
                    c.getKeys(false).forEach(k -> c.set(k, null)));

            items.forEach((slot, item) -> get().set("items." + slot, item));
            if (save) {
                save();
            }
        }

        public boolean isSpawnTeleportJoinSougen() {
            return get().getBoolean("spawn-teleport.join-sougen", true);
        }

        public boolean isSpawnTeleportJoinOtherSougen() {
            return get().getBoolean("spawn-teleport.join-other", false);
        }

        public boolean isSpawnTeleportFirstJoin() {
            return get().getBoolean("spawn-teleport.first-join", true);
        }

    }

}
