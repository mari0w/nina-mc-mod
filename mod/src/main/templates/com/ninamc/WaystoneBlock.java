package com.ninamc;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

final class WaystoneBlock extends HorizontalDirectionalBlock {
    ${waystoneCodecField}
    private static final VoxelShape SHAPE = Shapes.or(
        box(0.45, 0, 0.45, 15.55, 2.62, 15.55), box(1.2, 2.62, 1.2, 14.8, 10.3, 14.8),
        box(0.54, 9.48, 0.57, 15.46, 11.66, 15.43), box(2.14, 11.66, 2.14, 13.86, 13.76, 13.86),
        box(5.4, 13.33, 5.4, 10.6, 15.96, 10.6));
    static final WaystoneBlock BLOCK = registerBlock();

    private WaystoneBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    private static WaystoneBlock registerBlock() {
        var key = ResourceKey.create(Registries.BLOCK, Platform.id("waystone"));
        var block = new WaystoneBlock(Properties.of().setId(key).strength(2.5F).noOcclusion()
            .sound(SoundType.STONE).lightLevel(state -> 6).pushReaction(PushReaction.${waystonePushReaction}));
        return Registry.register(BuiltInRegistries.BLOCK, key, block);
    }

    static void register() {
        var key = ResourceKey.create(Registries.ITEM, Platform.id("waystone"));
        var item = new BlockItem(BLOCK, new Item.Properties().setId(key).useBlockDescriptionPrefix());
        Registry.register(BuiltInRegistries.ITEM, key, item);
        item.registerBlocks(Item.BY_BLOCK, item);
    }

    ${blockCodec}

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (level instanceof ServerLevel world && world.dimension().equals(Level.OVERWORLD)) {
            Waystones.place(world, pos);
        }
    }

    @Override
    protected void affectNeighborsAfterRemoval(BlockState state, ServerLevel level, BlockPos pos, boolean movedByPiston) {
        super.affectNeighborsAfterRemoval(state, level, pos, movedByPiston);
        if (level.dimension().equals(Level.OVERWORLD) && !level.getBlockState(pos).is(this)) {
            Waystones.remove(level, pos);
        }
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos,
                                               Player player, BlockHitResult hit) {
        if (player.isSpectator()) {
            return InteractionResult.PASS;
        }
        if (player instanceof ServerPlayer traveler && level instanceof ServerLevel world) {
            Waystones.open(traveler, world, pos);
        }
        return InteractionResult.SUCCESS;
    }
}
