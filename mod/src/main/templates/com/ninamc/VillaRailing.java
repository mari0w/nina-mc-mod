package com.ninamc;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.function.UnaryOperator;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.StairsShape;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

final class VillaRailing extends Block {
    ${villaRailingCodec}
    private static final String ID = "villa_railing";
    private static final int MAX_EDIT_CELLS = 512;
    private static final int APPEARANCE_UPDATE = UPDATE_CLIENTS | UPDATE_KNOWN_SHAPE;
    static final EnumProperty<Profile> PROFILE = EnumProperty.create("profile", Profile.class);
    private static final Direction[] DIRECTIONS = {Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST};
    private static final BooleanProperty[] EDGES = {
        BlockStateProperties.NORTH, BlockStateProperties.EAST, BlockStateProperties.SOUTH, BlockStateProperties.WEST
    };
    private static final VoxelShape[] OUTLINES = shapes(17.75);
    private static final VoxelShape[] COLLISIONS = shapes(24);
    static final VillaRailing BLOCK = create();

    private VillaRailing(Properties properties) {
        super(properties);
        var state = stateDefinition.any().setValue(PROFILE, Profile.FLAT)
            .setValue(FurnitureAppearance.Kind.VILLA_RAILING.style, 0)
            .setValue(FurnitureAppearance.COLOR, FurnitureAppearance.Palette.ORIGINAL);
        registerDefaultState(withEdges(state, 1));
    }

    private static VillaRailing create() {
        var key = ResourceKey.create(Registries.BLOCK, Platform.id(ID));
        return Registry.register(BuiltInRegistries.BLOCK, key, new VillaRailing(
            Properties.of().setId(key).strength(0.8F).noOcclusion().sound(SoundType.METAL)
                .pushReaction(PushReaction.${christmasTreePushReaction})));
    }

    static void register() {
        var key = ResourceKey.create(Registries.ITEM, Platform.id(ID));
        var item = Registry.register(BuiltInRegistries.ITEM, key,
            new RailingItem(new Item.Properties().setId(key).useBlockDescriptionPrefix()));
        item.registerBlocks(Item.BY_BLOCK, item);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(EDGES);
        builder.add(PROFILE, FurnitureAppearance.Kind.VILLA_RAILING.style, FurnitureAppearance.COLOR);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        var pos = context.getClickedPos();
        var profile = profileAt(context.getLevel(), pos.below());
        if (context.getClickedFace() != Direction.UP || profile == null) {
            return null;
        }
        int edge = edgeAt(pos, context.getClickLocation(), profile);
        return withEdges(defaultBlockState().setValue(PROFILE, profile), 1 << edge);
    }

    private static Profile profileAt(BlockGetter level, BlockPos support) {
        var state = level.getBlockState(support);
        if (state.getBlock() instanceof StairBlock && state.getValue(StairBlock.HALF) == Half.BOTTOM) {
            return state.getValue(StairBlock.SHAPE) == StairsShape.STRAIGHT
                ? Profile.of(state.getValue(StairBlock.FACING)) : null;
        }
        return state.isFaceSturdy(level, support, Direction.UP) ? Profile.FLAT : null;
    }

    private static int edgeAt(BlockPos pos, Vec3 hit, Profile profile) {
        double x = hit.x - pos.getX();
        double z = hit.z - pos.getZ();
        if (profile.up != null) {
            return profile.up.getAxis() == Direction.Axis.Z ? (x < .5 ? 3 : 1) : (z < .5 ? 0 : 2);
        }
        double[] distances = {z, 1 - x, 1 - z, x};
        int nearest = 0;
        for (int index = 1; index < distances.length; index++) {
            if (distances[index] < distances[nearest]) {
                nearest = index;
            }
        }
        return nearest;
    }

    @Override
    protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        var profile = profileAt(level, pos.below());
        return profile != null && (edges(state) & profile.allowedEdges()) == edges(state);
    }

    @Override
    protected BlockState updateShape(BlockState state, LevelReader level, ScheduledTickAccess ticks, BlockPos pos,
                                     Direction from, BlockPos neighborPos, BlockState neighbor, RandomSource random) {
        if (from != Direction.DOWN) {
            return state;
        }
        var profile = profileAt(level, neighborPos);
        return profile != null && (edges(state) & profile.allowedEdges()) == edges(state)
            ? state.setValue(PROFILE, profile) : Blocks.AIR.defaultBlockState();
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return OUTLINES[edges(state)];
    }

    @Override
    protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return COLLISIONS[edges(state)];
    }

    @Override
    protected VoxelShape getBlockSupportShape(BlockState state, BlockGetter level, BlockPos pos) {
        return Shapes.empty();
    }

    @Override
    protected List<ItemStack> getDrops(BlockState state, LootParams.Builder params) {
        var drops = super.getDrops(state, params);
        for (var stack : drops) {
            if (stack.is(asItem())) {
                stack.setCount(Integer.bitCount(edges(state)));
            }
        }
        return drops;
    }

    static boolean changeConnectedAppearance(ServerLevel level, ServerPlayer player, BlockPos start, int style,
                                             FurnitureAppearance.Palette color) {
        var connected = new ArrayList<BlockPos>();
        var visited = new HashSet<BlockPos>();
        connected.add(start);
        visited.add(start);

        for (int index = 0; index < connected.size(); index++) {
            var pos = connected.get(index);
            if (!level.mayInteract(player, pos)) {
                return blockedEdit(player);
            }
            var state = level.getBlockState(pos);
            int present = edges(state);
            var profile = state.getValue(PROFILE);
            for (int edge = 0; edge < EDGES.length; edge++) {
                if ((present & (1 << edge)) == 0) {
                    continue;
                }
                var side = DIRECTIONS[edge];
                for (var toward : List.of(side.getClockWise(), side.getCounterClockWise())) {
                    int height = endpointHeight(pos, profile, toward);
                    var neighbor = pos.relative(toward).atY(height);
                    if (!level.isLoaded(neighbor)) {
                        return blockedEdit(player);
                    }
                    // A rail endpoint is either at the flat/top height or one block below its anchor.
                    for (var candidate : List.of(neighbor, neighbor.above())) {
                        var next = level.getBlockState(candidate);
                        if (!next.is(BLOCK) || !next.getValue(EDGES[edge])
                            || endpointHeight(candidate, next.getValue(PROFILE), toward.getOpposite()) != height
                            || !visited.add(candidate)) {
                            continue;
                        }
                        if (connected.size() >= MAX_EDIT_CELLS) {
                            player.sendOverlayMessage(Component.translatable("nina_mc_mod.furniture.villa_railing.too_long"));
                            return false;
                        }
                        connected.add(candidate);
                    }
                }
            }
        }

        var property = FurnitureAppearance.Kind.VILLA_RAILING.style;
        for (var pos : connected) {
            var state = level.getBlockState(pos).setValue(property, style).setValue(FurnitureAppearance.COLOR, color);
            level.setBlock(pos, state, APPEARANCE_UPDATE);
        }
        return true;
    }

    private static int endpointHeight(BlockPos pos, Profile profile, Direction toward) {
        return profile.up != null && toward == profile.up.getOpposite() ? pos.getY() - 1 : pos.getY();
    }

    private static boolean blockedEdit(ServerPlayer player) {
        player.sendOverlayMessage(Component.translatable("nina_mc_mod.furniture.villa_railing.unavailable"));
        return false;
    }

    @Override
    protected BlockState rotate(BlockState state, Rotation rotation) {
        return transform(state, rotation::rotate);
    }

    @Override
    protected BlockState mirror(BlockState state, Mirror mirror) {
        return transform(state, mirror::mirror);
    }

    private static BlockState transform(BlockState state, UnaryOperator<Direction> transform) {
        int mask = edges(state);
        int result = 0;
        for (int index = 0; index < DIRECTIONS.length; index++) {
            if ((mask & (1 << index)) != 0) {
                result |= 1 << horizontalIndex(transform.apply(DIRECTIONS[index]));
            }
        }
        var profile = state.getValue(PROFILE);
        return withEdges(state, result).setValue(PROFILE, profile.up == null ? profile : Profile.of(transform.apply(profile.up)));
    }

    private static int horizontalIndex(Direction direction) {
        return (direction.get2DDataValue() + 2) & 3;
    }

    private static int edges(BlockState state) {
        int mask = 0;
        for (int index = 0; index < EDGES.length; index++) {
            if (state.getValue(EDGES[index])) {
                mask |= 1 << index;
            }
        }
        return mask;
    }

    private static BlockState withEdges(BlockState state, int mask) {
        for (int index = 0; index < EDGES.length; index++) {
            state = state.setValue(EDGES[index], (mask & (1 << index)) != 0);
        }
        return state;
    }

    private static VoxelShape[] shapes(double height) {
        var strips = Shapes.rotateHorizontal(box(0, 0, 0, 16, height, 1.85));
        var result = new VoxelShape[16];
        result[0] = Shapes.empty();
        for (int mask = 1; mask < result.length; mask++) {
            int edge = Integer.numberOfTrailingZeros(mask);
            result[mask] = Shapes.or(result[mask & (mask - 1)], strips.get(DIRECTIONS[edge]));
        }
        return result;
    }

    enum Profile implements StringRepresentable {
        FLAT(null), NORTH(Direction.NORTH), EAST(Direction.EAST), SOUTH(Direction.SOUTH), WEST(Direction.WEST);

        private final Direction up;

        Profile(Direction up) {
            this.up = up;
        }

        static Profile of(Direction up) {
            return values()[horizontalIndex(up) + 1];
        }

        int allowedEdges() {
            return up == null ? 15 : up.getAxis() == Direction.Axis.Z ? 10 : 5;
        }

        @Override
        public String getSerializedName() {
            return up == null ? "flat" : up.getSerializedName();
        }
    }

    private static final class RailingItem extends BlockItem {
        private RailingItem(Properties properties) {
            super(BLOCK, properties);
        }

        @Override
        public InteractionResult useOn(UseOnContext context) {
            var level = context.getLevel();
            var support = context.getClickedPos();
            var profile = profileAt(level, support);
            var player = context.getPlayer();
            var face = context.getClickedFace();
            if (profile == null || player == null || face == Direction.DOWN
                || face != Direction.UP && profile == Profile.FLAT) {
                return InteractionResult.PASS;
            }
            var pos = support.above();
            var placed = level.getBlockState(pos);
            if (!level.mayInteract(player, pos) || !level.mayInteract(player, support)) {
                return InteractionResult.FAIL;
            }
            if (!placed.is(BLOCK)) {
                // A click on the front riser attaches to the stair above the same block footprint.
                var top = new BlockHitResult(context.getClickLocation(), Direction.UP, support, context.isInside());
                return place(new BlockPlaceContext(player, context.getHand(), context.getItemInHand(), top));
            }
            int mask = edges(placed);
            int edge = 1 << edgeAt(pos, context.getClickLocation(), profile);
            if ((mask & edge) != 0 || (mask & ~profile.allowedEdges()) != 0) {
                return InteractionResult.FAIL;
            }
            if (level instanceof ServerLevel) {
                var updated = withEdges(placed.setValue(PROFILE, profile), mask | edge);
                var added = withEdges(updated, edge);
                if (!level.isUnobstructed(added, pos, CollisionContext.of(player)) || !level.setBlock(pos, updated, UPDATE_ALL)) {
                    return InteractionResult.FAIL;
                }
                level.playSound(null, pos, SoundType.METAL.getPlaceSound(), SoundSource.BLOCKS, 0.65F, 0.85F);
                context.getItemInHand().consume(1, player);
            }
            return InteractionResult.SUCCESS;
        }
    }
}
