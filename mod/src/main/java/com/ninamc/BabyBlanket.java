package com.ninamc;

import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.object.builder.v1.block.entity.FabricBlockEntityTypeBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Prediction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

public final class BabyBlanket extends Block implements EntityBlock {
    static final EnumProperty<Direction> FACING = BlockStateProperties.HORIZONTAL_FACING;
    private static final VoxelShape PILE = box(0.7, 0, 0.7, 15.3, 2.4, 15.3);
    static final BabyBlanket BLOCK = create();
    static final BlockEntityType<Pile> TYPE = Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE,
        Platform.id("baby_blanket"), FabricBlockEntityTypeBuilder.create(Pile::new, BLOCK).build());
    private static final ResourceKey<Item> ITEM_KEY = ResourceKey.create(Registries.ITEM, Platform.id("baby_blanket"));
    public static final Item ITEM = new BlanketItem();

    private BabyBlanket(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    private static BabyBlanket create() {
        var key = ResourceKey.create(Registries.BLOCK, Platform.id("baby_blanket"));
        return Registry.register(BuiltInRegistries.BLOCK, key, new BabyBlanket(Properties.of().setId(key)
            .strength(0.2f).sound(SoundType.WOOL).noCollision().noOcclusion().pushReaction(PushReaction.POPPED)));
    }

    static void register() {
        Registry.register(BuiltInRegistries.ITEM, ITEM_KEY, ITEM);
        ((BlockItem) ITEM).registerBlocks(Item.BY_BLOCK, ITEM);
        var tab = ResourceKey.create(Registries.CREATIVE_MODE_TAB, Platform.minecraftId("functional_blocks"));
        CreativeModeTabEvents.modifyOutputEvent(tab).register(output -> output.accept(ITEM));
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            for (var player : server.getPlayerList().getPlayers()) {
                if ((player.getMainHandItem().is(ITEM) || player.getOffhandItem().is(ITEM)) && !canCarry(player)) {
                    stow(player, InteractionHand.MAIN_HAND);
                    stow(player, InteractionHand.OFF_HAND);
                }
            }
        });
    }

    public static boolean canCarry(ServerPlayer player) {
        return !player.isSpectator() && Wardrobe.isBaby(player);
    }

    private static void stow(ServerPlayer player, InteractionHand hand) {
        var stack = player.getItemInHand(hand);
        if (!stack.is(ITEM)) {
            return;
        }
        player.setItemInHand(hand, ItemStack.EMPTY);
        var inventory = player.getInventory();
        // Keep it out of the hotbar when an adult crafts one or changes out of a baby outfit.
        for (int slot = Inventory.SELECTION_SIZE; slot < Inventory.INVENTORY_SIZE; slot++) {
            if (inventory.getItem(slot).isEmpty()) {
                inventory.setItem(slot, stack);
                return;
            }
        }
        player.drop(stack, false, Prediction.SERVER_ONLY);
    }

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
        return PILE;
    }

    @Override
    protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        return level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), Direction.UP);
    }

    @Override
    protected BlockState updateShape(BlockState state, LevelReader level, ScheduledTickAccess ticks, BlockPos pos,
                                     Direction face, BlockPos neighborPos, BlockState neighbor, RandomSource random) {
        return face == Direction.DOWN && !canSurvive(state, level, pos)
            ? Blocks.AIR.defaultBlockState() : super.updateShape(state, level, ticks, pos, face, neighborPos, neighbor, random);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new Pile(pos, state);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!(player instanceof ServerPlayer viewer)) {
            return InteractionResult.SUCCESS;
        }
        if (!canCarry(viewer)) {
            viewer.sendOverlayMessage(Component.translatable("nina_mc_mod.baby_blanket.baby_only"));
            return InteractionResult.FAIL;
        }
        if (!level.mayInteract(viewer, pos) || !viewer.getMainHandItem().isEmpty()) {
            return InteractionResult.FAIL;
        }
        if (level.removeBlock(pos, false)) {
            viewer.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ITEM));
            level.playSound(null, pos, SoundType.WOOL.getPlaceSound(), viewer.getSoundSource(), .4f, 1.1f);
        }
        return InteractionResult.SUCCESS;
    }

    static final class Pile extends BlockEntity {
        Pile(BlockPos pos, BlockState state) {
            super(TYPE, pos, state);
        }
    }

    private static final class BlanketItem extends BlockItem {
        BlanketItem() {
            super(BLOCK, new Item.Properties().setId(ITEM_KEY).stacksTo(1).useBlockDescriptionPrefix());
        }

        @Override
        public InteractionResult place(BlockPlaceContext context) {
            if (context.getPlayer() instanceof ServerPlayer viewer && !canCarry(viewer)) {
                viewer.sendOverlayMessage(Component.translatable("nina_mc_mod.baby_blanket.baby_only"));
                return InteractionResult.FAIL;
            }
            return context.getPlayer() == null ? InteractionResult.FAIL : super.place(context);
        }
    }
}
