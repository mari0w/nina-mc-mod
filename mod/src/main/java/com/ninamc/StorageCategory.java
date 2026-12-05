package com.ninamc;

import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

enum StorageCategory {
    ALL("all"), BUILDING("building"), EQUIPMENT("equipment"),
    FOOD("food"), REDSTONE("redstone"), MATERIALS("materials"), OTHER("other");

    private static final TagKey<Item> EQUIPMENT_ITEMS = TagKey.create(Registries.ITEM, Platform.id("storage_equipment"));
    private static final TagKey<Item> REDSTONE_ITEMS = TagKey.create(Registries.ITEM, Platform.id("storage_redstone"));
    private static final TagKey<Item> MATERIAL_ITEMS = TagKey.create(Registries.ITEM, Platform.id("storage_materials"));
    private static final StorageCategory[] CATEGORIES = values();
    final String key;

    StorageCategory(String key) {
        this.key = "nina_mc_mod.storage.category." + key;
    }

    static StorageCategory fromId(int id) {
        return id >= 0 && id < CATEGORIES.length ? CATEGORIES[id] : ALL;
    }

    static StorageCategory of(ItemStack stack) {
        if (stack.has(DataComponents.FOOD)) {
            return FOOD;
        }
        if (stack.has(DataComponents.TOOL) || stack.has(DataComponents.EQUIPPABLE) || stack.is(EQUIPMENT_ITEMS)) {
            return EQUIPMENT;
        }
        if (stack.is(REDSTONE_ITEMS)) {
            return REDSTONE;
        }
        if (stack.getItem() instanceof BlockItem) {
            return BUILDING;
        }
        return stack.is(MATERIAL_ITEMS) ? MATERIALS : OTHER;
    }
}
