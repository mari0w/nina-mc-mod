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
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

final class DiningStool extends HorizontalDirectionalBlock {
    ${diningStoolCodecField}
    static final double SEAT_HEIGHT = ${diningStoolSeatHeight} / 16.0;
    private static final List<Map<Direction, VoxelShape>> SHAPES = List.of(${diningStoolShapes});
    private static final FurnitureAppearance.Kind KIND = FurnitureAppearance.Kind.DINING_STOOL;
    private static final int COMPANION_STYLE = KIND.styles.indexOf("hospital_companion");
    static final DiningStool BLOCK = create();

    static boolean isCompanionChair(BlockState state) {
        return state.is(BLOCK) && state.getValue(KIND.style) == COMPANION_STYLE;
    }

    private DiningStool(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH)
            .setValue(FurnitureAppearance.Kind.DINING_STOOL.style, 0)
            .setValue(FurnitureAppearance.COLOR, FurnitureAppearance.Palette.ORIGINAL));
    }

    private static DiningStool create() {
        var key = ResourceKey.create(Registries.BLOCK, Platform.id("dining_stool"));
        return Registry.register(BuiltInRegistries.BLOCK, key, new DiningStool(Properties.of().setId(key)
            .strength(1.0F).noOcclusion().sound(SoundType.WOOD).pushReaction(PushReaction.${christmasTreePushReaction})));
    }

    static void register() {
        var key = ResourceKey.create(Registries.ITEM, Platform.id("dining_stool"));
        var item = new BlockItem(BLOCK, new Item.Properties().setId(key).useBlockDescriptionPrefix());
        Registry.register(BuiltInRegistries.ITEM, key, item);
        item.registerBlocks(Item.BY_BLOCK, item);
        DiningSeat.register();
    }

    ${blockCodec}

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, FurnitureAppearance.Kind.DINING_STOOL.style, FurnitureAppearance.COLOR);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection());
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
        return SHAPES.get(state.getValue(FurnitureAppearance.Kind.DINING_STOOL.style)).get(state.getValue(FACING));
    }

    @Override
    protected InteractionResult useItemOn(ItemStack item, BlockState state, Level level, BlockPos pos, Player player,
                                           InteractionHand hand, BlockHitResult hit) {
        return hand == InteractionHand.MAIN_HAND ? useWithoutItem(state, level, pos, player, hit) : InteractionResult.PASS;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (player.isShiftKeyDown() || player.isSpectator()) {
            return InteractionResult.PASS;
        }
        if (level instanceof ServerLevel world && player instanceof ServerPlayer viewer && world.mayInteract(viewer, pos)) {
            DiningSeat.sit(world, pos, state.getValue(FACING), viewer, SEAT_HEIGHT, 0);
        }
        return InteractionResult.SUCCESS;
    }
}
