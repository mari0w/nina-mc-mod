package com.ninamc;

import java.util.Map;
import net.fabricmc.fabric.api.object.builder.v1.block.entity.FabricBlockEntityTypeBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

final class Refrigerator extends TallStorageBlock {
    ${refrigeratorCodecField}
    private static final Map<Direction, VoxelShape> SHAPES =
        Shapes.rotateHorizontal(box(0.55, 0, 0.35, 15.45, 16, 15.8));
    static final Refrigerator BLOCK = create();
    static final BlockEntityType<FurnitureStorage> STORAGE = Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE,
        Platform.id("refrigerator"), FabricBlockEntityTypeBuilder.create(Refrigerator::storage, BLOCK).build());

    private Refrigerator(Properties properties) {
        super(properties, SHAPES);
    }

    private static Refrigerator create() {
        var key = ResourceKey.create(Registries.BLOCK, Platform.id("refrigerator"));
        return Registry.register(BuiltInRegistries.BLOCK, key, new Refrigerator(
            Properties.of().setId(key).strength(1.8f).noOcclusion().sound(SoundType.METAL)
                .pushReaction(PushReaction.${christmasTreePushReaction})));
    }

    static void register() {
        var key = ResourceKey.create(Registries.ITEM, Platform.id("refrigerator"));
        var item = new BlockItem(BLOCK, new Item.Properties().setId(key).useBlockDescriptionPrefix());
        Registry.register(BuiltInRegistries.ITEM, key, item);
        item.registerBlocks(Item.BY_BLOCK, item);
    }

    ${blockCodec}

    @Override
    protected net.minecraft.world.level.block.state.properties.IntegerProperty styleProperty() {
        return FurnitureAppearance.Kind.REFRIGERATOR.style;
    }

    @Override
    protected FurnitureStorage createStorage(BlockPos pos, BlockState state) {
        return storage(pos, state);
    }

    private static FurnitureStorage storage(BlockPos pos, BlockState state) {
        return new FurnitureStorage(STORAGE, pos, state, 3);
    }
}
