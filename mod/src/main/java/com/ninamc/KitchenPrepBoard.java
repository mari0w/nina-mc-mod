package com.ninamc;

import java.util.Map;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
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
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

final class KitchenPrepBoard extends Block {
    static final Map<String, String> CUTS = Map.of("tomato", "tomato_pieces", "green_pepper", "pepper_strips",
        "porkchop", "pork_slices", "potato", "potato_strips");
    private static final VoxelShape SHAPE = box(1, 0, 2, 15, 2, 14);

    private KitchenPrepBoard(Properties props) {
        super(props);
    }

    static void register() {
        var key = ResourceKey.create(Registries.BLOCK, Platform.id("kitchen_prep_board"));
        var block = Registry.register(BuiltInRegistries.BLOCK, key,
            new KitchenPrepBoard(Properties.of().setId(key).strength(0.8F).sound(SoundType.WOOD).noOcclusion()));
        var itemKey = ResourceKey.create(Registries.ITEM, Platform.id("kitchen_prep_board"));
        var item = new BlockItem(block, new Item.Properties().setId(itemKey).useBlockDescriptionPrefix());
        Registry.register(BuiltInRegistries.ITEM, itemKey, item);
        item.registerBlocks(Item.BY_BLOCK, item);
        var tab = ResourceKey.create(Registries.CREATIVE_MODE_TAB, Platform.minecraftId("functional_blocks"));
        CreativeModeTabEvents.modifyOutputEvent(tab).register(output -> output.accept(item));
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return canSurvive(defaultBlockState(), context.getLevel(), context.getClickedPos()) ? defaultBlockState() : null;
    }

    @Override
    protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        return level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), Direction.UP);
    }

    @Override
    protected BlockState updateShape(BlockState state, LevelReader level, ScheduledTickAccess ticks, BlockPos pos,
                                     Direction direction, BlockPos neighborPos, BlockState neighbor, RandomSource random) {
        return direction == Direction.DOWN && !canSurvive(state, level, pos) ? Blocks.AIR.defaultBlockState()
            : super.updateShape(state, level, ticks, pos, direction, neighborPos, neighbor, random);
    }

    @Override
    protected InteractionResult useItemOn(ItemStack held, BlockState state, Level level, BlockPos pos,
                                          Player player, InteractionHand hand, BlockHitResult hit) {
        if (hand != InteractionHand.MAIN_HAND || player.isSpectator() || player.isShiftKeyDown()) {
            return InteractionResult.PASS;
        }
        var cutting = held.is(KitchenItems.item("knife")) ? player.getOffhandItem() : held;
        String input = KitchenItems.ingredientId(cutting);
        String cut = input == null ? null : CUTS.get(input);
        if (level instanceof ServerLevel world && player instanceof ServerPlayer viewer && world.mayInteract(viewer, pos)) {
            if (cut != null) {
                cutting.consume(1, viewer);
                KitchenItems.give(world, pos, viewer, new ItemStack(KitchenItems.item(cut)));
                world.playSound(null, pos, SoundEvents.WOODEN_BUTTON_CLICK_ON, SoundSource.BLOCKS, 0.6F, 1.3F);
                viewer.sendOverlayMessage(Component.translatable("nina_mc_mod.kitchen.cut", KitchenItems.name(cut)));
            } else {
                viewer.sendOverlayMessage(Component.translatable("nina_mc_mod.kitchen.prep_tip"));
            }
        }
        return InteractionResult.SUCCESS;
    }
}
