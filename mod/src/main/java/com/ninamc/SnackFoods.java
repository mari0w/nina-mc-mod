package com.ninamc;

import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.component.Consumables;

/** Individually edible snacks for the school race prize and normal inventory use. */
final class SnackFoods {
    private SnackFoods() {
    }

    static void register() {
        var chips = registerFood("potato_chips", 3, 0.3F, false);
        var orangeJuice = registerFood("orange_juice", 2, 0.2F, true);
        var strawberryDrink = registerFood("strawberry_drink", 2, 0.2F, true);
        var foodTab = ResourceKey.create(Registries.CREATIVE_MODE_TAB, Platform.minecraftId("food_and_drinks"));
        CreativeModeTabEvents.modifyOutputEvent(foodTab).register(output -> {
            output.accept(chips);
            output.accept(orangeJuice);
            output.accept(strawberryDrink);
        });
    }

    private static Item registerFood(String id, int nutrition, float saturation, boolean drink) {
        var key = ResourceKey.create(Registries.ITEM, Platform.id(id));
        var food = new FoodProperties.Builder().nutrition(nutrition).saturationModifier(saturation).alwaysEdible().build();
        var properties = new Item.Properties().setId(key);
        if (drink) {
            properties.stacksTo(16).food(food, Consumables.DEFAULT_DRINK);
        } else {
            properties.food(food);
        }
        return Registry.register(BuiltInRegistries.ITEM, key, new Item(properties));
    }
}
