package com.ninamc;

import net.fabricmc.fabric.api.creativetab.v1.FabricCreativeModeTab;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;

final class CommercialStreet {
    private CommercialStreet() {}

    static void register() {
        registerTab("common", "street_crosswalk",
            "shop_wall_sign", "shop_projecting_sign", "shop_awning", "shop_display_window", "sliding_door",
            "shop_chalkboard", "shop_welcome_mat", "shop_checkout_counter", "shop_cash_register",
            "shop_payment_placard", "shop_paper_bag", "shop_goods_shelf", "shop_display_case",
            "shop_wall_lantern", "shop_flower_box", "shop_hanging_basket", "park_bench", "park_planter", "trash_can",
            "dining_table", "dining_stool", "refrigerator", "kitchen_cabinet", "ceiling_lamp");
        registerTab("food", "street_bakery_counter", "shop_croissant", "shop_cake_slice", "shop_coffee_cup", "shop_serving_tray");
        registerTab("retail", "street_toy_fixtures", "shop_flower_bouquet", "flower_vase", "small_potted_plant");
        registerTab("services", "street_salon_chair", "hospital_medicine_box", "hospital_medicine_bottle", "hospital_thermometer");
        registerTab("museum", "museum_antiquity");
    }

    private static void registerTab(String category, String icon, String... existing) {
        String id = "commercial_" + category;
        Registry.register(BuiltInRegistries.CREATIVE_MODE_TAB, Platform.id(id), FabricCreativeModeTab.builder()
            .title(Component.translatable("itemGroup.nina_mc_mod." + id))
            .icon(() -> new ItemStack(ShopFixture.block(icon)))
            .displayItems((parameters, output) -> {
                for (var itemId : existing) {
                    var stack = new ItemStack(BuiltInRegistries.ITEM.getValue(Platform.id(itemId)));
                    if (!stack.isEmpty()) {
                        output.accept(stack, CreativeModeTab.TabVisibility.PARENT_TAB_ONLY);
                    }
                }
                ShopFixture.commercialItems(category, output::accept);
            })
            .build());
    }
}
