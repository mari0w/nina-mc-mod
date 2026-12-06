package com.ninamc;

import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.${identifier};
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
import net.minecraft.world.item.component.BlockItemStateProperties;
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
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

class KitchenAppliance extends HorizontalDirectionalBlock {
    ${kitchenApplianceCodecField}
    static final IntegerProperty STYLE = IntegerProperty.create("style", 0, 2);
    static final BooleanProperty LIT = BlockStateProperties.LIT;
    static final KitchenAppliance COOKTOP = create("cooktop", 7, false, List.of(${cooktopShapes}));
    static final KitchenAppliance RANGE_HOOD = create("range_hood", 9, true, List.of(${rangeHoodShapes}));
    private final List<Map<Direction, VoxelShape>> shapes;

    private KitchenAppliance(Properties properties, List<Map<Direction, VoxelShape>> shapes) {
        super(properties);
        this.shapes = shapes;
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(STYLE, 0)
            .setValue(FurnitureAppearance.COLOR, FurnitureAppearance.Palette.ORIGINAL).setValue(LIT, false));
    }

    private static KitchenAppliance create(String id, int light, boolean mounted,
                                            List<Map<Direction, VoxelShape>> shapes) {
        var key = ResourceKey.create(Registries.BLOCK, Platform.id(id));
        var properties = Properties.of().setId(key).strength(1.6F).noOcclusion().sound(SoundType.METAL)
            .lightLevel(state -> state.getValue(LIT) ? light : 0);
        var block = mounted ? new RangeHood(properties.pushReaction(PushReaction.${christmasTreePushReaction}), shapes)
            : new KitchenAppliance(properties, shapes);
        return Registry.register(BuiltInRegistries.BLOCK, key, block);
    }

    static void register() {
        registerItem("cooktop", COOKTOP);
        registerItem("range_hood", RANGE_HOOD);
    }

    private static void registerItem(String id, Block block) {
        var key = ResourceKey.create(Registries.ITEM, Platform.id(id));
        var item = new BlockItem(block, new Item.Properties().setId(key).useBlockDescriptionPrefix());
        Registry.register(BuiltInRegistries.ITEM, key, item);
        item.registerBlocks(Item.BY_BLOCK, item);
        var tab = ResourceKey.create(Registries.CREATIVE_MODE_TAB, ${identifier}.withDefaultNamespace("functional_blocks"));
        CreativeModeTabEvents.modifyOutputEvent(tab).register(output -> output.accept(item));
    }

    ${kitchenApplianceCodec}

    private static Map<Direction, VoxelShape> oriented(VoxelShape first, VoxelShape... rest) {
        return Shapes.rotateHorizontal(Shapes.or(first, rest));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, STYLE, FurnitureAppearance.COLOR, LIT);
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
        return state.setValue(FACING, mirror.mirror(state.getValue(FACING)));
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return shapes.get(state.getValue(STYLE)).get(state.getValue(FACING));
    }

    @Override
    protected ItemStack getCloneItemStack(LevelReader level, BlockPos pos, BlockState state, boolean includeData) {
        var stack = new ItemStack(this);
        stack.set(DataComponents.BLOCK_STATE,
            BlockItemStateProperties.EMPTY.with(STYLE, state).with(FurnitureAppearance.COLOR, state));
        return stack;
    }

    @Override
    protected InteractionResult useItemOn(ItemStack held, BlockState state, Level level, BlockPos pos,
                                          Player player, InteractionHand hand, BlockHitResult hit) {
        return hand == InteractionHand.MAIN_HAND ? useWithoutItem(state, level, pos, player, hit) : InteractionResult.PASS;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player,
                                               BlockHitResult hit) {
        if (player.isSpectator() || player.isShiftKeyDown()) {
            return InteractionResult.PASS;
        }
        if (level instanceof ServerLevel world && player instanceof ServerPlayer viewer && world.mayInteract(viewer, pos)) {
            var updated = state.cycle(LIT);
            if (world.setBlock(pos, updated, UPDATE_ALL)) {
                boolean lit = updated.getValue(LIT);
                var sound = this == COOKTOP && lit ? SoundEvents.FLINTANDSTEEL_USE : SoundEvents.LEVER_CLICK;
                world.playSound(null, pos, sound, SoundSource.BLOCKS, 0.32f, lit ? 1.05f : 0.85f);
            }
        }
        return InteractionResult.SUCCESS;
    }

    private static final class RangeHood extends KitchenAppliance {
        private static final BooleanProperty CEILING = BooleanProperty.create("ceiling");

        private RangeHood(Properties properties, List<Map<Direction, VoxelShape>> shapes) {
            super(properties, shapes);
            registerDefaultState(defaultBlockState().setValue(CEILING, false));
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            super.createBlockStateDefinition(builder);
            builder.add(CEILING);
        }

        @Override
        public BlockState getStateForPlacement(BlockPlaceContext context) {
            var state = super.getStateForPlacement(context);
            var clicked = context.getClickedFace();
            if (clicked == Direction.DOWN) {
                state = state.setValue(CEILING, true);
            } else if (clicked.getAxis().isHorizontal()) {
                state = state.setValue(FACING, clicked);
            } else {
                return null;
            }
            return canSurvive(state, context.getLevel(), context.getClickedPos()) ? state : null;
        }

        private static Direction supportDirection(BlockState state) {
            return state.getValue(CEILING) ? Direction.UP : state.getValue(FACING).getOpposite();
        }

        @Override
        protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
            var direction = supportDirection(state);
            var support = pos.relative(direction);
            return level.getBlockState(support).isFaceSturdy(level, support, direction.getOpposite(), SupportType.CENTER);
        }

        @Override
        protected BlockState updateShape(BlockState state, LevelReader level, ScheduledTickAccess ticks, BlockPos pos,
                                         Direction direction, BlockPos neighbor, BlockState neighborState,
                                         RandomSource random) {
            return direction == supportDirection(state) && !canSurvive(state, level, pos) ? Blocks.AIR.defaultBlockState()
                : super.updateShape(state, level, ticks, pos, direction, neighbor, neighborState, random);
        }
    }
}
