package com.ninamc;

import java.util.OptionalDouble;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** The crib entity supplies the geometry. This block supplies the vanilla bed head and respawn point. */
final class CribSleepBlock extends BedBlock {
    private static final ResourceKey<Block> KEY = ResourceKey.create(Registries.BLOCK, Platform.id("crib_sleep"));
    static final CribSleepBlock BLOCK = new CribSleepBlock(Properties.of().setId(KEY)
        .noCollision().noLootTable().pushReaction(PushReaction.IMMOVEABLE));

    private CribSleepBlock(Properties properties) {
        super(DyeColor.WHITE, properties);
    }

    static void register() {
        Registry.register(BuiltInRegistries.BLOCK, KEY, BLOCK);
    }

    static BlockState head(Direction facing) {
        return BLOCK.defaultBlockState().setValue(PART, BedPart.HEAD).setValue(FACING, facing);
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.INVISIBLE;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return Shapes.empty();
    }

    @Override
    protected BlockState updateShape(BlockState state, LevelReader level, ScheduledTickAccess ticks, BlockPos pos,
                                    Direction direction, BlockPos neighborPos, BlockState neighbor, RandomSource random) {
        // The crib supplies both halves of the furniture and manages removal.
        return state;
    }

    @Override
    public OptionalDouble getSleepHeight(BlockState state, Level level, BlockPos pos) {
        return OptionalDouble.of(NurseryBed.CRIB_MATTRESS_HEIGHT);
    }
}
