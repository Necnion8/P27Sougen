package com.gmail.necnionch.myplugin.p27sougen.bukkit.sougen;

import com.gmail.necnionch.myplugin.p27sougen.bukkit.SougenPlugin;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataHolder;
import org.bukkit.persistence.PersistentDataType;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Optional;

public class SougenItem {

    public static final NamespacedKey PDC_KEY = new NamespacedKey(SougenPlugin.getPlugin(SougenPlugin.class), "item");

    private SougenItem() {}

    @SuppressWarnings("unused")
    public enum Type {
        TOGGLE("toggle"),
        ENTITY_MARKER("entity_marker"),
        BERRY("berry");

        private final String type;

        Type(String type) {
            this.type = type;
        }

        public String getType() {
            return type;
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

        public void removeTag(PersistentDataContainer pdc) {
            pdc.remove(PDC_KEY);
        }

        public void removeTag(ItemStack itemStack) {
            Optional.ofNullable(itemStack.getItemMeta())
                    .map(PersistentDataHolder::getPersistentDataContainer)
                    .ifPresent(this::removeTag);
        }

    }


    private static TextComponent titleText(String text) {
        return Component.text(text, NamedTextColor.YELLOW).decoration(TextDecoration.ITALIC, false);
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
        ItemStack itemStack = ItemStack.of(Material.LEVER);
        itemStack.editMeta(meta -> {
            meta.displayName(titleText("想現マップ切替"));
            meta.lore(List.of(
                    descriptionText("右クリックすると想現マップを切り替えます")
            ));
            SougenItem.Type.TOGGLE.setTag(meta.getPersistentDataContainer());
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
            SougenItem.Type.ENTITY_MARKER.setTag(meta.getPersistentDataContainer());
        });
        return itemStack;
    }

}
