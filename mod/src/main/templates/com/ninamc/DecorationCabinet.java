package com.ninamc;

import java.util.Map;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockSetType;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.level.redstone.Orientation;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

final class DecorationCabinet extends DoorBlock {
    private static final Map<Direction, VoxelShape> SHAPES = Shapes.rotateHorizontal(box(1, 0, 2, 15, 16, 15));
    private static final Component TITLE = Component.translatable("block.nina_mc_mod.decoration_cabinet");
    static final DecorationCabinet BLOCK = create();

    private DecorationCabinet(Properties properties) {
        super(BlockSetType.OAK, properties);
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

    static boolean isComplete(Level level, BlockPos root) {
        var lower = level.getBlockState(root);
        var upper = level.getBlockState(root.above());
        return lower.is(BLOCK) && lower.getValue(HALF) == DoubleBlockHalf.LOWER
            && upper.is(BLOCK) && upper.getValue(HALF) == DoubleBlockHalf.UPPER
            && lower.getValue(FACING) == upper.getValue(FACING);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(FurnitureAppearance.Kind.DECORATION_CABINET.style, FurnitureAppearance.COLOR);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        var state = super.getStateForPlacement(context);
        return state == null ? null : state.setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPES.get(state.getValue(FACING));
    }

    @Override
    protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block neighbor,
                                   Orientation orientation, boolean movedByPiston) {
    }

    @Override
    protected InteractionResult useItemOn(ItemStack held, BlockState state, Level level, BlockPos pos,
                                          Player player, InteractionHand hand, BlockHitResult hit) {
        return useWithoutItem(state, level, pos, player, hit);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos,
                                               Player player, BlockHitResult hit) {
        if (!player.isAlive() || player.isSpectator()) {
            return InteractionResult.PASS;
        }
        if (player instanceof ServerPlayer viewer) {
            BlockPos root = state.getValue(HALF) == DoubleBlockHalf.UPPER ? pos.below() : pos;
            var world = viewer.level();
            if (world.mayInteract(viewer, pos) && world.mayInteract(viewer, root) && isComplete(world, root)
                && ServerPlayNetworking.canSend(viewer, StoragePackets.Page.TYPE)) {
                viewer.openMenu(new SimpleMenuProvider((id, inventory, opener) ->
                    new StorageMenu(id, inventory, world, root, viewer, true), TITLE));
            }
        }
        return InteractionResult.SUCCESS;
    }
}
