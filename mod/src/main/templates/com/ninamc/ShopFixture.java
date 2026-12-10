package com.ninamc;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.stream.Stream;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUtils;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.BlockItemStateProperties;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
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

class ShopFixture extends HorizontalDirectionalBlock {
    static final IntegerProperty STYLE = IntegerProperty.create("style", 0, ${shopMaxStyle});
    private static final List<Design> DESIGNS = Stream.of(${shopDefinitions}).flatMap(List::stream).toList();
    private static final Map<String, ShopFixture> BLOCKS = new LinkedHashMap<>();
    private final Design design;

    ShopFixture(Properties properties, Design design) {
        super(properties);
        this.design = design;
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH)
            .setValue(styleProperty(), 0).setValue(FurnitureAppearance.COLOR, FurnitureAppearance.Palette.ORIGINAL)
            .setValue(BlockStateProperties.LIT, true));
    }

    ${shopDefinitionMethods}

    static void register() {
        var furnishings = ResourceKey.create(Registries.CREATIVE_MODE_TAB, Platform.minecraftId("functional_blocks"));
        var materials = ResourceKey.create(Registries.CREATIVE_MODE_TAB, Platform.minecraftId("building_blocks"));
        for (var design : DESIGNS) {
            var key = ResourceKey.create(Registries.BLOCK, Platform.id(design.id));
            var styleProperty = design.behavior == Behavior.ASSEMBLY || design.behavior == Behavior.FOUNTAIN || design.behavior == Behavior.ESTATE_GATE
                ? HospitalAssembly.STYLE : STYLE;
            var properties = Properties.of().setId(key).strength(1.0F).sound(design.sound)
                .pushReaction(PushReaction.${christmasTreePushReaction})
                .lightLevel(state -> state.getValue(BlockStateProperties.LIT) ? design.variant(state.getValue(styleProperty)).light : 0);
            if (!design.fullCube) {
                properties.noOcclusion();
            }
            if (!design.solid) {
                properties.noCollision();
            }
            var block = switch (design.behavior) {
                case SIGN -> new ShopSign(properties, design);
                case DISPLAY -> new ShopDisplay(properties, design);
                case ASSEMBLY, FOUNTAIN, FLORAL_ASSEMBLY, SEATING_ASSEMBLY, ESTATE_GATE -> HospitalAssembly.create(properties, design);
                case VASE -> new FlowerVase(properties, design);
                case XRAY -> new XrayViewer(properties, design);
                default -> new ShopFixture(properties, design);
            };
            Registry.register(BuiltInRegistries.BLOCK, key, block);
            BLOCKS.put(design.id, block);
            var itemKey = ResourceKey.create(Registries.ITEM, Platform.id(design.id));
            var itemProperties = new Item.Properties().setId(itemKey).useBlockDescriptionPrefix();
            var item = Registry.register(BuiltInRegistries.ITEM, itemKey, switch (design.behavior) {
                case STETHOSCOPE -> new Stethoscope(block, itemProperties);
                default -> design.category == null ? new BlockItem(block, itemProperties) : new CommercialItem(block, itemProperties);
            });
            item.registerBlocks(Item.BY_BLOCK, item);
            if (design.category == null) {
                CreativeModeTabEvents.modifyOutputEvent(design.fullCube ? materials : furnishings)
                    .register(output -> output.accept(item));
            }
        }
    }

    static Stream<String> commercialIds() {
        return DESIGNS.stream().filter(design -> design.category != null).map(Design::id);
    }

    static void commercialItems(String category, Consumer<ItemStack> output) {
        for (var block : BLOCKS.values()) {
            if (!category.equals(block.design.category)) {
                continue;
            }
            for (int style = 0; style < block.design.variants.size(); style++) {
                var stack = new ItemStack(block);
                stack.set(DataComponents.BLOCK_STATE, BlockItemStateProperties.EMPTY
                    .with(block.styleProperty(), style).with(FurnitureAppearance.COLOR, FurnitureAppearance.Palette.ORIGINAL));
                output.accept(stack);
            }
        }
    }

    private static final class CommercialItem extends BlockItem {
        private final ShopFixture fixture;

        CommercialItem(ShopFixture fixture, Item.Properties properties) {
            super(fixture, properties);
            this.fixture = fixture;
        }

        @Override
        public Component getName(ItemStack stack) {
            var kind = FurnitureAppearance.Kind.of(fixture.defaultBlockState());
            var state = stack.getOrDefault(DataComponents.BLOCK_STATE, BlockItemStateProperties.EMPTY);
            var selected = state.get(fixture.styleProperty());
            int index = fixture.styleIndex(selected == null ? 0 : selected);
            var style = Component.translatable("nina_mc_mod.furniture." + kind.id + "." + kind.styles.get(index));
            return Component.translatable("nina_mc_mod.commercial.item", style, super.getName(stack));
        }
    }

    static ShopFixture block(String id) {
        return BLOCKS.get(id);
    }

    static Block[] blocks() {
        return BLOCKS.values().toArray(Block[]::new);
    }

    final String fixtureId() {
        return design.id;
    }

    static int tint(BlockState state) {
        var palette = state.getValue(FurnitureAppearance.COLOR);
        return palette == FurnitureAppearance.Palette.ORIGINAL ? 0xffffffff : 0xff000000 | palette.rgb;
    }

    final boolean isCommercial() {
        return design.category != null;
    }

    final boolean hasSeat() {
        return design.behavior == Behavior.SEAT || design.behavior == Behavior.SEATING_ASSEMBLY;
    }

    final int styleIndex(int index) {
        return design.styleIndex(index);
    }

    @Override
    protected InteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                                          Player player, InteractionHand hand, BlockHitResult hit) {
        if (design.behavior == Behavior.ELEVATOR && HospitalTransport.isPlacementItem(stack)) {
            return InteractionResult.PASS;
        }
        if (design.behavior != Behavior.WATER || !stack.is(Items.GLASS_BOTTLE)
            || player.isSpectator() || player.isShiftKeyDown()) {
            return super.useItemOn(stack, state, level, pos, player, hand, hit);
        }
        if (level instanceof ServerLevel world && world.mayInteract(player, pos)) {
            var water = PotionContents.createItemStack(Items.POTION, Potions.WATER);
            player.setItemInHand(hand, ItemUtils.createFilledResult(stack, player, water));
            world.playSound(null, pos, SoundEvents.BOTTLE_FILL, SoundSource.BLOCKS, 0.45F, 1.12F);
        }
        return InteractionResult.SUCCESS;
    }

    protected IntegerProperty styleProperty() {
        return STYLE;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, styleProperty(), FurnitureAppearance.COLOR, BlockStateProperties.LIT);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        var face = context.getClickedFace();
        var facing = context.getHorizontalDirection().getOpposite();
        switch (design.mount) {
            case WALL -> {
                if (!face.getAxis().isHorizontal()) {
                    return null;
                }
                facing = face;
            }
            case CEILING -> {
                if (face != Direction.DOWN) {
                    return null;
                }
            }
            case FLOOR_OR_WALL -> {
                if (face.getAxis().isHorizontal()) {
                    facing = face;
                }
            }
            default -> { }
        }
        var state = defaultBlockState().setValue(FACING, facing);
        return canSurvive(state, context.getLevel(), context.getClickedPos()) ? state : null;
    }

    @Override
    protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        var facing = state.getValue(FACING);
        return switch (design.mount) {
            case FREE -> true;
            case WALL -> supported(level, pos, facing);
            case CEILING -> supported(level, pos, Direction.DOWN);
            case FLOOR, SURFACE -> supported(level, pos, Direction.UP);
            case FLOOR_OR_WALL -> supported(level, pos, Direction.UP) || supported(level, pos, facing);
        };
    }

    private static boolean supported(LevelReader level, BlockPos pos, Direction face) {
        var support = pos.relative(face.getOpposite());
        var state = level.getBlockState(support);
        return state.isFaceSturdy(level, support, face, SupportType.CENTER)
            || face == Direction.UP && state.getBlock() instanceof ShopFixture fixture && fixture.design.surface;
    }

    @Override
    protected BlockState updateShape(BlockState state, LevelReader level, ScheduledTickAccess ticks, BlockPos pos,
                                     Direction direction, BlockPos neighbor, BlockState neighborState, RandomSource random) {
        return canSurvive(state, level, pos)
            ? super.updateShape(state, level, ticks, pos, direction, neighbor, neighborState, random)
            : Blocks.AIR.defaultBlockState();
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (player.isSpectator() || player.isShiftKeyDown()) {
            return InteractionResult.PASS;
        }
        if (design.id.equals("shop_checkout_counter")
            && FurnitureAppearance.Kind.SHOP_CHECKOUT_COUNTER.styles.get(styleIndex(state.getValue(STYLE)))
                .equals("hospital_ct_console")) {
            if (level instanceof ServerLevel world && player instanceof ServerPlayer viewer && world.mayInteract(viewer, pos)) {
                HospitalAssembly.toggleNearbyScanner(world, pos, viewer);
            }
            return InteractionResult.SUCCESS;
        }
        return switch (design.behavior) {
            case BELL -> {
                level.playSound(player, pos, SoundEvents.NOTE_BLOCK_BELL.value(), SoundSource.BLOCKS, 0.55F, 1.65F);
                yield InteractionResult.SUCCESS;
            }
            case CALL_BELL -> {
                if (level instanceof ServerLevel world && player instanceof ServerPlayer caller
                    && world.mayInteract(caller, pos) && HospitalRecovery.callForCare(caller)) {
                    world.playSound(null, pos, SoundEvents.NOTE_BLOCK_BELL.value(), SoundSource.BLOCKS, 0.55F, 1.9F);
                }
                yield InteractionResult.SUCCESS;
            }
            case SEAT -> {
                if (level instanceof ServerLevel world && player instanceof ServerPlayer rider && world.mayInteract(rider, pos)) {
                    DiningSeat.sit(world, pos, state.getValue(FACING), rider, design.seatHeight, design.seatForward);
                }
                yield InteractionResult.SUCCESS;
            }
            case LAMP -> {
                if (level instanceof ServerLevel world && world.mayInteract(player, pos)) {
                    if (design.id.equals("xiaobuwan_campus_screen")) {
                        toggleCampusDisplay(world, pos, state, player);
                    } else if (design.id.equals("cinema_screen_panel")) {
                        toggleCinemaScreen(world, pos, state, player);
                    } else {
                        world.setBlockAndUpdate(pos, state.cycle(BlockStateProperties.LIT));
                    }
                }
                yield InteractionResult.SUCCESS;
            }
            case HANDRAIL -> {
                if (design.variant(state.getValue(STYLE)).offShapes == null) {
                    yield InteractionResult.PASS;
                }
                if (level instanceof ServerLevel world && world.mayInteract(player, pos)) {
                    var next = state.cycle(BlockStateProperties.LIT);
                    if (world.isUnobstructed(next, pos, CollisionContext.empty())) {
                        world.setBlockAndUpdate(pos, next);
                        world.playSound(null, pos, SoundEvents.IRON_TRAPDOOR_CLOSE, SoundSource.BLOCKS, 0.4F, 1.2F);
                    }
                }
                yield InteractionResult.SUCCESS;
            }
            case ELEVATOR -> {
                if (level instanceof ServerLevel world && player instanceof ServerPlayer rider
                    && world.mayInteract(rider, pos)) {
                    HospitalElevator.use(world, pos, state.getValue(FACING), rider, hit);
                }
                yield InteractionResult.SUCCESS;
            }
            case KIOSK -> {
                if (level instanceof ServerLevel world && player instanceof ServerPlayer visitor
                    && world.mayInteract(visitor, pos)) {
                    HospitalKiosk.issueTicket(world, visitor);
                }
                yield InteractionResult.SUCCESS;
            }
            default -> InteractionResult.PASS;
        };
    }

    private void toggleCinemaScreen(ServerLevel world, BlockPos pos, BlockState state, Player player) {
        var facing = state.getValue(FACING);
        var right = facing.getClockWise();
        var directions = List.of(right, right.getOpposite(), Direction.UP, Direction.DOWN);
        var visited = new HashSet<BlockPos>();
        var panels = new LinkedHashMap<BlockPos, BlockState>();
        var pending = new ArrayDeque<BlockPos>();
        pending.add(pos);
        visited.add(pos);
        while (!pending.isEmpty()) {
            var target = pending.removeFirst();
            if (!world.isLoaded(target)) {
                return;
            }
            var panel = world.getBlockState(target);
            if (!panel.is(this) || panel.getValue(FACING) != facing) {
                continue;
            }
            if (panels.size() == 16 * 9 || !world.mayInteract(player, target)) {
                return;
            }
            panels.put(target, panel);
            for (var direction : directions) {
                var neighbor = target.relative(direction);
                if (visited.add(neighbor)) {
                    pending.addLast(neighbor);
                }
            }
        }
        boolean lit = !state.getValue(BlockStateProperties.LIT);
        panels.forEach((target, panel) -> world.setBlockAndUpdate(target, panel.setValue(BlockStateProperties.LIT, lit)));
    }

    private void toggleCampusDisplay(ServerLevel world, BlockPos pos, BlockState state, Player player) {
        int style = state.getValue(STYLE);
        var facing = state.getValue(FACING);
        boolean lit = !state.getValue(BlockStateProperties.LIT);
        if (style < 3) {
            var right = facing.getCounterClockWise();
            var start = pos.relative(right.getOpposite(), style);
            for (int i = 0; i < 3; i++) {
                var target = start.relative(right, i);
                if (!world.isLoaded(target) || !world.mayInteract(player, target)) {
                    return;
                }
                var panel = world.getBlockState(target);
                if (!panel.is(this) || panel.getValue(FACING) != facing || panel.getValue(STYLE) != i) {
                    world.setBlockAndUpdate(pos, state.setValue(BlockStateProperties.LIT, lit));
                    return;
                }
            }
            for (int i = 0; i < 3; i++) {
                var target = start.relative(right, i);
                world.setBlockAndUpdate(target, world.getBlockState(target).setValue(BlockStateProperties.LIT, lit));
            }
            return;
        }
        world.setBlockAndUpdate(pos, state.setValue(BlockStateProperties.LIT, lit));
    }

    @Override
    protected ItemStack getCloneItemStack(LevelReader level, BlockPos pos, BlockState state, boolean includeData) {
        var stack = new ItemStack(this);
        stack.set(DataComponents.BLOCK_STATE, BlockItemStateProperties.EMPTY
            .with(styleProperty(), styleIndex(state.getValue(styleProperty()))).with(FurnitureAppearance.COLOR, state));
        return stack;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return design.variant(state.getValue(STYLE)).shape(state);
    }

    @Override
    protected BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    protected BlockState mirror(BlockState state, Mirror mirror) {
        return rotate(state, mirror.getRotation(state.getValue(FACING)));
    }

    ${shopFixtureCodec}

    enum Mount { FLOOR, WALL, CEILING, SURFACE, FLOOR_OR_WALL, FREE }

    enum Behavior {
        PLAIN, SIGN, DISPLAY, BELL, CALL_BELL, LAMP, WATER, SEAT, ASSEMBLY, XRAY, FOUNTAIN, FLORAL_ASSEMBLY, VASE,
        STETHOSCOPE, HANDRAIL, ELEVATOR, KIOSK, SEATING_ASSEMBLY, ESTATE_GATE
    }

    record Design(String id, Mount mount, SoundType sound, boolean solid, boolean fullCube, boolean surface,
                  Behavior behavior, String category, double seatHeight, double seatForward, List<Variant> variants) {
        int styleIndex(int index) {
            return index >= 0 && index < variants.size() ? index : 0;
        }

        Variant variant(int index) {
            return variants.get(styleIndex(index));
        }
    }

    record Variant(Map<Direction, VoxelShape> shapes, Map<Direction, VoxelShape> offShapes, int light) {
        Variant(VoxelShape outline, int light) {
            this(Shapes.rotateHorizontal(outline), null, light);
        }

        Variant(VoxelShape outline, VoxelShape folded, int light) {
            this(Shapes.rotateHorizontal(outline), Shapes.rotateHorizontal(folded), light);
        }

        VoxelShape shape(BlockState state) {
            return (offShapes != null && !state.getValue(BlockStateProperties.LIT) ? offShapes : shapes)
                .get(state.getValue(FACING));
        }
    }
}
