package com.gmail.necnionch.myplugin.p27sougen.bukkit.item;

import com.gmail.necnionch.myplugin.p27sougen.bukkit.SougenPerms;
import com.gmail.necnionch.myplugin.p27sougen.bukkit.config.SougenConfig;
import com.gmail.necnionch.myplugin.p27sougen.bukkit.sougen.SougenItem;
import com.gmail.necnionch.myplugin.p27sougen.bukkit.util.Placeholders;
import org.bukkit.ChatColor;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;

import java.util.ArrayList;
import java.util.List;

public class ItemManager {

    private final SougenConfig config;

    public ItemManager(SougenConfig config) {
        this.config = config;
    }

    public SougenConfig.ToggleItem getToggleItemConfig() {
        return config.getToggleItem();
    }

    public SougenConfig.LobbyItems getLobbyItemsConfig() {
        return config.getLobbyItems();
    }

    public boolean checkMapToggleItemUnlock(Player player) {
        if (player.hasPermission(SougenPerms.Item.Bypass.TOGGLE_REQUIRES)) return true;
        String condition = config.getToggleItem().getRequiresPlaceholderCondition();
        if (condition != null) {
            String result = Placeholders.setPlaceholders(player, condition);
            //noinspection deprecation
            return config.getToggleItem().getRequiresPlaceholderValue().equalsIgnoreCase(ChatColor.stripColor(result));
        }
        return true;
    }

    public ItemStack createMapToggleItemOrLocked(Player player) {
        return checkMapToggleItemUnlock(player) ? SougenItem.createToggle() : SougenItem.createToggleLocked();
    }

    /**
     * プレイヤーが持っている切り替えアイテムを権限や条件に基づいてアイテムを更新します
     */
    public void updateToggleItemOrLocked(Player player) {
        PlayerInventory inv = player.getInventory();
        boolean unlocked = checkMapToggleItemUnlock(player);
        SougenItem.Type targetType = unlocked ? SougenItem.Type.TOGGLE_LOCKED : SougenItem.Type.TOGGLE;

        for (int i = 0; i < inv.getContents().length; i++) {
            ItemStack itemStack = inv.getItem(i);
            if (itemStack != null && targetType.hasTag(itemStack)) {
                int amount = itemStack.getAmount();
                ItemStack replacement = unlocked ? SougenItem.createToggle() : SougenItem.createToggleLocked();
                replacement.setAmount(Math.min(amount, replacement.getAmount()));
                inv.setItem(i, replacement);
            }
        }
    }

    public void setupLobbyInventory(Player player) {
        PlayerInventory inv = player.getInventory();

        if (config.getLobbyItems().isClear()) {
            ItemStack[] armorContents = inv.getArmorContents();
            inv.clear();
            inv.setArmorContents(armorContents);

        } else {
            // clear lobby items
            for (ItemStack itemStack : inv.getContents()) {
                if (itemStack != null && SougenItem.hasTag(itemStack)) {
                    inv.removeItem(itemStack);
                }
            }
            for (ItemStack itemStack : inv.getArmorContents()) {
                if (itemStack != null && SougenItem.hasTag(itemStack)) {
                    inv.removeItemAnySlot(itemStack);
                }
            }
            if (SougenItem.hasTag(inv.getItemInOffHand())) {
                inv.removeItemAnySlot(inv.getItemInOffHand());
            }
        }

        List<ItemStack> keepItems = new ArrayList<>();
        config.getLobbyItems().getItems().forEach((slot, itemStack) -> {
            ItemStack item = inv.getItem(slot);
            if (item != null) {
                keepItems.add(item);
            }

            itemStack = itemStack.clone();
            if (SougenItem.Type.TOGGLE.hasTag(itemStack)) {
                itemStack = createMapToggleItemOrLocked(player);
            } else if (!SougenItem.hasTag(itemStack)) {
                SougenItem.Type.LOBBY.setTag(itemStack);
            }
            inv.setItem(slot, itemStack);
        });
        keepItems.forEach(inv::addItem);
    }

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
