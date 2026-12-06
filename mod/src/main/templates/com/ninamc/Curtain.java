package com.ninamc;

import java.util.List;
import java.util.Map;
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

final class Curtain extends HorizontalDirectionalBlock implements EntityBlock {
    ${curtainCodecField}
    static final int DEFAULT_SIZE = 3;
    static final int MAX_SIZE = 8;
    static final EnumProperty<Column> COLUMN = EnumProperty.create("column", Column.class);
    static final EnumProperty<Row> ROW = EnumProperty.create("row", Row.class);
    private static final Map<Direction, VoxelShape> RAIL = oriented(box(0, 5.4, 11, 16, 7.4, 16));
    private static final Map<Direction, VoxelShape> CLOSED_TOP = oriented(box(0, 0, 11, 16, 7.4, 16));
    private static final Map<Direction, VoxelShape> CLOSED_BODY = oriented(box(0, 0, 11, 16, 16, 16));
    private static final Map<Direction, VoxelShape> LEFT_GATHER = oriented(box(10.5, 0, 11, 16, 16, 16));
    private static final Map<Direction, VoxelShape> RIGHT_GATHER = oriented(box(0, 0, 11, 5.5, 16, 16));
    private static final Map<Direction, VoxelShape> LEFT_TOP = oriented(box(10.5, 0, 11, 16, 5.4, 16));
    private static final Map<Direction, VoxelShape> RIGHT_TOP = oriented(box(0, 0, 11, 5.5, 5.4, 16));
    private static final int PART_UPDATE = UPDATE_CLIENTS | UPDATE_KNOWN_SHAPE;
    static final Curtain BLOCK = create();
    static final BlockEntityType<CurtainPart> PART_TYPE = Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE,
        Platform.id("curtain"), FabricBlockEntityTypeBuilder.create(CurtainPart::new, BLOCK).build());

    private Curtain(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH)
            .setValue(COLUMN, Column.MIDDLE).setValue(ROW, Row.TOP)
            .setValue(BlockStateProperties.OPEN, false)
            .setValue(FurnitureAppearance.Kind.CURTAIN.style, 0)
            .setValue(FurnitureAppearance.COLOR, FurnitureAppearance.Palette.ORIGINAL));
    }

    private static Curtain create() {
        var key = ResourceKey.create(Registries.BLOCK, Platform.id("curtain"));
        return Registry.register(BuiltInRegistries.BLOCK, key, new Curtain(
            Properties.of().setId(key).strength(0.4f).noCollision().sound(SoundType.WOOL)
                .pushReaction(PushReaction.${christmasTreePushReaction})));
    }

    static void register() {
        var key = ResourceKey.create(Registries.ITEM, Platform.id("curtain"));
        var item = new BlockItem(BLOCK, new Item.Properties().setId(key).useBlockDescriptionPrefix());
        Registry.register(BuiltInRegistries.ITEM, key, item);
        item.registerBlocks(Item.BY_BLOCK, item);
    }

    ${blockCodec}

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new CurtainPart(pos, state);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, COLUMN, ROW, BlockStateProperties.OPEN,
            FurnitureAppearance.Kind.CURTAIN.style, FurnitureAppearance.COLOR);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        var side = context.getClickedFace();
        var facing = side.getAxis().isHorizontal() ? side : context.getHorizontalDirection().getOpposite();
        var layout = layoutFromItem(context.getItemInHand(), context.getClickedPos());
        var level = context.getLevel();
        for (var cell : layout.cells(facing)) {
            if (!level.isInWorldBounds(cell) || !level.isLoaded(cell)
                || !cell.equals(layout.anchor()) && !level.getBlockState(cell).isAir()
                || context.getPlayer() != null && !level.mayInteract(context.getPlayer(), cell)) {
                return null;
            }
        }
        return layout.stateAt(defaultBlockState().setValue(FACING, facing), layout.anchor());
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
        if (level instanceof ServerLevel world) {
            writeLayout(world, layoutFromItem(stack, pos), state);
        }
    }

    @Override
    protected List<ItemStack> getDrops(BlockState state, LootParams.Builder params) {
        var items = super.getDrops(state, params);
        if (!items.isEmpty() && params.create(LootContextParamSets.BLOCK).contextMap().get(LootContextParams.BLOCK_ENTITY)
            instanceof CurtainPart part && part.layout() != null) {
            var dimensions = new CompoundTag();
            dimensions.putInt("width", part.layout().width());
            dimensions.putInt("height", part.layout().height());
            for (var stack : items) {
                if (stack.is(asItem())) {
                    stack.set(DataComponents.CUSTOM_DATA, CustomData.of(dimensions));
                }
            }
        }
        return items;
    }

    private static Layout layoutFromItem(ItemStack stack, BlockPos anchor) {
        var data = stack.get(DataComponents.CUSTOM_DATA);
        return data == null ? new Layout(anchor.immutable(), DEFAULT_SIZE, DEFAULT_SIZE)
            : Layout.fromTag(anchor, data.copyTag());
    }

    @Override
    protected InteractionResult useItemOn(ItemStack held, BlockState state, Level level, BlockPos pos,
                                           Player player, InteractionHand hand, BlockHitResult hit) {
        return useWithoutItem(state, level, pos, player, hit);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (player.isShiftKeyDown() || player.isSpectator()) {
            return InteractionResult.PASS;
        }
        if (player instanceof ServerPlayer viewer && level instanceof ServerLevel world
            && world.getBlockEntity(pos) instanceof CurtainPart part && part.layout() != null) {
            var layout = part.layout();
            var facing = state.getValue(FACING);
            if (canWrite(world, viewer, layout, layout, facing)) {
                writeLayout(world, layout, state.cycle(BlockStateProperties.OPEN));
            }
        }
        return InteractionResult.SUCCESS;
    }

    static void changeAppearance(ServerLevel level, ServerPlayer player, CurtainPart part, BlockState state,
                                 int style, FurnitureAppearance.Palette palette, int width, int height) {
        var current = part.layout();
        if (current == null || !validSize(width) || !validSize(height)) {
            return;
        }
        var updated = new Layout(current.anchor(), width, height);
        var facing = state.getValue(FACING);
        if (!canWrite(level, player, current, updated, facing)) {
            player.sendOverlayMessage(Component.translatable("nina_mc_mod.furniture.curtain.blocked"));
            return;
        }
        writeLayout(level, updated, state.setValue(FurnitureAppearance.Kind.CURTAIN.style, style)
            .setValue(FurnitureAppearance.COLOR, palette));
        var retained = updated.cells(facing);
        for (var cell : current.cells(facing)) {
            if (!retained.contains(cell)) {
                clearPart(level, cell);
            }
        }
    }

    private static boolean canWrite(ServerLevel level, ServerPlayer player, Layout current, Layout target, Direction facing) {
        var currentCells = current.cells(facing);
        for (var cell : currentCells) {
            if (!level.isLoaded(cell) || !level.mayInteract(player, cell) || !linked(level, cell, current)) {
                return false;
            }
        }
        for (var cell : target.cells(facing)) {
            if (!level.isInWorldBounds(cell) || !level.isLoaded(cell) || !level.mayInteract(player, cell)
                || !currentCells.contains(cell) && !level.getBlockState(cell).isAir()) {
                return false;
            }
        }
        return true;
    }

    private static boolean linked(ServerLevel level, BlockPos cell, Layout layout) {
        return level.getBlockEntity(cell) instanceof CurtainPart part && layout.equals(part.layout());
    }

    private static void writeLayout(ServerLevel level, Layout layout, BlockState common) {
        var facing = common.getValue(FACING);
        for (var cell : layout.cells(facing)) {
            level.setBlock(cell, layout.stateAt(common, cell), PART_UPDATE);
            if (level.getBlockEntity(cell) instanceof CurtainPart part) {
                part.setLayout(layout);
            }
        }
    }

    static void removeOtherParts(ServerLevel level, Layout layout, BlockPos removed, BlockState state) {
        var cells = layout.cells(state.getValue(FACING));
        if (!cells.contains(removed)) {
            return;
        }
        for (var cell : cells) {
            if (!cell.equals(removed) && linked(level, cell, layout)) {
                clearPart(level, cell);
            }
        }
    }

    private static void clearPart(ServerLevel level, BlockPos cell) {
        level.setBlock(cell, Blocks.AIR.defaultBlockState(), PART_UPDATE | UPDATE_SKIP_BLOCK_ENTITY_SIDEEFFECTS);
    }

    static boolean validSize(int size) {
        return size >= 1 && size <= MAX_SIZE;
    }

    static int savedSize(int size) {
        return validSize(size) ? size : DEFAULT_SIZE;
    }

    private static Map<Direction, VoxelShape> oriented(VoxelShape north) {
        return Shapes.rotateHorizontal(north);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        var facing = state.getValue(FACING);
        var row = state.getValue(ROW);
        boolean top = row == Row.TOP || row == Row.SHORT;
        if (!state.getValue(BlockStateProperties.OPEN)) {
            return (top ? CLOSED_TOP : CLOSED_BODY).get(facing);
        }
        var column = state.getValue(COLUMN);
        var shape = top ? RAIL.get(facing) : Shapes.empty();
        if (column == Column.LEFT || column == Column.SINGLE) {
            shape = Shapes.or(shape, (top ? LEFT_TOP : LEFT_GATHER).get(facing));
        }
        if (column == Column.RIGHT || column == Column.SINGLE) {
            shape = Shapes.or(shape, (top ? RIGHT_TOP : RIGHT_GATHER).get(facing));
        }
        return shape;
    }

    enum Column implements StringRepresentable {
        LEFT, MIDDLE, RIGHT, SINGLE;

        @Override
        public String getSerializedName() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    enum Row implements StringRepresentable {
        TOP, MIDDLE, TIE, HEM, SHORT;

        @Override
        public String getSerializedName() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    record Layout(BlockPos anchor, int width, int height) {
        private int leftOfAnchor() {
            return (width - 1) / 2;
        }

        List<BlockPos> cells(Direction facing) {
            var right = facing.getCounterClockWise();
            var left = anchor.relative(right, -leftOfAnchor());
            var cells = new java.util.ArrayList<BlockPos>(width * height);
            for (int row = 0; row < height; row++) {
                for (int column = 0; column < width; column++) {
                    cells.add(left.relative(right, column).below(row));
                }
            }
            return cells;
        }

        BlockState stateAt(BlockState base, BlockPos cell) {
            var right = base.getValue(FACING).getCounterClockWise();
            int column = leftOfAnchor() + (cell.getX() - anchor.getX()) * right.getStepX()
                + (cell.getZ() - anchor.getZ()) * right.getStepZ();
            int row = anchor.getY() - cell.getY();
            var edge = width == 1 ? Column.SINGLE : column == 0 ? Column.LEFT : column == width - 1 ? Column.RIGHT : Column.MIDDLE;
            var band = height == 1 ? Row.SHORT : row == 0 ? Row.TOP : row == height - 1 ? Row.HEM
                : row == (height - 1) / 2 ? Row.TIE : Row.MIDDLE;
            return base.setValue(COLUMN, edge).setValue(ROW, band);
        }

        static Layout fromTag(BlockPos pos, CompoundTag data) {
            return new Layout(pos.immutable(), savedSize(data.getIntOr("width", DEFAULT_SIZE)),
                savedSize(data.getIntOr("height", DEFAULT_SIZE)));
        }
    }
}
