package com.ninamc;

import java.util.List;
import java.util.Locale;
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
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

final class DiningTable extends HorizontalDirectionalBlock {
    ${diningTableCodecField}
    private static final int DEFAULT_LENGTH = ${diningTableDefaultLength};
    private static final int DEFAULT_WIDTH = ${diningTableDefaultWidth};
    static final int MAX_LENGTH = 8;
    static final int MAX_WIDTH = 4;
    private static final EnumProperty<Edge> LENGTH_EDGE = EnumProperty.create("length_edge", Edge.class);
    private static final EnumProperty<Edge> WIDTH_EDGE = EnumProperty.create("width_edge", Edge.class);
    private static final int EDGE_TYPE_COUNT = Edge.values().length;
    private static final List<List<Map<Direction, VoxelShape>>> SHAPES = List.of(${diningTableShapes});
    static final DiningTable BLOCK = create();

    private DiningTable(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH)
            .setValue(LENGTH_EDGE, Edge.START).setValue(WIDTH_EDGE, Edge.START)
            .setValue(FurnitureAppearance.Kind.DINING_TABLE.style, 0)
            .setValue(FurnitureAppearance.COLOR, FurnitureAppearance.Palette.ORIGINAL));
    }

    private static DiningTable create() {
        var key = ResourceKey.create(Registries.BLOCK, Platform.id("dining_table"));
        return Registry.register(BuiltInRegistries.BLOCK, key, new DiningTable(Properties.of().setId(key)
            .strength(1.5F).noOcclusion().sound(SoundType.WOOD).pushReaction(PushReaction.${christmasTreePushReaction})));
    }

    static void register() {
        var key = ResourceKey.create(Registries.ITEM, Platform.id("dining_table"));
        var item = new BlockItem(BLOCK, new Item.Properties().setId(key).useBlockDescriptionPrefix());
        Registry.register(BuiltInRegistries.ITEM, key, item);
        item.registerBlocks(Item.BY_BLOCK, item);
    }

    ${blockCodec}

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, LENGTH_EDGE, WIDTH_EDGE, FurnitureAppearance.Kind.DINING_TABLE.style, FurnitureAppearance.COLOR);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        var appearance = FurnitureAppearance.placementAppearance(defaultBlockState(), context);
        var layout = placementLayout(context.getClickedPos(), context.getHorizontalDirection(), appearance);
        var level = context.getLevel();
        for (int across = 0; across < layout.length; across++) {
            for (int back = 0; back < layout.width; back++) {
                if ((across != 0 || back != 0) && !canAdd(level, layout.at(across, back), context.getPlayer())) {
                    return null;
                }
            }
        }
        return layout.state(appearance, 0, 0);
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
        if (level instanceof ServerLevel) {
            var layout = placementLayout(pos, state.getValue(FACING), state);
            setParts(level, layout, state);
        }
    }

    private static Layout placementLayout(BlockPos pos, Direction facing, BlockState state) {
        var kind = FurnitureAppearance.Kind.DINING_TABLE;
        if (kind.styles.get(state.getValue(kind.style)).equals("bistro_round")) {
            return new Layout(pos, facing, 1, 1);
        }
        return new Layout(pos, facing, DEFAULT_LENGTH, DEFAULT_WIDTH);
    }

    private static boolean canAdd(Level level, BlockPos pos, Player player) {
        return level.isInWorldBounds(pos) && level.isLoaded(pos) && level.getWorldBorder().isWithinBounds(pos)
            && (player == null || level.mayInteract(player, pos)) && level.getBlockState(pos).isAir()
            && level.isUnobstructed(null, Shapes.block().move(pos.getX(), pos.getY(), pos.getZ()));
    }

    static boolean validDimensions(int length, int width) {
        return length >= 1 && length <= MAX_LENGTH && width >= 1 && width <= MAX_WIDTH;
    }

    static Layout findLayout(ServerLevel level, BlockPos hit, BlockState original) {
        if (!original.is(BLOCK)) {
            return null;
        }
        Direction facing = original.getValue(FACING);
        var left = facing.getCounterClockWise();
        var root = edge(level, hit, hit, original, left, LENGTH_EDGE, MAX_LENGTH);
        if (root != null) {
            root = edge(level, root, hit, original, facing, WIDTH_EDGE, MAX_WIDTH);
        }
        if (root == null) {
            return null;
        }
        var right = facing.getClockWise();
        var rear = facing.getOpposite();
        var end = edge(level, root, hit, original, right, LENGTH_EDGE, MAX_LENGTH);
        var far = edge(level, root, hit, original, rear, WIDTH_EDGE, MAX_WIDTH);
        return end == null || far == null ? null
            : new Layout(root, facing, root.distManhattan(end) + 1, root.distManhattan(far) + 1);
    }

    private static BlockPos edge(ServerLevel level, BlockPos from, BlockPos hit, BlockState original,
                                 Direction direction, EnumProperty<Edge> axis, int limit) {
        var facing = original.getValue(FACING);
        boolean towardStart = direction == facing || direction == facing.getCounterClockWise();
        for (int index = 0; index < limit; index++) {
            var pos = from.relative(direction, index);
            // The hit cell may already be air when Minecraft calls the removal hook.
            var state = pos.equals(hit) ? original : level.getBlockState(pos);
            if (!state.is(BLOCK) || state.getValue(FACING) != facing) {
                return null;
            }
            var edge = state.getValue(axis);
            if (index > 0 && (edge == Edge.SINGLE || edge == (towardStart ? Edge.END : Edge.START))) {
                return null;
            }
            if (edge == Edge.SINGLE || edge == (towardStart ? Edge.START : Edge.END)) {
                return pos;
            }
        }
        return null;
    }

    static boolean canEdit(ServerPlayer player, ServerLevel level, Layout layout) {
        for (int across = 0; across < layout.length; across++) {
            for (int back = 0; back < layout.width; back++) {
                var pos = layout.at(across, back);
                if (!level.isLoaded(pos) || !level.mayInteract(player, pos)
                    || !layout.matches(level.getBlockState(pos), across, back)) {
                    return false;
                }
            }
        }
        return true;
    }

    static void apply(ServerPlayer player, ServerLevel level, Layout old, int length, int width, int style,
                      FurnitureAppearance.Palette color) {
        if (!validDimensions(length, width) || !canEdit(player, level, old)) {
            return;
        }
        var updatedLayout = new Layout(old.root, old.facing, length, width);
        for (int across = 0; across < length; across++) {
            for (int back = 0; back < width; back++) {
                if ((across >= old.length || back >= old.width) && !canAdd(level, updatedLayout.at(across, back), player)) {
                    player.sendSystemMessage(Component.translatable("nina_mc_mod.furniture.dining_table.blocked"));
                    return;
                }
            }
        }
        var state = level.getBlockState(old.root).setValue(FurnitureAppearance.Kind.DINING_TABLE.style, style)
            .setValue(FurnitureAppearance.COLOR, color);
        setParts(level, updatedLayout, state);
        for (int across = 0; across < old.length; across++) {
            for (int back = 0; back < old.width; back++) {
                if (across >= length || back >= width) {
                    clearPart(level, old.at(across, back));
                }
            }
        }
    }

    private static void setParts(Level level, Layout layout, BlockState state) {
        for (int across = 0; across < layout.length; across++) {
            for (int back = 0; back < layout.width; back++) {
                level.setBlock(layout.at(across, back), layout.state(state, across, back), UPDATE_ALL);
            }
        }
    }

    private static void clearPart(ServerLevel level, BlockPos pos) {
        // Notify tabletop decorations without recursively dismantling the rest of this table.
        level.setBlock(pos, Blocks.AIR.defaultBlockState(), UPDATE_ALL | UPDATE_SKIP_BLOCK_ENTITY_SIDEEFFECTS);
    }

    @Override
    protected void affectNeighborsAfterRemoval(BlockState state, ServerLevel level, BlockPos pos, boolean movedByPiston) {
        super.affectNeighborsAfterRemoval(state, level, pos, movedByPiston);
        if (level.getBlockState(pos).is(this)) {
            return;
        }
        var layout = findLayout(level, pos, state);
        if (layout == null) {
            return;
        }
        for (int across = 0; across < layout.length; across++) {
            for (int back = 0; back < layout.width; back++) {
                var other = layout.at(across, back);
                if (!other.equals(pos) && layout.matches(level.getBlockState(other), across, back)) {
                    clearPart(level, other);
                }
            }
        }
    }

    @Override
    protected BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    protected BlockState mirror(BlockState state, Mirror mirror) {
        return mirror == Mirror.NONE ? state : state.setValue(FACING, mirror.mirror(state.getValue(FACING)))
            .setValue(LENGTH_EDGE, state.getValue(LENGTH_EDGE).mirrored());
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPES.get(state.getValue(FurnitureAppearance.Kind.DINING_TABLE.style))
            .get(state.getValue(LENGTH_EDGE).ordinal() * EDGE_TYPE_COUNT + state.getValue(WIDTH_EDGE).ordinal())
            .get(state.getValue(FACING));
    }

    record Layout(BlockPos root, Direction facing, int length, int width) {
        BlockPos at(int across, int back) {
            return root.relative(facing.getClockWise(), across).relative(facing.getOpposite(), back);
        }

        BlockState state(BlockState base, int across, int back) {
            return base.setValue(FACING, facing).setValue(LENGTH_EDGE, Edge.at(across, length))
                .setValue(WIDTH_EDGE, Edge.at(back, width));
        }

        boolean matches(BlockState state, int across, int back) {
            return state.is(BLOCK) && state.getValue(FACING) == facing && state.getValue(LENGTH_EDGE) == Edge.at(across, length)
                && state.getValue(WIDTH_EDGE) == Edge.at(back, width);
        }
    }

    private enum Edge implements StringRepresentable {
        ${diningTableEdges};

        static Edge at(int index, int size) {
            if (size == 1) {
                return SINGLE;
            }
            return index == 0 ? START : index == size - 1 ? END : MIDDLE;
        }

        Edge mirrored() {
            return switch (this) {
                case START -> END;
                case END -> START;
                default -> this;
            };
        }

        @Override
        public String getSerializedName() {
            return name().toLowerCase(Locale.ROOT);
        }
    }
}
