package com.ninamc;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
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
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

final class ChristmasTree extends Block {
    private static final Part[] PARTS = {
        ${christmasTreeParts}
    };
    private static final IntegerProperty PART = IntegerProperty.create("part", 0, PARTS.length - 1);
    private static final VoxelShape TRUNK = box(4.66, 0, 4.66, 11.34, 10.33, 11.34);
    static final ChristmasTree BLOCK = create();

    private ChristmasTree(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(PART, 0)
            .setValue(FurnitureAppearance.Kind.CHRISTMAS_TREE.style, 0)
            .setValue(FurnitureAppearance.COLOR, FurnitureAppearance.Palette.ORIGINAL));
    }

    private static ChristmasTree create() {
        var key = ResourceKey.create(Registries.BLOCK, Platform.id("christmas_tree"));
        return Registry.register(BuiltInRegistries.BLOCK, key, new ChristmasTree(Properties.of().setId(key)
            .strength(1.0F).noOcclusion().sound(SoundType.WOOD).lightLevel(ChristmasTree::lightLevel)
            .pushReaction(PushReaction.${christmasTreePushReaction})));
    }

    private static int lightLevel(BlockState state) {
        var part = PARTS[state.getValue(PART)];
        if (part.x != 0 || part.z != 0 || part.y == 0) {
            return 0;
        }
        return switch (FurnitureAppearance.Kind.CHRISTMAS_TREE.styles.get(
            state.getValue(FurnitureAppearance.Kind.CHRISTMAS_TREE.style))) {
            case "classic", "snowy", "frost", "party" -> 7;
            default -> 0;
        };
    }

    static void register() {
        var key = ResourceKey.create(Registries.ITEM, Platform.id("christmas_tree"));
        var item = new BlockItem(BLOCK, new Item.Properties().setId(key).useBlockDescriptionPrefix());
        Registry.register(BuiltInRegistries.ITEM, key, item);
        item.registerBlocks(Item.BY_BLOCK, item);
    }

    ${christmasTreeCodec}

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(PART, FurnitureAppearance.Kind.CHRISTMAS_TREE.style, FurnitureAppearance.COLOR);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        var level = context.getLevel();
        var root = context.getClickedPos();
        if (!level.getBlockState(root.below()).isFaceSturdy(level, root.below(), Direction.UP)) {
            return null;
        }
        for (int index = 1; index < PARTS.length; index++) {
            var pos = PARTS[index].at(root);
            if (!level.isInWorldBounds(pos) || !level.isLoaded(pos) || !level.getBlockState(pos).isAir()
                || context.getPlayer() != null && !level.mayInteract(context.getPlayer(), pos)) {
                return null;
            }
        }
        return defaultBlockState();
    }

    @Override
    public void setPlacedBy(Level level, BlockPos root, BlockState state, LivingEntity placer, ItemStack stack) {
        if (!(level instanceof ServerLevel)) {
            return;
        }
        for (int index = 1; index < PARTS.length; index++) {
            level.setBlock(PARTS[index].at(root), state.setValue(PART, index), UPDATE_CLIENTS);
        }
    }

    static BlockPos root(BlockPos pos, BlockState state) {
        var offset = PARTS[state.getValue(PART)];
        return pos.offset(-offset.x, -offset.y, -offset.z);
    }

    private static boolean isPart(BlockState state, int index) {
        return state.is(BLOCK) && state.getValue(PART) == index;
    }

    @Override
    protected void affectNeighborsAfterRemoval(BlockState state, ServerLevel level, BlockPos pos, boolean movedByPiston) {
        super.affectNeighborsAfterRemoval(state, level, pos, movedByPiston);
        if (level.getBlockState(pos).is(this)) {
            return;
        }
        var root = root(pos, state);
        // Clear the rest of the tree with no drops or recursive removal callbacks.
        for (int index = 0; index < PARTS.length; index++) {
            var other = PARTS[index].at(root);
            if (!other.equals(pos) && isPart(level.getBlockState(other), index)) {
                level.setBlock(other, Blocks.AIR.defaultBlockState(), UPDATE_CLIENTS | UPDATE_KNOWN_SHAPE);
            }
        }
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return PARTS[state.getValue(PART)].outlines[state.getValue(FurnitureAppearance.Kind.CHRISTMAS_TREE.style)];
    }

    @Override
    protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return state.getValue(PART) == 0 ? TRUNK : Shapes.empty();
    }

    @Override
    protected InteractionResult useItemOn(ItemStack held, BlockState state, Level level, BlockPos pos,
                                          Player player, InteractionHand hand, BlockHitResult hit) {
        return useWithoutItem(state, level, pos, player, hit);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (player.isSpectator() || player.isShiftKeyDown()) {
            return InteractionResult.PASS;
        }
        if (player instanceof ServerPlayer viewer && level instanceof ServerLevel world) {
            var kind = FurnitureAppearance.Kind.CHRISTMAS_TREE;
            var anchor = root(pos, state);
            int style = (state.getValue(kind.style) + 1) % kind.styles.size();
            var palette = state.getValue(FurnitureAppearance.COLOR);
            changeAppearance(viewer, world, anchor, style, palette);
            FurnitureAppearance.rememberApplied(viewer, kind, anchor, style, palette);
        }
        return InteractionResult.SUCCESS;
    }

    static void changeAppearance(ServerPlayer player, ServerLevel level, BlockPos root, int style,
                                 FurnitureAppearance.Palette color) {
        for (int index = 0; index < PARTS.length; index++) {
            var pos = PARTS[index].at(root);
            if (!level.isLoaded(pos) || !level.mayInteract(player, pos) || !isPart(level.getBlockState(pos), index)) {
                return;
            }
        }
        for (var part : PARTS) {
            var pos = part.at(root);
            var updated = level.getBlockState(pos).setValue(FurnitureAppearance.Kind.CHRISTMAS_TREE.style, style)
                .setValue(FurnitureAppearance.COLOR, color);
            level.setBlock(pos, updated, UPDATE_CLIENTS | UPDATE_KNOWN_SHAPE);
        }
    }

    private record Part(int x, int y, int z, VoxelShape[] outlines) {
        BlockPos at(BlockPos root) {
            return root.offset(x, y, z);
        }
    }
}
