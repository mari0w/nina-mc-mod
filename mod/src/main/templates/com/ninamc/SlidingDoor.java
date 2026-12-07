package com.ninamc;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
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

final class SlidingDoor extends HorizontalDirectionalBlock {
    ${slidingDoorCodecField}
    static final int STEPS = ${slidingDoorSteps};
    static final IntegerProperty PART = IntegerProperty.create("part", 0, 3);
    static final IntegerProperty TRAVEL = IntegerProperty.create("travel", 0, STEPS);
    private static final int SYNC = UPDATE_CLIENTS | UPDATE_KNOWN_SHAPE;
    private static final List<List<Map<Direction, VoxelShape>>> SHAPES = makeShapes();
    static final SlidingDoor BLOCK = create();

    private SlidingDoor(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(PART, 0)
            .setValue(TRAVEL, 0).setValue(BlockStateProperties.OPEN, false)
            .setValue(FurnitureAppearance.Kind.SLIDING_DOOR.style, 0)
            .setValue(FurnitureAppearance.COLOR, FurnitureAppearance.Palette.ORIGINAL));
    }

    private static SlidingDoor create() {
        var key = ResourceKey.create(Registries.BLOCK, Platform.id("sliding_door"));
        return Registry.register(BuiltInRegistries.BLOCK, key, new SlidingDoor(Properties.of().setId(key)
            .strength(1.6F).noOcclusion().sound(SoundType.WOOD).pushReaction(PushReaction.${christmasTreePushReaction})));
    }

    static void register() {
        var key = ResourceKey.create(Registries.ITEM, Platform.id("sliding_door"));
        var item = new BlockItem(BLOCK, new Item.Properties().setId(key).useBlockDescriptionPrefix());
        Registry.register(BuiltInRegistries.ITEM, key, item);
        item.registerBlocks(Item.BY_BLOCK, item);
        var tab = ResourceKey.create(Registries.CREATIVE_MODE_TAB, Platform.minecraftId("functional_blocks"));
        CreativeModeTabEvents.modifyOutputEvent(tab).register(output -> output.accept(item));
    }

    ${blockCodec}

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, PART, TRAVEL, BlockStateProperties.OPEN,
            FurnitureAppearance.Kind.SLIDING_DOOR.style, FurnitureAppearance.COLOR);
    }

    static BlockPos root(BlockPos pos, BlockState state) {
        int part = state.getValue(PART);
        return pos.below(part / 2).relative(state.getValue(FACING).getCounterClockWise(), part % 2);
    }

    private static BlockPos partPos(BlockPos root, BlockState base, int part) {
        return root.above(part / 2).relative(base.getValue(FACING).getClockWise(), part % 2);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        var base = defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
        var level = context.getLevel();
        var root = context.getClickedPos();
        for (int part = 0; part < 4; part++) {
            var pos = partPos(root, base, part);
            var state = base.setValue(PART, part);
            if (!level.isInWorldBounds(pos) || !level.getWorldBorder().isWithinBounds(pos) || !level.isLoaded(pos)
                || (part != 0 && !level.getBlockState(pos).isAir())
                || (context.getPlayer() != null && !level.mayInteract(context.getPlayer(), pos))
                || !canSurvive(state, level, pos) || !level.isUnobstructed(state, pos, CollisionContext.empty())) {
                return null;
            }
        }
        return base;
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
        if (level instanceof ServerLevel world) {
            writeAssembly(world, pos, state.setValue(PART, 0).setValue(TRAVEL, 0).setValue(BlockStateProperties.OPEN, false));
        }
    }

    @Override
    protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        if (state.getValue(PART) >= 2) {
            return true;
        }
        var floor = pos.below();
        return level.getBlockState(floor).isFaceSturdy(level, floor, Direction.UP, SupportType.CENTER);
    }

    @Override
    protected BlockState updateShape(BlockState state, LevelReader level, ScheduledTickAccess ticks, BlockPos pos,
                                     Direction direction, BlockPos neighbor, BlockState neighborState, RandomSource random) {
        return direction == Direction.DOWN && !canSurvive(state, level, pos) ? Blocks.AIR.defaultBlockState()
            : super.updateShape(state, level, ticks, pos, direction, neighbor, neighborState, random);
    }

    boolean canEdit(ServerLevel world, BlockPos root, BlockState base, ServerPlayer player) {
        if (!complete(world, root, base)) {
            return false;
        }
        for (int part = 0; part < 4; part++) {
            if (!world.mayInteract(player, partPos(root, base, part))) {
                return false;
            }
        }
        return true;
    }

    private boolean complete(ServerLevel world, BlockPos root, BlockState base) {
        if (!base.is(this) || base.getValue(PART) != 0) {
            return false;
        }
        for (int part = 1; part < 4; part++) {
            var pos = partPos(root, base, part);
            if (!world.isLoaded(pos) || world.getBlockState(pos) != base.setValue(PART, part)) {
                return false;
            }
        }
        return true;
    }

    void changeAppearance(ServerLevel world, BlockPos root, BlockState base, ServerPlayer player, int style,
                          FurnitureAppearance.Palette palette) {
        if (canEdit(world, root, base, player)) {
            writeAssembly(world, root, base.setValue(FurnitureAppearance.Kind.SLIDING_DOOR.style, style)
                .setValue(FurnitureAppearance.COLOR, palette));
        }
    }

    private static void writeAssembly(ServerLevel world, BlockPos root, BlockState base) {
        for (int part = 0; part < 4; part++) {
            world.setBlock(partPos(root, base, part), base.setValue(PART, part), SYNC);
        }
    }

    @Override
    protected InteractionResult useItemOn(ItemStack item, BlockState state, Level level, BlockPos pos,
                                          Player player, InteractionHand hand, BlockHitResult hit) {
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
            if (canEdit(world, root, base, viewer)) {
                var updated = base.cycle(BlockStateProperties.OPEN);
                writeAssembly(world, root, updated);
                world.scheduleTick(root, this, 1);
                world.playSound(null, root, updated.getValue(BlockStateProperties.OPEN)
                    ? SoundEvents.WOODEN_DOOR_OPEN : SoundEvents.WOODEN_DOOR_CLOSE, SoundSource.BLOCKS, .55F, .86F);
            }
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    protected void tick(BlockState state, ServerLevel world, BlockPos pos, RandomSource random) {
        if (state.getValue(PART) != 0) {
            return;
        }
        int travel = state.getValue(TRAVEL);
        int target = state.getValue(BlockStateProperties.OPEN) ? STEPS : 0;
        if (travel == target) {
            return;
        }
        if (!world.isLoaded(partPos(pos, state, 1))) {
            world.scheduleTick(pos, this, 10);
            return;
        }
        if (!complete(world, pos, state)) {
            return;
        }
        var next = state.setValue(TRAVEL, travel + Integer.signum(target - travel));
        for (int part = target == 0 ? 0 : 1; part < 4; part += 2) {
            if (!world.isUnobstructed(next.setValue(PART, part), partPos(pos, state, part), CollisionContext.empty())) {
                if (target == 0) {
                    writeAssembly(world, pos, state.setValue(BlockStateProperties.OPEN, true));
                }
                world.scheduleTick(pos, this, target == 0 ? 1 : 4);
                return;
            }
        }
        writeAssembly(world, pos, next);
        if (next.getValue(TRAVEL) != target) {
            world.scheduleTick(pos, this, 1);
        }
    }

    @Override
    protected void affectNeighborsAfterRemoval(BlockState state, ServerLevel world, BlockPos pos, boolean movedByPiston) {
        super.affectNeighborsAfterRemoval(state, world, pos, movedByPiston);
        if (world.getBlockState(pos).is(this)) {
            return;
        }
        var root = root(pos, state);
        for (int part = 0; part < 4; part++) {
            var otherPos = partPos(root, state, part);
            var other = world.getBlockState(otherPos);
            if (other.is(this) && other.getValue(PART) == part && other.getValue(FACING) == state.getValue(FACING)) {
                world.setBlock(otherPos, Blocks.AIR.defaultBlockState(), UPDATE_ALL | UPDATE_SUPPRESS_DROPS);
            }
        }
    }

    @Override
    protected ItemStack getCloneItemStack(LevelReader level, BlockPos pos, BlockState state, boolean includeData) {
        var stack = new ItemStack(this);
        stack.set(DataComponents.BLOCK_STATE, BlockItemStateProperties.EMPTY
            .with(FurnitureAppearance.Kind.SLIDING_DOOR.style, state).with(FurnitureAppearance.COLOR, state));
        return stack;
    }

    @Override
    protected BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    protected BlockState mirror(BlockState state, Mirror mirror) {
        return mirror == Mirror.NONE ? state
            : state.setValue(FACING, mirror.mirror(state.getValue(FACING))).setValue(PART, state.getValue(PART) ^ 1);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPES.get(state.getValue(TRAVEL)).get(state.getValue(PART)).get(state.getValue(FACING));
    }

    private static List<List<Map<Direction, VoxelShape>>> makeShapes() {
        var frames = new ArrayList<List<Map<Direction, VoxelShape>>>();
        for (int travel = 0; travel <= STEPS; travel++) {
            var parts = new ArrayList<Map<Direction, VoxelShape>>();
            double shift = 16.0 * travel / STEPS;
            for (int part = 0; part < 4; part++) {
                boolean right = part % 2 == 1;
                boolean top = part >= 2;
                var rail = top ? box(0, 15.2, 5.15, 16, 16, 10.65) : box(0, 0, 5.15, 16, .65, 10.65);
                var jamb = right ? box(15.3, 0, 5.15, 16, 16, 10.65) : box(0, 0, 5.15, .7, 16, 10.65);
                var shape = Shapes.or(rail, jamb);
                if (right) {
                    shape = Shapes.or(shape, box(0, 0, 8.2, 15.45, 16, 9.7));
                }
                double offset = right ? 16 : 0;
                double left = Math.max(0, .55 + shift - offset);
                double end = Math.min(16, 15.45 + shift - offset);
                if (end > left) {
                    shape = Shapes.or(shape, box(left, 0, 5.8, end, 16, 7.2));
                }
                parts.add(Shapes.rotateHorizontal(shape));
            }
            frames.add(List.copyOf(parts));
        }
        return List.copyOf(frames);
    }
}
