package com.ninamc;

import java.util.List;
import net.fabricmc.fabric.api.biome.v1.BiomeModifications;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;

final class PrismheartOre {
    private PrismheartOre() {
    }

    static void register() {
        var id = Platform.id("prismheart_ore");
        var blockKey = ResourceKey.create(Registries.BLOCK, id);
        var properties = BlockBehaviour.Properties.ofLegacyCopy(Blocks.IRON_ORE).setId(blockKey);
        Block ore = Registry.register(BuiltInRegistries.BLOCK, blockKey, new Block(properties));
        var itemKey = ResourceKey.create(Registries.ITEM, id);
        var item = new BlockItem(ore, new Item.Properties().setId(itemKey).useBlockDescriptionPrefix());
        Registry.register(BuiltInRegistries.ITEM, itemKey, item);
        item.registerBlocks(Item.BY_BLOCK, item);

        for (String distribution : List.of("upper", "middle", "small")) {
            ResourceKey<PlacedFeature> iron = ResourceKey.create(Registries.PLACED_FEATURE,
                Platform.minecraftId("ore_iron_" + distribution));
            ResourceKey<PlacedFeature> prismheart = ResourceKey.create(Registries.PLACED_FEATURE,
                Platform.id("ore_prismheart_" + distribution));
            BiomeModifications.addFeature(context -> context.hasPlacedFeature(iron),
                GenerationStep.Decoration.UNDERGROUND_ORES, prismheart);
        }
    }
}
