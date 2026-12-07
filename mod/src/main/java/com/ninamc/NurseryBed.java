package com.ninamc;

import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.DismountHelper;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.BlockItemStateProperties;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SupportType;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;

final class NurseryBed extends Entity {
    private static final EntityDataAccessor<Integer> STYLE =
        SynchedEntityData.defineId(NurseryBed.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> COLOR =
        SynchedEntityData.defineId(NurseryBed.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> ANGLE =
        SynchedEntityData.defineId(NurseryBed.class, EntityDataSerializers.FLOAT);
    private static final String MESSAGE = "nina_mc_mod.nursery_bed.";
    static final double ROCKER_PIVOT = 1.0;
    static final double CRIB_MATTRESS_HEIGHT = 8.15 / 16;
    private static final float MAX_ANGLE = 8.0F;
    private static final float PHASE_STEP = (float) (Math.TAU / 52.0);

    static final EntityType<NurseryBed> CRIB = type("baby_crib");
    static final EntityType<NurseryBed> CRADLE = type("rocking_cradle");
    private static final Item CRIB_ITEM = item("baby_crib", CRIB);
    private static final Item CRADLE_ITEM = item("rocking_cradle", CRADLE);

    private boolean rocking;
    private float phase;
    private float amplitude;
    private float previousAngle;
    private float receivedAngle;
    private int angleTick;

    private NurseryBed(EntityType<? extends NurseryBed> type, Level level) {
        super(type, level);
        noPhysics = true;
        blocksBuilding = true;
        setNoGravity(true);
    }

    private static EntityType<NurseryBed> type(String id) {
        var key = ResourceKey.create(Registries.ENTITY_TYPE, Platform.id(id));
        return EntityType.Builder.<NurseryBed>of(NurseryBed::new, MobCategory.MISC)
            .sized(0.96F, 1.05F).clientTrackingRange(6).updateInterval(1).noSummon().build(key);
    }

    private static Item item(String id, EntityType<NurseryBed> type) {
        var key = ResourceKey.create(Registries.ITEM, Platform.id(id));
        return new BedItem(new Item.Properties().setId(key), type);
    }

    static void register() {
        CribSleepBlock.register();
        Registry.register(BuiltInRegistries.ENTITY_TYPE, Platform.id("baby_crib"), CRIB);
        Registry.register(BuiltInRegistries.ENTITY_TYPE, Platform.id("rocking_cradle"), CRADLE);
        Registry.register(BuiltInRegistries.ITEM, Platform.id("baby_crib"), CRIB_ITEM);
        Registry.register(BuiltInRegistries.ITEM, Platform.id("rocking_cradle"), CRADLE_ITEM);
        var tab = ResourceKey.create(Registries.CREATIVE_MODE_TAB, Platform.minecraftId("functional_blocks"));
        CreativeModeTabEvents.modifyOutputEvent(tab).register(output -> {
            output.accept(CRIB_ITEM);
            output.accept(CRADLE_ITEM);
        });
    }

    private boolean isCradle() {
        return getType() == CRADLE;
    }

    FurnitureAppearance.Kind kind() {
        return isCradle() ? FurnitureAppearance.Kind.ROCKING_CRADLE : FurnitureAppearance.Kind.BABY_CRIB;
    }

    static boolean supports(FurnitureAppearance.Kind kind) {
        return kind == FurnitureAppearance.Kind.BABY_CRIB || kind == FurnitureAppearance.Kind.ROCKING_CRADLE;
    }

    private BlockPos endCell(Direction end) {
        return BlockPos.containing(position().relative(end, 0.5));
    }

    private boolean canInteract(ServerPlayer player) {
        var facing = Direction.fromYRot(getYRot());
        return isAlive() && player.isAlive() && !player.isSpectator() && level() == player.level()
            && player.isWithinEntityInteractionRange(this, 0.0)
            && level().mayInteract(player, endCell(facing)) && level().mayInteract(player, endCell(facing.getOpposite()));
    }

    boolean canCustomize(ServerPlayer player) {
        return canInteract(player) && !isOccupied();
    }

    @Override
    public InteractionResult interact(Player player, InteractionHand hand, Vec3 hit) {
        if (hand != InteractionHand.MAIN_HAND || !isAlive() || player.isSpectator()) {
            return InteractionResult.PASS;
        }
        if (player instanceof ServerPlayer viewer && canInteract(viewer)) {
            if (viewer.isShiftKeyDown()) {
                FurnitureAppearance.openNurseryBed(viewer, this);
            } else if (Wardrobe.isBaby(viewer)) {
                rest(viewer);
            } else if (isCradle()) {
                rocking = !rocking;
                message(viewer, rocking ? "rocking" : "stopped");
            } else {
                message(viewer, "baby_only");
            }
        }
        return InteractionResult.SUCCESS;
    }

    private Direction cribHeadDirection() {
        return Direction.fromYRot(getYRot()).getOpposite();
    }

    private ServerPlayer sleepingPlayer() {
        if (isCradle() || !(level() instanceof ServerLevel world)) {
            return null;
        }
        var head = endCell(cribHeadDirection());
        if (!world.isLoaded(head) || !world.getBlockState(head).is(CribSleepBlock.BLOCK)) {
            return null;
        }
        for (var player : world.players()) {
            if (player.isSleeping() && player.getSleepingPos().filter(head::equals).isPresent()) {
                return player;
            }
        }
        return null;
    }

    private boolean isOccupied() {
        return isVehicle() || sleepingPlayer() != null;
    }

    private void rest(ServerPlayer player) {
        if (isOccupied()) {
            message(player, "occupied");
            return;
        }
        if (player.isPassenger() || player.isSleeping()) {
            return;
        }
        if (!isCradle() && sleepInCrib(player)) {
            return;
        }
        if (riderFits(player, entityData.get(ANGLE)) && player.startRiding(this, true, true)) {
            message(player, "resting");
        }
    }

    private boolean sleepInCrib(ServerPlayer player) {
        var world = player.level();
        var facing = cribHeadDirection();
        var head = endCell(facing);
        if (!world.isLoaded(head) || !world.isLoaded(endCell(facing.getOpposite()))) {
            message(player, "blocked");
            return true;
        }
        var rule = CribSleepBlock.BLOCK.getBedRule(world, head);
        if (!rule.canSleep(world) || rule.destroyOnUse() || rule.destroyOnLeave()) {
            return false;
        }
        var state = world.getBlockState(head);
        var bedHead = CribSleepBlock.head(facing);
        if (!hasFloor() || !world.getWorldBorder().isWithinBounds(head)
            || (!state.is(CribSleepBlock.BLOCK) && !state.isAir())
            || (state != bedHead && !world.setBlockAndUpdate(head, bedHead))) {
            message(player, "blocked");
            return true;
        }
        player.startSleepInBed(CribSleepBlock.BLOCK, bedHead, rule, head).ifLeft(problem -> {
            if (problem.message() != null) {
                player.sendOverlayMessage(problem.message());
            }
        });
        return true;
    }

    @Override
    public void onRemoval(RemovalReason reason) {
        if (!isCradle() && (reason.shouldDestroy() || reason == RemovalReason.CHANGED_DIMENSION)
            && level() instanceof ServerLevel world) {
            var head = endCell(cribHeadDirection());
            if (world.getBlockState(head).is(CribSleepBlock.BLOCK)) {
                var sleeper = sleepingPlayer();
                if (sleeper != null) {
                    sleeper.stopSleepInBed(true, true);
                }
                world.setBlockAndUpdate(head, Blocks.AIR.defaultBlockState());
            }
        }
        super.onRemoval(reason);
    }

    private static void message(ServerPlayer player, String key) {
        player.sendSystemMessage(Component.translatable(MESSAGE + key), true);
    }

    private static boolean isBaby(Entity passenger) {
        return passenger instanceof ServerPlayer player && player.isAlive() && !player.isSpectator()
            && !player.hasDisconnected() && Wardrobe.isBaby(player);
    }

    @Override
    protected boolean canAddPassenger(Entity passenger) {
        return !isVehicle() && isBaby(passenger);
    }

    @Override
    public boolean isPickable() {
        return isAlive();
    }

    @Override
    public boolean canBeCollidedWith(Entity other) {
        return isAlive() && !hasPassenger(other);
    }

    @Override
    public ItemStack getPickResult() {
        return appearanceStack(kind(), style(), palette());
    }

    @Override
    public boolean skipAttackInteraction(Entity attacker) {
        if (attacker instanceof ServerPlayer player && player.isShiftKeyDown() && player.getMainHandItem().isEmpty()
            && canInteract(player) && level() instanceof ServerLevel world) {
            if (isOccupied()) {
                message(player, "occupied");
            } else {
                var item = getPickResult();
                player.getInventory().add(item);
                if (!item.isEmpty()) {
                    spawnAtLocation(world, item);
                }
                discard();
            }
        }
        return true;
    }

    @Override
    public boolean hurtServer(ServerLevel world, DamageSource damage, float amount) {
        return false;
    }

    @Override
    public void tick() {
        super.tick();
        if (!(level() instanceof ServerLevel world)) {
            if (tickCount > angleTick + 1) {
                previousAngle = receivedAngle;
            }
            return;
        }
        if (tickCount % 20 == 0 && !hasFloor()) {
            ejectPassengers();
            if (Platform.blockDropsEnabled(world)) {
                spawnAtLocation(world, getPickResult());
            }
            discard();
            return;
        }
        var rider = getFirstPassenger();
        if (rider != null && !isBaby(rider)) {
            rider.stopRiding();
            rider = null;
        }
        if (!isCradle() || !rocking && amplitude == 0 && entityData.get(ANGLE) == 0) {
            return;
        }
        amplitude = rocking ? Math.min(MAX_ANGLE, amplitude + 0.40F) : Math.max(0, amplitude - 0.32F);
        phase = (phase + PHASE_STEP) % (float) Math.TAU;
        float angle = amplitude * Mth.sin(phase);
        if (rider == null || riderFits(rider, angle)) {
            entityData.set(ANGLE, angle);
        }
    }

    private boolean riderFits(Entity rider, float angle) {
        var origin = mattressPoint(angle);
        return level().noBlockCollision(rider, rider.getDimensions(Pose.STANDING).makeBoundingBox(origin));
    }

    private Vec3 mattressPoint(float angle) {
        double height = isCradle() ? 7.1 / 16 : CRIB_MATTRESS_HEIGHT;
        double radians = Math.toRadians(angle);
        var side = Direction.fromYRot(getYRot()).getClockWise();
        return position().relative(side, (ROCKER_PIVOT - height) * Math.sin(radians))
            .add(0, ROCKER_PIVOT + (height - ROCKER_PIVOT) * Math.cos(radians), 0);
    }

    @Override
    public Vec3 getPassengerRidingPosition(Entity passenger) {
        float angle = level().isClientSide() ? receivedAngle : entityData.get(ANGLE);
        return mattressPoint(angle).add(passenger.getVehicleAttachmentPoint(this));
    }

    @Override
    public Vec3 getDismountLocationForPassenger(LivingEntity passenger) {
        var facing = Direction.fromYRot(getYRot());
        for (var end : new Direction[] {facing, facing.getOpposite()}) {
            var cell = endCell(end);
            for (var side : new Direction[] {end.getClockWise(), end.getCounterClockWise(), end}) {
                var destination = DismountHelper.findSafeDismountLocation(passenger.getType(), level(), cell.relative(side), true);
                if (destination != null) {
                    return destination;
                }
            }
        }
        return super.getDismountLocationForPassenger(passenger);
    }

    @Override
    protected AABB makeBoundingBox(Vec3 at) {
        boolean alongX = Direction.fromYRot(getYRot()).getAxis() == Direction.Axis.X;
        double length = isCradle() ? 0.69 : 0.87;
        double width = isCradle() ? 0.49 : 0.46;
        double x = alongX ? length : width;
        double z = alongX ? width : length;
        return new AABB(at.x - x, at.y, at.z - z, at.x + x, at.y + (isCradle() ? 0.88 : 1.05), at.z + z);
    }

    @Override
    public void setYRot(float yaw) {
        var previous = Direction.fromYRot(getYRot()).getAxis();
        super.setYRot(yaw);
        if (Direction.fromYRot(yaw).getAxis() != previous) {
            setBoundingBox(makeBoundingBox(position()));
        }
    }

    private boolean hasFloor() {
        var facing = Direction.fromYRot(getYRot());
        return supported(endCell(facing).below()) && supported(endCell(facing.getOpposite()).below());
    }

    private boolean supported(BlockPos floor) {
        // The other end can be temporarily unloaded at a chunk border.
        return !level().isLoaded(floor)
            || level().getBlockState(floor).isFaceSturdy(level(), floor, Direction.UP, SupportType.CENTER);
    }

    private boolean fits(ServerLevel world, ServerPlayer player) {
        var bounds = getBoundingBox().deflate(1.0E-5);
        if (!hasFloor() || !world.getWorldBorder().isWithinBounds(bounds)
            || !world.noBlockCollision(this, bounds) || !world.isUnobstructed(this, Shapes.create(bounds))) {
            return false;
        }
        for (var cell : BlockPos.betweenClosed(BlockPos.containing(bounds.minX, bounds.minY, bounds.minZ),
            BlockPos.containing(bounds.maxX, bounds.maxY, bounds.maxZ))) {
            if (!world.isInWorldBounds(cell) || !world.isLoaded(cell) || !world.mayInteract(player, cell)
                || !world.getFluidState(cell).isEmpty()) {
                return false;
            }
        }
        return true;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(STYLE, 0);
        builder.define(COLOR, FurnitureAppearance.Palette.ORIGINAL.ordinal());
        builder.define(ANGLE, 0.0F);
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (key.equals(ANGLE) && level().isClientSide()) {
            previousAngle = receivedAngle;
            receivedAngle = entityData.get(ANGLE);
            angleTick = tickCount;
        }
    }

    float renderedAngle(float partialTick) {
        return Mth.lerp(partialTick, previousAngle, receivedAngle);
    }

    int style() {
        return entityData.get(STYLE);
    }

    FurnitureAppearance.Palette palette() {
        return FurnitureAppearance.Palette.byIndex(entityData.get(COLOR));
    }

    void setAppearance(int style, FurnitureAppearance.Palette color) {
        entityData.set(STYLE, style);
        entityData.set(COLOR, color.ordinal());
    }

    static ItemStack appearanceStack(FurnitureAppearance.Kind kind, int style, FurnitureAppearance.Palette color) {
        var stack = new ItemStack(kind == FurnitureAppearance.Kind.ROCKING_CRADLE ? CRADLE_ITEM : CRIB_ITEM);
        stack.set(DataComponents.BLOCK_STATE, BlockItemStateProperties.EMPTY
            .with(kind.style, style).with(FurnitureAppearance.COLOR, color));
        return stack;
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        int style = input.getIntOr("style", 0);
        var color = FurnitureAppearance.COLOR.getValue(input.getStringOr("color", ""))
            .orElse(FurnitureAppearance.Palette.ORIGINAL);
        setAppearance(style >= 0 && style < kind().styles.size() ? style : 0, color);
        rocking = isCradle() && input.getBooleanOr("rocking", false);
        setBoundingBox(makeBoundingBox(position()));
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        output.putInt("style", style());
        output.putString("color", palette().id);
        if (isCradle()) {
            output.putBoolean("rocking", rocking);
        }
    }

    private static final class BedItem extends Item {
        private final EntityType<NurseryBed> type;

        private BedItem(Properties properties, EntityType<NurseryBed> type) {
            super(properties);
            this.type = type;
        }

        @Override
        public InteractionResult useOn(UseOnContext context) {
            if (context.getClickedFace() != Direction.UP) {
                return InteractionResult.PASS;
            }
            if (context.getLevel() instanceof ServerLevel world && context.getPlayer() instanceof ServerPlayer player) {
                var bed = type.create(world, EntitySpawnReason.TRIGGERED);
                if (bed == null) {
                    return InteractionResult.FAIL;
                }
                var base = context.getClickedPos().above();
                var facing = Direction.fromYRot(context.getRotation()).getOpposite();
                var center = Vec3.atBottomCenterOf(base).relative(facing, 0.5);
                bed.snapTo(center.x, center.y, center.z, facing.toYRot(), 0);
                if (!bed.fits(world, player)) {
                    message(player, "blocked");
                    return InteractionResult.FAIL;
                }
                var kind = bed.kind();
                var appearance = FurnitureAppearance.placementProperties(context, kind);
                var style = appearance.get(kind.style);
                var color = appearance.get(FurnitureAppearance.COLOR);
                bed.setAppearance(style == null ? 0 : style, color == null ? FurnitureAppearance.Palette.ORIGINAL : color);
                if (!world.addFreshEntity(bed)) {
                    return InteractionResult.FAIL;
                }
                context.getItemInHand().consume(1, player);
            }
            return InteractionResult.SUCCESS;
        }
    }
}
