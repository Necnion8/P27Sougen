package com.gmail.necnionch.myplugin.p27sougen.bukkit.util;

import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.lang.reflect.Method;

@SuppressWarnings("JavaReflectionMemberAccess")
public class Items {

    private static final Method SET_ITEM_COOLDOWN;
    private static final Method GET_ITEM_COOLDOWN;
    private static final Method GET_USE_COOLDOWN;
    private static final Method SET_COOLDOWN_GROUP;
    private static final Method SET_USE_COOLDOWN;

    static {
        Method method;
        try {
            //noinspection JavaReflectionMemberAccess
            method = Player.class.getMethod("setCooldown", ItemStack.class, int.class);
        } catch (NoSuchMethodException e) {
            method = null;
        }
        SET_ITEM_COOLDOWN = method;

        try {
            //noinspection JavaReflectionMemberAccess
            method = Player.class.getMethod("getCooldown", ItemStack.class);
        } catch (NoSuchMethodException e) {
            method = null;
        }
        GET_ITEM_COOLDOWN = method;

        Method getUseCooldown = null;
        Method setCooldownGroup = null;
        Method setUseCooldown = null;

        try {
            getUseCooldown = ItemMeta.class.getMethod("getUseCooldown");
            Class<?> cooldownClass = getUseCooldown.getReturnType();
            setCooldownGroup = cooldownClass.getMethod("setCooldownGroup", NamespacedKey.class);
            setUseCooldown = ItemMeta.class.getMethod("setUseCooldown", cooldownClass);

        } catch (ReflectiveOperationException ignored) {
        }

        GET_USE_COOLDOWN = getUseCooldown;
        SET_COOLDOWN_GROUP = setCooldownGroup;
        SET_USE_COOLDOWN = setUseCooldown;
    }

    private Items() {}

    /**
     * 1.21.3 以降では指定された ItemStack に対してクールダウンを設定しますが、
     * それ以外の環境では ItemStack#getType が返す Material に対してクールダウンを設定します。
     */
    public static void setCooldown(Player player, ItemStack item, int ticks) {
        if (item == null || item.getType().isAir()) {
            return;
        }

        if (SET_ITEM_COOLDOWN != null) {
            try {
                SET_ITEM_COOLDOWN.invoke(player, item, ticks);
                return;
            } catch (ReflectiveOperationException ignored) {
            }
        }

        player.setCooldown(item.getType(), ticks);
    }

    /**
     * 1.21.3 以降では指定された ItemStack に対するクールダウンを取得しますが、
     * それ以外の環境では ItemStack#getType が返す Material に対するクールダウンを返します。
     */
    public static int getCooldown(Player player, ItemStack item) {
        if (item == null || item.getType().isAir()) {
            return 0;
        }

        if (GET_ITEM_COOLDOWN != null) {
            try {
                return (int) GET_ITEM_COOLDOWN.invoke(player, item);
            } catch (ReflectiveOperationException ignored) {
            }
        }

        return player.getCooldown(item.getType());
    }

    /**
     * 1.21.3 以降などで設定できる UseCooldownComponent を ItemMeta に付与します
     */
    public static boolean setUseCooldownGroup(NamespacedKey group, ItemMeta meta) {
        if (GET_USE_COOLDOWN == null) return false;

        try {
            Object cooldown = GET_USE_COOLDOWN.invoke(meta);
            SET_COOLDOWN_GROUP.invoke(cooldown, group);
            SET_USE_COOLDOWN.invoke(meta, cooldown);

        } catch (ReflectiveOperationException e) {
            return false;
        }
        return true;
    }

}
