package com.ninamc;

import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.fabricmc.fabric.api.object.builder.v1.block.entity.FabricBlockEntityTypeBuilder;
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
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

final class Nightstand extends HorizontalDirectionalBlock implements EntityBlock {
    ${nightstandCodecField}
    private static final List<Map<Direction, VoxelShape>> SHAPES = List.of(${nightstandShapes});
    static final Nightstand BLOCK = create();
    private static final BlockEntityType<FurnitureStorage> STORAGE = Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE,
        Platform.id("nightstand"), FabricBlockEntityTypeBuilder.create(Nightstand::storage, BLOCK).build());

    private Nightstand(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH)
            .setValue(FurnitureAppearance.Kind.NIGHTSTAND.style, 0)
            .setValue(FurnitureAppearance.COLOR, FurnitureAppearance.Palette.ORIGINAL));
    }

    private static Nightstand create() {
        var key = ResourceKey.create(Registries.BLOCK, Platform.id("nightstand"));
        return Registry.register(BuiltInRegistries.BLOCK, key, new Nightstand(Properties.of().setId(key)
            .strength(1.3F).noOcclusion().sound(SoundType.WOOD).pushReaction(PushReaction.${christmasTreePushReaction})));
    }

    static void register() {
        var key = ResourceKey.create(Registries.ITEM, Platform.id("nightstand"));
        var item = new BlockItem(BLOCK, new Item.Properties().setId(key).useBlockDescriptionPrefix());
        Registry.register(BuiltInRegistries.ITEM, key, item);
        item.registerBlocks(Item.BY_BLOCK, item);
        var tab = ResourceKey.create(Registries.CREATIVE_MODE_TAB, Platform.minecraftId("functional_blocks"));
        CreativeModeTabEvents.modifyOutputEvent(tab).register(output -> output.accept(item));
    }

    ${blockCodec}

    private static FurnitureStorage storage(BlockPos pos, BlockState state) {
        return new FurnitureStorage(STORAGE, pos, state, 1);
    }

    private static Map<Direction, VoxelShape> oriented(VoxelShape first, VoxelShape... rest) {
        return Shapes.rotateHorizontal(Shapes.or(first, rest));
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return storage(pos, state);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, FurnitureAppearance.Kind.NIGHTSTAND.style, FurnitureAppearance.COLOR);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    @Override
    protected InteractionResult useItemOn(ItemStack held, BlockState state, Level level, BlockPos pos,
                                          Player player, InteractionHand hand, BlockHitResult hit) {
        return hand == InteractionHand.MAIN_HAND ? useWithoutItem(state, level, pos, player, hit) : InteractionResult.PASS;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (player.isSpectator() || player.isShiftKeyDown()) {
            return InteractionResult.PASS;
        }
        if (level instanceof ServerLevel world && player instanceof ServerPlayer viewer && world.mayInteract(viewer, pos)
            && level.getBlockEntity(pos) instanceof FurnitureStorage storage) {
            viewer.openMenu(storage);
        }
        return InteractionResult.SUCCESS;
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
        return SHAPES.get(state.getValue(FurnitureAppearance.Kind.NIGHTSTAND.style)).get(state.getValue(FACING));
    }
}
