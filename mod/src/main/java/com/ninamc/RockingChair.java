package com.ninamc;

import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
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
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.DismountHelper;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.BlockItemStateProperties;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.SupportType;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;

final class RockingChair extends Entity {
    private static final FurnitureAppearance.Kind KIND = FurnitureAppearance.Kind.ROCKING_CHAIR;
    private static final ResourceKey<EntityType<?>> ENTITY_KEY =
        ResourceKey.create(Registries.ENTITY_TYPE, Platform.id("rocking_chair"));
    private static final ResourceKey<Item> ITEM_KEY = ResourceKey.create(Registries.ITEM, Platform.id("rocking_chair"));
    private static final EntityDataAccessor<Integer> STYLE = SynchedEntityData.defineId(RockingChair.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> COLOR = SynchedEntityData.defineId(RockingChair.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> ANGLE = SynchedEntityData.defineId(RockingChair.class, EntityDataSerializers.FLOAT);
    static final double PIVOT = 0.96;
    private static final double SEAT_ATTACHMENT = 0.40;
    private static final float MAX_ANGLE = 9.0F;
    private static final float PHASE_STEP = (float) (Math.TAU / 46.0);

    static final EntityType<RockingChair> TYPE = EntityType.Builder.of(RockingChair::new, MobCategory.MISC)
        .sized(0.96F, 1.20F).clientTrackingRange(6).updateInterval(1).noSummon().build(ENTITY_KEY);
    static final Item ITEM = new ChairItem(new Item.Properties().setId(ITEM_KEY));

    private float phase;
    private float amplitude;
    private float previousAngle;
    private float receivedAngle;
    private int lastAngleTick;

    private RockingChair(EntityType<? extends RockingChair> type, Level level) {
        super(type, level);
        noPhysics = true;
        setNoGravity(true);
        blocksBuilding = true;
    }

    static void register() {
        Registry.register(BuiltInRegistries.ENTITY_TYPE, ENTITY_KEY, TYPE);
        Registry.register(BuiltInRegistries.ITEM, ITEM_KEY, ITEM);
        var tab = ResourceKey.create(Registries.CREATIVE_MODE_TAB, Platform.minecraftId("functional_blocks"));
        CreativeModeTabEvents.modifyOutputEvent(tab).register(output -> output.accept(ITEM));
    }

    private boolean canInteract(ServerPlayer player) {
        return isAlive() && player.isAlive() && !player.isSpectator() && level() == player.level()
            && player.isWithinEntityInteractionRange(this, 0.0) && level().mayInteract(player, blockPosition());
    }

    boolean canCustomize(ServerPlayer player) {
        return !isVehicle() && canInteract(player);
    }

    @Override
    public InteractionResult interact(Player player, InteractionHand hand, Vec3 relativeHit) {
        if (hand != InteractionHand.MAIN_HAND || !isAlive() || player.isSpectator()) {
            return InteractionResult.PASS;
        }
        if (player instanceof ServerPlayer viewer && canInteract(viewer)) {
            if (viewer.isShiftKeyDown()) {
                FurnitureAppearance.openRockingChair(viewer, this);
            } else if (!isVehicle() && !viewer.isPassenger() && !viewer.isSleeping()
                && hasRoom(entityData.get(ANGLE), viewer)) {
                viewer.startRiding(this, true, true);
            }
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    protected boolean canAddPassenger(Entity passenger) {
        return passenger instanceof Player && !isVehicle();
    }

    @Override
    public boolean isPickable() {
        return isAlive();
    }

    @Override
    public ItemStack getPickResult() {
        return appearanceStack(style(), palette());
    }

    @Override
    public boolean skipAttackInteraction(Entity attacker) {
        if (attacker instanceof ServerPlayer player && player.isShiftKeyDown() && player.getMainHandItem().isEmpty()
            && canCustomize(player) && level() instanceof ServerLevel world) {
            var item = getPickResult();
            player.getInventory().add(item);
            if (!item.isEmpty()) {
                spawnAtLocation(world, item);
            }
            discard();
        }
        return true;
    }

    @Override
    public boolean hurtServer(ServerLevel world, DamageSource source, float amount) {
        return false;
    }

    @Override
    public void tick() {
        super.tick();
        if (!(level() instanceof ServerLevel world)) {
            if (tickCount > lastAngleTick + 1) {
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
        float angle = entityData.get(ANGLE);
        if (rider == null && amplitude == 0 && angle == 0) {
            phase = 0;
            return;
        }
        amplitude = rider == null ? Math.max(0, amplitude - 0.27F) : Math.min(MAX_ANGLE, amplitude + 0.36F);
        phase = (phase + PHASE_STEP) % (float) Math.TAU;
        float next = amplitude * Mth.sin(phase);
        if (next != angle && hasRoom(next, rider)) {
            entityData.set(ANGLE, next);
        }
    }

    private boolean hasRoom(float angle, Entity rider) {
        // Check the backrest and rider separately so a chair can sit close to a wall.
        var backrest = rockedPoint(0.91, -0.29, angle);
        boolean facesX = Direction.fromYRot(getYRot()).getAxis() == Direction.Axis.X;
        double halfX = facesX ? 0.13 : 0.41;
        double halfZ = facesX ? 0.41 : 0.13;
        if (!level().noBlockCollision(this, new AABB(backrest.x - halfX, backrest.y - 0.27, backrest.z - halfZ,
            backrest.x + halfX, backrest.y + 0.27, backrest.z + halfZ))) {
            return false;
        }
        if (rider == null) {
            return true;
        }
        var seat = rockedPoint(SEAT_ATTACHMENT, 0, angle);
        return level().noBlockCollision(this, rider.getDimensions(rider.getPose()).makeBoundingBox(seat));
    }

    private Vec3 rockedPoint(double height, double forward, float degrees) {
        double angle = Math.toRadians(degrees);
        double vertical = height - PIVOT;
        return position().add(Vec3.directionFromRotation(0, getYRot()).scale(forward * Math.cos(angle) - vertical * Math.sin(angle)))
            .add(0, PIVOT + vertical * Math.cos(angle) + forward * Math.sin(angle), 0);
    }

    @Override
    public Vec3 getPassengerRidingPosition(Entity passenger) {
        float angle = level().isClientSide() ? receivedAngle : entityData.get(ANGLE);
        return rockedPoint(SEAT_ATTACHMENT, 0, angle);
    }

    @Override
    public Vec3 getDismountLocationForPassenger(LivingEntity passenger) {
        var front = Direction.fromYRot(getYRot());
        for (var direction : new Direction[] {front, front.getClockWise(), front.getCounterClockWise(), front.getOpposite()}) {
            var position = blockPosition().relative(direction);
            var result = DismountHelper.findSafeDismountLocation(passenger.getType(), level(), position, true);
            if (result != null) {
                return result;
            }
        }
        return super.getDismountLocationForPassenger(passenger);
    }

    private boolean hasFloor() {
        var floor = blockPosition().below();
        return level().getBlockState(floor).isFaceSturdy(level(), floor, Direction.UP, SupportType.CENTER);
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
            lastAngleTick = tickCount;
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

    static ItemStack appearanceStack(int style, FurnitureAppearance.Palette color) {
        var stack = new ItemStack(ITEM);
        stack.set(DataComponents.BLOCK_STATE, BlockItemStateProperties.EMPTY
            .with(KIND.style, style).with(FurnitureAppearance.COLOR, color));
        return stack;
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        int style = input.getIntOr("style", 0);
        var color = FurnitureAppearance.COLOR.getValue(input.getStringOr("color", "")).orElse(FurnitureAppearance.Palette.ORIGINAL);
        setAppearance(style >= 0 && style < KIND.styles.size() ? style : 0, color);
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        output.putInt("style", style());
        output.putString("color", palette().id);
    }

    private boolean fits(ServerLevel world, ServerPlayer player) {
        var bounds = getBoundingBox().deflate(1.0E-5);
        if (!hasFloor() || !world.getWorldBorder().isWithinBounds(bounds)
            || !world.noBlockCollision(this, bounds) || !world.isUnobstructed(this, Shapes.create(bounds))) {
            return false;
        }
        for (var pos : BlockPos.betweenClosed(BlockPos.containing(bounds.minX, bounds.minY, bounds.minZ),
            BlockPos.containing(bounds.maxX, bounds.maxY, bounds.maxZ))) {
            if (!world.isInWorldBounds(pos) || !world.isLoaded(pos) || !world.mayInteract(player, pos)
                || !world.getFluidState(pos).isEmpty()) {
                return false;
            }
        }
        return true;
    }

    private static final class ChairItem extends Item {
        private ChairItem(Properties properties) {
            super(properties);
        }

        @Override
        public InteractionResult useOn(UseOnContext context) {
            if (context.getClickedFace() != Direction.UP) {
                return InteractionResult.PASS;
            }
            if (context.getLevel() instanceof ServerLevel world && context.getPlayer() instanceof ServerPlayer player) {
                var chair = TYPE.create(world, EntitySpawnReason.TRIGGERED);
                if (chair == null) {
                    return InteractionResult.FAIL;
                }
                var base = context.getClickedPos().above();
                var facing = Direction.fromYRot(context.getRotation()).getOpposite();
                chair.snapTo(base.getX() + 0.5, base.getY(), base.getZ() + 0.5, facing.toYRot(), 0);
                if (!chair.fits(world, player)) {
                    return InteractionResult.FAIL;
                }
                var appearance = FurnitureAppearance.placementProperties(context, KIND);
                var style = appearance.get(KIND.style);
                var color = appearance.get(FurnitureAppearance.COLOR);
                chair.setAppearance(style == null ? 0 : style, color == null ? FurnitureAppearance.Palette.ORIGINAL : color);
                if (!world.addFreshEntity(chair)) {
                    return InteractionResult.FAIL;
                }
                context.getItemInHand().consume(1, player);
            }
            return InteractionResult.SUCCESS;
        }
    }
}
