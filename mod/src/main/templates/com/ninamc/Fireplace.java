package com.ninamc;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Locale;
import net.fabricmc.fabric.api.object.builder.v1.block.entity.FabricBlockEntityTypeBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

final class Fireplace extends HorizontalDirectionalBlock implements EntityBlock {
    ${fireplaceCodecField}
    static final int DEFAULT_WIDTH = 2;
    static final int DEFAULT_HEIGHT = 3;
    static final int MAX_WIDTH = 5;
    static final int MAX_HEIGHT = 4;
    static final EnumProperty<Column> COLUMN = EnumProperty.create("column", Column.class);
    static final EnumProperty<Row> ROW = EnumProperty.create("row", Row.class);
    private static final Map<Direction, VoxelShape> HEARTH = oriented(Shapes.or(box(0, 0, 0.75, 16, 2, 16),
        box(0, 2, 13.8, 16, 16, 16)));
    private static final Map<Direction, VoxelShape> BACK = oriented(box(0, 0, 13.8, 16, 16, 16));
    private static final Map<Direction, VoxelShape> UPPER_LINTEL = oriented(box(0, 9, 3.05, 16, 16, 13.8));
    private static final Map<Direction, VoxelShape> LEFT_ARCH = oriented(Shapes.or(
        box(9.7, 1.7, 2.75, 12.4, 9, 13.8), box(7, 4.1, 2.75, 9.7, 9, 13.8), box(4.6, 6.5, 2.75, 7, 9, 13.8)));
    private static final Map<Direction, VoxelShape> RIGHT_ARCH = oriented(Shapes.or(
        box(3.6, 1.7, 2.75, 6.3, 9, 13.8), box(6.3, 4.1, 2.75, 9, 9, 13.8), box(9, 6.5, 2.75, 11.4, 9, 13.8)));
    private static final Map<Direction, VoxelShape> GLASS = oriented(box(0, 2, 3, 16, 16, 3.55));
    private static final Map<Direction, VoxelShape> LEFT_JAMB = oriented(box(12.4, 0, 2.6, 16, 16, 16));
    private static final Map<Direction, VoxelShape> RIGHT_JAMB = oriented(box(0, 0, 2.6, 3.6, 16, 16));
    private static final Map<Direction, VoxelShape> LINTEL = oriented(box(0, 12.6, 1.8, 16, 16, 16));
    private static final Map<Direction, VoxelShape> MANTEL = oriented(box(0, 0, 1.2, 16, 16, 16));
    private static final Map<Direction, VoxelShape> CHIMNEY = oriented(box(0, 0, 5, 16, 16, 16));
    private static final int PART_UPDATE = UPDATE_CLIENTS | UPDATE_KNOWN_SHAPE;
    static final Fireplace BLOCK = create();
    static final BlockEntityType<FireplacePart> PART_TYPE = Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE,
        Platform.id("fireplace"), FabricBlockEntityTypeBuilder.create(FireplacePart::new, BLOCK).build());

    private Fireplace(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH)
            .setValue(COLUMN, Column.MIDDLE).setValue(ROW, Row.HEARTH).setValue(BlockStateProperties.LIT, true)
            .setValue(FurnitureAppearance.Kind.FIREPLACE.style, 0)
            .setValue(FurnitureAppearance.COLOR, FurnitureAppearance.Palette.ORIGINAL));
    }

    private static Fireplace create() {
        var key = ResourceKey.create(Registries.BLOCK, Platform.id("fireplace"));
        return Registry.register(BuiltInRegistries.BLOCK, key, new Fireplace(
            Properties.of().setId(key).strength(1.8f).noOcclusion().sound(SoundType.STONE)
                .lightLevel(state -> state.getValue(BlockStateProperties.LIT) && state.getValue(ROW).showsFlame() ? 10 : 0)
                .pushReaction(PushReaction.${christmasTreePushReaction})));
    }

    static void register() {
        var key = ResourceKey.create(Registries.ITEM, Platform.id("fireplace"));
        var item = new BlockItem(BLOCK, new Item.Properties().setId(key).useBlockDescriptionPrefix());
        Registry.register(BuiltInRegistries.ITEM, key, item);
        item.registerBlocks(Item.BY_BLOCK, item);
    }

    ${blockCodec}

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new FireplacePart(pos, state);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, COLUMN, ROW, BlockStateProperties.LIT,
            FurnitureAppearance.Kind.FIREPLACE.style, FurnitureAppearance.COLOR);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        var level = context.getLevel();
        var anchor = context.getClickedPos();
        var facing = context.getHorizontalDirection().getOpposite();
        var layout = layoutFromItem(context.getItemInHand(), anchor);
        var base = defaultBlockState().setValue(FACING, facing);
        for (var cell : layout.cells(facing)) {
            if (!level.isInWorldBounds(cell) || !level.isLoaded(cell)
                || context.getPlayer() != null && !level.mayInteract(context.getPlayer(), cell)
                || !cell.equals(anchor) && !available(level, cell, layout.stateAt(base, cell))) {
                return null;
            }
        }
        return layout.stateAt(base, anchor);
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
        if (level instanceof ServerLevel world) {
            var layout = layoutFromItem(stack, pos);
            writeLayout(world, layout, state, true);
        }
    }

    @Override
    protected List<ItemStack> getDrops(BlockState state, LootParams.Builder params) {
        var items = super.getDrops(state, params);
        if (!items.isEmpty() && params.create(LootContextParamSets.BLOCK).contextMap().get(LootContextParams.BLOCK_ENTITY)
            instanceof FireplacePart part && part.layout() != null) {
            var tag = new CompoundTag();
            tag.putInt("width", part.layout().width());
            tag.putInt("height", part.layout().height());
            for (var stack : items) {
                if (stack.is(asItem())) {
                    stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
                }
            }
        }
        return items;
    }

    private static Layout layoutFromItem(ItemStack stack, BlockPos anchor) {
        var data = stack.get(DataComponents.CUSTOM_DATA);
        var tag = data == null ? new CompoundTag() : data.copyTag();
        return sized(anchor, tag.getIntOr("width", DEFAULT_WIDTH), tag.getIntOr("height", DEFAULT_HEIGHT));
    }

    static Layout sized(BlockPos anchor, int width, int height) {
        return validDimensions(width, height) ? new Layout(anchor.immutable(), width, height)
            : new Layout(anchor.immutable(), DEFAULT_WIDTH, DEFAULT_HEIGHT);
    }

    static boolean validDimensions(int width, int height) {
        return width >= 1 && width <= MAX_WIDTH && height >= 1 && height <= MAX_HEIGHT;
    }

    @Override
    protected InteractionResult useItemOn(ItemStack held, BlockState state, Level level, BlockPos pos,
                                           Player player, InteractionHand hand, BlockHitResult hit) {
        return hand == InteractionHand.MAIN_HAND ? useWithoutItem(state, level, pos, player, hit) : InteractionResult.PASS;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (player.isShiftKeyDown() || player.isSpectator()) {
            return InteractionResult.PASS;
        }
        if (player instanceof ServerPlayer viewer && level instanceof ServerLevel world
            && world.getBlockEntity(pos) instanceof FireplacePart part && part.layout() != null) {
            var layout = part.layout();
            var facing = state.getValue(FACING);
            if (canEdit(world, viewer, layout, facing)) {
                var hearth = world.getBlockState(layout.anchor());
                writeLayout(world, layout, state, !hearth.getValue(BlockStateProperties.LIT));
            }
        }
        return InteractionResult.SUCCESS;
    }

    static void changeAppearance(ServerLevel level, ServerPlayer player, FireplacePart part, BlockState state,
                                 int style, FurnitureAppearance.Palette palette, int width, int height) {
        var current = part.layout();
        if (current == null || !validDimensions(width, height)) {
            return;
        }
        var updated = new Layout(current.anchor(), width, height);
        var facing = state.getValue(FACING);
        var existing = current.cells(facing);
        var target = updated.cells(facing);
        if (!canEdit(level, player, current, facing) || target.stream().anyMatch(cell -> !existing.contains(cell)
            && (!level.isInWorldBounds(cell) || !level.isLoaded(cell) || !level.mayInteract(player, cell)
                || !available(level, cell, updated.stateAt(state, cell))))) {
            player.sendOverlayMessage(Component.translatable("nina_mc_mod.furniture.fireplace.blocked"));
            return;
        }
        boolean lit = level.getBlockState(current.anchor()).getValue(BlockStateProperties.LIT);
        writeLayout(level, updated, state.setValue(FurnitureAppearance.Kind.FIREPLACE.style, style)
            .setValue(FurnitureAppearance.COLOR, palette), lit);
        for (var cell : existing) {
            if (!target.contains(cell)) clearPart(level, cell);
        }
    }

    private static boolean available(Level level, BlockPos pos, BlockState state) {
        return level.getBlockState(pos).isAir() && level.isUnobstructed(state, pos, CollisionContext.empty());
    }

    private static boolean canEdit(ServerLevel level, ServerPlayer player, Layout layout, Direction facing) {
        return layout.cells(facing).stream().allMatch(cell -> level.isLoaded(cell) && level.mayInteract(player, cell)
            && linked(level, cell, layout));
    }

    private static boolean linked(ServerLevel level, BlockPos cell, Layout layout) {
        return level.getBlockEntity(cell) instanceof FireplacePart part && layout.equals(part.layout());
    }

    private static void writeLayout(ServerLevel level, Layout layout, BlockState common, boolean lit) {
        for (var cell : layout.cells(common.getValue(FACING))) {
            var state = layout.stateAt(common, cell);
            var row = state.getValue(ROW);
            level.setBlock(cell, state.setValue(BlockStateProperties.LIT, lit && (row.showsFlame() || row == Row.UPPER_HEARTH)), PART_UPDATE);
            if (level.getBlockEntity(cell) instanceof FireplacePart part) {
                part.setLayout(layout);
            }
        }
    }

    static void removeOtherParts(ServerLevel level, Layout layout, BlockPos removed, BlockState state) {
        var cells = layout.cells(state.getValue(FACING));
        if (cells.contains(removed)) {
            for (var cell : cells) {
                if (!cell.equals(removed) && linked(level, cell, layout)) clearPart(level, cell);
            }
        }
    }

    private static void clearPart(ServerLevel level, BlockPos pos) {
        level.setBlock(pos, Blocks.AIR.defaultBlockState(), PART_UPDATE | UPDATE_SKIP_BLOCK_ENTITY_SIDEEFFECTS);
    }

    private static Map<Direction, VoxelShape> oriented(VoxelShape north) {
        return Shapes.rotateHorizontal(north);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        var facing = state.getValue(FACING);
        var row = state.getValue(ROW);
        if (row == Row.MANTEL) return MANTEL.get(facing);
        if (row == Row.CHIMNEY) return CHIMNEY.get(facing);
        var column = state.getValue(COLUMN);
        boolean left = column == Column.LEFT || column == Column.SINGLE;
        boolean right = column == Column.RIGHT || column == Column.SINGLE;
        var shape = (row == Row.UPPER_HEARTH ? BACK : HEARTH).get(facing);
        if (row == Row.UPPER_HEARTH) {
            shape = Shapes.or(shape, UPPER_LINTEL.get(facing));
            var kind = FurnitureAppearance.Kind.FIREPLACE;
            if (kind.styles.get(state.getValue(kind.style)).equals("medieval_arch")) {
                if (left) shape = Shapes.or(shape, LEFT_ARCH.get(facing));
                if (right) shape = Shapes.or(shape, RIGHT_ARCH.get(facing));
            }
        }
        if (row == Row.GLAZED_HEARTH) shape = Shapes.or(shape, GLASS.get(facing));
        if (left) shape = Shapes.or(shape, LEFT_JAMB.get(facing));
        if (right) shape = Shapes.or(shape, RIGHT_JAMB.get(facing));
        return row == Row.SHORT ? Shapes.or(shape, LINTEL.get(facing)) : shape;
    }

    enum Column implements StringRepresentable {
        LEFT, MIDDLE, RIGHT, SINGLE;

        @Override
        public String getSerializedName() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    enum Row implements StringRepresentable {
        HEARTH, MANTEL, CHIMNEY, SHORT, GLAZED_HEARTH, UPPER_HEARTH;

        boolean showsFlame() {
            return this == HEARTH || this == SHORT || this == GLAZED_HEARTH;
        }

        @Override
        public String getSerializedName() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    record Layout(BlockPos anchor, int width, int height) {
        private int leftOfAnchor() {
            return (width - 1) / 2;
        }

        List<BlockPos> cells(Direction facing) {
            var right = facing.getCounterClockWise();
            var left = anchor.relative(right, -leftOfAnchor());
            var cells = new ArrayList<BlockPos>(width * height);
            for (int row = 0; row < height; row++) {
                for (int col = 0; col < width; col++) {
                    cells.add(left.relative(right, col).above(row));
                }
            }
            return cells;
        }

        BlockState stateAt(BlockState base, BlockPos cell) {
            var right = base.getValue(FACING).getCounterClockWise();
            int col = leftOfAnchor() + (cell.getX() - anchor.getX()) * right.getStepX()
                + (cell.getZ() - anchor.getZ()) * right.getStepZ();
            int row = cell.getY() - anchor.getY();
            var edge = width == 1 ? Column.SINGLE : col == 0 ? Column.LEFT : col == width - 1 ? Column.RIGHT : Column.MIDDLE;
            var band = switch (row) {
                case 0 -> height == 1 ? Row.SHORT : Row.GLAZED_HEARTH;
                case 1 -> height == 2 ? Row.MANTEL : Row.UPPER_HEARTH;
                case 2 -> Row.MANTEL;
                default -> Row.CHIMNEY;
            };
            return base.setValue(COLUMN, edge).setValue(ROW, band);
        }
    }
}
