package com.gmail.necnionch.myplugin.p27sougen.bukkit.sougen;

import com.gmail.necnionch.myplugin.p27sougen.bukkit.SougenPlugin;
import com.gmail.necnionch.myplugin.p27sougen.bukkit.util.Items;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataHolder;
import org.bukkit.persistence.PersistentDataType;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Locale;
import java.util.Optional;

@SuppressWarnings("unused")
public class SougenItem {

    public static final NamespacedKey PDC_KEY = new NamespacedKey(SougenPlugin.getPlugin(SougenPlugin.class), "item");
    public static final NamespacedKey PDC_ITEM_COMMAND_RUN = new NamespacedKey(SougenPlugin.getPlugin(SougenPlugin.class), "run");
    public static final NamespacedKey CD_GROUP_TOGGLE = new NamespacedKey(SougenPlugin.getPlugin(SougenPlugin.class), "cooldown-toggle");

    private SougenItem() {}

    public static boolean hasTag(@Nullable ItemStack itemStack) {
        return Optional.ofNullable(itemStack)
                .map(ItemStack::getItemMeta)
                .map(meta -> meta.getPersistentDataContainer().has(PDC_KEY, PersistentDataType.STRING))
                .orElse(false);
    }

    public static @Nullable Type getTagType(@Nullable ItemStack itemStack) {
        return Optional.ofNullable(itemStack)
                .map(ItemStack::getItemMeta)
                .map(PersistentDataHolder::getPersistentDataContainer)
                .map(pdc -> pdc.get(PDC_KEY, PersistentDataType.STRING))
                .map(typeName -> {
                    try {
                        return Type.valueOf(typeName.toUpperCase(Locale.ROOT));
                    } catch (IllegalArgumentException e) {
                        return null;
                    }
                })
                .orElse(null);
    }

    public enum Type {
        TOGGLE("toggle", false),
        TOGGLE_LOCKED("toggle_locked", false),
        ENTITY_MARKER("entity_marker", false),
        BERRY("berry", true),
        LOBBY("lobby", false),
        PLAYER_COMMAND("player_command", false),
        CONSOLE_COMMAND("console_command", false);

        private final String type;
        private final boolean allowDrop;

        Type(String type, boolean allowDrop) {
            this.type = type;
            this.allowDrop = allowDrop;
        }

        public String getType() {
            return type;
        }

        public boolean isAllowDrop() {
            return allowDrop;
        }

        public boolean hasTag(PersistentDataContainer pdc) {
            return type.equals(pdc.get(PDC_KEY, PersistentDataType.STRING));
        }

        public boolean hasTag(@Nullable ItemStack itemStack) {
            return Optional.ofNullable(itemStack)
                    .map(ItemStack::getItemMeta)
                    .map(PersistentDataHolder::getPersistentDataContainer)
                    .map(this::hasTag)
                    .orElse(false);
        }

        public void setTag(PersistentDataContainer pdc) {
            pdc.set(PDC_KEY, PersistentDataType.STRING, type);
        }

        public void setTag(ItemStack itemStack) {
            itemStack.editMeta(meta -> setTag(meta.getPersistentDataContainer()));
        }

        public static void removeTag(PersistentDataContainer pdc) {
            pdc.remove(PDC_KEY);
        }

        public void removeTag(ItemStack itemStack) {
            Optional.ofNullable(itemStack.getItemMeta())
                    .map(PersistentDataHolder::getPersistentDataContainer)
                    .ifPresent(Type::removeTag);
        }

    }


    private static TextComponent titleText(String text, TextColor color) {
        return Component.text(text, color).decoration(TextDecoration.ITALIC, false);
    }

    private static TextComponent titleText(String text) {
        return titleText(text, NamedTextColor.YELLOW);
    }

    private static TextComponent descriptionText(String text) {
        return Component.text(text, NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, false);
    }


    public static ItemStack createBerry() {
        ItemStack itemStack = ItemStack.of(Material.SWEET_BERRIES);
        Type.BERRY.setTag(itemStack);
        return itemStack;
    }

    public static ItemStack createToggle() {
        ItemStack itemStack = ItemStack.of(Material.RECOVERY_COMPASS);
        itemStack.editMeta(meta -> {
            meta.displayName(titleText("マップ切替"));
            meta.lore(List.of(
                    descriptionText("右クリックすると想現マップを切り替えます")
            ));
            Items.setUseCooldownGroup(CD_GROUP_TOGGLE, meta);
            Type.TOGGLE.setTag(meta.getPersistentDataContainer());
        });
        return itemStack;
    }

    public static ItemStack createToggleLocked() {
        ItemStack itemStack = ItemStack.of(Material.STONE_BUTTON);
        itemStack.editMeta(meta -> {
            meta.displayName(titleText("？？？", NamedTextColor.GRAY));
            meta.lore(List.of(
                    descriptionText("まだアンロックされていません")
            ));
            Type.TOGGLE_LOCKED.setTag(meta.getPersistentDataContainer());
        });
        return itemStack;
    }

    public static ItemStack createEntityMarker() {
        ItemStack itemStack = ItemStack.of(Material.NAME_TAG);
        itemStack.editMeta(meta -> {
            meta.displayName(titleText("エンティティタグマーカー"));
            meta.lore(List.of(
                    descriptionText("このアイテムでエンティティを右クリックすると"),
                    descriptionText("現在の想現マップとの紐づきを設定/解除できます。")
            ));
            Type.ENTITY_MARKER.setTag(meta.getPersistentDataContainer());
        });
        return itemStack;
    }

}
