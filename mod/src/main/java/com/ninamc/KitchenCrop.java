package com.ninamc;

import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

final class KitchenCrop extends Block {
    static final IntegerProperty AGE = IntegerProperty.create("age", 0, 3);
    private final Item produce;
    private Item seed;

    private KitchenCrop(Properties props, String cropKey) {
        super(props);
        this.produce = KitchenItems.item(cropKey);
        registerDefaultState(stateDefinition.any().setValue(AGE, 0));
    }

    static void register() {
        var tab = ResourceKey.create(Registries.CREATIVE_MODE_TAB, Platform.minecraftId("natural_blocks"));
        for (String crop : KitchenItems.CROPS) {
            var key = ResourceKey.create(Registries.BLOCK, Platform.id("kitchen_" + crop + "_crop"));
            var block = Registry.register(BuiltInRegistries.BLOCK, key, new KitchenCrop(Properties.of()
                .setId(key).randomTicks().strength(0.1F).noOcclusion().noCollision().sound(SoundType.CROP)
                .pushReaction(PushReaction.POPPED), crop));
            var seedKey = ResourceKey.create(Registries.ITEM, Platform.id("kitchen_" + crop + "_seeds"));
            var seed = new BlockItem(block, new Item.Properties().setId(seedKey));
            Registry.register(BuiltInRegistries.ITEM, seedKey, seed);
            seed.registerBlocks(Item.BY_BLOCK, seed);
            block.seed = seed;
            CreativeModeTabEvents.modifyOutputEvent(tab).register(output -> output.accept(seed));
        }
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(AGE);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return canSurvive(defaultBlockState(), context.getLevel(), context.getClickedPos()) ? defaultBlockState() : null;
    }

    @Override
    protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        return level.getBlockState(pos.below()).is(Blocks.FARMLAND);
    }

    @Override
    protected BlockState updateShape(BlockState state, LevelReader level, ScheduledTickAccess ticks, BlockPos pos,
                                     Direction direction, BlockPos neighborPos, BlockState neighbor, RandomSource random) {
        return direction == Direction.DOWN && !canSurvive(state, level, pos) ? Blocks.AIR.defaultBlockState()
            : super.updateShape(state, level, ticks, pos, direction, neighborPos, neighbor, random);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return box(1, 0, 1, 15, 3 + state.getValue(AGE) * 3, 15);
    }

    @Override
    protected boolean isRandomlyTicking(BlockState state) {
        return state.getValue(AGE) < 3;
    }

    @Override
    protected void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (state.getValue(AGE) < 3 && random.nextInt(3) == 0) {
            level.setBlock(pos, state.cycle(AGE), UPDATE_CLIENTS);
        }
    }

    @Override
    protected InteractionResult useItemOn(ItemStack held, BlockState state, Level level, BlockPos pos,
                                          Player player, InteractionHand hand, BlockHitResult hit) {
        if (hand == InteractionHand.MAIN_HAND && held.is(Items.BONE_MEAL) && state.getValue(AGE) < 3
            && !player.isSpectator() && !player.isShiftKeyDown()) {
            if (level instanceof ServerLevel world && player instanceof ServerPlayer viewer
                && world.mayInteract(viewer, pos)) {
                world.setBlock(pos, state.cycle(AGE), UPDATE_CLIENTS);
                held.consume(1, viewer);
            }
            return InteractionResult.SUCCESS;
        }
        return InteractionResult.TRY_WITH_EMPTY_HAND;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player,
                                               BlockHitResult hit) {
        if (player.isSpectator() || player.isShiftKeyDown() || !player.getMainHandItem().isEmpty()
            || state.getValue(AGE) != 3) {
            return InteractionResult.PASS;
        }
        if (level instanceof ServerLevel world && player instanceof ServerPlayer viewer && world.mayInteract(viewer, pos)) {
            if (world.setBlock(pos, state.setValue(AGE, 0), UPDATE_CLIENTS)) {
                KitchenItems.give(world, pos, viewer, new ItemStack(produce, 2));
            }
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    protected ItemStack getCloneItemStack(LevelReader level, BlockPos pos, BlockState state, boolean includeData) {
        return new ItemStack(seed);
    }
}
