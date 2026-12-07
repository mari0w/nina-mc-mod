package com.ninamc;

import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.fabricmc.fabric.api.object.builder.v1.block.entity.FabricBlockEntityTypeBuilder;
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
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.SupportType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

final class Television extends HorizontalDirectionalBlock implements EntityBlock {
    ${televisionCodecField}

    private static final String ID = "television";
    private static final FurnitureAppearance.Kind KIND = FurnitureAppearance.Kind.TELEVISION;
    static final int MAX_WIDTH = ${televisionMaxWidth};
    static final int MAX_HEIGHT = ${televisionMaxHeight};
    // The first three part values are the original one-row layouts. Larger values identify
    // a custom size and a position in that rectangle, so old saves keep their footprint.
    static final IntegerProperty PART = IntegerProperty.create("part", 0, ${televisionLastPart});
    private static final List<Size> SIZES = List.of(${televisionSizes});
    private static final int COMPACT_WALL = KIND.styles.indexOf("compact_wall");
    private static final int ASSEMBLY_UPDATE = UPDATE_CLIENTS | UPDATE_KNOWN_SHAPE;
    private static final List<Design> DESIGNS = List.of(
        ${televisionShapes}
    );
    private static final ResourceKey<Block> KEY = ResourceKey.create(Registries.BLOCK, Platform.id(ID));
    static final Television BLOCK = Registry.register(BuiltInRegistries.BLOCK, KEY, new Television(
        Properties.of().setId(KEY).strength(1.2F).noOcclusion().sound(SoundType.METAL)
            .pushReaction(PushReaction.${christmasTreePushReaction})
            .lightLevel(state -> state.getValue(BlockStateProperties.LIT) ? 12 : 0)
    ));
    static final BlockEntityType<TelevisionProgram> PROGRAM_TYPE = Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE,
        Platform.id(ID), FabricBlockEntityTypeBuilder.create(TelevisionProgram::new, BLOCK).build());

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
        TelevisionProgram.register();
    }

    ${blockCodec}

    @Override
    public TelevisionProgram newBlockEntity(BlockPos pos, BlockState state) {
        return state.getValue(PART) == size(state).firstPart ? new TelevisionProgram(pos, state) : null;
    }

    private record Design(boolean wallMounted, int presetWidth, int frameColor, double screenBottom, double screenTop,
                          double screenDepth, List<List<Map<Direction, VoxelShape>>> shapes) {
    }

    record Screen(double left, double right, double bottom, double top, double depth) {
    }

    static Screen screen(BlockState state) {
        var size = size(state);
        var design = design(state);
        double bezel = (size.width == 1 ? 1.1 : 0.85) + 0.42;
        return new Screen(bezel / 16, size.width - bezel / 16, design.screenBottom / 16,
            (design.screenTop + 16 * (size.height - 1)) / 16, design.screenDepth / 16);
    }

    record Size(int width, int height, int firstPart) {
        int area() {
            return width * height;
        }
    }

    private static Map<Direction, VoxelShape> oriented(VoxelShape first, VoxelShape... rest) {
        return Shapes.rotateHorizontal(Shapes.or(first, rest));
    }

    private static Design design(BlockState state) {
        return DESIGNS.get(state.getValue(KIND.style));
    }

    static int frameColor(BlockState state) {
        var palette = state.getValue(FurnitureAppearance.COLOR);
        return palette == FurnitureAppearance.Palette.ORIGINAL ? design(state).frameColor : 0xFF000000 | palette.rgb;
    }

    static int presetWidth(int style) {
        return DESIGNS.get(style).presetWidth;
    }

    static boolean validSize(int width, int height) {
        return width >= 1 && width <= MAX_WIDTH && height >= 1 && height <= MAX_HEIGHT;
    }

    private static int sizeIndex(int width, int height) {
        return (height - 1) * MAX_WIDTH + width - 1;
    }

    static int itemPart(int style, int width, int height) {
        if (!validSize(width, height) || width == presetWidth(style) && height == 1) {
            return 0;
        }
        return SIZES.get(sizeIndex(width, height)).firstPart;
    }

    static Size size(BlockState state) {
        return size(state.getValue(PART), state.getValue(KIND.style));
    }

    private static Size size(int part, int style) {
        if (part < MAX_WIDTH) {
            return new Size(presetWidth(style), 1, 0);
        }
        for (var size : SIZES) {
            if (part < size.firstPart + size.area()) {
                return size;
            }
        }
        throw new IllegalArgumentException("Invalid television part: " + part);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, KIND.style, FurnitureAppearance.COLOR, PART, BlockStateProperties.LIT);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        var appearance = FurnitureAppearance.placementProperties(context, KIND);
        var style = appearance.get(KIND.style);
        var color = appearance.get(FurnitureAppearance.COLOR);
        var face = context.getClickedFace();
        var level = context.getLevel();
        var pos = context.getClickedPos();
        // Clicking a wall with an unconfigured item places the small wall-mounted model.
        int selected = style != null ? style : face.getAxis().isHorizontal() ? COMPACT_WALL : 0;
        var state = defaultBlockState().setValue(KIND.style, selected)
            .setValue(FurnitureAppearance.COLOR, color == null ? FurnitureAppearance.Palette.ORIGINAL : color);
        var savedPart = appearance.get(PART);
        if (savedPart != null) {
            state = state.setValue(PART, size(savedPart, selected).firstPart);
        }
        var facing = design(state).wallMounted && face.getAxis().isHorizontal()
            ? face : context.getHorizontalDirection().getOpposite();
        state = state.setValue(FACING, facing);
        if (style == null && selected == COMPACT_WALL && !canSurvive(state, level, pos)) {
            state = state.setValue(KIND.style, 0).setValue(FACING, context.getHorizontalDirection().getOpposite());
        }
        return canFit(level, pos, null, state, context.getPlayer()) ? state : null;
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
        if (level instanceof ServerLevel world) {
            writeAssembly(world, pos, state);
        }
    }

    @Override
    protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        var size = size(state);
        if (!design(state).wallMounted && state.getValue(PART) - size.firstPart >= size.width) {
            return true;
        }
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
        var size = size(state);
        int part = state.getValue(PART) - size.firstPart;
        var parts = design(state).shapes.get(sizeIndex(size.width, size.height));
        return part < parts.size() ? parts.get(part).get(state.getValue(FACING)) : Shapes.empty();
    }

    @Override
    protected BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    protected BlockState mirror(BlockState state, Mirror mirror) {
        if (mirror == Mirror.NONE) {
            return state;
        }
        var size = size(state);
        int part = state.getValue(PART) - size.firstPart;
        int rowStart = part / size.width * size.width;
        int mirroredPart = rowStart + size.width - 1 - part % size.width;
        return state.setValue(FACING, mirror.mirror(state.getValue(FACING))).setValue(PART, size.firstPart + mirroredPart);
    }

    static BlockPos root(BlockPos pos, BlockState state) {
        var size = size(state);
        int part = state.getValue(PART) - size.firstPart;
        return pos.relative(state.getValue(FACING).getClockWise(), -(part % size.width)).below(part / size.width);
    }

    private static BlockPos position(BlockPos root, Direction facing, Size size, int index) {
        return root.relative(facing.getClockWise(), index % size.width).above(index / size.width);
    }

    private static boolean fitsWithin(int index, Size size, Size other) {
        return index % size.width < other.width && index / size.width < other.height;
    }

    static boolean canEdit(ServerLevel level, BlockPos root, BlockState base, ServerPlayer player) {
        if (!base.is(BLOCK)) {
            return false;
        }
        var size = size(base);
        if (base.getValue(PART) != size.firstPart) {
            return false;
        }
        var facing = base.getValue(FACING);
        for (int index = 0; index < size.area(); index++) {
            var pos = position(root, facing, size, index);
            if (!level.isLoaded(pos) || !level.mayInteract(player, pos)
                || level.getBlockState(pos) != base.setValue(PART, size.firstPart + index)) {
                return false;
            }
        }
        return true;
    }

    static void nextChannel(ServerLevel world, BlockPos root, BlockState base, ServerPlayer player) {
        if (!canEdit(world, root, base, player)) {
            return;
        }
        if (!base.getValue(BlockStateProperties.LIT)) {
            writeAssembly(world, root, base.setValue(BlockStateProperties.LIT, true));
        }
        var program = program(world, root);
        var channel = program.channel().next();
        program.select(channel, world.getGameTime());
        player.sendOverlayMessage(Component.translatable(channel.label()));
    }

    private static TelevisionProgram program(ServerLevel world, BlockPos root) {
        if (world.getBlockEntity(root) instanceof TelevisionProgram existing) {
            return existing;
        }
        // Existing televisions may have been saved before they had a block entity.
        var program = new TelevisionProgram(root, world.getBlockState(root));
        world.setBlockEntity(program);
        return program;
    }

    private boolean canFit(Level level, BlockPos root, Size previous, BlockState state, Player player) {
        var size = size(state);
        var facing = state.getValue(FACING);
        for (int index = 0; index < size.area(); index++) {
            var pos = position(root, facing, size, index);
            var segment = state.setValue(PART, size.firstPart + index);
            boolean existing = previous == null ? index == 0 : fitsWithin(index, size, previous);
            if (!level.isInWorldBounds(pos) || !level.isLoaded(pos) || !level.getWorldBorder().isWithinBounds(pos)
                || (player != null && !level.mayInteract(player, pos)) || (!existing && !level.getBlockState(pos).isAir())
                || !canSurvive(segment, level, pos) || !level.isUnobstructed(segment, pos, CollisionContext.empty())) {
                return false;
            }
        }
        return true;
    }

    static void changeAppearance(ServerLevel level, BlockPos root, BlockState base, ServerPlayer player, int style,
                                 FurnitureAppearance.Palette palette, int width, int height) {
        if (!validSize(width, height) || !canEdit(level, root, base, player)) {
            return;
        }
        var previous = size(base);
        var updated = base.setValue(KIND.style, style).setValue(PART, itemPart(style, width, height))
            .setValue(FurnitureAppearance.COLOR, palette);
        var next = size(updated);
        if ((style != base.getValue(KIND.style) || !previous.equals(next))
            && !BLOCK.canFit(level, root, previous, updated, player)) {
            player.sendOverlayMessage(Component.translatable("nina_mc_mod.furniture.television.blocked"));
            return;
        }
        writeAssembly(level, root, updated);
        var facing = base.getValue(FACING);
        for (int index = 0; index < previous.area(); index++) {
            if (!fitsWithin(index, previous, next)) {
                level.setBlock(position(root, facing, previous, index), Blocks.AIR.defaultBlockState(), ASSEMBLY_UPDATE);
            }
        }
    }

    private static void writeAssembly(ServerLevel level, BlockPos root, BlockState state) {
        var size = size(state);
        var facing = state.getValue(FACING);
        for (int index = 0; index < size.area(); index++) {
            level.setBlock(position(root, facing, size, index), state.setValue(PART, size.firstPart + index), ASSEMBLY_UPDATE);
        }
    }

    @Override
    protected void affectNeighborsAfterRemoval(BlockState state, ServerLevel level, BlockPos pos, boolean movedByPiston) {
        super.affectNeighborsAfterRemoval(state, level, pos, movedByPiston);
        if (level.getBlockState(pos).is(this)) {
            return;
        }
        var size = size(state);
        var root = root(pos, state);
        var base = state.setValue(PART, size.firstPart);
        // A removed edge may belong to the television's old size after a resize.
        if (state != base && level.getBlockState(root) != base) {
            return;
        }
        var facing = base.getValue(FACING);
        for (int index = 0; index < size.area(); index++) {
            var segment = position(root, facing, size, index);
            if (!segment.equals(pos) && level.getBlockState(segment) == base.setValue(PART, size.firstPart + index)) {
                level.setBlock(segment, Blocks.AIR.defaultBlockState(), UPDATE_ALL | UPDATE_SUPPRESS_DROPS);
            }
        }
    }

    @Override
    protected List<ItemStack> getDrops(BlockState state, LootParams.Builder params) {
        var drops = super.getDrops(state, params);
        for (var stack : drops) {
            if (stack.is(asItem())) {
                saveAppearance(stack, state);
            }
        }
        return drops;
    }

    @Override
    protected ItemStack getCloneItemStack(LevelReader level, BlockPos pos, BlockState state, boolean includeData) {
        var stack = new ItemStack(this);
        saveAppearance(stack, state);
        return stack;
    }

    private static void saveAppearance(ItemStack stack, BlockState state) {
        var appearance = stack.getOrDefault(DataComponents.BLOCK_STATE, BlockItemStateProperties.EMPTY);
        stack.set(DataComponents.BLOCK_STATE, appearance.with(KIND.style, state).with(FurnitureAppearance.COLOR, state)
            .with(PART, size(state).firstPart));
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
                if (lit) {
                    var program = program(world, root);
                    program.select(program.channel(), world.getGameTime());
                }
                world.playSound(null, pos, SoundEvents.LEVER_CLICK, SoundSource.BLOCKS, 0.3F, lit ? 1.12F : 0.83F);
            }
        }
        return InteractionResult.SUCCESS;
    }
}
