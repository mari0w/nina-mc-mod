package com.ninamc;

import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.minecraft.core.BlockPos;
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
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

final class GomokuTable extends Block implements EntityBlock {
    static final float INSET = 1.5F / 16;
    static final float SPACING = (1 - 2 * INSET) / (GomokuGame.SIZE - 1);
    static final float TOP = 13F / 16;
    private static final FurnitureAppearance.Kind KIND = FurnitureAppearance.Kind.GOMOKU_TABLE;
    private static final VoxelShape TOP_SHAPE = box(0, 11, 0, 16, 13, 16);
    private static final VoxelShape WALNUT_SHAPE = Shapes.or(TOP_SHAPE, box(6, 1, 6, 10, 11, 10), box(2, 0, 2, 14, 1, 14));
    private static final VoxelShape MODERN_SHAPE = Shapes.or(TOP_SHAPE, box(2.5, 0, 3, 4.5, 11, 13), box(11.5, 0, 3, 13.5, 11, 13));

    static final GomokuTable BLOCK = create();
    static final net.minecraft.world.level.block.entity.BlockEntityType<GomokuBoard> TYPE = Registry.register(
        BuiltInRegistries.BLOCK_ENTITY_TYPE, Platform.id("gomoku_table"),
        net.fabricmc.fabric.api.object.builder.v1.block.entity.FabricBlockEntityTypeBuilder.create(GomokuBoard::new, BLOCK).build());

    private GomokuTable(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(KIND.style, 0)
            .setValue(FurnitureAppearance.COLOR, FurnitureAppearance.Palette.ORIGINAL));
    }

    private static GomokuTable create() {
        var key = ResourceKey.create(Registries.BLOCK, Platform.id("gomoku_table"));
        return Registry.register(BuiltInRegistries.BLOCK, key, new GomokuTable(Properties.of().setId(key).strength(1.5F)
            .sound(SoundType.WOOD).noOcclusion().pushReaction(PushReaction.IMMOVEABLE)));
    }

    static void register() {
        var key = ResourceKey.create(Registries.ITEM, Platform.id("gomoku_table"));
        var item = new BlockItem(BLOCK, new Item.Properties().setId(key).useBlockDescriptionPrefix());
        Registry.register(BuiltInRegistries.ITEM, key, item);
        item.registerBlocks(Item.BY_BLOCK, item);
        var tab = ResourceKey.create(Registries.CREATIVE_MODE_TAB, Platform.minecraftId("functional_blocks"));
        CreativeModeTabEvents.modifyOutputEvent(tab).register(output -> output.accept(item));
        GomokuBoard.registerPackets();
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(KIND.style, FurnitureAppearance.COLOR);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return FurnitureAppearance.placementAppearance(defaultBlockState(), context);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return state.getValue(KIND.style) == 0 ? WALNUT_SHAPE : MODERN_SHAPE;
    }

    @Override
    public GomokuBoard newBlockEntity(BlockPos pos, BlockState state) {
        return new GomokuBoard(pos, state);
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
            GomokuBoard.open(serverPlayer, pos);
        }
        return InteractionResult.SUCCESS;
    }
}
