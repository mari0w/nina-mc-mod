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
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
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
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

class Fan extends HorizontalDirectionalBlock {
    static final IntegerProperty STYLE = IntegerProperty.create("style", 0, 2);
    static final IntegerProperty FLOOR_STYLE = IntegerProperty.create("style", 0, 3);
    static final int TALL_PEDESTAL = 3;
    private static final int UPDATE_PART = UPDATE_CLIENTS | UPDATE_KNOWN_SHAPE;
    private static final VoxelShape CEILING_HUB = box(5, 10, 5, 11, 16, 11);
    private static final VoxelShape CEILING_OUTLINE = Shapes.or(CEILING_HUB, box(0.35, 9.95, 0.35, 15.65, 12.25, 15.65));
    private static final List<Map<Direction, VoxelShape>> FLOOR_SHAPES = List.of(
        Shapes.rotateHorizontal(Shapes.or(box(2.4, 0, 3, 13.6, 1.4, 13),
            box(7.3, 1.4, 7.3, 8.7, 7, 8.7), box(2, 5, 3.9, 14, 16, 9.5))),
        Shapes.rotateHorizontal(Shapes.or(box(2.3, 0, 3, 13.7, 1.2, 14),
            box(7.3, 1.2, 7.8, 8.7, 6, 9.3), box(2, 5.5, 3.6, 14, 15.8, 10))),
        Shapes.rotateHorizontal(box(1.4, 0, 3, 14.6, 14.1, 12.9)));

    static final Fan CEILING = create("ceiling_fan", properties -> new Fan(properties, true));
    static final FloorFan FLOOR = create("floor_fan", FloorFan::new);

    private final boolean ceiling;

    private Fan(Properties properties, boolean ceiling) {
        super(properties);
        this.ceiling = ceiling;
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH)
            .setValue(styleProperty(), 0).setValue(FurnitureAppearance.COLOR, FurnitureAppearance.Palette.ORIGINAL)
            .setValue(BlockStateProperties.POWERED, false));
    }

    private static <T extends Fan> T create(String id, Function<Properties, T> factory) {
        var key = ResourceKey.create(Registries.BLOCK, Platform.id(id));
        var properties = Properties.of().setId(key).strength(1.2F).noOcclusion().sound(SoundType.METAL)
            .pushReaction(PushReaction.${christmasTreePushReaction});
        return Registry.register(BuiltInRegistries.BLOCK, key, factory.apply(properties));
    }

    static void register() {
        var tab = ResourceKey.create(Registries.CREATIVE_MODE_TAB, Platform.minecraftId("functional_blocks"));
        for (var fan : List.of(CEILING, FLOOR)) {
            var key = ResourceKey.create(Registries.ITEM, BuiltInRegistries.BLOCK.getKey(fan));
            var item = new BlockItem(fan, new Item.Properties().setId(key).useBlockDescriptionPrefix());
            Registry.register(BuiltInRegistries.ITEM, key, item);
            item.registerBlocks(Item.BY_BLOCK, item);
            CreativeModeTabEvents.modifyOutputEvent(tab).register(output -> output.accept(item));
        }
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, styleProperty(), FurnitureAppearance.COLOR, BlockStateProperties.POWERED);
    }

    protected IntegerProperty styleProperty() {
        return STYLE;
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        var state = defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
        return canSurvive(state, context.getLevel(), context.getClickedPos()) ? state : null;
    }

    @Override
    protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        var direction = ceiling ? Direction.UP : Direction.DOWN;
        var support = pos.relative(direction);
        return level.getBlockState(support).isFaceSturdy(level, support, direction.getOpposite(), SupportType.CENTER);
    }

    @Override
    protected BlockState updateShape(BlockState state, LevelReader level, ScheduledTickAccess ticks, BlockPos pos,
                                     Direction direction, BlockPos neighbor, BlockState neighborState, RandomSource random) {
        return direction == (ceiling ? Direction.UP : Direction.DOWN) && !canSurvive(state, level, pos)
            ? Blocks.AIR.defaultBlockState() : state;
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
        return ceiling ? CEILING_OUTLINE : floorShape(state);
    }

    @Override
    protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return ceiling ? CEILING_HUB : floorShape(state);
    }

    protected VoxelShape floorShape(BlockState state) {
        return FLOOR_SHAPES.get(state.getValue(FLOOR_STYLE)).get(state.getValue(FACING));
    }

    @Override
    protected InteractionResult useItemOn(ItemStack item, BlockState state, Level level, BlockPos pos,
                                          Player player, InteractionHand hand, BlockHitResult hit) {
        return hand == InteractionHand.MAIN_HAND ? useWithoutItem(state, level, pos, player, hit) : InteractionResult.PASS;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos,
                                               Player player, BlockHitResult hit) {
        if (player.isSpectator() || player.isShiftKeyDown()) {
            return InteractionResult.PASS;
        }
        if (level instanceof ServerLevel world && world.mayInteract(player, pos)) {
            toggle(world, pos, state, player);
        }
        return InteractionResult.SUCCESS;
    }

    protected void toggle(ServerLevel level, BlockPos pos, BlockState state, Player player) {
        var updated = state.cycle(BlockStateProperties.POWERED);
        level.setBlock(pos, updated, UPDATE_CLIENTS);
        playClick(level, pos, updated);
    }

    private static void playClick(ServerLevel level, BlockPos pos, BlockState updated) {
        level.playSound(null, pos, SoundEvents.LEVER_CLICK, SoundSource.BLOCKS,
            0.32F, updated.getValue(BlockStateProperties.POWERED) ? 1.0F : 0.8F);
    }

    static final class FloorFan extends Fan {
        private static final Map<Direction, VoxelShape> TALL_BASE = Shapes.rotateHorizontal(Shapes.or(
            box(2.05, 0, 2.7, 13.95, 1.5, 13.7), box(6.5, 1.5, 7.2, 9.5, 16, 10.1)));
        private static final Map<Direction, VoxelShape> TALL_TOP = Shapes.rotateHorizontal(Shapes.or(
            box(6.7, 0, 7.25, 9.3, 7, 10), box(1.6, 2.4, 3.3, 14.4, 14.7, 10.8)));

        private FloorFan(Properties properties) {
            super(properties, false);
            registerDefaultState(defaultBlockState().setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.LOWER));
        }

        @Override
        protected IntegerProperty styleProperty() {
            return FLOOR_STYLE;
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            super.createBlockStateDefinition(builder);
            builder.add(BlockStateProperties.DOUBLE_BLOCK_HALF);
        }

        @Override
        protected VoxelShape floorShape(BlockState state) {
            if (!tall(state)) {
                return super.floorShape(state);
            }
            return (upper(state) ? TALL_TOP : TALL_BASE).get(state.getValue(FACING));
        }

        @Override
        public BlockState getStateForPlacement(BlockPlaceContext context) {
            var state = FurnitureAppearance.placementAppearance(super.getStateForPlacement(context), context);
            if (state != null && tall(state)
                && !canAddTop(context.getLevel(), context.getClickedPos().above(), state, context.getPlayer())) {
                return null;
            }
            return state;
        }

        @Override
        public void setPlacedBy(Level level, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
            if (level instanceof ServerLevel && tall(state)) {
                level.setBlock(pos.above(), asTop(state), UPDATE_ALL);
            }
        }

        @Override
        protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
            if (upper(state)) {
                return matches(level.getBlockState(pos.below()), state, DoubleBlockHalf.LOWER);
            }
            return super.canSurvive(state, level, pos);
        }

        @Override
        protected BlockState updateShape(BlockState state, LevelReader level, ScheduledTickAccess ticks, BlockPos pos,
                                         Direction direction, BlockPos neighbor, BlockState neighborState, RandomSource random) {
            if (upper(state) && direction == Direction.DOWN && !canSurvive(state, level, pos)) {
                return Blocks.AIR.defaultBlockState();
            }
            return super.updateShape(state, level, ticks, pos, direction, neighbor, neighborState, random);
        }

        @Override
        protected void affectNeighborsAfterRemoval(BlockState state, ServerLevel level, BlockPos pos, boolean movedByPiston) {
            super.affectNeighborsAfterRemoval(state, level, pos, movedByPiston);
            if (!tall(state) || level.getBlockState(pos).is(this)) {
                return;
            }
            var other = upper(state) ? pos.below() : pos.above();
            var expected = upper(state) ? DoubleBlockHalf.LOWER : DoubleBlockHalf.UPPER;
            if (matches(level.getBlockState(other), state, expected)) {
                level.setBlock(other, Blocks.AIR.defaultBlockState(), UPDATE_PART);
            }
        }

        BlockPos root(BlockPos pos, BlockState state) {
            return upper(state) ? pos.below() : pos;
        }

        boolean canEdit(ServerLevel level, BlockPos pos, BlockState state, Player player) {
            return state.is(this) && !upper(state) && level.mayInteract(player, pos)
                && (!tall(state) || level.isLoaded(pos.above()) && level.mayInteract(player, pos.above())
                    && matches(level.getBlockState(pos.above()), state, DoubleBlockHalf.UPPER));
        }

        void changeAppearance(ServerLevel level, BlockPos pos, BlockState state, ServerPlayer player, int style,
                              FurnitureAppearance.Palette palette) {
            if (!canEdit(level, pos, state, player)) {
                return;
            }
            var updated = state.setValue(FLOOR_STYLE, style).setValue(FurnitureAppearance.COLOR, palette);
            var top = pos.above();
            if (tall(updated) && !tall(state) && !canAddTop(level, top, updated, player)) {
                player.sendOverlayMessage(Component.translatable("nina_mc_mod.furniture.floor_fan.needs_space"));
                return;
            }
            level.setBlock(pos, updated, UPDATE_PART);
            if (tall(updated)) {
                level.setBlock(top, asTop(updated), tall(state) ? UPDATE_PART : UPDATE_ALL);
            } else if (tall(state)) {
                level.setBlock(top, Blocks.AIR.defaultBlockState(), UPDATE_ALL);
            }
        }

        @Override
        protected void toggle(ServerLevel level, BlockPos pos, BlockState state, Player player) {
            var root = root(pos, state);
            var base = level.getBlockState(root);
            if (!canEdit(level, root, base, player)) {
                return;
            }
            var updated = base.cycle(BlockStateProperties.POWERED);
            level.setBlock(root, updated, UPDATE_PART);
            if (tall(base)) {
                level.setBlock(root.above(), asTop(updated), UPDATE_PART);
            }
            playClick(level, pos, updated);
        }

        private static boolean canAddTop(Level level, BlockPos top, BlockState base, Player player) {
            return level.isInWorldBounds(top) && level.isLoaded(top) && level.getBlockState(top).isAir()
                && (player == null || level.mayInteract(player, top))
                && level.isUnobstructed(asTop(base), top, CollisionContext.empty());
        }

        private boolean matches(BlockState candidate, BlockState other, DoubleBlockHalf half) {
            return candidate.is(this) && tall(candidate) && candidate.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == half
                && candidate.getValue(FACING) == other.getValue(FACING);
        }

        private static boolean tall(BlockState state) {
            return state.getValue(FLOOR_STYLE) == TALL_PEDESTAL;
        }

        private static boolean upper(BlockState state) {
            return state.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.UPPER;
        }

        private static BlockState asTop(BlockState state) {
            return state.setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.UPPER);
        }
    }
}
