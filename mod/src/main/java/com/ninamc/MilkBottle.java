package com.ninamc;

import java.util.function.Consumer;

import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.Consumables;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.Level;

final class MilkBottle extends Item {
    private static final int TOTAL_SIPS = 10;
    private static final String SIPS_LEFT = "sips_left";

    private MilkBottle(Properties properties) {
        super(properties);
    }

    static void register() {
        var key = ResourceKey.create(Registries.ITEM, Platform.id("milk_bottle"));
        var food = new FoodProperties.Builder().nutrition(1).saturationModifier(0.3F).build();
        var item = Registry.register(BuiltInRegistries.ITEM, key,
            new MilkBottle(new Properties().setId(key).stacksTo(1).food(food, Consumables.DEFAULT_DRINK)));
        var tab = ResourceKey.create(Registries.CREATIVE_MODE_TAB, Platform.minecraftId("food_and_drinks"));
        CreativeModeTabEvents.modifyOutputEvent(tab).register(output -> output.accept(item));
    }

    private static int sipsLeft(ItemStack stack) {
        var data = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY);
        return Math.clamp(data.copyTag().getIntOr(SIPS_LEFT, TOTAL_SIPS), 1, TOTAL_SIPS);
    }

    @Override
    public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity user) {
        int remaining = sipsLeft(stack);
        if (remaining == 1 || user.hasInfiniteMaterials()) {
            return super.finishUsingItem(stack, level, user);
        }

        // Run the usual drink behavior on one serving and keep the partially full bottle.
        super.finishUsingItem(stack.copy(), level, user);
        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> tag.putInt(SIPS_LEFT, remaining - 1));
        return stack;
    }

    @Override
    public boolean isBarVisible(ItemStack stack) {
        return sipsLeft(stack) < TOTAL_SIPS;
    }

    @Override
    public int getBarWidth(ItemStack stack) {
        return Math.round(MAX_BAR_WIDTH * sipsLeft(stack) / (float) TOTAL_SIPS);
    }

    @Override
    public int getBarColor(ItemStack stack) {
        return 0x71C5C4;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display,
                                Consumer<Component> tooltip, TooltipFlag flag) {
        tooltip.accept(Component.translatable("item.nina_mc_mod.milk_bottle.sips", sipsLeft(stack), TOTAL_SIPS));
    }
}
