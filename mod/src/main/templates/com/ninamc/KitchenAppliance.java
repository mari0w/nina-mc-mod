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
import net.minecraft.resources.${identifier};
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
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

class KitchenAppliance extends HorizontalDirectionalBlock {
    ${kitchenApplianceCodecField}
    static final IntegerProperty STYLE = IntegerProperty.create("style", 0, ${kitchenStyleCount} - 1);
    private static final BooleanProperty WING = BooleanProperty.create("wing");
    private static final int ASSEMBLY_UPDATE = UPDATE_CLIENTS | UPDATE_KNOWN_SHAPE;
    static final BooleanProperty LIT = BlockStateProperties.LIT;
    static final KitchenAppliance COOKTOP = create("cooktop", 7, false, List.of(${cooktopShapes}));
    static final KitchenAppliance RANGE_HOOD = create("range_hood", 9, true, List.of(${rangeHoodShapes}));
    private final List<List<Map<Direction, VoxelShape>>> shapes;

    private KitchenAppliance(Properties properties, List<List<Map<Direction, VoxelShape>>> shapes) {
        super(properties);
        this.shapes = shapes;
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(STYLE, 0)
            .setValue(FurnitureAppearance.COLOR, FurnitureAppearance.Palette.ORIGINAL).setValue(LIT, false).setValue(WING, false));
    }

    private static KitchenAppliance create(String id, int light, boolean mounted,
                                            List<List<Map<Direction, VoxelShape>>> shapes) {
        var key = ResourceKey.create(Registries.BLOCK, Platform.id(id));
        var properties = Properties.of().setId(key).strength(1.6F).noOcclusion().sound(SoundType.METAL)
            .pushReaction(PushReaction.${christmasTreePushReaction}).lightLevel(state -> state.getValue(LIT) ? light : 0);
        var block = mounted ? new RangeHood(properties, shapes)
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
        builder.add(FACING, STYLE, FurnitureAppearance.COLOR, LIT, WING);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        var state = placementState(context).setValue(FACING, context.getHorizontalDirection().getOpposite());
        return canPlaceAssembly(context, state) ? state : null;
    }

    final BlockState placementState(BlockPlaceContext context) {
        var appearance = context.getItemInHand().getOrDefault(DataComponents.BLOCK_STATE, BlockItemStateProperties.EMPTY);
        var style = appearance.get(STYLE);
        var color = appearance.get(FurnitureAppearance.COLOR);
        return defaultBlockState().setValue(STYLE, style == null ? 0 : style)
            .setValue(FurnitureAppearance.COLOR, color == null ? FurnitureAppearance.Palette.ORIGINAL : color);
    }

    final boolean canPlaceAssembly(BlockPlaceContext context, BlockState state) {
        var pos = context.getClickedPos();
        return canSurvive(state, context.getLevel(), pos)
            && (!wide(state) || available(context.getLevel(), wing(pos, state), state.setValue(WING, true), context.getPlayer()));
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state,
                            LivingEntity placer, ItemStack stack) {
        if (level instanceof ServerLevel && wide(state)) {
            level.setBlock(wing(pos, state), state.setValue(WING, true), ASSEMBLY_UPDATE);
        }
    }

    @Override
    protected BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    protected BlockState mirror(BlockState state, Mirror mirror) {
        var mirrored = state.setValue(FACING, mirror.mirror(state.getValue(FACING)));
        return mirror != Mirror.NONE && wide(state) ? mirrored.cycle(WING) : mirrored;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        var parts = shapes.get(state.getValue(STYLE));
        int part = state.getValue(WING) && parts.size() > 1 ? 1 : 0;
        return parts.get(part).get(state.getValue(FACING));
    }

    int width(int style) {
        return shapes.get(style).size();
    }

    private boolean wide(BlockState state) {
        return width(state.getValue(STYLE)) == 2;
    }

    static BlockPos root(BlockPos pos, BlockState state) {
        return state.getValue(WING) ? pos.relative(state.getValue(FACING).getCounterClockWise()) : pos;
    }

    private static BlockPos wing(BlockPos root, BlockState state) {
        return root.relative(state.getValue(FACING).getClockWise());
    }

    boolean complete(Level level, BlockPos root, BlockState base) {
        if (!base.is(this) || base.getValue(WING)) {
            return false;
        }
        if (!wide(base)) {
            return true;
        }
        var wing = wing(root, base);
        return level.isLoaded(wing) && level.getBlockState(wing) == base.setValue(WING, true);
    }

    private boolean available(Level level, BlockPos pos, BlockState state, Player player) {
        return level.isInWorldBounds(pos) && level.isLoaded(pos) && level.getWorldBorder().isWithinBounds(pos)
            && level.getBlockState(pos).isAir() && (player == null || level.mayInteract(player, pos))
            && canSurvive(state, level, pos) && level.isUnobstructed(state, pos, CollisionContext.empty());
    }

    private boolean canChange(ServerLevel level, BlockPos root, BlockState base, ServerPlayer player) {
        return complete(level, root, base) && level.mayInteract(player, root)
            && (!wide(base) || level.mayInteract(player, wing(root, base)));
    }

    void changeAppearance(ServerLevel level, BlockPos root, BlockState base, ServerPlayer player, int style,
                          FurnitureAppearance.Palette palette) {
        if (!canChange(level, root, base, player)) {
            return;
        }
        var updated = base.setValue(STYLE, style).setValue(FurnitureAppearance.COLOR, palette);
        if (!wide(base) && wide(updated)
            && !available(level, wing(root, updated), updated.setValue(WING, true), player)) {
            player.sendOverlayMessage(Component.translatable("nina_mc_mod.furniture.kitchen.blocked"));
            return;
        }
        writeAssembly(level, root, updated);
        if (wide(base) && !wide(updated)) {
            level.setBlock(wing(root, base), Blocks.AIR.defaultBlockState(), ASSEMBLY_UPDATE);
        }
    }

    private void writeAssembly(ServerLevel level, BlockPos root, BlockState state) {
        level.setBlock(root, state, ASSEMBLY_UPDATE);
        if (wide(state)) {
            level.setBlock(wing(root, state), state.setValue(WING, true), ASSEMBLY_UPDATE);
        }
    }

    @Override
    protected void affectNeighborsAfterRemoval(BlockState state, ServerLevel level, BlockPos pos, boolean movedByPiston) {
        super.affectNeighborsAfterRemoval(state, level, pos, movedByPiston);
        if (!wide(state) || level.getBlockState(pos).is(this)) {
            return;
        }
        var mate = state.getValue(WING) ? root(pos, state) : wing(pos, state);
        if (level.getBlockState(mate) == state.cycle(WING)) {
            level.setBlock(mate, Blocks.AIR.defaultBlockState(), UPDATE_ALL | UPDATE_SUPPRESS_DROPS);
        }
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
        if (level instanceof ServerLevel world && player instanceof ServerPlayer viewer) {
            var root = root(pos, state);
            var base = world.getBlockState(root);
            if (canChange(world, root, base, viewer)) {
                var updated = base.cycle(LIT);
                writeAssembly(world, root, updated);
                boolean lit = updated.getValue(LIT);
                var sound = this == COOKTOP && lit ? SoundEvents.FLINTANDSTEEL_USE : SoundEvents.LEVER_CLICK;
                world.playSound(null, pos, sound, SoundSource.BLOCKS, 0.32f, lit ? 1.05f : 0.85f);
            }
        }
        return InteractionResult.SUCCESS;
    }

    private static final class RangeHood extends KitchenAppliance {
        private static final BooleanProperty CEILING = BooleanProperty.create("ceiling");

        private RangeHood(Properties properties, List<List<Map<Direction, VoxelShape>>> shapes) {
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
            var state = placementState(context).setValue(FACING, context.getHorizontalDirection().getOpposite());
            var clicked = context.getClickedFace();
            if (clicked == Direction.DOWN) {
                state = state.setValue(CEILING, true);
            } else if (clicked.getAxis().isHorizontal()) {
                state = state.setValue(FACING, clicked);
            } else {
                return null;
            }
            return canPlaceAssembly(context, state) ? state : null;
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
