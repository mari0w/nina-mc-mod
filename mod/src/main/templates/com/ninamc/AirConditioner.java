package com.ninamc;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.SupportType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

class AirConditioner extends HorizontalDirectionalBlock {
    static final IntegerProperty STYLE = IntegerProperty.create("style", 0, 2);
    private static final int UPDATE_PART = UPDATE_CLIENTS | UPDATE_KNOWN_SHAPE;
    static final Block WALL = create("wall_air_conditioner", WallUnit::new);
    static final Block FLOOR = create("floor_air_conditioner", FloorUnit::new);
    static final Block OUTDOOR = create("air_conditioner_outdoor_unit", OutdoorUnit::new);

    private final Map<Direction, VoxelShape> shapes;

    private AirConditioner(Properties properties, VoxelShape shape) {
        super(properties);
        shapes = Shapes.rotateHorizontal(shape);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(STYLE, 0)
            .setValue(FurnitureAppearance.COLOR, FurnitureAppearance.Palette.ORIGINAL));
    }

    private static Block create(String id, Function<Properties, Block> factory) {
        var key = ResourceKey.create(Registries.BLOCK, Platform.id(id));
        var properties = Properties.of().setId(key).strength(1.2F).noOcclusion().sound(SoundType.METAL)
            .pushReaction(PushReaction.${christmasTreePushReaction});
        return Registry.register(BuiltInRegistries.BLOCK, key, factory.apply(properties));
    }

    static void register() {
        var tab = ResourceKey.create(Registries.CREATIVE_MODE_TAB, Platform.minecraftId("functional_blocks"));
        for (var block : List.of(WALL, FLOOR, OUTDOOR)) {
            var key = ResourceKey.create(Registries.ITEM, BuiltInRegistries.BLOCK.getKey(block));
            var item = new BlockItem(block, new Item.Properties().setId(key).useBlockDescriptionPrefix());
            Registry.register(BuiltInRegistries.ITEM, key, item);
            item.registerBlocks(Item.BY_BLOCK, item);
            CreativeModeTabEvents.modifyOutputEvent(tab).register(output -> output.accept(item));
        }
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, STYLE, FurnitureAppearance.COLOR);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        var state = defaultBlockState().setValue(FACING, placementFacing(context));
        return canSurvive(state, context.getLevel(), context.getClickedPos()) ? state : null;
    }

    protected Direction placementFacing(BlockPlaceContext context) {
        return context.getHorizontalDirection().getOpposite();
    }

    protected static boolean hasSupport(LevelReader level, BlockPos pos, Direction direction) {
        var support = pos.relative(direction);
        return level.getBlockState(support).isFaceSturdy(level, support, direction.getOpposite(), SupportType.CENTER);
    }

    @Override
    protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        return hasSupport(level, pos, Direction.DOWN);
    }

    @Override
    protected BlockState updateShape(BlockState state, LevelReader level, ScheduledTickAccess ticks, BlockPos pos,
                                     Direction direction, BlockPos neighbor, BlockState neighborState, RandomSource random) {
        return canSurvive(state, level, pos) ? state : Blocks.AIR.defaultBlockState();
    }

    @Override
    protected BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    protected BlockState mirror(BlockState state, Mirror mirror) {
        return rotate(state, mirror.getRotation(state.getValue(FACING)));
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return shapes.get(state.getValue(FACING));
    }

    private static final class WallUnit extends AirConditioner {
        private WallUnit(Properties properties) {
            super(properties, box(0.5, 5.1, 9.05, 15.5, 12.8, 16));
        }

        @Override
        protected Direction placementFacing(BlockPlaceContext context) {
            return context.getClickedFace().getAxis().isHorizontal() ? context.getClickedFace() : super.placementFacing(context);
        }

        @Override
        protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
            return hasSupport(level, pos, state.getValue(FACING).getOpposite());
        }
    }

    private static final class OutdoorUnit extends AirConditioner {
        private OutdoorUnit(Properties properties) {
            super(properties, box(0.5, 0, 1.9, 15.5, 13.5, 16));
        }

        @Override
        protected Direction placementFacing(BlockPlaceContext context) {
            return context.getClickedFace().getAxis().isHorizontal() ? context.getClickedFace() : super.placementFacing(context);
        }

        @Override
        protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
            return super.canSurvive(state, level, pos) || hasSupport(level, pos, state.getValue(FACING).getOpposite());
        }
    }

    private static final class FloorUnit extends AirConditioner {
        private static final Map<Direction, VoxelShape> UPPER_SHAPES =
            Shapes.rotateHorizontal(box(2, 0, 2.4, 14, 13.7, 14));

        private FloorUnit(Properties properties) {
            super(properties, box(1.75, 0, 1.7, 14.25, 16, 14.5));
            registerDefaultState(defaultBlockState().setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.LOWER));
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            super.createBlockStateDefinition(builder);
            builder.add(BlockStateProperties.DOUBLE_BLOCK_HALF);
        }

        @Override
        public BlockState getStateForPlacement(BlockPlaceContext context) {
            var state = super.getStateForPlacement(context);
            var level = context.getLevel();
            var upper = context.getClickedPos().above();
            var player = context.getPlayer();
            if (state == null || !level.isInWorldBounds(upper) || !level.getBlockState(upper).isAir()
                || (player != null && !level.mayInteract(player, upper))
                || !level.isUnobstructed(state.setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.UPPER),
                    upper, CollisionContext.empty())) {
                return null;
            }
            return state;
        }

        @Override
        public void setPlacedBy(Level level, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
            if (level instanceof ServerLevel) {
                level.setBlock(pos.above(), state.setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.UPPER),
                    UPDATE_ALL);
            }
        }

        @Override
        protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
            if (state.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.UPPER) {
                return matches(level.getBlockState(pos.below()), state, DoubleBlockHalf.LOWER);
            }
            return super.canSurvive(state, level, pos);
        }

        @Override
        protected void affectNeighborsAfterRemoval(BlockState state, ServerLevel level, BlockPos pos, boolean movedByPiston) {
            super.affectNeighborsAfterRemoval(state, level, pos, movedByPiston);
            if (level.getBlockState(pos).is(this)) {
                return;
            }
            var half = state.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF);
            var other = half == DoubleBlockHalf.UPPER ? pos.below() : pos.above();
            var otherHalf = half == DoubleBlockHalf.UPPER ? DoubleBlockHalf.LOWER : DoubleBlockHalf.UPPER;
            if (matches(level.getBlockState(other), state, otherHalf)) {
                level.setBlock(other, Blocks.AIR.defaultBlockState(), UPDATE_PART);
            }
        }

        private boolean matches(BlockState other, BlockState state, DoubleBlockHalf half) {
            return other.is(this) && other.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == half
                && other.getValue(FACING) == state.getValue(FACING);
        }

        @Override
        protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
            return state.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.UPPER
                ? UPPER_SHAPES.get(state.getValue(FACING)) : super.getShape(state, level, pos, context);
        }
    }
}
