package com.ninamc;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Prediction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.BlockItemStateProperties;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

final class FlowerVase extends ShopFixture {
    private static final List<Item> FLOWERS = List.of(${vaseFlowers});
    static final IntegerProperty FLOWER = IntegerProperty.create("flower", 0, FLOWERS.size());
    private static final VoxelShape BLOOMS = box(4, 4.6, 4, 12, 12, 12);

    FlowerVase(Properties properties, Design design) {
        super(properties, design);
        registerDefaultState(defaultBlockState().setValue(FLOWER, 0));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(FLOWER);
    }

    @Override
    protected InteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                                          Player player, InteractionHand hand, BlockHitResult hit) {
        if (stack.isEmpty()) {
            return super.useItemOn(stack, state, level, pos, player, hand, hit);
        }
        int flower = FLOWERS.indexOf(stack.getItem()) + 1;
        if (flower == 0 || player.isSpectator() || player.isShiftKeyDown()) {
            return InteractionResult.PASS;
        }
        if (level instanceof ServerLevel world) {
            changeFlower(world, pos, state, player, flower, stack);
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player,
                                               BlockHitResult hit) {
        if (state.getValue(FLOWER) == 0 || player.isSpectator() || player.isShiftKeyDown()
            || !player.getMainHandItem().isEmpty() || FLOWERS.contains(player.getOffhandItem().getItem())) {
            return InteractionResult.PASS;
        }
        if (level instanceof ServerLevel world) {
            changeFlower(world, pos, state, player, 0, ItemStack.EMPTY);
        }
        return InteractionResult.SUCCESS;
    }

    private static void changeFlower(ServerLevel world, BlockPos pos, BlockState state, Player player, int flower,
                                     ItemStack held) {
        int previous = state.getValue(FLOWER);
        if (flower == previous || !world.mayInteract(player, pos)
            || !world.setBlockAndUpdate(pos, state.setValue(FLOWER, flower))) {
            return;
        }
        if (!held.isEmpty()) {
            held.consume(1, player);
        }
        if (previous != 0 && !player.getAbilities().instabuild) {
            player.getInventory().placeItemBackInInventory(new ItemStack(FLOWERS.get(previous - 1)), Prediction.SERVER_ONLY);
        }
        world.playSound(null, pos, SoundEvents.FLOWERING_AZALEA_PLACE, SoundSource.BLOCKS, 0.6F, 1.1F);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        var vase = super.getShape(state, level, pos, context);
        return state.getValue(FLOWER) == 0 ? vase : Shapes.or(vase, BLOOMS);
    }

    @Override
    protected ItemStack getCloneItemStack(LevelReader level, BlockPos pos, BlockState state, boolean includeData) {
        var stack = super.getCloneItemStack(level, pos, state, includeData);
        stack.update(DataComponents.BLOCK_STATE, BlockItemStateProperties.EMPTY, properties -> properties.with(FLOWER, state));
        return stack;
    }
}
