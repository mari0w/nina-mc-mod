package com.ninamc;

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
import net.minecraft.world.inventory.ContainerLevelAccess;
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

final class TrashCan extends HorizontalDirectionalBlock {
    ${trashCanCodecField}
    private static final VoxelShape SHAPE = box(4.425, 0, 4.425, 11.575, 8.525, 11.575);
    private static final FurnitureAppearance.Kind KIND = FurnitureAppearance.Kind.TRASH_CAN;
    private static final int HOSPITAL_STYLE = KIND.styles.indexOf("hospital_waste");
    private static final VoxelShape HOSPITAL_SHAPE = box(3.8, 0, 3.6, 12.2, 10.7, 12.4);
    private static final Component TITLE = Component.translatable("block.nina_mc_mod.trash_can");
    static final TrashCan BLOCK = registerBlock();

    private TrashCan(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    private static TrashCan registerBlock() {
        var key = ResourceKey.create(Registries.BLOCK, Platform.id("trash_can"));
        var block = new TrashCan(Properties.of().setId(key).strength(2.0F).noOcclusion().sound(SoundType.METAL));
        return Registry.register(BuiltInRegistries.BLOCK, key, block);
    }

    static void register() {
        var key = ResourceKey.create(Registries.ITEM, Platform.id("trash_can"));
        var item = new BlockItem(BLOCK, new Item.Properties().setId(key).useBlockDescriptionPrefix());
        Registry.register(BuiltInRegistries.ITEM, key, item);
        item.registerBlocks(Item.BY_BLOCK, item);
        Registry.register(BuiltInRegistries.MENU, Platform.id("trash_can"), TrashCanMenu.TYPE);
    }

    ${blockCodec}

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, FurnitureAppearance.Kind.TRASH_CAN.style, FurnitureAppearance.COLOR);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return state.getValue(KIND.style) == HOSPITAL_STYLE ? HOSPITAL_SHAPE : SHAPE;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos,
                                               Player player, BlockHitResult hit) {
        if (player.isSpectator()) {
            return InteractionResult.PASS;
        }
        if (player instanceof ServerPlayer viewer && level instanceof ServerLevel world && world.mayInteract(viewer, pos)) {
            var access = ContainerLevelAccess.create(world, pos);
            viewer.openMenu(new SimpleMenuProvider((id, inventory, opener) ->
                new TrashCanMenu(id, inventory, access), TITLE));
        }
        return InteractionResult.SUCCESS;
    }
}
