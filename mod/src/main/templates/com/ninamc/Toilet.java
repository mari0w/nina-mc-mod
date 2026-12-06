package com.ninamc;

import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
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
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

final class Toilet extends HorizontalDirectionalBlock {
    ${toiletCodecField}
    private static final VoxelShape BASE = box(3.1, 0, 3.1, 12.9, 3.5, 15.25);
    private static final VoxelShape BOWL = box(2.5, 3.5, 0.85, 13.5, 8.75, 11.9);
    private static final List<Map<Direction, VoxelShape>> SHAPES = List.of(
        Shapes.rotateHorizontal(Shapes.or(BASE, BOWL, box(2.75, 1.2, 10.75, 13.25, 14.4, 15.4))),
        Shapes.rotateHorizontal(Shapes.or(BASE, BOWL, box(3.2, 0, 10.35, 12.8, 13.1, 15.4))),
        Shapes.rotateHorizontal(Shapes.or(BASE, BOWL, box(3.2, 0, 10.35, 12.8, 9.6, 15.4)))
    );
    private static final double[] BUTTON_HEIGHTS = {14.0 / 16, 12.7 / 16, 9.2 / 16};
    private static final SoundEvent FLUSH = SoundEvent.createVariableRangeEvent(Platform.id("toilet.flush"));
    static final Toilet BLOCK = create();

    private Toilet(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH)
            .setValue(FurnitureAppearance.Kind.TOILET.style, 0)
            .setValue(FurnitureAppearance.COLOR, FurnitureAppearance.Palette.ORIGINAL));
    }

    private static Toilet create() {
        var key = ResourceKey.create(Registries.BLOCK, Platform.id("toilet"));
        var block = new Toilet(Properties.of().setId(key).strength(1.5F).noOcclusion().sound(SoundType.STONE));
        return Registry.register(BuiltInRegistries.BLOCK, key, block);
    }

    static void register() {
        var key = ResourceKey.create(Registries.ITEM, Platform.id("toilet"));
        var item = new BlockItem(BLOCK, new Item.Properties().setId(key).useBlockDescriptionPrefix());
        Registry.register(BuiltInRegistries.ITEM, key, item);
        item.registerBlocks(Item.BY_BLOCK, item);
        ToiletSeat.register();
        Registry.register(BuiltInRegistries.SOUND_EVENT, FLUSH.location(), FLUSH);
    }

    ${blockCodec}

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, FurnitureAppearance.Kind.TOILET.style, FurnitureAppearance.COLOR);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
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
    protected InteractionResult useItemOn(ItemStack item, BlockState state, Level level, BlockPos pos, Player player,
                                          InteractionHand hand, BlockHitResult hit) {
        return hand == InteractionHand.MAIN_HAND ? useWithoutItem(state, level, pos, player, hit) : InteractionResult.PASS;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (player.isSpectator() || player.isShiftKeyDown()) {
            return InteractionResult.PASS;
        }
        var facing = state.getValue(FACING);
        var local = hit.getLocation().subtract(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
        double forward = local.x * facing.getStepX() + local.z * facing.getStepZ();
        double side = local.x * facing.getStepZ() - local.z * facing.getStepX();
        double buttonHeight = BUTTON_HEIGHTS[state.getValue(FurnitureAppearance.Kind.TOILET.style)];
        boolean button = hit.getDirection() == Direction.UP && local.y >= buttonHeight
            && Math.abs(side) <= 1.50 / 16 && Math.abs(forward + 5.5 / 16) <= 1.45 / 16;
        boolean bowl = forward >= -0.17 && local.y >= 0.24;
        if (!button && !bowl) {
            return InteractionResult.PASS;
        }
        if (level instanceof ServerLevel world && player instanceof ServerPlayer viewer && world.mayInteract(viewer, pos)) {
            if (button) {
                if (!world.getBlockTicks().hasScheduledTick(pos, this)) {
                    world.playSound(null, pos, FLUSH, SoundSource.BLOCKS, 0.65F, 1.0F);
                    world.scheduleTick(pos, this, 36);
                }
            } else {
                ToiletSeat.sit(world, pos, facing, viewer);
            }
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPES.get(state.getValue(FurnitureAppearance.Kind.TOILET.style)).get(state.getValue(FACING));
    }
}
