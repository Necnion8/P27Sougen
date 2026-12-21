package com.gmail.necnionch.myplugin.p27sougen.bukkit.sougen;

import com.gmail.necnionch.myplugin.p27sougen.bukkit.SougenPlugin;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataHolder;
import org.bukkit.persistence.PersistentDataType;
import org.jetbrains.annotations.Nullable;

import java.util.Optional;

public class SougenItem {

    public static final NamespacedKey PDC_KEY = new NamespacedKey(SougenPlugin.getPlugin(SougenPlugin.class), "item");

    private SougenItem() {}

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

    public static ItemStack createBerry() {
        ItemStack itemStack = ItemStack.of(Material.SWEET_BERRIES);
        Type.BERRY.setTag(itemStack);
        return itemStack;
    }

}
