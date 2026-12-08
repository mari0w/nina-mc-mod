package com.ninamc;

import java.util.Locale;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Prediction;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

final class CtFilm {
    private static final ResourceKey<Item> KEY = ResourceKey.create(Registries.ITEM, Platform.id("ct_film"));
    private static Item item;

    private CtFilm() {}

    static void register() {
        item = Registry.register(BuiltInRegistries.ITEM, KEY, new Item(new Item.Properties().setId(KEY).stacksTo(1)));
    }

    static boolean isFilm(ItemStack stack) {
        return stack.is(item);
    }

    static ItemStack photograph(ServerPlayer patient, Gesture gesture) {
        var size = Wardrobe.isBaby(patient) ? "baby" : "adult";
        var stack = new ItemStack(item);
        stack.set(DataComponents.ITEM_MODEL, Platform.id("ct_film_" + size + "_" + gesture.id));
        stack.set(DataComponents.ITEM_NAME, Component.translatable("item.nina_mc_mod.ct_film." + size,
            Component.translatable("nina_mc_mod.ct.pose." + gesture.id)));
        return stack;
    }

    static void give(ServerPlayer player, ItemStack stack) {
        player.getInventory().add(stack);
        if (!stack.isEmpty()) {
            player.drop(stack, false, Prediction.SERVER_ONLY);
        }
    }

    enum Gesture {
        REST, WAVE, RAISE;

        private static final Gesture[] VALUES = values();
        final String id = name().toLowerCase(Locale.ROOT);

        Gesture next() {
            return VALUES[(ordinal() + 1) % VALUES.length];
        }

        static Gesture byIndex(int index) {
            return index >= 0 && index < VALUES.length ? VALUES[index] : REST;
        }
    }
}
