package com.ninamc;

import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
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
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.SupportType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

final class Fan extends HorizontalDirectionalBlock {
    static final IntegerProperty STYLE = IntegerProperty.create("style", 0, 2);
    private static final VoxelShape CEILING_HUB = box(5, 10, 5, 11, 16, 11);
    private static final VoxelShape CEILING_OUTLINE = Shapes.or(CEILING_HUB, box(0.35, 9.95, 0.35, 15.65, 12.25, 15.65));
    private static final List<Map<Direction, VoxelShape>> FLOOR_SHAPES = List.of(
        Shapes.rotateHorizontal(Shapes.or(box(2.4, 0, 3, 13.6, 1.4, 13),
            box(7.3, 1.4, 7.3, 8.7, 7, 8.7), box(2, 5, 3.9, 14, 16, 9.5))),
        Shapes.rotateHorizontal(Shapes.or(box(2.3, 0, 3, 13.7, 1.2, 14),
            box(7.3, 1.2, 7.8, 8.7, 6, 9.3), box(2, 5.5, 3.6, 14, 15.8, 10))),
        Shapes.rotateHorizontal(box(1.4, 0, 3, 14.6, 14.1, 12.9)));

    static final Fan CEILING = create("ceiling_fan", true);
    static final Fan FLOOR = create("floor_fan", false);

    private final boolean ceiling;

    private Fan(Properties properties, boolean ceiling) {
        super(properties);
        this.ceiling = ceiling;
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH)
            .setValue(STYLE, 0).setValue(FurnitureAppearance.COLOR, FurnitureAppearance.Palette.ORIGINAL)
            .setValue(BlockStateProperties.POWERED, false));
    }

    private static Fan create(String id, boolean ceiling) {
        var key = ResourceKey.create(Registries.BLOCK, Platform.id(id));
        var properties = Properties.of().setId(key).strength(1.2F).noOcclusion().sound(SoundType.METAL)
            .pushReaction(PushReaction.${christmasTreePushReaction});
        return Registry.register(BuiltInRegistries.BLOCK, key, new Fan(properties, ceiling));
    }

    static void register() {
        var tab = ResourceKey.create(Registries.CREATIVE_MODE_TAB, Platform.minecraftId("functional_blocks"));
        for (var fan : List.of(CEILING, FLOOR)) {
            var key = ResourceKey.create(Registries.ITEM, BuiltInRegistries.BLOCK.getKey(fan));
            var item = new BlockItem(fan, new Item.Properties().setId(key).useBlockDescriptionPrefix());
            Registry.register(BuiltInRegistries.ITEM, key, item);
            item.registerBlocks(Item.BY_BLOCK, item);
            CreativeModeTabEvents.modifyOutputEvent(tab).register(output -> output.accept(item));
        }
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, STYLE, FurnitureAppearance.COLOR, BlockStateProperties.POWERED);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        var state = defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
        return canSurvive(state, context.getLevel(), context.getClickedPos()) ? state : null;
    }

    @Override
    protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        var direction = ceiling ? Direction.UP : Direction.DOWN;
        var support = pos.relative(direction);
        return level.getBlockState(support).isFaceSturdy(level, support, direction.getOpposite(), SupportType.CENTER);
    }

    @Override
    protected BlockState updateShape(BlockState state, LevelReader level, ScheduledTickAccess ticks, BlockPos pos,
                                     Direction direction, BlockPos neighbor, BlockState neighborState, RandomSource random) {
        return direction == (ceiling ? Direction.UP : Direction.DOWN) && !canSurvive(state, level, pos)
            ? Blocks.AIR.defaultBlockState() : state;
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
        return ceiling ? CEILING_OUTLINE : floorShape(state);
    }

    @Override
    protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return ceiling ? CEILING_HUB : floorShape(state);
    }

    private VoxelShape floorShape(BlockState state) {
        return FLOOR_SHAPES.get(state.getValue(STYLE)).get(state.getValue(FACING));
    }

    @Override
    protected InteractionResult useItemOn(ItemStack item, BlockState state, Level level, BlockPos pos,
                                          Player player, InteractionHand hand, BlockHitResult hit) {
        return hand == InteractionHand.MAIN_HAND ? useWithoutItem(state, level, pos, player, hit) : InteractionResult.PASS;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos,
                                               Player player, BlockHitResult hit) {
        if (player.isSpectator() || player.isShiftKeyDown()) {
            return InteractionResult.PASS;
        }
        if (level instanceof ServerLevel world && world.mayInteract(player, pos)) {
            var updated = state.cycle(BlockStateProperties.POWERED);
            world.setBlock(pos, updated, UPDATE_CLIENTS);
            world.playSound(null, pos, SoundEvents.LEVER_CLICK, SoundSource.BLOCKS,
                0.32F, updated.getValue(BlockStateProperties.POWERED) ? 1.0F : 0.8F);
        }
        return InteractionResult.SUCCESS;
    }
}
