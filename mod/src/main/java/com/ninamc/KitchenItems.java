package com.ninamc;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;

final class KitchenItems {
    static final List<String> CROPS = List.of("tomato", "green_pepper", "white_radish", "scallion", "garlic", "ginger", "napa_cabbage", "rice", "soybean");
    private static final Map<String, Item> items = new LinkedHashMap<>();
    private static final Map<String, Item> ingredients = new LinkedHashMap<>();
    private static final Map<Item, String> ingredientIds = new LinkedHashMap<>();

    private KitchenItems() {
    }

    static void register() {
        simple("tomato", 2);
        simple("green_pepper", 2);
        simple("white_radish", 2);
        simple("scallion", 1);
        simple("garlic", 1);
        simple("ginger", 0);
        simple("napa_cabbage", 2);
        simple("rice", 0);
        simple("soybean", 0);
        simple("tomato_pieces", 2);
        simple("pepper_strips", 2);
        simple("pork_slices", 0);
        simple("potato_strips", 0);
        simple("tofu", 2);
        simple("flour", 0);
        simple("oil", 0);
        simple("salt", 0);
        simple("soy_sauce", 0);
        simple("vinegar", 0);
        simple("cooking_wine", 0);
        simple("starch", 0);
        simple("bean_paste", 0);
        simple("plate", 0);
        simple("spatula", 0);
        simple("ladle", 0);
        simple("knife", 0);
        var guideKey = ResourceKey.create(Registries.ITEM, Platform.id("kitchen_cookbook"));
        register("cookbook", new Cookbook(new Item.Properties().setId(guideKey)));
        for (var recipe : KitchenRecipes.ALL) {
            var key = ResourceKey.create(Registries.ITEM, Platform.id("kitchen_" + recipe.key()));
            var food = new FoodProperties.Builder().nutrition(recipe.nutrition()).saturationModifier(0.6F).build();
            register(recipe.key(), new Dish(new Item.Properties().setId(key).stacksTo(1).food(food), recipe.serving()));
        }
        ingredients.putAll(items);
        ingredients.put("egg", Items.EGG);
        ingredients.put("sugar", Items.SUGAR);
        ingredients.put("water_bucket", Items.WATER_BUCKET);
        ingredients.put("carrot", Items.CARROT);
        ingredients.put("potato", Items.POTATO);
        ingredients.put("porkchop", Items.PORKCHOP);
        ingredients.put("beef", Items.BEEF);
        ingredients.put("salmon", Items.SALMON);
        ingredients.put("chicken", Items.CHICKEN);
        ingredients.put("cod", Items.COD);
        ingredients.put("brown_mushroom", Items.BROWN_MUSHROOM);
        ingredients.forEach((key, item) -> ingredientIds.put(item, key));

        var tab = ResourceKey.create(Registries.CREATIVE_MODE_TAB, Platform.minecraftId("food_and_drinks"));
        CreativeModeTabEvents.modifyOutputEvent(tab).register(output -> items.values().forEach(output::accept));
        KitchenCrop.register();
        KitchenCookware.register();
        KitchenPrepBoard.register();
    }

    private static void simple(String key, int nutrition) {
        var resource = ResourceKey.create(Registries.ITEM, Platform.id("kitchen_" + key));
        var props = new Item.Properties().setId(resource);
        if (nutrition > 0) {
            props.food(new FoodProperties.Builder().nutrition(nutrition).saturationModifier(0.25F).build());
        }
        register(key, new Item(props));
    }

    private static void register(String key, Item item) {
        var resource = ResourceKey.create(Registries.ITEM, Platform.id("kitchen_" + key));
        Registry.register(BuiltInRegistries.ITEM, resource, item);
        items.put(key, item);
    }

    static Item item(String key) {
        return ingredients.getOrDefault(key, items.get(key));
    }

    static String ingredientId(ItemStack stack) {
        return stack.isEmpty() ? null : ingredientIds.get(stack.getItem());
    }

    static Item serving(KitchenRecipes.Serving serving) {
        return serving == KitchenRecipes.Serving.PLATE ? item("plate") : Items.BOWL;
    }

    static Component name(String key) {
        Item item = item(key);
        return item == null ? Component.literal(key) : new ItemStack(item).getHoverName();
    }

    static void give(ServerLevel world, BlockPos pos, ServerPlayer viewer, ItemStack result) {
        viewer.getInventory().add(result);
        if (!result.isEmpty()) {
            Block.popResource(world, pos.above(), result);
        }
    }

    private static final class Dish extends Item {
        private final KitchenRecipes.Serving serving;

        Dish(Properties props, KitchenRecipes.Serving serving) {
            super(props);
            this.serving = serving;
        }

        @Override
        public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity user) {
            var result = super.finishUsingItem(stack, level, user);
            if (!user.hasInfiniteMaterials() && result.isEmpty()) {
                return new ItemStack(serving(serving));
            }
            return result;
        }
    }

    private static final class Cookbook extends Item {
        Cookbook(Properties props) {
            super(props);
        }

        @Override
        public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display,
                                    Consumer<Component> tooltip, TooltipFlag flag) {
            tooltip.accept(Component.translatable("nina_mc_mod.kitchen.book_tip"));
            tooltip.accept(Component.translatable("nina_mc_mod.kitchen.prep_tip"));
        }
    }
}
