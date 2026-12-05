package com.ninamc;

import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

final class StorageHub extends HorizontalDirectionalBlock {
    ${storageCodecField}
    private static final VoxelShape SHAPE = box(1, 0, 1, 15, 15, 15);
    static final StorageHub BLOCK = registerBlock();
    private static final Component TITLE = Component.translatable("block.nina_mc_mod.storage_hub");

    private StorageHub(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    private static StorageHub registerBlock() {
        var key = ResourceKey.create(Registries.BLOCK, Platform.id("storage_hub"));
        var block = new StorageHub(Properties.of().setId(key).strength(2.5F).noOcclusion().sound(SoundType.WOOD));
        return Registry.register(BuiltInRegistries.BLOCK, key, block);
    }

    static void register() {
        var key = ResourceKey.create(Registries.ITEM, Platform.id("storage_hub"));
        var item = new BlockItem(BLOCK, new Item.Properties().setId(key).useBlockDescriptionPrefix());
        Registry.register(BuiltInRegistries.ITEM, key, item);
        item.registerBlocks(Item.BY_BLOCK, item);
        StorageMenu.register();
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
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos,
                                               Player player, BlockHitResult hit) {
        if (player.isSpectator()) {
            return InteractionResult.PASS;
        }
        if (player instanceof ServerPlayer viewer && level instanceof ServerLevel world
            && world.mayInteract(viewer, pos) && ServerPlayNetworking.canSend(viewer, StoragePackets.Page.TYPE)) {
            viewer.openMenu(new SimpleMenuProvider((id, inventory, opener) ->
                new StorageMenu(id, inventory, world, pos, viewer), TITLE));
        }
        return InteractionResult.SUCCESS;
    }
}
