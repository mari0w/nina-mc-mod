package com.ninamc;

import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.particle.v1.FabricParticleTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Registry;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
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
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

final class Shower extends HorizontalDirectionalBlock {
    ${showerCodecField}
    private static final int HEAD = 2;
    private static final IntegerProperty PART = IntegerProperty.create("part", 0, HEAD);
    private static final BooleanProperty RUNNING = BooleanProperty.create("running");
    private static final VoxelShape RISER = box(7.25, 0, 13.8, 8.75, 16, 15.5);
    private static final List<Map<Direction, VoxelShape>> OUTLINES = List.of(
        Shapes.rotateHorizontal(Shapes.or(RISER, box(6.15, 0, 13.35, 9.85, 1, 15.9))),
        Shapes.rotateHorizontal(Shapes.or(RISER, box(4.55, 0.75, 11.95, 12.75, 12.5, 15.8))),
        Shapes.rotateHorizontal(Shapes.or(box(7.25, 0, 13.8, 8.75, 11.5, 15.5),
            box(7.15, 9.7, 6.65, 8.85, 11.5, 15.5), box(3.1, 8.7, 2.7, 12.9, 10.5, 12.25)))
    );
    static final SimpleParticleType DROP = FabricParticleTypes.simple();
    static final Shower BLOCK = create();

    private Shower(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH)
            .setValue(PART, 0).setValue(RUNNING, false)
            .setValue(FurnitureAppearance.Kind.SHOWER.style, 0)
            .setValue(FurnitureAppearance.COLOR, FurnitureAppearance.Palette.ORIGINAL));
    }

    private static Shower create() {
        var key = ResourceKey.create(Registries.BLOCK, Platform.id("shower"));
        var block = new Shower(Properties.of().setId(key).strength(1.5F).noOcclusion().noCollision()
            .sound(SoundType.METAL).pushReaction(PushReaction.${waystonePushReaction}));
        return Registry.register(BuiltInRegistries.BLOCK, key, block);
    }

    static void register() {
        var key = ResourceKey.create(Registries.ITEM, Platform.id("shower"));
        var item = new BlockItem(BLOCK, new Item.Properties().setId(key).useBlockDescriptionPrefix());
        Registry.register(BuiltInRegistries.ITEM, key, item);
        item.registerBlocks(Item.BY_BLOCK, item);
        Registry.register(BuiltInRegistries.PARTICLE_TYPE, Platform.id("shower_drop"), DROP);
    }

    ${blockCodec}

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, PART, RUNNING, FurnitureAppearance.Kind.SHOWER.style, FurnitureAppearance.COLOR);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        var level = context.getLevel();
        var base = context.getClickedPos();
        if (!level.getBlockState(base.below()).isFaceSturdy(level, base.below(), Direction.UP)) {
            return null;
        }
        for (int part = 1; part <= HEAD; part++) {
            var pos = base.above(part);
            if (!level.isInWorldBounds(pos) || !level.getBlockState(pos).isAir()
                || context.getPlayer() != null && !level.mayInteract(context.getPlayer(), pos)) {
                return null;
            }
        }
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
        if (level instanceof ServerLevel) {
            for (int part = 1; part <= HEAD; part++) {
                level.setBlock(pos.above(part), state.setValue(PART, part), UPDATE_CLIENTS);
            }
        }
    }

    static BlockPos root(BlockPos pos, BlockState state) {
        return pos.below(state.getValue(PART));
    }

    private static boolean matches(BlockState state, int part, Direction facing) {
        return state.is(BLOCK) && state.getValue(PART) == part && state.getValue(FACING) == facing;
    }

    private static boolean canChange(ServerLevel level, BlockPos root, ServerPlayer player, Direction facing) {
        for (int part = 0; part <= HEAD; part++) {
            var pos = root.above(part);
            if (!matches(level.getBlockState(pos), part, facing) || !level.mayInteract(player, pos)) {
                return false;
            }
        }
        return true;
    }

    static void changeAppearance(ServerPlayer player, ServerLevel level, BlockPos root, int style,
                                 FurnitureAppearance.Palette color) {
        var facing = level.getBlockState(root).getValue(FACING);
        if (!canChange(level, root, player, facing)) {
            return;
        }
        for (int part = 0; part <= HEAD; part++) {
            var pos = root.above(part);
            var updated = level.getBlockState(pos).setValue(FurnitureAppearance.Kind.SHOWER.style, style)
                .setValue(FurnitureAppearance.COLOR, color);
            level.setBlock(pos, updated, UPDATE_CLIENTS | UPDATE_KNOWN_SHAPE);
        }
    }

    @Override
    protected void affectNeighborsAfterRemoval(BlockState state, ServerLevel level, BlockPos pos, boolean movedByPiston) {
        super.affectNeighborsAfterRemoval(state, level, pos, movedByPiston);
        if (level.getBlockState(pos).is(this)) {
            return;
        }
        var root = root(pos, state);
        for (int part = 0; part <= HEAD; part++) {
            var other = root.above(part);
            if (!other.equals(pos) && matches(level.getBlockState(other), part, state.getValue(FACING))) {
                level.setBlock(other, Blocks.AIR.defaultBlockState(), UPDATE_CLIENTS | UPDATE_KNOWN_SHAPE);
            }
        }
    }

    @Override
    protected BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    protected BlockState mirror(BlockState state, Mirror mirror) {
        return rotate(state, mirror.getRotation(state.getValue(FACING)));
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return OUTLINES.get(state.getValue(PART)).get(state.getValue(FACING));
    }

    @Override
    protected InteractionResult useItemOn(ItemStack item, BlockState state, Level level, BlockPos pos, Player player,
                                          InteractionHand hand, BlockHitResult hit) {
        return hand == InteractionHand.MAIN_HAND ? useWithoutItem(state, level, pos, player, hit) : InteractionResult.PASS;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (player.isSpectator() || player.isShiftKeyDown()) {
            return InteractionResult.PASS;
        }
        if (level instanceof ServerLevel world && player instanceof ServerPlayer viewer) {
            var root = root(pos, state);
            if (canChange(world, root, viewer, state.getValue(FACING))) {
                boolean running = !world.getBlockState(root).getValue(RUNNING);
                for (int part = 0; part <= HEAD; part++) {
                    var target = root.above(part);
                    world.setBlock(target, world.getBlockState(target).setValue(RUNNING, running),
                        UPDATE_CLIENTS | UPDATE_KNOWN_SHAPE);
                }
                if (running) {
                    world.scheduleTick(root.above(HEAD), this, 1);
                }
            }
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (!state.getValue(RUNNING) || state.getValue(PART) != HEAD) {
            return;
        }
        var facing = state.getValue(FACING);
        double x = pos.getX() + 0.5 + facing.getStepX() * 0.055;
        double z = pos.getZ() + 0.5 + facing.getStepZ() * 0.055;
        level.sendParticles(${showerWaterParticle}, x, pos.getY() + 0.535, z, 10, 0.12, 0.023, 0.12, 0);
        level.scheduleTick(pos, this, 1);
    }
}
