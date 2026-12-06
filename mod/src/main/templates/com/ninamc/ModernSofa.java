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
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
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
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

final class ModernSofa extends HorizontalDirectionalBlock {
    ${sofaCodecField}
    static final IntegerProperty SEATS = IntegerProperty.create("seats", 2, 3);
    private static final IntegerProperty PART = IntegerProperty.create("part", 0, 2);
    private static final double SEAT_HEIGHT = ${sofaSeatHeight} / 16.0;
    private static final double SEAT_FORWARD = 1.9 / 16.0;
    private static final int UPDATE_PART = UPDATE_CLIENTS | UPDATE_KNOWN_SHAPE;
    private static final List<List<Map<Direction, VoxelShape>>> SHAPES = List.of(${modernSofaShapes});
    static final ModernSofa BLOCK = create();

    private ModernSofa(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH)
            .setValue(SEATS, 2).setValue(PART, 0)
            .setValue(FurnitureAppearance.Kind.MODERN_SOFA.style, 0)
            .setValue(FurnitureAppearance.COLOR, FurnitureAppearance.Palette.ORIGINAL));
    }

    private static ModernSofa create() {
        var key = ResourceKey.create(Registries.BLOCK, Platform.id("modern_sofa"));
        return Registry.register(BuiltInRegistries.BLOCK, key, new ModernSofa(Properties.of().setId(key)
            .strength(1.0F).sound(SoundType.WOOL).noOcclusion().pushReaction(PushReaction.${christmasTreePushReaction})));
    }

    static void register() {
        var key = ResourceKey.create(Registries.ITEM, Platform.id("modern_sofa"));
        var item = new BlockItem(BLOCK, new Item.Properties().setId(key).useBlockDescriptionPrefix());
        Registry.register(BuiltInRegistries.ITEM, key, item);
        item.registerBlocks(Item.BY_BLOCK, item);
        var tab = ResourceKey.create(Registries.CREATIVE_MODE_TAB, Platform.minecraftId("functional_blocks"));
        CreativeModeTabEvents.modifyOutputEvent(tab).register(output -> output.accept(item));
    }

    ${blockCodec}

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, SEATS, PART, FurnitureAppearance.Kind.MODERN_SOFA.style, FurnitureAppearance.COLOR);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        var appearance = context.getItemInHand().getOrDefault(DataComponents.BLOCK_STATE, BlockItemStateProperties.EMPTY);
        var styleProperty = FurnitureAppearance.Kind.MODERN_SOFA.style;
        Integer style = appearance.get(styleProperty);
        Integer seats = appearance.get(SEATS);
        var color = appearance.get(FurnitureAppearance.COLOR);
        var base = defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite())
            .setValue(styleProperty, style == null ? 0 : style)
            .setValue(SEATS, seats == null ? 2 : seats)
            .setValue(FurnitureAppearance.COLOR, color == null ? FurnitureAppearance.Palette.ORIGINAL : color);
        var layout = new Layout(context.getClickedPos(), base);
        return canAddParts(context.getLevel(), layout, context.getPlayer(), 1) ? base : null;
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
        if (!(level instanceof ServerLevel)) {
            return;
        }
        var layout = new Layout(pos, state.setValue(PART, 0));
        // BlockItem applies the item component after the first cell is placed.
        var player = placer instanceof Player owner ? owner : null;
        if (!canAddParts(level, layout, player, 1)) {
            level.setBlock(pos, Blocks.AIR.defaultBlockState(), UPDATE_PART);
            return;
        }
        setParts(level, layout);
    }

    private static boolean canAddParts(Level level, Layout layout, Player player, int first) {
        for (int index = first; index < layout.seats(); index++) {
            var pos = layout.at(index);
            if (!level.isInWorldBounds(pos) || !level.isLoaded(pos) || !level.getWorldBorder().isWithinBounds(pos)
                || !level.getBlockState(pos).isAir() || player != null && !level.mayInteract(player, pos)
                || !hasFloor(level, pos)
                || !level.isUnobstructed(layout.state(index), pos, CollisionContext.empty())) {
                return false;
            }
        }
        return true;
    }

    @Override
    protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        return hasFloor(level, pos);
    }

    private static boolean hasFloor(LevelReader level, BlockPos pos) {
        var below = pos.below();
        return level.getBlockState(below).isFaceSturdy(level, below, Direction.UP, SupportType.CENTER);
    }

    @Override
    protected BlockState updateShape(BlockState state, LevelReader level, ScheduledTickAccess ticks, BlockPos pos,
                                     Direction direction, BlockPos neighbor, BlockState neighborState, RandomSource random) {
        return direction == Direction.DOWN && !hasFloor(level, pos) ? Blocks.AIR.defaultBlockState() : state;
    }

    private static Layout layoutAt(BlockPos pos, BlockState state) {
        var root = pos.relative(state.getValue(FACING).getCounterClockWise(), state.getValue(PART));
        return new Layout(root, state.setValue(PART, 0));
    }

    static Layout findLayout(ServerLevel level, BlockPos pos, BlockState state) {
        if (!hasSeat(state)) {
            return null;
        }
        var layout = layoutAt(pos, state);
        for (int index = 0; index < layout.seats(); index++) {
            var cell = layout.at(index);
            if (!level.isLoaded(cell) || level.getBlockState(cell) != layout.state(index)) {
                return null;
            }
        }
        return layout;
    }

    static boolean hasSeat(BlockState state) {
        return state.is(BLOCK) && state.getValue(PART) < state.getValue(SEATS);
    }

    static boolean canEdit(ServerPlayer player, ServerLevel level, Layout layout) {
        for (int index = 0; index < layout.seats(); index++) {
            if (!level.mayInteract(player, layout.at(index))) {
                return false;
            }
        }
        return true;
    }

    static void apply(ServerPlayer player, ServerLevel level, Layout current, int seats, int style,
                      FurnitureAppearance.Palette color) {
        if (!SEATS.getPossibleValues().contains(seats) || !canEdit(player, level, current)) {
            return;
        }
        var base = current.base().setValue(SEATS, seats).setValue(FurnitureAppearance.Kind.MODERN_SOFA.style, style)
            .setValue(FurnitureAppearance.COLOR, color);
        var updated = new Layout(current.root(), base);
        if (!canAddParts(level, updated, player, current.seats())) {
            player.sendSystemMessage(Component.translatable("nina_mc_mod.furniture.modern_sofa.blocked"));
            return;
        }
        for (int index = seats; index < current.seats(); index++) {
            if (DiningSeat.occupied(level, current.at(index))) {
                player.sendSystemMessage(Component.translatable("nina_mc_mod.furniture.modern_sofa.occupied"));
                return;
            }
        }
        setParts(level, updated);
        for (int index = seats; index < current.seats(); index++) {
            level.setBlock(current.at(index), Blocks.AIR.defaultBlockState(), UPDATE_PART);
        }
    }

    private static void setParts(Level level, Layout layout) {
        for (int index = 0; index < layout.seats(); index++) {
            level.setBlock(layout.at(index), layout.state(index), UPDATE_PART);
        }
    }

    @Override
    protected void affectNeighborsAfterRemoval(BlockState state, ServerLevel level, BlockPos pos, boolean movedByPiston) {
        super.affectNeighborsAfterRemoval(state, level, pos, movedByPiston);
        if (level.getBlockState(pos).is(this)) {
            return;
        }
        var layout = layoutAt(pos, state);
        for (int index = 0; index < layout.seats(); index++) {
            var cell = layout.at(index);
            if (level.getBlockState(cell) == layout.state(index)) {
                // The struck cell processes the loot. The other cells are removed without callbacks.
                level.setBlock(cell, Blocks.AIR.defaultBlockState(), UPDATE_PART);
            }
        }
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        int part = state.getValue(PART);
        int seats = state.getValue(SEATS);
        if (part >= seats) {
            return Shapes.empty();
        }
        int section = part == seats - 1 ? 2 : part;
        return SHAPES.get(state.getValue(FurnitureAppearance.Kind.MODERN_SOFA.style))
            .get(section).get(state.getValue(FACING));
    }

    @Override
    protected VoxelShape getBlockSupportShape(BlockState state, BlockGetter level, BlockPos pos) {
        return Shapes.empty();
    }

    @Override
    protected BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    protected BlockState mirror(BlockState state, Mirror mirror) {
        if (mirror == Mirror.NONE || !hasSeat(state)) {
            return state;
        }
        return state.setValue(FACING, mirror.mirror(state.getValue(FACING)))
            .setValue(PART, state.getValue(SEATS) - 1 - state.getValue(PART));
    }

    @Override
    protected InteractionResult useItemOn(ItemStack item, BlockState state, Level level, BlockPos pos, Player player,
                                          InteractionHand hand, BlockHitResult hit) {
        return hand == InteractionHand.MAIN_HAND ? useWithoutItem(state, level, pos, player, hit) : InteractionResult.PASS;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (player.isShiftKeyDown() || player.isSpectator()) {
            return InteractionResult.PASS;
        }
        if (level instanceof ServerLevel world && player instanceof ServerPlayer viewer && world.mayInteract(viewer, pos)
            && findLayout(world, pos, state) != null) {
            DiningSeat.sit(world, pos, state.getValue(FACING), viewer, SEAT_HEIGHT, SEAT_FORWARD);
        }
        return InteractionResult.SUCCESS;
    }

    record Layout(BlockPos root, BlockState base) {
        int seats() {
            return base.getValue(SEATS);
        }

        BlockPos at(int index) {
            return root.relative(base.getValue(FACING).getClockWise(), index);
        }

        BlockState state(int index) {
            return base.setValue(PART, index);
        }
    }
}
