package com.gmail.necnionch.myplugin.p27sougen.bukkit.listener;

import com.gmail.necnionch.myplugin.p27sougen.bukkit.SougenPerms;
import com.gmail.necnionch.myplugin.p27sougen.bukkit.item.ItemManager;
import com.gmail.necnionch.myplugin.p27sougen.bukkit.sougen.SougenItem;
import com.gmail.necnionch.myplugin.p27sougen.bukkit.sougen.SougenManager;
import com.gmail.necnionch.myplugin.p27sougen.bukkit.sougen.SougenMap;
import com.gmail.necnionch.myplugin.p27sougen.bukkit.util.Items;
import org.bukkit.Sound;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.*;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;

import java.util.Iterator;
import java.util.List;

public class PlayerEventListener implements Listener {

    private final SougenManager sougenManager;
    private final ItemManager itemManager;

    public PlayerEventListener(SougenManager sougenManager, ItemManager itemManager) {
        this.sougenManager = sougenManager;
        this.itemManager = itemManager;
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        if (!player.getWorld().getName().equals(sougenManager.getConfig().getWorld()))
            return;

        itemManager.setupLobbyInventory(player);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        Player player = event.getPlayer();
        itemManager.clearBerries(player);
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onItemDrop(PlayerDropItemEvent event) {
        Item item = event.getItemDrop();
        SougenItem.Type itemType = SougenItem.getTagType(item.getItemStack());
        if (itemType == null || itemType.isAllowDrop()) return;
        item.remove();
        event.getPlayer().playSound(event.getPlayer().getLocation(), Sound.ENTITY_BLAZE_HURT, .5f, 1f);
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onDeath(PlayerDeathEvent event) {
        for (Iterator<ItemStack> it = event.getDrops().iterator(); it.hasNext(); ) {
            SougenItem.Type itemType = SougenItem.getTagType(it.next());
            if (itemType != null && !itemType.isAllowDrop()) {
                it.remove();
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onTeleportToOtherWorld(PlayerTeleportEvent event) {
        if (event.getTo().getWorld().equals(event.getFrom().getWorld())) return;
        Player player = event.getPlayer();
        if (!sougenManager.containsPlayerInMapWorld(player)) return;
        itemManager.clearBerries(player);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onChangedWorld(PlayerChangedWorldEvent event) {
        Player player = event.getPlayer();
        if (!player.getWorld().getName().equals(sougenManager.getConfig().getWorld())) return;
        itemManager.setupLobbyInventory(player);
    }

    // item function

    @EventHandler
    public void onInteractByToggle(PlayerInteractEvent event) {
        if (!event.getAction().isRightClick() || !EquipmentSlot.HAND.equals(event.getHand()))
            return;

        ItemStack item = event.getItem();
        if (!SougenItem.Type.TOGGLE.hasTag(item) && !SougenItem.Type.TOGGLE_LOCKED.hasTag(item))
            return;

        event.setCancelled(true);
        Player player = event.getPlayer();
        if (!sougenManager.containsPlayerInMapWorld(player))
            return;

        List<String> ids = sougenManager.getConfig().getToggleList();
        if (ids.isEmpty())
            return;

        itemManager.updateToggleItemOrLocked(player);
        if (!itemManager.checkMapToggleItemUnlock(player))
            return;

        int coolDelay = itemManager.getToggleItemConfig().getCoolTime();
        if (0 < coolDelay && !player.hasPermission(SougenPerms.Item.Bypass.TOGGLE_COOLTIME)) {
            if (0 < Items.getCooldown(player, item))
                return;
        }

        String mapId;
        SougenMap currentMap = sougenManager.getPlayerMap(player);
        int index = ids.indexOf(currentMap != null ? currentMap.id() : null) + 1;
        mapId = ids.get(index % ids.size());

        if (mapId != null) {
            sougenManager.addPlayer(player, mapId, true);
        } else {
            sougenManager.removePlayer(player, true);
        }

        if (0 < coolDelay && !player.hasPermission(SougenPerms.Item.Bypass.TOGGLE_COOLTIME)) {
            Items.setCooldown(player, item, coolDelay * 20);
        }
    }

    @EventHandler
    public void onInteractByEntityMarker(PlayerInteractAtEntityEvent event) {
        if (!EquipmentSlot.HAND.equals(event.getHand()))
            return;

        Player player = event.getPlayer();

        if (!SougenItem.Type.ENTITY_MARKER.hasTag(player.getInventory().getItemInMainHand()))
            return;

        event.setCancelled(true);
        Entity targetEntity = event.getRightClicked();

        if (!player.hasPermission(SougenPerms.Item.ADMIN))
            return;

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
