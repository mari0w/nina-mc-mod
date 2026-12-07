package com.ninamc;

import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.SupportType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.shapes.VoxelShape;

final class Bathtub extends KitchenAppliance {
    ${bathtubCodecField}
    static final IntegerProperty STYLE = IntegerProperty.create("style", 0, ${bathtubStyleCount} - 1);
    private static final List<List<Map<Direction, VoxelShape>>> SHAPES = List.of(${bathtubShapes});
    static final Bathtub BLOCK = create();

    private Bathtub(Properties properties) {
        super(properties, SHAPES);
    }

    private static Bathtub create() {
        var key = ResourceKey.create(Registries.BLOCK, Platform.id("bathtub"));
        return Registry.register(BuiltInRegistries.BLOCK, key, new Bathtub(Properties.of().setId(key)
            .strength(1.5F).noOcclusion().sound(SoundType.STONE).pushReaction(PushReaction.${christmasTreePushReaction})));
    }

    static void register() {
        registerItem("bathtub", BLOCK);
    }

    ${bathtubCodec}

    @Override
    protected IntegerProperty styleProperty() {
        return STYLE;
    }

    @Override
    protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        var floor = pos.below();
        return level.getBlockState(floor).isFaceSturdy(level, floor, Direction.UP, SupportType.CENTER);
    }

    @Override
    protected BlockState updateShape(BlockState state, LevelReader level, ScheduledTickAccess ticks, BlockPos pos,
                                     Direction direction, BlockPos neighbor, BlockState neighborState, RandomSource random) {
        return direction == Direction.DOWN && !canSurvive(state, level, pos) ? Blocks.AIR.defaultBlockState()
            : super.updateShape(state, level, ticks, pos, direction, neighbor, neighborState, random);
    }

    @Override
    protected void playToggleSound(ServerLevel level, BlockPos pos, boolean full) {
        level.playSound(null, pos, full ? SoundEvents.BUCKET_EMPTY : SoundEvents.BUCKET_FILL, SoundSource.BLOCKS,
            0.55F, full ? 0.98F : 0.9F);
    }
}
