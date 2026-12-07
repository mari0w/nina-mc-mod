package com.ninamc;

import java.util.Map;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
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

final class Piano extends HorizontalDirectionalBlock {
    private static final FurnitureAppearance.Kind KIND = FurnitureAppearance.Kind.PIANO;
    private static final Map<Direction, VoxelShape> UPRIGHT = Shapes.rotateHorizontal(Shapes.or(
        box(0, 0, 6.5, 16, 16, 15), box(0, 8.4, 1, 16, 10.4, 7), box(1, 0, 1.4, 2.3, 8.4, 3),
        box(13.7, 0, 1.4, 15, 8.4, 3)));
    private static final Map<Direction, VoxelShape> ELECTRIC = Shapes.rotateHorizontal(Shapes.or(
        box(0.2, 8.5, 1.2, 15.8, 11.2, 12.7), box(1.7, 0, 3, 3.1, 8.5, 10.9),
        box(12.9, 0, 3, 14.3, 8.5, 10.9)));

    static final Piano BLOCK = create();

    private Piano(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(KIND.style, 0)
            .setValue(FurnitureAppearance.COLOR, FurnitureAppearance.Palette.ORIGINAL));
    }

    private static Piano create() {
        var key = ResourceKey.create(Registries.BLOCK, Platform.id("piano"));
        return Registry.register(BuiltInRegistries.BLOCK, key, new Piano(Properties.of().setId(key).strength(1.5F)
            .sound(SoundType.WOOD).noOcclusion().pushReaction(PushReaction.IMMOVEABLE)));
    }

    static void register() {
        var key = ResourceKey.create(Registries.ITEM, Platform.id("piano"));
        var item = new BlockItem(BLOCK, new Item.Properties().setId(key).useBlockDescriptionPrefix());
        Registry.register(BuiltInRegistries.ITEM, key, item);
        item.registerBlocks(Item.BY_BLOCK, item);
        var tab = ResourceKey.create(Registries.CREATIVE_MODE_TAB, Platform.minecraftId("functional_blocks"));
        CreativeModeTabEvents.modifyOutputEvent(tab).register(output -> output.accept(item));
        PianoMusic.register();
    }

    static int style(BlockState state) {
        return state.getValue(KIND.style);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, KIND.style, FurnitureAppearance.COLOR);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return FurnitureAppearance.placementAppearance(defaultBlockState(), context)
            .setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return (style(state) == 0 ? UPRIGHT : ELECTRIC).get(state.getValue(FACING));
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
    protected InteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                                          Player player, InteractionHand hand, BlockHitResult hit) {
        return hand == InteractionHand.MAIN_HAND ? useWithoutItem(state, level, pos, player, hit) : InteractionResult.PASS;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (player.isSpectator() || player.isShiftKeyDown()) {
            return InteractionResult.PASS;
        }
        if (player instanceof ServerPlayer serverPlayer) {
            PianoMusic.open(serverPlayer, pos);
        }
        return InteractionResult.SUCCESS;
    }
}
