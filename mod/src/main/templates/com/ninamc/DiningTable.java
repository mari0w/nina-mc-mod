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
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

final class DiningTable extends HorizontalDirectionalBlock {
    ${diningTableCodecField}
    private static final BooleanProperty EXTENSION = BooleanProperty.create("extension");
    private static final List<List<Map<Direction, VoxelShape>>> SHAPES = List.of(${diningTableShapes});
    static final DiningTable BLOCK = create();

    private DiningTable(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH).setValue(EXTENSION, false)
            .setValue(FurnitureAppearance.Kind.DINING_TABLE.style, 0)
            .setValue(FurnitureAppearance.COLOR, FurnitureAppearance.Palette.ORIGINAL));
    }

    private static DiningTable create() {
        var key = ResourceKey.create(Registries.BLOCK, Platform.id("dining_table"));
        return Registry.register(BuiltInRegistries.BLOCK, key, new DiningTable(Properties.of().setId(key)
            .strength(1.5F).noOcclusion().sound(SoundType.WOOD).pushReaction(PushReaction.${christmasTreePushReaction})));
    }

    static void register() {
        var key = ResourceKey.create(Registries.ITEM, Platform.id("dining_table"));
        var item = new BlockItem(BLOCK, new Item.Properties().setId(key).useBlockDescriptionPrefix());
        Registry.register(BuiltInRegistries.ITEM, key, item);
        item.registerBlocks(Item.BY_BLOCK, item);
    }

    ${blockCodec}

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, EXTENSION, FurnitureAppearance.Kind.DINING_TABLE.style, FurnitureAppearance.COLOR);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        var state = defaultBlockState().setValue(FACING, context.getHorizontalDirection());
        var level = context.getLevel();
        var other = otherHalf(context.getClickedPos(), state);
        var player = context.getPlayer();
        if (!level.isInWorldBounds(other) || !level.isLoaded(other) || !level.getWorldBorder().isWithinBounds(other)
            || !level.getBlockState(other).isAir() || player != null && !level.mayInteract(player, other)
            || !level.isUnobstructed(null, Shapes.block().move(other.getX(), other.getY(), other.getZ()))) {
            return null;
        }
        return state;
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
        if (level instanceof ServerLevel) {
            level.setBlock(otherHalf(pos, state), state.setValue(EXTENSION, true), UPDATE_ALL);
        }
    }

    private static BlockPos otherHalf(BlockPos pos, BlockState state) {
        var right = state.getValue(FACING).getClockWise();
        return pos.relative(state.getValue(EXTENSION) ? right.getOpposite() : right);
    }

    private static boolean isPartner(BlockState state, BlockState other) {
        return other.is(BLOCK) && state.getValue(FACING) == other.getValue(FACING)
            && state.getValue(EXTENSION) != other.getValue(EXTENSION);
    }

    static BlockPos root(BlockPos pos, BlockState state) {
        return state.getValue(EXTENSION) ? otherHalf(pos, state) : pos;
    }

    static boolean canChangeAppearance(ServerPlayer player, ServerLevel level, BlockPos pos, BlockState state) {
        var other = otherHalf(pos, state);
        return !state.getValue(EXTENSION) && level.isLoaded(other) && level.mayInteract(player, other)
            && isPartner(state, level.getBlockState(other));
    }

    static void changeAppearance(ServerPlayer player, ServerLevel level, BlockPos pos, BlockState state, int style,
                                 FurnitureAppearance.Palette color) {
        if (canChangeAppearance(player, level, pos, state)) {
            var other = otherHalf(pos, state);
            var updated = state.setValue(FurnitureAppearance.Kind.DINING_TABLE.style, style)
                .setValue(FurnitureAppearance.COLOR, color);
            level.setBlock(pos, updated, UPDATE_CLIENTS);
            level.setBlock(other, updated.setValue(EXTENSION, true), UPDATE_CLIENTS);
        }
    }

    @Override
    protected void affectNeighborsAfterRemoval(BlockState state, ServerLevel level, BlockPos pos, boolean movedByPiston) {
        super.affectNeighborsAfterRemoval(state, level, pos, movedByPiston);
        var other = otherHalf(pos, state);
        if (!level.getBlockState(pos).is(this) && isPartner(state, level.getBlockState(other))) {
            // The broken half supplies the loot. Notify furniture and blocks resting on the other half.
            level.setBlock(other, Blocks.AIR.defaultBlockState(), UPDATE_ALL);
        }
    }

    @Override
    protected BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    protected BlockState mirror(BlockState state, Mirror mirror) {
        // A reflection reverses the extension direction relative to the facing.
        return mirror == Mirror.NONE ? state : state.setValue(FACING, mirror.mirror(state.getValue(FACING)).getOpposite());
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPES.get(state.getValue(FurnitureAppearance.Kind.DINING_TABLE.style))
            .get(state.getValue(EXTENSION) ? 1 : 0).get(state.getValue(FACING));
    }
}
