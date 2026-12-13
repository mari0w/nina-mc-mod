package com.ninamc;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;

final class VenuePanel {
    private static final ResourceKey<EntityType<?>> KEY =
        ResourceKey.create(Registries.ENTITY_TYPE, Platform.id("venue_panel"));
    static final EntityType<Display.ItemDisplay> TYPE = EntityType.Builder
        .of(Display.ItemDisplay::new, MobCategory.MISC)
        .sized(0, 0)
        .clientTrackingRange(48)
        .noUpdateInterval()
        .dontTrackDeltas()
        .noLootTable()
        .build(KEY);

    static void register() {
        Registry.register(BuiltInRegistries.ENTITY_TYPE, KEY, TYPE);
    }
}
