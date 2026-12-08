package com.ninamc;

import java.util.List;
import java.util.Map;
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
import net.minecraft.world.entity.LivingEntity;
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

class ModernLamp extends HorizontalDirectionalBlock {
    static final IntegerProperty STYLE = IntegerProperty.create("style", 0, ${modernLampMaxStyle});
    private static final IntegerProperty PART = IntegerProperty.create("part", 0, 2);
    private static final int UPDATE_PART = UPDATE_CLIENTS | UPDATE_KNOWN_SHAPE;

    ${modernLampDefinitions}

    private final Direction supportDirection;
    private final int light;
    private final List<List<Map<Direction, VoxelShape>>> shapes;

    private ModernLamp(Properties properties, boolean ceiling, int light, List<List<Map<Direction, VoxelShape>>> shapes) {
        super(properties);
        this.supportDirection = ceiling ? Direction.UP : Direction.DOWN;
        this.light = light;
        this.shapes = shapes;
        var state = stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(STYLE, 0)
            .setValue(FurnitureAppearance.COLOR, FurnitureAppearance.Palette.ORIGINAL).setValue(BlockStateProperties.LIT, true);
        registerDefaultState(state.trySetValue(PART, 0));
    }

    private static ModernLamp create(String id, boolean ceiling, int light, List<List<Map<Direction, VoxelShape>>> shapes) {
        var key = ResourceKey.create(Registries.BLOCK, Platform.id(id));
        var properties = Properties.of().setId(key).strength(0.55F).noOcclusion().sound(SoundType.METAL)
            .pushReaction(PushReaction.${christmasTreePushReaction})
            .lightLevel(state -> state.getValue(BlockStateProperties.LIT)
                && part(state) == styleParts(shapes, state).size() - 1 ? light : 0);
        var block = shapes.stream().anyMatch(style -> style.size() > 1)
            ? new TallLamp(properties, ceiling, light, shapes) : new ModernLamp(properties, ceiling, light, shapes);
        return Registry.register(BuiltInRegistries.BLOCK, key, block);
    }

    static void register() {
        for (var lamp : List.of(CEILING_LAMP, PENDANT_LAMP, FLOOR_LAMP, TABLE_LAMP)) {
            var id = BuiltInRegistries.BLOCK.getKey(lamp);
            var key = ResourceKey.create(Registries.ITEM, id);
            var item = new BlockItem(lamp, new Item.Properties().setId(key).useBlockDescriptionPrefix());
            Registry.register(BuiltInRegistries.ITEM, key, item);
            item.registerBlocks(Item.BY_BLOCK, item);
        }
        ${lampCreativeTab}
    }

    ${lampCodec}

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, STYLE, FurnitureAppearance.COLOR, BlockStateProperties.LIT);
    }

    private static int part(BlockState state) {
        return state.getValueOrElse(PART, 0);
    }

    private int partCount(BlockState state) {
        return styleParts(shapes, state).size();
    }

    private static List<Map<Direction, VoxelShape>> styleParts(List<List<Map<Direction, VoxelShape>>> shapes,
                                                               BlockState state) {
        return shapes.get(validStyle(state.getValue(STYLE), shapes.size()));
    }

    int styleIndex(int style) {
        return validStyle(style, shapes.size());
    }

    private static int validStyle(int style, int count) {
        return style < count ? style : 0;
    }

    private BlockPos partPos(BlockPos root, int index) {
        return root.relative(supportDirection.getOpposite(), index);
    }

    BlockPos root(BlockPos pos, BlockState state) {
        return pos.relative(supportDirection, part(state));
    }

    private boolean isPart(BlockState state, int index) {
        return state.is(this) && part(state) == index;
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        var state = FurnitureAppearance.placementAppearance(defaultBlockState(), context)
            .setValue(FACING, context.getHorizontalDirection().getOpposite());
        state = state.setValue(STYLE, styleIndex(state.getValue(STYLE)));
        return hasSpace(context.getLevel(), context.getClickedPos(), context.getPlayer(), state, 1) ? state : null;
    }

    private boolean hasSpace(Level level, BlockPos root, Player player, BlockState state, int firstPart) {
        for (int index = firstPart; index < partCount(state); index++) {
            var pos = partPos(root, index);
            if (!level.isInWorldBounds(pos) || !level.isLoaded(pos) || !level.getBlockState(pos).isAir()
                || player != null && !level.mayInteract(player, pos)
                || !level.isUnobstructed(state.setValue(PART, index), pos, CollisionContext.empty())) {
                return false;
            }
        }
        return true;
    }

    @Override
    public void setPlacedBy(Level level, BlockPos root, BlockState state, LivingEntity placer, ItemStack stack) {
        if (!(level instanceof ServerLevel)) {
            return;
        }
        // A block-state component from commands may contain a part index. The clicked cell is always the root.
        var base = state.trySetValue(PART, 0).setValue(STYLE, styleIndex(state.getValue(STYLE)));
        if (base != state) {
            level.setBlock(root, base, UPDATE_PART);
        }
        for (int index = 1; index < partCount(base); index++) {
            level.setBlock(partPos(root, index), base.setValue(PART, index), UPDATE_PART);
        }
    }

    @Override
    protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        var support = pos.relative(supportDirection);
        var neighbor = level.getBlockState(support);
        int index = part(state);
        return index == 0 ? neighbor.isFaceSturdy(level, support, supportDirection.getOpposite(), SupportType.CENTER)
            : isPart(neighbor, index - 1) && index < partCount(neighbor);
    }

    @Override
    protected BlockState updateShape(BlockState state, LevelReader level, ScheduledTickAccess ticks, BlockPos pos,
                                     Direction direction, BlockPos neighbor, BlockState neighborState, RandomSource random) {
        return direction == supportDirection && !canSurvive(state, level, pos)
            ? Blocks.AIR.defaultBlockState() : state;
    }

    @Override
    protected void affectNeighborsAfterRemoval(BlockState state, ServerLevel level, BlockPos pos, boolean movedByPiston) {
        super.affectNeighborsAfterRemoval(state, level, pos, movedByPiston);
        if (level.getBlockState(pos).is(this)) {
            return;
        }
        var root = root(pos, state);
        // The broken part handles the loot. Remove the other cells without running their removal callbacks.
        for (int index = 0; index < partCount(state); index++) {
            var other = partPos(root, index);
            if (isPart(level.getBlockState(other), index)) {
                level.setBlock(other, Blocks.AIR.defaultBlockState(), UPDATE_PART);
            }
        }
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        var parts = styleParts(shapes, state);
        int index = part(state);
        return index < parts.size() ? parts.get(index).get(state.getValue(FACING)) : Shapes.empty();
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
        if (level instanceof ServerLevel world && player instanceof ServerPlayer viewer) {
            var root = root(pos, state);
            var base = world.getBlockState(root);
            if (isPart(base, 0) && canUpdate(world, root, viewer, base)) {
                var updated = base.cycle(BlockStateProperties.LIT);
                updateParts(world, root, base, updated);
                world.playSound(null, pos, SoundEvents.LEVER_CLICK, SoundSource.BLOCKS,
                    0.35F, updated.getValue(BlockStateProperties.LIT) ? 1.0F : 0.8F);
            }
        }
        return InteractionResult.SUCCESS;
    }

    void changeAppearance(ServerLevel level, BlockPos root, ServerPlayer player, int style, FurnitureAppearance.Palette color) {
        var base = level.getBlockState(root);
        if (!isPart(base, 0) || !canUpdate(level, root, player, base)) {
            return;
        }
        var updated = base.setValue(STYLE, style).setValue(FurnitureAppearance.COLOR, color);
        if (!hasSpace(level, root, player, updated, partCount(base))) {
            player.sendSystemMessage(Component.translatable("nina_mc_mod.furniture.floor_lamp.needs_space"));
            return;
        }
        updateParts(level, root, base, updated);
    }

    private boolean canUpdate(ServerLevel level, BlockPos root, ServerPlayer player, BlockState base) {
        for (int index = 0; index < partCount(base); index++) {
            var pos = partPos(root, index);
            if (!level.mayInteract(player, pos) || !isPart(level.getBlockState(pos), index)) {
                return false;
            }
        }
        return true;
    }

    private void updateParts(ServerLevel level, BlockPos root, BlockState base, BlockState updated) {
        int newCount = partCount(updated);
        for (int index = newCount; index < partCount(base); index++) {
            level.setBlock(partPos(root, index), Blocks.AIR.defaultBlockState(), UPDATE_PART);
        }
        for (int index = 0; index < newCount; index++) {
            level.setBlock(partPos(root, index), updated.trySetValue(PART, index), UPDATE_PART);
        }
    }

    private static final class TallLamp extends ModernLamp {
        private TallLamp(Properties properties, boolean ceiling, int light, List<List<Map<Direction, VoxelShape>>> shapes) {
            super(properties, ceiling, light, shapes);
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            super.createBlockStateDefinition(builder);
            builder.add(PART);
        }
    }
}
