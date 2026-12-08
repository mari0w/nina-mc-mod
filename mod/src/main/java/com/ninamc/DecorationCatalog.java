package com.ninamc;

import java.util.Arrays;
import java.util.List;
import java.util.stream.Stream;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ItemStack;

enum DecorationCatalog {
    ALL("all"),
    FURNITURE("furniture", "modern_sofa", "dining_table", "dining_stool", "wardrobe", "sliding_door",
        "wall_closet", "nightstand", "furniture_bed", "curtain", "fireplace", "rocking_chair",
        "study_desk", "office_chair", "baby_crib", "rocking_cradle", "shop_display_window",
        "shop_display_case", "shop_goods_shelf", "shop_checkout_counter", "shop_wall_finish", "shop_metal_trim",
        "hospital_iv_stand", "hospital_monitor", "hospital_call_bell", "hospital_wheelchair",
        "hospital_stretcher", "hospital_medical_cart", "hospital_overbed_table", "hospital_ct_scanner",
        "hospital_bedhead_unit", "hospital_oxygen_cylinder", "floor_plant", "plant_stand"),
    LIGHTS("lights", "ceiling_lamp", "pendant_lamp", "floor_lamp", "table_lamp", "neon_garland", "shop_wall_lantern",
        "hospital_xray_viewer"),
    KITCHEN_BATH("kitchen_bath", "kitchen_cabinet", "refrigerator", "cooktop", "range_hood", "washbasin",
        "toilet", "shower", "bathtub", "washing_machine", "trash_can", "hospital_water_dispenser"),
    OUTDOORS("outdoors", "villa_railing", "garden_swing", "playground_slide",
        "shop_wall_sign", "shop_projecting_sign", "shop_chalkboard", "shop_awning",
        "shop_flower_box", "shop_hanging_basket", "shop_welcome_mat", "hospital_ambulance", "hospital_emergency_canopy",
        "park_bench", "park_fountain", "park_path_lamp", "park_planter", "park_sandbox", "park_balance_beam",
        "park_paving"),
    FESTIVE("festive", "christmas_tree", "christmas_gift_box", "christmas_stocking", "christmas_wreath",
        "christmas_spruce_garland", "christmas_candle_centerpiece", "christmas_gingerbread_house",
        "christmas_cookie_plate", "christmas_tree_skirt", "christmas_snowflake_rug", "christmas_snowman",
        "christmas_sleigh", "candy_cane_path_lamp", "music_disc_jingle_bells", "music_disc_silent_night"),
    HOUSEWARES("housewares", "television", "computer", "piano", "gomoku_table", "ceiling_fan", "floor_fan",
        "wall_air_conditioner", "floor_air_conditioner", "air_conditioner_outdoor_unit", "storage_hub",
        "baby_stroller", "baby_blanket", "xiaobai_bed", "xiaobai_bowls", "xiaobai_fetch_ball",
        "shop_cash_register", "shop_payment_placard", "shop_service_bell", "shop_paper_bag", "shop_croissant",
        "shop_cake_slice", "shop_coffee_cup", "shop_serving_tray", "shop_flower_bouquet", "flower_vase", "small_potted_plant",
        "hospital_stethoscope", "hospital_medicine_box", "hospital_medicine_bottle", "hospital_first_aid_kit",
        "hospital_blood_pressure_monitor", "hospital_thermometer", "hospital_soap_dispenser", "hospital_chart_clipboard"),
    COMMERCIAL("commercial");

    private static final DecorationCatalog[] GROUPS = values();
    final String key;
    private final List<String> items;

    DecorationCatalog(String name, String... items) {
        this.key = "nina_mc_mod.decoration_cabinet.category." + name;
        this.items = List.of(items);
    }

    private Stream<String> itemIds() {
        return this == COMMERCIAL ? ShopFixture.commercialIds() : items.stream();
    }

    static List<StoragePackets.Entry> entries(int group) {
        var category = group > 0 && group < GROUPS.length ? GROUPS[group] : ALL;
        var ids = category == ALL ? Arrays.stream(GROUPS).flatMap(DecorationCatalog::itemIds) : category.itemIds();
        return ids.map(Platform::id).map(BuiltInRegistries.ITEM::getValue).map(ItemStack::new)
            .filter(stack -> !stack.isEmpty()).map(stack -> new StoragePackets.Entry(stack, 1)).toList();
    }
}
