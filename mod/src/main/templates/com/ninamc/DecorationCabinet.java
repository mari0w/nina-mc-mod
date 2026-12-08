package com.ninamc;

import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.BlockItemStateProperties;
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
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

final class DecorationCabinet extends HorizontalDirectionalBlock {
    ${decorationCabinetCodecField}
    private static final int LEGACY = 0;
    private static final int CENTER = 1;
    private static final int LEFT = 2;
    private static final int RIGHT = 3;
    static final IntegerProperty COLUMN = IntegerProperty.create("column", LEGACY, RIGHT);
    private static final EnumProperty<DoubleBlockHalf> HALF = BlockStateProperties.DOUBLE_BLOCK_HALF;
    private static final List<Integer> COLUMNS = List.of(CENTER, LEFT, RIGHT);
    private static final List<DoubleBlockHalf> HALVES = List.of(DoubleBlockHalf.LOWER, DoubleBlockHalf.UPPER);
    private static final int SYNC = UPDATE_CLIENTS | UPDATE_KNOWN_SHAPE;
    private static final List<Map<Direction, VoxelShape>> SHAPES = List.of(
        Shapes.rotateHorizontal(box(1, 0, 2, 15, 16, 15)),
        Shapes.rotateHorizontal(box(0, 0, 1.5, 16, 16, 15.5)),
        Shapes.rotateHorizontal(box(0.5, 0, 1.5, 16, 16, 15.5)),
        Shapes.rotateHorizontal(box(0, 0, 1.5, 15.5, 16, 15.5)));
    private static final Component TITLE = Component.translatable("block.nina_mc_mod.decoration_cabinet");
    static final DecorationCabinet BLOCK = create();

    private DecorationCabinet(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH)
            .setValue(HALF, DoubleBlockHalf.LOWER).setValue(COLUMN, LEGACY)
            .setValue(FurnitureAppearance.Kind.DECORATION_CABINET.style, 0)
            .setValue(FurnitureAppearance.COLOR, FurnitureAppearance.Palette.ORIGINAL));
    }

    private static DecorationCabinet create() {
        var key = ResourceKey.create(Registries.BLOCK, Platform.id("decoration_cabinet"));
        return Registry.register(BuiltInRegistries.BLOCK, key,
            new DecorationCabinet(Properties.of().setId(key).strength(2).sound(SoundType.WOOD)
                .noOcclusion().pushReaction(PushReaction.${christmasTreePushReaction})));
    }

    static void register() {
        var key = ResourceKey.create(Registries.ITEM, Platform.id("decoration_cabinet"));
        var item = new BlockItem(BLOCK, new Item.Properties().setId(key).useBlockDescriptionPrefix());
        Registry.register(BuiltInRegistries.ITEM, key, item);
        item.registerBlocks(Item.BY_BLOCK, item);
    }

    ${blockCodec}

    static BlockPos root(BlockPos pos, BlockState state) {
        return pos.below(state.getValue(HALF) == DoubleBlockHalf.UPPER ? 1 : 0)
            .relative(state.getValue(FACING).getClockWise(), -offset(state.getValue(COLUMN)));
    }

    private static int offset(int column) {
        return column == LEFT ? -1 : column == RIGHT ? 1 : 0;
    }

    private static List<Integer> columns(BlockState state) {
        return state.getValue(COLUMN) == LEGACY ? List.of(LEGACY) : COLUMNS;
    }

    private static BlockPos partPos(BlockPos root, BlockState base, int column, DoubleBlockHalf half) {
        return root.above(half == DoubleBlockHalf.UPPER ? 1 : 0)
            .relative(base.getValue(FACING).getClockWise(), offset(column));
    }

    static boolean canUse(ServerLevel world, BlockPos root, ServerPlayer player) {
        var base = world.getBlockState(root);
        if (!base.is(BLOCK) || base.getValue(HALF) != DoubleBlockHalf.LOWER
            || offset(base.getValue(COLUMN)) != 0) {
            return false;
        }
        for (int column : columns(base)) {
            for (var half : HALVES) {
                var pos = partPos(root, base, column, half);
                if (!world.isLoaded(pos) || !world.mayInteract(player, pos)
                    || world.getBlockState(pos) != base.setValue(COLUMN, column).setValue(HALF, half)) {
                    return false;
                }
            }
        }
        return true;
    }

    private static void writeAssembly(ServerLevel world, BlockPos root, BlockState base) {
        for (int column : columns(base)) {
            for (var half : HALVES) {
                world.setBlock(partPos(root, base, column, half), base.setValue(COLUMN, column).setValue(HALF, half), SYNC);
            }
        }
    }

    static boolean changeAppearance(ServerLevel world, BlockPos root, ServerPlayer player, int style,
                                    FurnitureAppearance.Palette palette) {
        if (!canUse(world, root, player)) {
            return false;
        }
        var base = world.getBlockState(root).setValue(FurnitureAppearance.Kind.DECORATION_CABINET.style, style)
            .setValue(FurnitureAppearance.COLOR, palette);
        writeAssembly(world, root, base);
        return true;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, HALF, COLUMN, FurnitureAppearance.Kind.DECORATION_CABINET.style, FurnitureAppearance.COLOR);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        var base = defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite()).setValue(COLUMN, CENTER);
        var level = context.getLevel();
        var root = context.getClickedPos();
        for (int column : COLUMNS) {
            for (var half : HALVES) {
                var pos = partPos(root, base, column, half);
                var part = base.setValue(COLUMN, column).setValue(HALF, half);
                if (!level.isInWorldBounds(pos) || !level.getWorldBorder().isWithinBounds(pos) || !level.isLoaded(pos)
                    || (!pos.equals(root) && !level.getBlockState(pos).isAir())
                    || (context.getPlayer() != null && !level.mayInteract(context.getPlayer(), pos))
                    || !canSurvive(part, level, pos) || !level.isUnobstructed(part, pos, CollisionContext.empty())) {
                    return null;
                }
            }
        }
        return base;
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
        if (level instanceof ServerLevel world) {
            writeAssembly(world, pos, state.setValue(COLUMN, CENTER).setValue(HALF, DoubleBlockHalf.LOWER));
        }
    }

    @Override
    protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        var floor = pos.below();
        return state.getValue(HALF) == DoubleBlockHalf.UPPER
            || level.getBlockState(floor).isFaceSturdy(level, floor, Direction.UP, SupportType.CENTER);
    }

    @Override
    protected BlockState updateShape(BlockState state, LevelReader level, ScheduledTickAccess ticks, BlockPos pos,
                                    Direction direction, BlockPos neighbor, BlockState neighborState, RandomSource random) {
        return direction == Direction.DOWN && !canSurvive(state, level, pos) ? Blocks.AIR.defaultBlockState()
            : super.updateShape(state, level, ticks, pos, direction, neighbor, neighborState, random);
    }

    @Override
    protected void affectNeighborsAfterRemoval(BlockState state, ServerLevel world, BlockPos pos, boolean movedByPiston) {
        super.affectNeighborsAfterRemoval(state, world, pos, movedByPiston);
        if (world.getBlockState(pos).is(this)) {
            return;
        }
        var root = root(pos, state);
        for (int column : columns(state)) {
            for (var half : HALVES) {
                var other = partPos(root, state, column, half);
                if (world.getBlockState(other) == state.setValue(COLUMN, column).setValue(HALF, half)) {
                    world.setBlock(other, Blocks.AIR.defaultBlockState(), UPDATE_ALL | UPDATE_SUPPRESS_DROPS);
                }
            }
        }
    }

    @Override
    protected ItemStack getCloneItemStack(LevelReader level, BlockPos pos, BlockState state, boolean includeData) {
        var stack = new ItemStack(this);
        stack.set(DataComponents.BLOCK_STATE, BlockItemStateProperties.EMPTY
            .with(FurnitureAppearance.Kind.DECORATION_CABINET.style, state).with(FurnitureAppearance.COLOR, state));
        return stack;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPES.get(state.getValue(COLUMN)).get(state.getValue(FACING));
    }

    @Override
    protected BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    protected BlockState mirror(BlockState state, Mirror mirror) {
        int column = state.getValue(COLUMN);
        if (mirror != Mirror.NONE && column >= LEFT) {
            column = column == LEFT ? RIGHT : LEFT;
        }
        return state.setValue(FACING, mirror.mirror(state.getValue(FACING))).setValue(COLUMN, column);
    }

    @Override
    protected InteractionResult useItemOn(ItemStack held, BlockState state, Level level, BlockPos pos,
                                          Player player, InteractionHand hand, BlockHitResult hit) {
        return hand == InteractionHand.MAIN_HAND ? useWithoutItem(state, level, pos, player, hit) : InteractionResult.PASS;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos,
                                               Player player, BlockHitResult hit) {
        if (!player.isAlive() || player.isSpectator()) {
            return InteractionResult.PASS;
        }
        if (player instanceof ServerPlayer viewer) {
            var root = root(pos, state);
            var world = viewer.level();
            if (canUse(world, root, viewer) && ServerPlayNetworking.canSend(viewer, StoragePackets.Page.TYPE)) {
                viewer.openMenu(new SimpleMenuProvider((id, inventory, opener) ->
                    new StorageMenu(id, inventory, world, root, viewer, true), TITLE));
            }
        }
        return InteractionResult.SUCCESS;
    }
}
