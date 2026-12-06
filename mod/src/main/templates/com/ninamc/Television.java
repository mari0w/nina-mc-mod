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
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

final class Television extends HorizontalDirectionalBlock {
    ${televisionCodecField}

    private static final String ID = "television";
    private static final FurnitureAppearance.Kind KIND = FurnitureAppearance.Kind.TELEVISION;
    private static final IntegerProperty PART = IntegerProperty.create("part", 0, 2);
    private static final int COMPACT_WALL = KIND.styles.indexOf("compact_wall");
    private static final int ASSEMBLY_UPDATE = UPDATE_CLIENTS | UPDATE_KNOWN_SHAPE;
    private static final List<Design> DESIGNS = List.of(
        ${televisionShapes}
    );
    private static final ResourceKey<Block> KEY = ResourceKey.create(Registries.BLOCK, Platform.id(ID));
    static final Television BLOCK = Registry.register(BuiltInRegistries.BLOCK, KEY, new Television(
        Properties.of().setId(KEY).strength(1.2F).noOcclusion().sound(SoundType.METAL)
            .pushReaction(PushReaction.${christmasTreePushReaction})
            .lightLevel(state -> state.getValue(BlockStateProperties.LIT) ? 7 : 0)
    ));

    private Television(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(KIND.style, 0)
            .setValue(FurnitureAppearance.COLOR, FurnitureAppearance.Palette.ORIGINAL)
            .setValue(PART, 0).setValue(BlockStateProperties.LIT, false));
    }

    static void register() {
        var key = ResourceKey.create(Registries.ITEM, Platform.id(ID));
        var item = new BlockItem(BLOCK, new Item.Properties().setId(key).useBlockDescriptionPrefix());
        Registry.register(BuiltInRegistries.ITEM, key, item);
        item.registerBlocks(Item.BY_BLOCK, item);
        var tab = ResourceKey.create(Registries.CREATIVE_MODE_TAB, Platform.minecraftId("functional_blocks"));
        CreativeModeTabEvents.modifyOutputEvent(tab).register(output -> output.accept(item));
    }

    ${blockCodec}

    private record Design(boolean wallMounted, List<Map<Direction, VoxelShape>> parts) {
        int width() {
            return parts.size();
        }
    }

    private static Map<Direction, VoxelShape> oriented(VoxelShape first, VoxelShape... rest) {
        return Shapes.rotateHorizontal(Shapes.or(first, rest));
    }

    private static Design design(BlockState state) {
        return DESIGNS.get(state.getValue(KIND.style));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, KIND.style, FurnitureAppearance.COLOR, PART, BlockStateProperties.LIT);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        var appearance = context.getItemInHand().getOrDefault(DataComponents.BLOCK_STATE, BlockItemStateProperties.EMPTY);
        var style = appearance.get(KIND.style);
        var color = appearance.get(FurnitureAppearance.COLOR);
        var face = context.getClickedFace();
        var level = context.getLevel();
        var pos = context.getClickedPos();
        // Clicking a wall with an unconfigured item places the small wall-mounted model.
        int selected = style != null ? style : face.getAxis().isHorizontal() ? COMPACT_WALL : 0;
        var state = defaultBlockState().setValue(KIND.style, selected)
            .setValue(FurnitureAppearance.COLOR, color == null ? FurnitureAppearance.Palette.ORIGINAL : color);
        var facing = design(state).wallMounted && face.getAxis().isHorizontal()
            ? face : context.getHorizontalDirection().getOpposite();
        state = state.setValue(FACING, facing);
        if (style == null && selected == COMPACT_WALL && !canSurvive(state, level, pos)) {
            state = state.setValue(KIND.style, 0).setValue(FACING, context.getHorizontalDirection().getOpposite());
        }
        return canFit(level, pos, 1, state, context.getPlayer()) ? state : null;
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
        if (level instanceof ServerLevel world) {
            for (int part = 1; part < design(state).width(); part++) {
                world.setBlock(position(pos, state, part), state.setValue(PART, part), ASSEMBLY_UPDATE);
            }
        }
    }

    @Override
    protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        var direction = supportDirection(state);
        var support = pos.relative(direction);
        return level.getBlockState(support).isFaceSturdy(level, support, direction.getOpposite(), SupportType.CENTER);
    }

    private static Direction supportDirection(BlockState state) {
        return design(state).wallMounted ? state.getValue(FACING).getOpposite() : Direction.DOWN;
    }

    @Override
    protected BlockState updateShape(BlockState state, LevelReader level, ScheduledTickAccess ticks, BlockPos pos,
                                     Direction direction, BlockPos neighbor, BlockState neighborState, RandomSource random) {
        return direction == supportDirection(state) && !canSurvive(state, level, pos) ? Blocks.AIR.defaultBlockState()
            : super.updateShape(state, level, ticks, pos, direction, neighbor, neighborState, random);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        var parts = design(state).parts;
        int part = state.getValue(PART);
        return part < parts.size() ? parts.get(part).get(state.getValue(FACING)) : Shapes.empty();
    }

    @Override
    protected BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    protected BlockState mirror(BlockState state, Mirror mirror) {
        return mirror == Mirror.NONE ? state : state.setValue(FACING, mirror.mirror(state.getValue(FACING)))
            .setValue(PART, Math.max(0, design(state).width() - 1 - state.getValue(PART)));
    }

    static BlockPos root(BlockPos pos, BlockState state) {
        return position(pos, state, -state.getValue(PART));
    }

    private static BlockPos position(BlockPos root, BlockState state, int part) {
        return root.relative(state.getValue(FACING).getClockWise(), part);
    }

    static boolean canEdit(ServerLevel level, BlockPos root, BlockState base, ServerPlayer player) {
        if (!base.is(BLOCK) || base.getValue(PART) != 0) {
            return false;
        }
        for (int part = 0; part < design(base).width(); part++) {
            var pos = position(root, base, part);
            if (!level.isLoaded(pos) || !level.mayInteract(player, pos)
                || level.getBlockState(pos) != base.setValue(PART, part)) {
                return false;
            }
        }
        return true;
    }

    private boolean canFit(Level level, BlockPos root, int existingParts, BlockState state, Player player) {
        for (int part = 0; part < design(state).width(); part++) {
            var pos = position(root, state, part);
            var segment = state.setValue(PART, part);
            if (!level.isInWorldBounds(pos) || !level.isLoaded(pos) || !level.getWorldBorder().isWithinBounds(pos)
                || (player != null && !level.mayInteract(player, pos))
                || (part >= existingParts && !level.getBlockState(pos).isAir())
                || !canSurvive(segment, level, pos) || !level.isUnobstructed(segment, pos, CollisionContext.empty())) {
                return false;
            }
        }
        return true;
    }

    static void changeAppearance(ServerLevel level, BlockPos root, BlockState base, ServerPlayer player, int style,
                                 FurnitureAppearance.Palette palette) {
        if (!canEdit(level, root, base, player)) {
            return;
        }
        var updated = base.setValue(KIND.style, style).setValue(FurnitureAppearance.COLOR, palette);
        int previousWidth = design(base).width();
        if (style != base.getValue(KIND.style) && !BLOCK.canFit(level, root, previousWidth, updated, player)) {
            player.sendOverlayMessage(Component.translatable("nina_mc_mod.furniture.television.blocked"));
            return;
        }
        writeAssembly(level, root, updated);
        for (int part = design(updated).width(); part < previousWidth; part++) {
            level.setBlock(position(root, base, part), Blocks.AIR.defaultBlockState(), ASSEMBLY_UPDATE);
        }
    }

    private static void writeAssembly(ServerLevel level, BlockPos root, BlockState state) {
        for (int part = 0; part < design(state).width(); part++) {
            level.setBlock(position(root, state, part), state.setValue(PART, part), ASSEMBLY_UPDATE);
        }
    }

    @Override
    protected void affectNeighborsAfterRemoval(BlockState state, ServerLevel level, BlockPos pos, boolean movedByPiston) {
        super.affectNeighborsAfterRemoval(state, level, pos, movedByPiston);
        if (level.getBlockState(pos).is(this)) {
            return;
        }
        var basePos = root(pos, state);
        var base = state.setValue(PART, 0);
        int removed = state.getValue(PART);
        // The root can already be gone when a player broke it. A removed extension may
        // also belong to an old style after a resize, so only remove its matching assembly.
        if (removed != 0 && level.getBlockState(basePos) != base) {
            return;
        }
        for (int part = 0; part < design(state).width(); part++) {
            var segment = position(basePos, state, part);
            if (part != removed && level.getBlockState(segment) == base.setValue(PART, part)) {
                level.setBlock(segment, Blocks.AIR.defaultBlockState(), UPDATE_ALL | UPDATE_SUPPRESS_DROPS);
            }
        }
    }

    @Override
    protected ItemStack getCloneItemStack(LevelReader level, BlockPos pos, BlockState state, boolean includeData) {
        var stack = new ItemStack(this);
        stack.set(DataComponents.BLOCK_STATE, BlockItemStateProperties.EMPTY.with(KIND.style, state)
            .with(FurnitureAppearance.COLOR, state));
        return stack;
    }

    @Override
    protected InteractionResult useItemOn(ItemStack held, BlockState state, Level level, BlockPos pos,
                                          Player player, InteractionHand hand, BlockHitResult hit) {
        if (hand != InteractionHand.MAIN_HAND) {
            return InteractionResult.PASS;
        }
        return held.isEmpty() ? InteractionResult.TRY_WITH_EMPTY_HAND : useWithoutItem(state, level, pos, player, hit);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player,
                                               BlockHitResult hit) {
        if (player.isSpectator() || player.isShiftKeyDown()) {
            return InteractionResult.PASS;
        }
        if (level instanceof ServerLevel world && player instanceof ServerPlayer viewer) {
            var root = root(pos, state);
            var base = world.getBlockState(root);
            if (canEdit(world, root, base, viewer)) {
                var updated = base.cycle(BlockStateProperties.LIT);
                writeAssembly(world, root, updated);
                boolean lit = updated.getValue(BlockStateProperties.LIT);
                world.playSound(null, pos, SoundEvents.LEVER_CLICK, SoundSource.BLOCKS, 0.3F, lit ? 1.12F : 0.83F);
            }
        }
        return InteractionResult.SUCCESS;
    }
}
