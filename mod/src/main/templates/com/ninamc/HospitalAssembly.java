package com.ninamc;

import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SupportType;
import net.minecraft.world.level.redstone.Orientation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

class HospitalAssembly extends ShopFixture {
    static final IntegerProperty STYLE = IntegerProperty.create("style", 0, 1);
    private static final IntegerProperty PART = IntegerProperty.create("part", 0, ${hospitalAssemblyLastPart});
    private static final int SYNC = UPDATE_CLIENTS | UPDATE_KNOWN_SHAPE;
    private static final Map<String, List<Part>> BLUEPRINTS = Map.ofEntries(${hospitalAssemblyDefinitions});
    private final List<Part> parts;

    static HospitalAssembly create(Properties properties, Design design) {
        if (design.behavior() == Behavior.ESTATE_GATE) {
            return design.id().equals("estate_driveway_gate") ? new DrivewayGate(properties, design) : new EstateGate(properties, design);
        }
        if (design.behavior() == Behavior.FOUNTAIN) {
            return new Fountain(properties, design);
        }
        if (design.behavior() == Behavior.FLORAL_ASSEMBLY) {
            return new FloralAssembly(properties, design);
        }
        if (design.behavior() == Behavior.SEATING_ASSEMBLY) {
            return new SeatingAssembly(properties, design);
        }
        return design.id().equals("hospital_ct_scanner") ? new Scanner(properties, design) : new HospitalAssembly(properties, design);
    }

    static void toggleNearbyScanner(ServerLevel world, BlockPos console, ServerPlayer player) {
        for (var pos : BlockPos.withinManhattan(console, 6)) {
            if (!world.isLoaded(pos)) {
                continue;
            }
            var state = world.getBlockState(pos);
            if (state.getBlock() instanceof Scanner scanner) {
                scanner.toggle(world, scanner.root(pos, state), player);
                return;
            }
        }
    }

    static boolean isScannerRoot(ServerLevel world, BlockPos root) {
        var state = world.getBlockState(root);
        return state.getBlock() instanceof Scanner scanner && state.getValue(scanner.partProperty()) == 0;
    }

    static void alignPatient(ServerLevel world, BlockPos root, CtSeat seat) {
        var state = world.getBlockState(root);
        if (state.getBlock() instanceof Scanner scanner) {
            seat.moveWithBed(state.getValue(FACING), scanner.travel(state) / (double) Scanner.STEPS);
        }
    }

    static void returnAfterAbandonedScan(ServerLevel world, BlockPos root) {
        var state = world.getBlockState(root);
        if (state.getBlock() instanceof Scanner scanner && ((HospitalAssembly) scanner).complete(world, root, state)) {
            scanner.writeAssembly(world, root, state.setValue(BlockStateProperties.LIT, false));
            world.scheduleTick(root, scanner, 2);
        }
    }

    private HospitalAssembly(Properties properties, Design design) {
        super(properties, design);
        this.parts = BLUEPRINTS.get(design.id());
    }

    @Override
    protected IntegerProperty styleProperty() {
        return STYLE;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(partProperty());
    }

    IntegerProperty partProperty() {
        return PART;
    }

    private Part part(BlockState state) {
        return parts.get(Math.min(state.getValue(partProperty()), parts.size() - 1));
    }

    final BlockPos root(BlockPos hit, BlockState state) {
        return hit.subtract(offset(part(state), state.getValue(FACING)));
    }

    private static BlockPos offset(Part part, Direction facing) {
        var right = facing.getClockWise();
        var back = facing.getOpposite();
        return new BlockPos(part.x * right.getStepX() + part.z * back.getStepX(), part.y,
            part.x * right.getStepZ() + part.z * back.getStepZ());
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        if (context.getClickedFace() != Direction.UP) {
            return null;
        }
        var root = context.getClickedPos();
        var level = context.getLevel();
        var player = context.getPlayer();
        var base = FurnitureAppearance.placementAppearance(defaultBlockState(), context)
            .setValue(FACING, context.getHorizontalDirection().getOpposite());
        for (int i = 0; i < parts.size(); i++) {
            var part = parts.get(i);
            var pos = root.offset(offset(part, base.getValue(FACING)));
            var state = base.setValue(partProperty(), i);
            if (!level.isInWorldBounds(pos) || !level.getWorldBorder().isWithinBounds(pos) || !level.isLoaded(pos)
                || (i != 0 && !level.getBlockState(pos).isAir()) || !level.getFluidState(pos).isEmpty()
                || (player != null && !level.mayInteract(player, pos)) || !canSurvive(state, level, pos)
                || !level.isUnobstructed(state, pos, CollisionContext.empty())) {
                return null;
            }
        }
        return base;
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
        if (level instanceof ServerLevel world) {
            writeAssembly(world, pos, state);
        }
    }

    @Override
    protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        if (!part(state).needsFloor) {
            return true;
        }
        var floor = pos.below();
        return level.getBlockState(floor).isFaceSturdy(level, floor, Direction.UP, SupportType.CENTER);
    }

    @Override
    protected BlockState updateShape(BlockState state, LevelReader level, ScheduledTickAccess ticks, BlockPos pos,
                                     Direction direction, BlockPos neighbor, BlockState neighborState, RandomSource random) {
        return direction == Direction.DOWN && !canSurvive(state, level, pos) ? Blocks.AIR.defaultBlockState() : state;
    }

    final boolean canEdit(ServerLevel world, BlockPos root, BlockState base, ServerPlayer player) {
        return complete(world, root, base) && parts.stream().allMatch(part ->
            world.mayInteract(player, root.offset(offset(part, base.getValue(FACING)))));
    }

    private boolean partsLoaded(ServerLevel world, BlockPos root, BlockState base) {
        return parts.stream().allMatch(part -> world.isLoaded(root.offset(offset(part, base.getValue(FACING)))));
    }

    private boolean complete(ServerLevel world, BlockPos root, BlockState base) {
        if (!base.is(this) || base.getValue(partProperty()) != 0) {
            return false;
        }
        for (int i = 1; i < parts.size(); i++) {
            var pos = root.offset(offset(parts.get(i), base.getValue(FACING)));
            if (!world.isLoaded(pos) || world.getBlockState(pos) != base.setValue(partProperty(), i)) {
                return false;
            }
        }
        return true;
    }

    final void changeAppearance(ServerLevel world, BlockPos root, BlockState base, ServerPlayer player, int style,
                                FurnitureAppearance.Palette palette) {
        if (!canEdit(world, root, base, player)) {
            return;
        }
        var next = base.setValue(styleProperty(), style).setValue(FurnitureAppearance.COLOR, palette);
        if (style == base.getValue(styleProperty()) || clearFor(world, root, next, null)) {
            writeAssembly(world, root, next);
        }
    }

    final void writeAssembly(ServerLevel world, BlockPos root, BlockState base) {
        for (int i = 0; i < parts.size(); i++) {
            world.setBlock(root.offset(offset(parts.get(i), base.getValue(FACING))), base.setValue(partProperty(), i), SYNC);
        }
    }

    private boolean clearFor(ServerLevel world, BlockPos root, BlockState next, Entity patient) {
        for (int i = 0; i < parts.size(); i++) {
            var pos = root.offset(offset(parts.get(i), next.getValue(FACING)));
            var state = next.setValue(partProperty(), i);
            var shape = collision(state);
            if (shape != collision(world.getBlockState(pos))
                && !world.isUnobstructed(patient, shape.move(pos.getX(), pos.getY(), pos.getZ()))) {
                return false;
            }
        }
        return true;
    }

    @Override
    protected void affectNeighborsAfterRemoval(BlockState state, ServerLevel world, BlockPos pos, boolean movedByPiston) {
        super.affectNeighborsAfterRemoval(state, world, pos, movedByPiston);
        if (world.getBlockState(pos).is(this)) {
            return;
        }
        var root = root(pos, state);
        var facing = state.getValue(FACING);
        for (int i = 0; i < parts.size(); i++) {
            var otherPos = root.offset(offset(parts.get(i), facing));
            var other = world.getBlockState(otherPos);
            if (other.is(this) && other.getValue(partProperty()) == i && other.getValue(FACING) == facing) {
                world.setBlock(otherPos, Blocks.AIR.defaultBlockState(), UPDATE_ALL | UPDATE_SUPPRESS_DROPS);
            }
        }
    }

    int travel(BlockState state) {
        return 0;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        var part = part(state);
        return part.outlines.isEmpty() ? collision(state)
            : part.outlines.get(styleIndex(state.getValue(styleProperty()))).get(state.getValue(FACING));
    }

    final VoxelShape collision(BlockState state) {
        return part(state).shapes.get(styleIndex(state.getValue(styleProperty()))).get(travel(state)).get(state.getValue(FACING));
    }

    private record Part(int x, int y, int z, boolean needsFloor, List<List<Map<Direction, VoxelShape>>> shapes,
                        List<Map<Direction, VoxelShape>> outlines) {
    }

    private static Map<Direction, VoxelShape> oriented(VoxelShape... boxes) {
        return Shapes.rotateHorizontal(Shapes.or(Shapes.empty(), boxes));
    }

    private static final class SeatingAssembly extends HospitalAssembly {
        private static final IntegerProperty SEAT_PART = IntegerProperty.create("part", 0, 2);
        private final double height;
        private final double forward;

        private SeatingAssembly(Properties properties, Design design) {
            super(properties, design);
            this.height = design.seatHeight();
            this.forward = design.seatForward();
        }

        @Override
        protected IntegerProperty styleProperty() {
            return ShopFixture.STYLE;
        }

        @Override
        IntegerProperty partProperty() {
            return SEAT_PART;
        }

        @Override
        protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
            return collision(state);
        }

        @Override
        protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
            if (player.isSpectator() || player.isShiftKeyDown()) {
                return InteractionResult.PASS;
            }
            if (level instanceof ServerLevel world && player instanceof ServerPlayer rider) {
                var origin = root(pos, state);
                if (canEdit(world, origin, world.getBlockState(origin), rider)) {
                    HospitalAssembly assembly = this;
                    var facing = state.getValue(FACING);
                    if (assembly.part(state).z() < 0) {
                        facing = facing.getCounterClockWise();
                    }
                    DiningSeat.sit(world, pos, facing, rider, height, forward);
                }
            }
            return InteractionResult.SUCCESS;
        }
    }

    private static final class FloralAssembly extends HospitalAssembly {
        private static final IntegerProperty FLORAL_PART = IntegerProperty.create("part", 0, 1);

        private FloralAssembly(Properties properties, Design design) {
            super(properties, design);
        }

        @Override
        protected IntegerProperty styleProperty() {
            return ShopFixture.STYLE;
        }

        @Override
        IntegerProperty partProperty() {
            return FLORAL_PART;
        }

        @Override
        protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
            return collision(state);
        }
    }

    private static final class Fountain extends HospitalAssembly {
        private Fountain(Properties properties, Design design) {
            super(properties, design);
        }

        @Override
        protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
            if (player.isSpectator() || player.isShiftKeyDown()) {
                return InteractionResult.PASS;
            }
            if (level instanceof ServerLevel world && player instanceof ServerPlayer editor) {
                var origin = root(pos, state);
                var base = world.getBlockState(origin);
                if (canEdit(world, origin, base, editor)) {
                    var next = base.cycle(BlockStateProperties.LIT);
                    writeAssembly(world, origin, next);
                    world.playSound(null, origin, SoundEvents.BUCKET_EMPTY, SoundSource.BLOCKS, 0.42F,
                        next.getValue(BlockStateProperties.LIT) ? 1.25F : 0.78F);
                }
            }
            return InteractionResult.SUCCESS;
        }

        @Override
        public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
            if (!state.getValue(BlockStateProperties.LIT)) {
                return;
            }
            var origin = root(pos, state);
            for (int i = 0; i < 5; i++) {
                double angle = random.nextDouble() * Math.PI * 2.0;
                double drift = 0.02 + random.nextDouble() * 0.045;
                level.addParticle(ParticleTypes.SPLASH, origin.getX() + 0.5, origin.getY() + 0.89,
                    origin.getZ() + 0.5, Math.cos(angle) * drift, 0.16 + random.nextDouble() * 0.05,
                    Math.sin(angle) * drift);
            }
        }
    }

    private static class EstateGate extends HospitalAssembly {
        private static final int STEPS = ${hospitalScannerSteps};
        private static final int HOLD_TICKS = 100;
        private static final IntegerProperty GATE_PART = IntegerProperty.create("part", 0, ${estatePedestrianLastPart});
        private static final IntegerProperty TRAVEL = IntegerProperty.create("travel", 0, STEPS);

        private EstateGate(Properties properties, Design design) {
            super(properties, design);
            registerDefaultState(defaultBlockState().setValue(TRAVEL, 0).setValue(BlockStateProperties.LIT, false));
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            super.createBlockStateDefinition(builder);
            builder.add(TRAVEL);
        }

        @Override
        IntegerProperty partProperty() {
            return GATE_PART;
        }

        @Override
        int travel(BlockState state) {
            return state.getValue(TRAVEL);
        }

        @Override
        protected InteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                                              Player player, InteractionHand hand, BlockHitResult hit) {
            return hand == InteractionHand.MAIN_HAND ? useWithoutItem(state, level, pos, player, hit) : InteractionResult.PASS;
        }

        @Override
        protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos,
                                                   Player player, BlockHitResult hit) {
            if (player.isSpectator() || player.isShiftKeyDown()) {
                return InteractionResult.PASS;
            }
            if (level instanceof ServerLevel world && player instanceof ServerPlayer operator) {
                var origin = root(pos, state);
                var base = world.getBlockState(origin);
                if (canEdit(world, origin, base, operator)) {
                    startOpening(world, origin, base);
                }
            }
            return InteractionResult.SUCCESS;
        }

        @Override
        protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block neighbor,
                                       Orientation orientation, boolean movedByPiston) {
            if (level instanceof ServerLevel world) {
                var origin = root(pos, state);
                var base = world.getBlockState(origin);
                if (!super.complete(world, origin, base)) {
                    return;
                }
                if (!base.getValue(BlockStateProperties.LIT) && world.hasNeighborSignal(pos)) {
                    startOpening(world, origin, base);
                } else if (travel(base) == STEPS && base.getValue(BlockStateProperties.LIT)) {
                    world.scheduleTick(origin, this, HOLD_TICKS);
                }
            }
        }

        // A gate can take a signal on either side, including a powered block under the track.
        private boolean powered(ServerLevel world, BlockPos origin, BlockState base) {
            for (var part : super.parts) {
                if (world.hasNeighborSignal(origin.offset(offset(part, base.getValue(FACING))))) {
                    return true;
                }
            }
            return false;
        }

        private void startOpening(ServerLevel world, BlockPos origin, BlockState base) {
            if (!base.getValue(BlockStateProperties.LIT)) {
                writeAssembly(world, origin, base.setValue(BlockStateProperties.LIT, true));
                world.playSound(null, origin, SoundEvents.IRON_TRAPDOOR_OPEN, SoundSource.BLOCKS, 0.45F, 0.7F);
                world.scheduleTick(origin, this, 1);
            }
        }

        @Override
        protected void tick(BlockState state, ServerLevel world, BlockPos pos, RandomSource random) {
            if (state.getValue(partProperty()) != 0) {
                return;
            }
            if (!super.partsLoaded(world, pos, state)) {
                world.scheduleTick(pos, this, 20);
                return;
            }
            if (!super.complete(world, pos, state)) {
                return;
            }
            int current = travel(state);
            boolean opening = state.getValue(BlockStateProperties.LIT);
            if (current == STEPS && opening) {
                if (powered(world, pos, state)) {
                    return;
                }
                if (!super.clearFor(world, pos, state.setValue(TRAVEL, 0), null)) {
                    world.scheduleTick(pos, this, 10);
                    return;
                }
                opening = false;
            } else if (current == 0 && !opening) {
                return;
            }
            var next = state.setValue(BlockStateProperties.LIT, opening).setValue(TRAVEL, current + (opening ? 1 : -1));
            if (!super.clearFor(world, pos, next, null)) {
                if (!opening) {
                    startOpening(world, pos, state.setValue(BlockStateProperties.LIT, false));
                } else {
                    world.scheduleTick(pos, this, 10);
                }
                return;
            }
            writeAssembly(world, pos, next);
            if (!opening && travel(next) == 0) {
                world.playSound(null, pos, SoundEvents.IRON_TRAPDOOR_CLOSE, SoundSource.BLOCKS, 0.45F, 0.7F);
            } else if (opening && travel(next) == STEPS) {
                world.scheduleTick(pos, this, HOLD_TICKS);
            } else {
                world.scheduleTick(pos, this, 2);
            }
        }
    }

    private static final class DrivewayGate extends EstateGate {
        private static final IntegerProperty DRIVEWAY_PART = IntegerProperty.create("part", 0, ${estateDrivewayLastPart});

        private DrivewayGate(Properties properties, Design design) {
            super(properties, design);
        }

        @Override
        IntegerProperty partProperty() {
            return DRIVEWAY_PART;
        }
    }

    private static final class Scanner extends HospitalAssembly {
        private static final int STEPS = ${hospitalScannerSteps};
        private static final IntegerProperty SCANNER_PART = IntegerProperty.create("part", 0, ${hospitalScannerLastPart});
        private static final IntegerProperty TRAVEL = IntegerProperty.create("travel", 0, STEPS);

        private Scanner(Properties properties, Design design) {
            super(properties, design);
            registerDefaultState(defaultBlockState().setValue(TRAVEL, 0).setValue(BlockStateProperties.LIT, false));
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            super.createBlockStateDefinition(builder);
            builder.add(TRAVEL);
        }

        @Override
        IntegerProperty partProperty() {
            return SCANNER_PART;
        }

        @Override
        int travel(BlockState state) {
            return state.getValue(TRAVEL);
        }

        @Override
        protected InteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                                              Player player, InteractionHand hand, BlockHitResult hit) {
            return hand == InteractionHand.MAIN_HAND ? useWithoutItem(state, level, pos, player, hit) : InteractionResult.PASS;
        }

        @Override
        protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
            if (player.isSpectator() || player.isShiftKeyDown()) {
                return InteractionResult.PASS;
            }
            if (level instanceof ServerLevel world && player instanceof ServerPlayer viewer) {
                var root = root(pos, state);
                var base = world.getBlockState(root);
                if (!base.is(this)) {
                    return InteractionResult.SUCCESS;
                }
                var seat = CtSeat.at(world, root);
                if (seat != null && seat.patient() == viewer) {
                    if (travel(base) == 0) {
                        seat.nextGesture(viewer);
                    }
                } else if (seat == null && travel(base) == 0 && !base.getValue(BlockStateProperties.LIT)
                    && hitsMattress(root, base.getValue(FACING), hit.getLocation()) && canEdit(world, root, base, viewer)) {
                    CtSeat.mount(world, root, base.getValue(FACING), viewer);
                } else {
                    toggle(world, root, viewer);
                }
            }
            return InteractionResult.SUCCESS;
        }

        private static boolean hitsMattress(BlockPos root, Direction facing, Vec3 hit) {
            var relative = hit.subtract(Vec3.atBottomCenterOf(root));
            var axis = new Vec3(facing.getStepX(), 0, facing.getStepZ());
            double depth = 0.5 - relative.dot(axis);
            return relative.y >= 0.47 && relative.y <= 0.70 && depth >= 0 && depth < 2
                && Math.abs(relative.x * axis.z - relative.z * axis.x) <= 0.45;
        }

        private void toggle(ServerLevel world, BlockPos root, ServerPlayer viewer) {
            var base = world.getBlockState(root);
            if (!canEdit(world, root, base, viewer)) {
                return;
            }
            var seat = CtSeat.at(world, root);
            if (seat != null && (seat.patient() == viewer || seat.scanning())) {
                return;
            }
            boolean inward = !base.getValue(BlockStateProperties.LIT);
            if (seat != null && inward && travel(base) == 0) {
                seat.startScan();
                viewer.sendOverlayMessage(Component.translatable("nina_mc_mod.ct.scanning"));
            }
            writeAssembly(world, root, base.setValue(BlockStateProperties.LIT, inward));
            world.playSound(null, root, SoundEvents.IRON_TRAPDOOR_OPEN, SoundSource.BLOCKS, 0.38F, 0.82F);
            world.scheduleTick(root, this, 2);
        }

        @Override
        protected void tick(BlockState state, ServerLevel world, BlockPos pos, RandomSource random) {
            int travel = travel(state);
            int target = state.getValue(BlockStateProperties.LIT) ? STEPS : 0;
            if (travel == target && target == 0) {
                return;
            }
            if (!super.partsLoaded(world, pos, state)) {
                world.scheduleTick(pos, this, 10);
                return;
            }
            if (!super.complete(world, pos, state)) {
                return;
            }
            var seat = CtSeat.at(world, pos);
            if (travel == target) {
                if (seat != null && seat.finishScan()) {
                    world.playSound(null, pos, SoundEvents.NOTE_BLOCK_BELL.value(), SoundSource.BLOCKS, 0.55F, 1.7F);
                    writeAssembly(world, pos, state.setValue(BlockStateProperties.LIT, false));
                    world.scheduleTick(pos, this, 35);
                }
                return;
            }
            var next = state.setValue(TRAVEL, travel + Integer.signum(target - travel));
            if (!super.clearFor(world, pos, next, seat == null ? null : seat.patient())) {
                if (seat != null && seat.scanning()) {
                    seat.cancelScan();
                    writeAssembly(world, pos, state.setValue(BlockStateProperties.LIT, false));
                    if (travel != 0) {
                        world.scheduleTick(pos, this, 8);
                    }
                } else {
                    writeAssembly(world, pos, state.setValue(BlockStateProperties.LIT, travel != 0));
                    if (travel != 0 && travel != STEPS) {
                        world.scheduleTick(pos, this, 8);
                    }
                }
                return;
            }
            writeAssembly(world, pos, next);
            if (seat != null) {
                alignPatient(world, pos, seat);
            }
            if (travel(next) != target) {
                world.scheduleTick(pos, this, 2);
            } else if (target == STEPS && seat != null && seat.scanning()) {
                world.scheduleTick(pos, this, 12);
            }
        }
    }
}
