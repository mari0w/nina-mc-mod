package com.ninamc;

import java.util.Optional;
import java.util.OptionalDouble;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.attribute.BedRule;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.BlockItemStateProperties;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

final class FurnitureBed extends BedBlock {
    private static final FurnitureAppearance.Kind KIND = FurnitureAppearance.Kind.FURNITURE_BED;
    private static final int EXAM_STYLE = KIND.styles.indexOf("hospital_exam");
    private static final int SURGERY_STYLE = KIND.styles.indexOf("hospital_surgery");
    private static final BedRule EXAM_REST =
        new BedRule(BedRule.Rule.ALWAYS, BedRule.Rule.NEVER, false, false, Optional.empty());
    private static final BooleanProperty WING = BooleanProperty.create("wing");
    private static final int ASSEMBLY_UPDATE = UPDATE_CLIENTS | UPDATE_KNOWN_SHAPE;
    static final FurnitureBed BLOCK = create();

    private FurnitureBed(Properties properties) {
        super(DyeColor.WHITE, properties);
        registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH).setValue(WING, false)
            .setValue(KIND.style, 0).setValue(FurnitureAppearance.COLOR, FurnitureAppearance.Palette.ORIGINAL));
    }

    private static FurnitureBed create() {
        var key = ResourceKey.create(Registries.BLOCK, Platform.id("furniture_bed"));
        return Registry.register(BuiltInRegistries.BLOCK, key, new FurnitureBed(Properties.of().setId(key)
            .strength(0.2F).sound(SoundType.WOOD).noOcclusion().pushReaction(PushReaction.IMMOVEABLE)));
    }

    static void register() {
        var key = ResourceKey.create(Registries.ITEM, Platform.id("furniture_bed"));
        var item = new BlockItem(BLOCK, new Item.Properties().setId(key).useBlockDescriptionPrefix());
        Registry.register(BuiltInRegistries.ITEM, key, item);
        item.registerBlocks(Item.BY_BLOCK, item);
        var tab = ResourceKey.create(Registries.CREATIVE_MODE_TAB, Identifier.withDefaultNamespace("functional_blocks"));
        CreativeModeTabEvents.modifyOutputEvent(tab).register(output -> output.accept(item));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(WING, KIND.style, FurnitureAppearance.COLOR);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        var state = FurnitureAppearance.placementAppearance(defaultBlockState(), context)
            .setValue(FACING, context.getHorizontalDirection());
        var level = context.getLevel();
        var root = context.getClickedPos();
        for (var part : parts(state)) {
            if (part != Piece.FOOT && !available(level, part.at(root, state), part.state(state), context.getPlayer())) {
                return null;
            }
        }
        return state;
    }

    @Override
    public void setPlacedBy(Level level, BlockPos root, BlockState state, LivingEntity placer, ItemStack stack) {
        if (!level.isClientSide()) {
            var facing = placer == null ? state.getValue(FACING) : placer.getDirection();
            var base = defaultBlockState().setValue(FACING, facing).setValue(KIND.style, state.getValue(KIND.style))
                .setValue(FurnitureAppearance.COLOR, state.getValue(FurnitureAppearance.COLOR));
            write(level, root, base);
        }
    }

    @Override
    protected BlockState mirror(BlockState state, Mirror mirror) {
        var mirrored = super.mirror(state, mirror);
        return mirror != Mirror.NONE && wide(state) ? mirrored.cycle(WING) : mirrored;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return FurnitureBedModels.shape(state.getValue(KIND.style), state.getValue(PART), state.getValue(WING))
            .get(state.getValue(FACING));
    }

    @Override
    public OptionalDouble getSleepHeight(BlockState state, Level level, BlockPos pos) {
        return state.is(this) ? OptionalDouble.of(9.0 / 16.0) : OptionalDouble.empty();
    }

    @Override
    public BedRule getBedRule(Level level, BlockPos pos) {
        return isClinicalTable(level.getBlockState(pos)) ? EXAM_REST : super.getBedRule(level, pos);
    }

    static boolean isClinicalTable(BlockState state) {
        if (!state.is(BLOCK)) {
            return false;
        }
        int style = state.getValue(KIND.style);
        return style == EXAM_STYLE || style == SURGERY_STYLE;
    }

    @Override
    protected ItemStack getCloneItemStack(LevelReader level, BlockPos pos, BlockState state, boolean includeData) {
        var stack = new ItemStack(this);
        stack.set(DataComponents.BLOCK_STATE,
            BlockItemStateProperties.EMPTY.with(KIND.style, state).with(FurnitureAppearance.COLOR, state));
        return stack;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player,
                                               BlockHitResult hit) {
        if (!level.isClientSide() && !complete(level, root(pos, state))) {
            return InteractionResult.CONSUME;
        }
        return super.useWithoutItem(state, level, pos, player, hit);
    }

    @Override
    protected BlockState updateShape(BlockState state, LevelReader level, ScheduledTickAccess ticks, BlockPos pos,
                                    Direction direction, BlockPos other, BlockState neighbor, RandomSource random) {
        if (direction == getConnectedDirection(state) && !matches(neighbor, state.cycle(PART))) {
            return Blocks.AIR.defaultBlockState();
        }
        return super.updateShape(state, level, ticks, pos, direction, other, neighbor, random);
    }

    @Override
    protected void affectNeighborsAfterRemoval(BlockState state, ServerLevel level, BlockPos pos, boolean movedByPiston) {
        super.affectNeighborsAfterRemoval(state, level, pos, movedByPiston);
        if (level.getBlockState(pos).is(this)) {
            return;
        }
        var root = root(pos, state);
        for (var part : parts(state)) {
            var other = part.at(root, state);
            if (!other.equals(pos) && matches(level.getBlockState(other), part.state(state))) {
                level.setBlock(other, Blocks.AIR.defaultBlockState(), UPDATE_ALL | UPDATE_SUPPRESS_DROPS);
            }
        }
    }

    static BlockPos root(BlockPos pos, BlockState state) {
        var facing = state.getValue(FACING);
        if (state.getValue(PART) == BedPart.HEAD) {
            pos = pos.relative(facing.getOpposite());
        }
        if (state.getValue(WING)) {
            pos = pos.relative(facing.getCounterClockWise());
        }
        return pos;
    }

    static boolean complete(Level level, BlockPos root) {
        if (!level.isLoaded(root)) {
            return false;
        }
        var state = level.getBlockState(root);
        if (!state.is(BLOCK) || state.getValue(WING) || state.getValue(PART) != BedPart.FOOT) {
            return false;
        }
        for (var part : parts(state)) {
            var pos = part.at(root, state);
            if (!level.isLoaded(pos) || !matches(level.getBlockState(pos), part.state(state))) {
                return false;
            }
        }
        return true;
    }

    static void changeAppearance(ServerPlayer player, ServerLevel level, BlockPos root, int style,
                                 FurnitureAppearance.Palette color) {
        if (!complete(level, root)) {
            return;
        }
        var state = level.getBlockState(root);
        var updated = state.setValue(KIND.style, style).setValue(FurnitureAppearance.COLOR, color);
        for (var part : parts(state)) {
            var pos = part.at(root, state);
            if (!level.mayInteract(player, pos)) {
                return;
            }
            if (level.getBlockState(pos).getValue(OCCUPIED)) {
                player.sendOverlayMessage(Component.translatable("nina_mc_mod.furniture.furniture_bed.occupied"));
                return;
            }
        }
        if (!wide(state) && wide(updated)) {
            for (var part : Piece.WING_PARTS) {
                if (!available(level, part.at(root, updated), part.state(updated), player)) {
                    player.sendOverlayMessage(Component.translatable("nina_mc_mod.furniture.furniture_bed.blocked"));
                    return;
                }
            }
        }
        write(level, root, updated);
        if (wide(state) && !wide(updated)) {
            for (var part : Piece.WING_PARTS) {
                level.setBlock(part.at(root, state), Blocks.AIR.defaultBlockState(), ASSEMBLY_UPDATE);
            }
        }
    }

    private static void write(Level level, BlockPos root, BlockState state) {
        for (var part : parts(state)) {
            level.setBlock(part.at(root, state), part.state(state), ASSEMBLY_UPDATE);
        }
    }

    private static boolean available(Level level, BlockPos pos, BlockState state, Player player) {
        return level.isInWorldBounds(pos) && level.isLoaded(pos) && level.getWorldBorder().isWithinBounds(pos)
            && level.getBlockState(pos).isAir() && (player == null || level.mayInteract(player, pos))
            && level.isUnobstructed(state, pos, CollisionContext.empty());
    }

    private static boolean matches(BlockState actual, BlockState expected) {
        return actual.is(BLOCK) && actual.setValue(OCCUPIED, expected.getValue(OCCUPIED)) == expected;
    }

    private static boolean wide(BlockState state) {
        return FurnitureBedModels.isDouble(state.getValue(KIND.style));
    }

    private static Piece[] parts(BlockState state) {
        return wide(state) ? Piece.ALL : Piece.MAIN;
    }

    private enum Piece {
        FOOT(BedPart.FOOT, false),
        HEAD(BedPart.HEAD, false),
        WING_FOOT(BedPart.FOOT, true),
        WING_HEAD(BedPart.HEAD, true);

        private static final Piece[] ALL = values();
        private static final Piece[] MAIN = {FOOT, HEAD};
        private static final Piece[] WING_PARTS = {WING_FOOT, WING_HEAD};

        private final BedPart part;
        private final boolean wing;

        Piece(BedPart part, boolean wing) {
            this.part = part;
            this.wing = wing;
        }

        BlockPos at(BlockPos root, BlockState state) {
            var facing = state.getValue(FACING);
            var pos = wing ? root.relative(facing.getClockWise()) : root;
            return part == BedPart.HEAD ? pos.relative(facing) : pos;
        }

        BlockState state(BlockState base) {
            return base.setValue(PART, part).setValue(WING, wing);
        }
    }
}
