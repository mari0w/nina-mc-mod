package com.ninamc;

import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentTarget;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.fabricmc.fabric.api.object.builder.v1.block.entity.FabricBlockEntityTypeBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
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
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.BlockItemStateProperties;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.SupportType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

final class NeonGarland extends Block implements EntityBlock {
    static final int NEON_RGB = ${garlandNeonRgb};
    static final int[] BULB_RGB = {${garlandBulbRgb}};
    private static final String TEXT = "nina_mc_mod.garland.";
    private static final AttachmentType<Selection> PENDING = AttachmentRegistry.create(Platform.id("neon_garland_pending"));
    private static final int CLEAR = UPDATE_ALL | UPDATE_SUPPRESS_DROPS | UPDATE_SKIP_BLOCK_ENTITY_SIDEEFFECTS;
    static final EnumProperty<Direction> FACE = BlockStateProperties.FACING;
    static final BooleanProperty PRIMARY = BooleanProperty.create("primary");
    static final BooleanProperty LIT = BlockStateProperties.LIT;
    static final EnumProperty<GarlandMode> MODE = EnumProperty.create("mode", GarlandMode.class);
    private static final java.util.Map<Direction, VoxelShape> SHAPES = java.util.Map.of(
        Direction.UP, box(6.75, 0, 6.75, 9.25, 2.25, 9.25),
        Direction.DOWN, box(6.75, 13.75, 6.75, 9.25, 16, 9.25),
        Direction.NORTH, box(6.75, 6.75, 13.75, 9.25, 9.25, 16),
        Direction.SOUTH, box(6.75, 6.75, 0, 9.25, 9.25, 2.25),
        Direction.WEST, box(13.75, 6.75, 6.75, 16, 9.25, 9.25),
        Direction.EAST, box(0, 6.75, 6.75, 2.25, 9.25, 9.25));
    static final NeonGarland BLOCK = create();
    static final BlockEntityType<GarlandEndpoint> ENDPOINT_TYPE = Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE,
        Platform.id("neon_garland"), FabricBlockEntityTypeBuilder.create(GarlandEndpoint::new, BLOCK).build());

    private NeonGarland(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACE, Direction.DOWN).setValue(PRIMARY, false)
            .setValue(LIT, true).setValue(MODE, GarlandMode.STEADY).setValue(style(), 0)
            .setValue(FurnitureAppearance.COLOR, FurnitureAppearance.Palette.ORIGINAL));
    }

    private static NeonGarland create() {
        var key = ResourceKey.create(Registries.BLOCK, Platform.id("neon_garland"));
        return Registry.register(BuiltInRegistries.BLOCK, key, new NeonGarland(Properties.of().setId(key)
            .strength(0.2f).noCollision().noOcclusion().sound(SoundType.LANTERN)
            .pushReaction(PushReaction.${christmasTreePushReaction}).lightLevel(state -> mode(state) == GarlandMode.OFF ? 0 : 15)));
    }

    static void register() {
        var key = ResourceKey.create(Registries.ITEM, Platform.id("neon_garland"));
        var item = new GarlandItem(new Item.Properties().setId(key).useBlockDescriptionPrefix());
        Registry.register(BuiltInRegistries.ITEM, key, item);
        item.registerBlocks(Item.BY_BLOCK, item);
        var tab = ResourceKey.create(Registries.CREATIVE_MODE_TAB, Platform.minecraftId("functional_blocks"));
        CreativeModeTabEvents.modifyOutputEvent(tab).register(output -> output.accept(item));
    }

    ${neonGarlandCodec}

    private static net.minecraft.world.level.block.state.properties.IntegerProperty style() {
        return FurnitureAppearance.Kind.NEON_GARLAND.style;
    }

    @Override
    public GarlandEndpoint newBlockEntity(BlockPos pos, BlockState state) {
        return new GarlandEndpoint(pos, state);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACE, PRIMARY, LIT, MODE, style(), FurnitureAppearance.COLOR);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPES.get(state.getValue(FACE));
    }

    @Override
    protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        var face = state.getValue(FACE);
        var support = pos.relative(face.getOpposite());
        return level.getBlockState(support).isFaceSturdy(level, support, face, SupportType.CENTER);
    }

    @Override
    protected BlockState updateShape(BlockState state, LevelReader level, ScheduledTickAccess ticks, BlockPos pos,
                                     Direction direction, BlockPos neighbor, BlockState neighborState, RandomSource random) {
        return direction == state.getValue(FACE).getOpposite() && !canSurvive(state, level, pos)
            ? Blocks.AIR.defaultBlockState() : state;
    }

    @Override
    protected ItemStack getCloneItemStack(LevelReader level, BlockPos pos, BlockState state, boolean includeData) {
        var stack = new ItemStack(this);
        stack.set(DataComponents.BLOCK_STATE, BlockItemStateProperties.EMPTY.with(style(), state)
            .with(FurnitureAppearance.COLOR, state));
        return stack;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player,
                                               BlockHitResult hit) {
        if (player.isSpectator() || player.isShiftKeyDown()) {
            return InteractionResult.PASS;
        }
        if (level instanceof ServerLevel world && player instanceof ServerPlayer viewer) {
            var peer = editablePeer(world, pos, viewer);
            if (peer != null) {
                GarlandMode next = mode(state).next();
                boolean lit = next != GarlandMode.OFF;
                for (var end : java.util.List.of(pos, peer)) {
                    var updated = world.getBlockState(end).setValue(LIT, lit).setValue(MODE, next);
                    world.setBlock(end, updated, UPDATE_CLIENTS);
                }
                world.playSound(null, pos, SoundEvents.LEVER_CLICK, SoundSource.BLOCKS, 0.35f, lit ? 1.1f : 0.8f);
                viewer.sendOverlayMessage(Component.translatable(TEXT + "mode." + next.getSerializedName()));
            }
        }
        return InteractionResult.SUCCESS;
    }

    static GarlandMode mode(BlockState state) {
        // Older worlds stored only the lit flag. Preserve turned-off strings on upgrade.
        return state.getValue(LIT) ? state.getValue(MODE) : GarlandMode.OFF;
    }

    static BlockPos editablePeer(ServerLevel level, BlockPos pos, ServerPlayer player) {
        if (!level.mayInteract(player, pos) || !(level.getBlockEntity(pos) instanceof GarlandEndpoint endpoint)
            || endpoint.peer() == null || !level.isLoaded(endpoint.peer()) || !level.mayInteract(player, endpoint.peer())) {
            return null;
        }
        return linked(level, endpoint) ? endpoint.peer() : null;
    }

    static void changeAppearance(ServerLevel level, BlockPos pos, ServerPlayer player, int style,
                                 FurnitureAppearance.Palette palette) {
        var peer = editablePeer(level, pos, player);
        if (peer == null) {
            return;
        }
        for (var end : java.util.List.of(pos, peer)) {
            var updated = level.getBlockState(end).setValue(style(), style).setValue(FurnitureAppearance.COLOR, palette);
            level.setBlock(end, updated, UPDATE_CLIENTS);
        }
    }

    private static boolean linked(ServerLevel level, GarlandEndpoint endpoint) {
        return level.getBlockEntity(endpoint.peer()) instanceof GarlandEndpoint other
            && endpoint.getBlockPos().equals(other.peer());
    }

    static void removePeer(ServerLevel level, GarlandEndpoint endpoint) {
        if (linked(level, endpoint)) {
            level.setBlock(endpoint.peer(), Blocks.AIR.defaultBlockState(), CLEAR);
        }
    }

    private static boolean available(ServerLevel level, ServerPlayer player, BlockPos pos, Direction face) {
        var support = pos.relative(face.getOpposite());
        return level.isInWorldBounds(pos) && level.isLoaded(pos) && level.isLoaded(support)
            && level.getWorldBorder().isWithinBounds(pos) && level.mayInteract(player, pos)
            && level.mayInteract(player, support) && level.getBlockState(pos).isAir()
            && BLOCK.canSurvive(BLOCK.defaultBlockState().setValue(FACE, face), level, pos);
    }

    private static boolean clearPath(ServerLevel level, ServerPlayer player, GarlandSpan span) {
        Vec3 start = span.start();
        int segments = span.segments();
        for (int step = 1; step <= segments; step++) {
            Vec3 from = start;
            Vec3 to = span.at((double) step / segments);
            boolean blocked = BlockGetter.traverseBlocks(from, to, level, (world, pos) -> {
                if (!world.isLoaded(pos) || !world.mayInteract(player, pos)) {
                    return Boolean.TRUE;
                }
                var shape = world.getBlockState(pos).getCollisionShape(world, pos);
                return shape.clip(from, to, pos) != null ? Boolean.TRUE : null;
            }, world -> Boolean.FALSE);
            if (blocked) {
                return false;
            }
            start = to;
        }
        return true;
    }

    private static boolean place(ServerLevel level, Selection start, BlockPos end, Direction endFace,
                                 BlockItemStateProperties appearance) {
        var pos = start.pos().pos();
        var color = appearance.get(FurnitureAppearance.COLOR);
        var selectedStyle = appearance.get(style());
        var base = BLOCK.defaultBlockState()
            .setValue(FurnitureAppearance.COLOR, color == null ? FurnitureAppearance.Palette.ORIGINAL : color)
            .setValue(style(), selectedStyle == null ? 0 : selectedStyle);
        var first = base.setValue(FACE, start.face()).setValue(PRIMARY, true);
        var last = base.setValue(FACE, endFace);
        if (!level.setBlock(pos, first, UPDATE_ALL)) {
            return false;
        }
        if (!level.setBlock(end, last, UPDATE_ALL)
            || !(level.getBlockEntity(pos) instanceof GarlandEndpoint anchor)
            || !(level.getBlockEntity(end) instanceof GarlandEndpoint tail)) {
            if (level.getBlockState(end) == last) {
                level.setBlock(end, Blocks.AIR.defaultBlockState(), CLEAR);
            }
            level.setBlock(pos, Blocks.AIR.defaultBlockState(), CLEAR);
            return false;
        }
        anchor.connect(end, endFace);
        tail.connect(pos, start.face());
        return true;
    }

    private record Selection(GlobalPos pos, Direction face) {
    }

    private static final class GarlandItem extends BlockItem {
        private GarlandItem(Item.Properties properties) {
            super(BLOCK, properties);
        }

        @Override
        public InteractionResult useOn(UseOnContext context) {
            var player = context.getPlayer();
            if (player == null || !player.getAbilities().mayBuild) {
                return InteractionResult.PASS;
            }
            if (!(player instanceof ServerPlayer viewer) || !(context.getLevel() instanceof ServerLevel world)) {
                return InteractionResult.SUCCESS;
            }
            var face = context.getClickedFace();
            var target = context.getClickedPos().relative(face);
            var attachments = (AttachmentTarget) viewer;
            var start = attachments.getAttached(PENDING);
            var selection = new Selection(GlobalPos.of(world.dimension(), target.immutable()), face);
            if (selection.equals(start)) {
                attachments.removeAttached(PENDING);
                return message(viewer, "cancelled");
            }
            if (!available(world, viewer, target, face)) {
                return message(viewer, "anchor_blocked");
            }
            if (start == null || !world.dimension().equals(start.pos().dimension())
                || !available(world, viewer, start.pos().pos(), start.face())) {
                attachments.setAttached(PENDING, selection);
                return message(viewer, "selected", GarlandSpan.MAX_LENGTH);
            }
            var span = GarlandSpan.between(start.pos().pos(), start.face(), target, face);
            if (!span.validLength()) {
                return message(viewer, "distance", GarlandSpan.MAX_LENGTH);
            }
            var appearance = FurnitureAppearance.placementProperties(context, FurnitureAppearance.Kind.NEON_GARLAND);
            if (!clearPath(world, viewer, span) || !NeonGarland.place(world, start, target, face, appearance)) {
                return message(viewer, "path_blocked");
            }
            attachments.removeAttached(PENDING);
            context.getItemInHand().consume(1, viewer);
            world.playSound(null, target, SoundEvents.LANTERN_PLACE, SoundSource.BLOCKS, 0.65f, 1.1f);
            return message(viewer, "placed");
        }

        private static InteractionResult message(ServerPlayer player, String key, Object... arguments) {
            player.sendOverlayMessage(Component.translatable(TEXT + key, arguments));
            return InteractionResult.SUCCESS;
        }
    }
}
