package com.ninamc;

import java.util.Arrays;
import java.util.HashSet;
import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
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
import net.minecraft.world.item.component.BlockItemStateProperties;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

final class ChristmasTree extends Block {
    static final int MIN_HEIGHT = 4;
    static final int MAX_HEIGHT = ${christmasTreeMaxHeight};
    private static final FurnitureAppearance.Kind KIND = FurnitureAppearance.Kind.CHRISTMAS_TREE;
    private static final int[][] LAYOUTS = {
        ${christmasTreeLayouts}
    };
    private static final VoxelShape[][] OUTLINES = {
        ${christmasTreeOutlines}
    };
    private static final int WIDE_LAYOUT_START = ${christmasTreeWideStart};
    private static final int WIDE_MODEL_START = ${christmasTreeWideModelStart};
    private static final Part[] PARTS = Arrays.stream(rows(
        ${christmasTreeParts}
    )).map(row -> {
        var values = Arrays.stream(row.split(",")).mapToInt(Integer::parseInt).toArray();
        return new Part(values[0], values[1], values[2], values[3], values[4], values[5]);
    }).toArray(Part[]::new);
    private static final VoxelShape[] WIDE_OUTLINES = Arrays.stream(rows(
        ${christmasTreeWideShapes}
    )).map(row -> {
        var v = Arrays.stream(row.split(",")).mapToDouble(Double::parseDouble).toArray();
        return box(v[0], v[1], v[2], v[3], v[4], v[5]);
    }).toArray(VoxelShape[]::new);
    private static final IntegerProperty PART = IntegerProperty.create("part", 0, PARTS.length - 1);
    private static final VoxelShape TRUNK = box(4.66, 0, 4.66, 11.34, 10.33, 11.34);
    private static final VoxelShape TALL_TRUNK = box(4.66, 0, 4.66, 11.34, 16, 11.34);
    private static final int UPDATE_PART = UPDATE_CLIENTS | UPDATE_KNOWN_SHAPE | UPDATE_SUPPRESS_DROPS;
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
        if (part.x != 0 || part.z != 0 || part.y == 0 || part.y % 2 == 0 && part.y != part.height - 1) {
            return 0;
        }
        return switch (FurnitureAppearance.Kind.CHRISTMAS_TREE.styles.get(
            state.getValue(FurnitureAppearance.Kind.CHRISTMAS_TREE.style))) {
            case "classic", "snowy", "frost", "party" -> 11;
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

    static boolean validHeight(int height) {
        return height >= MIN_HEIGHT && height <= MAX_HEIGHT;
    }

    static int height(BlockState state) {
        return PARTS[state.getValue(PART)].height;
    }

    private static String[] rows(String... groups) {
        return String.join(";", groups).split(";");
    }

    private static int wideLayout(int height) {
        return height == MIN_HEIGHT ? 0 : WIDE_LAYOUT_START + height - MIN_HEIGHT - 1;
    }

    static int modelPart(BlockState state) {
        return PARTS[state.getValue(PART)].model;
    }

    private static int layout(BlockState state) {
        return PARTS[state.getValue(PART)].layout;
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        var level = context.getLevel();
        var root = context.getClickedPos();
        var player = context.getPlayer();
        var data = context.getItemInHand().get(DataComponents.CUSTOM_DATA);
        int height = data == null ? MIN_HEIGHT : data.copyTag().getIntOr("height", MIN_HEIGHT);
        var parts = LAYOUTS[wideLayout(validHeight(height) ? height : MIN_HEIGHT)];
        if (!level.getBlockState(root.below()).isFaceSturdy(level, root.below(), Direction.UP)) {
            return null;
        }
        for (int index : parts) {
            var pos = PARTS[index].at(root);
            if (!accessible(level, player, pos) || index != parts[0] && !level.getBlockState(pos).isAir()) {
                return null;
            }
        }
        return FurnitureAppearance.placementAppearance(defaultBlockState().setValue(PART, parts[0]), context);
    }

    @Override
    public void setPlacedBy(Level level, BlockPos root, BlockState state, LivingEntity placer, ItemStack stack) {
        if (level instanceof ServerLevel) {
            var parts = LAYOUTS[layout(state)];
            for (int offset = 1; offset < parts.length; offset++) {
                int index = parts[offset];
                level.setBlock(PARTS[index].at(root), state.setValue(PART, index), UPDATE_PART);
            }
        }
    }

    static BlockPos root(BlockPos pos, BlockState state) {
        var part = PARTS[state.getValue(PART)];
        return pos.offset(-part.x, -part.y, -part.z);
    }

    private static boolean accessible(Level level, Player player, BlockPos pos) {
        return level.isInWorldBounds(pos) && level.isLoaded(pos) && (player == null || level.mayInteract(player, pos));
    }

    @Override
    protected void affectNeighborsAfterRemoval(BlockState state, ServerLevel level, BlockPos pos, boolean movedByPiston) {
        super.affectNeighborsAfterRemoval(state, level, pos, movedByPiston);
        if (level.getBlockState(pos).is(this)) {
            return;
        }
        var root = root(pos, state);
        var parts = LAYOUTS[layout(state)];
        if (!pos.equals(root) && !isPart(level.getBlockState(root), parts[0])) {
            return;
        }
        // Remove the base first so the remaining parts cannot start another teardown.
        for (int index : parts) {
            var other = PARTS[index].at(root);
            if (!other.equals(pos) && isPart(level.getBlockState(other), index)) {
                level.setBlock(other, Blocks.AIR.defaultBlockState(), UPDATE_PART);
            }
        }
    }

    private static boolean isPart(BlockState state, int index) {
        return state.is(BLOCK) && state.getValue(PART) == index;
    }

    @Override
    protected List<ItemStack> getDrops(BlockState state, LootParams.Builder params) {
        var drops = super.getDrops(state, params);
        for (var stack : drops) {
            if (stack.is(asItem())) {
                saveConfiguration(stack, state);
            }
        }
        return drops;
    }

    @Override
    protected ItemStack getCloneItemStack(LevelReader level, BlockPos pos, BlockState state, boolean includeData) {
        var stack = new ItemStack(this);
        saveConfiguration(stack, state);
        return stack;
    }

    private static void saveConfiguration(ItemStack stack, BlockState state) {
        var appearance = stack.getOrDefault(DataComponents.BLOCK_STATE, BlockItemStateProperties.EMPTY);
        stack.set(DataComponents.BLOCK_STATE, appearance.with(KIND.style, state).with(FurnitureAppearance.COLOR, state));
        if (height(state) != MIN_HEIGHT) {
            var data = new CompoundTag();
            data.putInt("height", height(state));
            stack.set(DataComponents.CUSTOM_DATA, CustomData.of(data));
        }
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        int model = modelPart(state);
        return model >= WIDE_MODEL_START ? WIDE_OUTLINES[model - WIDE_MODEL_START]
            : OUTLINES[model][state.getValue(KIND.style)];
    }

    @Override
    protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        var part = PARTS[state.getValue(PART)];
        if (part.x == 0 && part.z == 0) {
            if (part.layout >= WIDE_LAYOUT_START) {
                double scale = part.height / (double) MIN_HEIGHT;
                double top = Math.min(16, 10.33 * scale - part.y * 16);
                if (top > 0) {
                    return top == 16 ? TALL_TRUNK : box(4.66, 0, 4.66, 11.34, top, 11.34);
                }
                return Shapes.empty();
            }
            if (part.y < part.height - MIN_HEIGHT) {
                return TALL_TRUNK;
            }
            if (part.y == part.height - MIN_HEIGHT) {
                return TRUNK;
            }
        }
        return Shapes.empty();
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
            if (applyLayout(viewer, world, anchor, layout(state), style, palette)) {
                FurnitureAppearance.rememberApplied(viewer, kind, anchor, style, palette);
            }
        }
        return InteractionResult.SUCCESS;
    }

    static boolean configure(ServerPlayer player, ServerLevel level, BlockPos root, int height, int style,
                             FurnitureAppearance.Palette color) {
        return validHeight(height) && applyLayout(player, level, root, wideLayout(height), style, color);
    }

    private static boolean applyLayout(ServerPlayer player, ServerLevel level, BlockPos root, int target, int style,
                                       FurnitureAppearance.Palette color) {
        var base = level.getBlockState(root);
        if (!base.is(BLOCK) || !root.equals(root(root, base))) {
            return false;
        }
        var previous = LAYOUTS[layout(base)];
        var replacement = LAYOUTS[target];
        var remaining = new HashSet<BlockPos>();
        for (int index : previous) {
            var pos = PARTS[index].at(root);
            if (!accessible(level, player, pos) || !isPart(level.getBlockState(pos), index)) {
                return false;
            }
            remaining.add(pos);
        }
        for (int index : replacement) {
            var pos = PARTS[index].at(root);
            if (!accessible(level, player, pos) || !remaining.contains(pos) && !level.getBlockState(pos).isAir()) {
                player.sendOverlayMessage(Component.translatable("nina_mc_mod.furniture.christmas_tree.blocked"));
                return false;
            }
        }

        var updated = base.setValue(KIND.style, style).setValue(FurnitureAppearance.COLOR, color);
        // Replace the base before clearing unused blocks so they no longer belong to the old tree.
        for (int index : replacement) {
            var pos = PARTS[index].at(root);
            level.setBlock(pos, updated.setValue(PART, index), UPDATE_PART);
            remaining.remove(pos);
        }
        for (var pos : remaining) {
            level.setBlock(pos, Blocks.AIR.defaultBlockState(), UPDATE_PART);
        }
        return true;
    }

    private record Part(int x, int y, int z, int model, int height, int layout) {
        BlockPos at(BlockPos root) {
            return root.offset(x, y, z);
        }
    }
}
