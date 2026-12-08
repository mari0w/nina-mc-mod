package com.ninamc;

import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentTarget;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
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
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.Pose;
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
import net.minecraft.world.entity.InterpolationHandler;
import net.minecraft.world.entity.LinearInterpolationHandler;

public final class HospitalTransport extends Entity {
    private static final ResourceKey<EntityType<?>> KEY =
        ResourceKey.create(Registries.ENTITY_TYPE, Platform.id("hospital_transport"));
    static final EntityType<HospitalTransport> TYPE = EntityType.Builder.of(HospitalTransport::new, MobCategory.MISC)
        .sized(0.94F, 1.0F).clientTrackingRange(6).updateInterval(2).build(KEY);
    private static final AttachmentType<HospitalTransport> PUSHING = AttachmentRegistry.create(Platform.id("pushing_hospital_transport"));
    private static final EntityDataAccessor<Integer> DESIGN = SynchedEntityData.defineId(HospitalTransport.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> STYLE = SynchedEntityData.defineId(HospitalTransport.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> COLOR = SynchedEntityData.defineId(HospitalTransport.class, EntityDataSerializers.INT);
    private static final Design[] DESIGNS = Design.values();
    private static final double MAX_PUSH_DISTANCE_SQUARED = 9.0;
    private static final double PUSH_SPEED = 0.20;
    private static final double WHEELCHAIR_SEAT_HEIGHT = 0.42;
    private ServerPlayer pusher;

    private HospitalTransport(EntityType<? extends HospitalTransport> type, Level level) {
        super(type, level);
        blocksBuilding = true;
    }

    static void register() {
        Registry.register(BuiltInRegistries.ENTITY_TYPE, KEY, TYPE);
        var tab = ResourceKey.create(Registries.CREATIVE_MODE_TAB, Platform.minecraftId("functional_blocks"));
        for (var design : DESIGNS) {
            var key = ResourceKey.create(Registries.ITEM, Platform.id(design.id));
            design.item = Registry.register(BuiltInRegistries.ITEM, key,
                new TransportItem(design, new Item.Properties().setId(key).stacksTo(1)));
            CreativeModeTabEvents.modifyOutputEvent(tab).register(output -> output.accept(design.item));
        }
    }

    enum Design {
        WHEELCHAIR("hospital_wheelchair", 0.44, 0.46, 1.12),
        STRETCHER("hospital_stretcher", 0.43, 0.96, 1.59),
        CART("hospital_medical_cart", 0.45, 0.44, 1.07),
        OVERBED_TABLE("hospital_overbed_table", 0.45, 0.38, 1.05),
        WALKER("hospital_walker", 0.44, 0.39, 0.98);

        final String id;
        final double halfWidth;
        final double halfLength;
        final double handle;
        Item item;

        Design(String id, double halfWidth, double halfLength, double handle) {
            this.id = id;
            this.halfWidth = halfWidth;
            this.halfLength = halfLength;
            this.handle = handle;
        }

        boolean carriesPassenger() {
            return this == WHEELCHAIR || this == STRETCHER;
        }

        FurnitureAppearance.Kind kind() {
            return switch (this) {
                case WHEELCHAIR -> FurnitureAppearance.Kind.HOSPITAL_WHEELCHAIR;
                case STRETCHER -> FurnitureAppearance.Kind.HOSPITAL_STRETCHER;
                case CART -> FurnitureAppearance.Kind.HOSPITAL_MEDICAL_CART;
                case OVERBED_TABLE -> FurnitureAppearance.Kind.HOSPITAL_OVERBED_TABLE;
                case WALKER -> FurnitureAppearance.Kind.HOSPITAL_WALKER;
            };
        }
    }

    Design design() {
        return DESIGNS[entityData.get(DESIGN)];
    }

    public boolean isStretcher() {
        return design() == Design.STRETCHER;
    }

    int style() {
        return entityData.get(STYLE);
    }

    FurnitureAppearance.Palette palette() {
        return FurnitureAppearance.Palette.byIndex(entityData.get(COLOR));
    }

    void setAppearance(int style, FurnitureAppearance.Palette palette) {
        entityData.set(STYLE, style);
        entityData.set(COLOR, palette.ordinal());
    }

    ItemStack appearanceStack() {
        var design = design();
        return appearanceStack(design, style(), palette());
    }

    static boolean supports(FurnitureAppearance.Kind kind) {
        return kind == FurnitureAppearance.Kind.HOSPITAL_WHEELCHAIR || kind == FurnitureAppearance.Kind.HOSPITAL_STRETCHER
            || kind == FurnitureAppearance.Kind.HOSPITAL_MEDICAL_CART || kind == FurnitureAppearance.Kind.HOSPITAL_OVERBED_TABLE
            || kind == FurnitureAppearance.Kind.HOSPITAL_WALKER;
    }

    static ItemStack appearanceStack(FurnitureAppearance.Kind kind, int style, FurnitureAppearance.Palette palette) {
        for (var design : DESIGNS) {
            if (design.kind() == kind) {
                return appearanceStack(design, style, palette);
            }
        }
        return ItemStack.EMPTY;
    }

    private static ItemStack appearanceStack(Design design, int style, FurnitureAppearance.Palette palette) {
        var stack = new ItemStack(design.item);
        stack.set(DataComponents.BLOCK_STATE, BlockItemStateProperties.EMPTY.with(design.kind().style, style)
            .with(FurnitureAppearance.COLOR, palette));
        return stack;
    }

    @Override
    public InteractionResult interact(Player player, InteractionHand hand, Vec3 relativeHit) {
        if (hand != InteractionHand.MAIN_HAND || player.isSpectator() || !isAlive()) {
            return InteractionResult.PASS;
        }
        if (player instanceof ServerPlayer viewer && canInteract(viewer)) {
            if (pusher == viewer) {
                release();
                tell(viewer, "released");
            } else if (viewer.isShiftKeyDown()) {
                FurnitureAppearance.openHospitalTransport(viewer, this);
            } else if (!design().carriesPassenger() || behind(viewer)) {
                if (pusher != null) {
                    tell(viewer, "busy");
                } else if (canPush(viewer)) {
                    var prior = ((AttachmentTarget) viewer).getAttached(PUSHING);
                    if (prior != null) {
                        prior.release();
                    }
                    ((AttachmentTarget) viewer).setAttached(PUSHING, this);
                    pusher = viewer;
                    tell(viewer, "pushing");
                }
            } else if (isVehicle() || !canAddPassenger(viewer) || viewer.isPassenger()) {
                tell(viewer, "occupied");
            } else if (passengerFits(viewer, position())) {
                viewer.startRiding(this, true, true);
            }
        }
        return InteractionResult.SUCCESS;
    }

    private static void tell(ServerPlayer player, String key) {
        player.sendOverlayMessage(Component.translatable("nina_mc_mod.hospital_transport." + key));
    }

    private boolean canInteract(ServerPlayer player) {
        return isAlive() && player.isAlive() && !player.isSpectator() && player.level() == level()
            && player.isWithinEntityInteractionRange(this, 0) && level().mayInteract(player, blockPosition());
    }

    boolean canCustomize(ServerPlayer player) {
        return pusher == null && canInteract(player);
    }

    @Override
    public ItemStack getPickResult() {
        return appearanceStack();
    }

    @Override
    public boolean skipAttackInteraction(Entity attacker) {
        if (attacker instanceof ServerPlayer player && player.isShiftKeyDown() && player.getMainHandItem().isEmpty()
            && level() instanceof ServerLevel world && canCustomize(player)) {
            if (isVehicle()) {
                tell(player, "occupied");
            } else {
                var stack = getPickResult();
                player.getInventory().add(stack);
                if (!stack.isEmpty()) {
                    spawnAtLocation(world, stack);
                }
                discard();
            }
        }
        return true;
    }

    private boolean behind(Player player) {
        return player.position().subtract(position()).dot(Vec3.directionFromRotation(0, getYRot())) < -0.34;
    }

    private boolean canPush(ServerPlayer player) {
        return player.level() == level() && player.isAlive() && !player.hasDisconnected() && !player.isSpectator()
            && !player.isPassenger() && !player.isSleeping() && !player.isShiftKeyDown()
            && !BabyStroller.isHoldingHandle(player) && player.distanceToSqr(this) <= MAX_PUSH_DISTANCE_SQUARED;
    }

    static HospitalTransport pushedBy(ServerPlayer player) {
        var transport = ((AttachmentTarget) player).getAttached(PUSHING);
        return transport != null && transport.pusher == player && transport.canPush(player) ? transport : null;
    }

    static boolean isPlacementItem(ItemStack stack) {
        return stack.getItem() instanceof TransportItem;
    }

    AABB elevatorFootprint() {
        return footprint(position(), getYRot());
    }

    private void release() {
        if (pusher != null) {
            var target = (AttachmentTarget) pusher;
            if (target.getAttached(PUSHING) == this) {
                target.removeAttached(PUSHING);
            }
            pusher = null;
        }
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide()) {
            getInterpolation().interpolate();
            return;
        }
        if (pusher != null && !canPush(pusher)) {
            release();
        }
        if (isVehicle() && !(getFirstPassenger() instanceof ServerPlayer player
            && player.isAlive() && !player.hasDisconnected() && !player.isSpectator())) {
            ejectPassengers();
        }
        if (pusher == null && onGround() && (tickCount % 10 != 0
            || !level().noBlockCollision(this, getBoundingBox().move(0, -0.035, 0)))) {
            return;
        }
        var movement = pusher == null ? Vec3.ZERO : pushStep();
        applyGravity();
        double vertical = Math.max(-0.45, getDeltaMovement().y);
        move(MoverType.SELF, movement.add(0, vertical, 0));
        setDeltaMovement(0, onGround() || verticalCollision ? 0 : vertical * 0.98, 0);
    }

    private Vec3 pushStep() {
        float yaw = pusher.getYRot();
        var goal = pusher.position().add(Vec3.directionFromRotation(0, yaw).scale(design().handle));
        var delta = new Vec3(goal.x - getX(), 0, goal.z - getZ());
        double distance = delta.horizontalDistance();
        if (distance < 0.045) {
            return Vec3.ZERO;
        }
        var step = delta.scale(Math.min(1, PUSH_SPEED / distance));
        var position = position().add(step);
        float facing = getYRot() + Mth.clamp(Mth.wrapDegrees(yaw - getYRot()), -12, 12);
        var bounds = footprint(position, facing);
        if (!wheelsFit(bounds) || getFirstPassenger() instanceof ServerPlayer passenger && !passengerFits(passenger, position)) {
            return Vec3.ZERO;
        }
        setYRot(facing);
        return step;
    }

    private AABB footprint(Vec3 position, float yaw) {
        var facing = Vec3.directionFromRotation(0, yaw);
        var design = design();
        double x = Math.abs(facing.x) * design.halfLength + Math.abs(facing.z) * design.halfWidth;
        double z = Math.abs(facing.z) * design.halfLength + Math.abs(facing.x) * design.halfWidth;
        return new AABB(position.x-x, position.y + 0.02, position.z-z, position.x+x, position.y + 0.94, position.z+z);
    }

    private boolean wheelsFit(AABB box) {
        var start = BlockPos.containing(box.minX, box.minY, box.minZ);
        var end = BlockPos.containing(box.maxX, box.maxY, box.maxZ);
        return level().isInWorldBounds(start) && level().isInWorldBounds(end)
            && level().getWorldBorder().isWithinBounds(box)
            && level().isLoaded(start) && level().isLoaded(end)
            && level().isLoaded(new BlockPos(start.getX(), start.getY(), end.getZ()))
            && level().isLoaded(new BlockPos(end.getX(), start.getY(), start.getZ()))
            && level().noBlockCollision(this, box);
    }

    private boolean passengerFits(ServerPlayer player, Vec3 position) {
        return level().noBlockCollision(player, passengerFootprint(player, position));
    }

    AABB passengerFootprint(ServerPlayer player, Vec3 position) {
        if (isStretcher()) {
            var bounds = footprint(position, getYRot()).inflate(0.01, 0, 0.01);
            return new AABB(bounds.minX, position.y + 0.52, bounds.minZ, bounds.maxX, position.y + 0.98, bounds.maxZ);
        }
        return player.getDimensions(Pose.STANDING).makeBoundingBox(position.add(0, WHEELCHAIR_SEAT_HEIGHT, 0));
    }

    @Override
    protected boolean couldAcceptPassenger() {
        return design().carriesPassenger() && !isVehicle();
    }

    @Override
    protected boolean canAddPassenger(Entity passenger) {
        return couldAcceptPassenger() && passenger instanceof ServerPlayer player && player != pusher
            && player.isAlive() && !player.isSleeping() && !player.isSpectator();
    }

    @Override
    public Vec3 getPassengerRidingPosition(Entity passenger) {
        if (isStretcher()) {
            return position().add(passenger.getVehicleAttachmentPoint(this)).add(0, 0.56, 0);
        }
        return position().add(0, WHEELCHAIR_SEAT_HEIGHT, 0);
    }

    @Override
    public Vec3 getDismountLocationForPassenger(LivingEntity passenger) {
        var forward = Direction.fromYRot(getYRot());
        for (var direction : new Direction[]{forward.getClockWise(), forward.getCounterClockWise(), forward, forward.getOpposite()}) {
            var target = blockPosition().relative(direction, isStretcher() && direction.getAxis() == forward.getAxis() ? 2 : 1);
            var exit = DismountHelper.findSafeDismountLocation(passenger.getType(), level(), target, true);
            if (exit != null) {
                return exit;
            }
        }
        return super.getDismountLocationForPassenger(passenger);
    }

    @Override
    protected InterpolationHandler createInterpolationHandler() {
        return LinearInterpolationHandler.create(this, 3);
    }

    @Override
    protected double getDefaultGravity() {
        return 0.04;
    }

    @Override
    public boolean isPickable() {
        return isAlive();
    }

    @Override
    public boolean canBeCollidedWith(Entity entity) {
        return isAlive() && entity != pusher && !hasPassenger(entity);
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        return false;
    }

    @Override
    public void onRemoval(RemovalReason reason) {
        release();
        super.onRemoval(reason);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(DESIGN, 0).define(STYLE, 0).define(COLOR, 0);
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        String id = input.getStringOr("design", "");
        for (var design : DESIGNS) {
            if (design.id.equals(id)) {
                entityData.set(DESIGN, design.ordinal());
                break;
            }
        }
        int style = input.getIntOr("style", 0);
        var palette = FurnitureAppearance.Palette.byId(input.getStringOr("color", "original"));
        setAppearance(style >= 0 && style < design().kind().styles.size() ? style : 0,
            palette == null ? FurnitureAppearance.Palette.ORIGINAL : palette);
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        output.putString("design", design().id);
        output.putInt("style", style());
        output.putString("color", palette().id);
    }

    private static final class TransportItem extends Item {
        private final Design design;

        private TransportItem(Design design, Properties properties) {
            super(properties);
            this.design = design;
        }

        @Override
        public InteractionResult useOn(UseOnContext context) {
            var level = context.getLevel();
            var ground = context.getClickedPos();
            var player = context.getPlayer();
            if (context.getClickedFace() != Direction.UP
                || !level.getBlockState(ground).isFaceSturdy(level, ground, Direction.UP, SupportType.CENTER)) {
                return InteractionResult.PASS;
            }
            if (level instanceof ServerLevel world) {
                var pos = ground.above();
                if (!level.isInWorldBounds(pos) || player != null && !level.mayInteract(player, pos)) {
                    return InteractionResult.FAIL;
                }
                var transport = TYPE.create(world, EntitySpawnReason.TRIGGERED);
                if (transport == null) {
                    return InteractionResult.FAIL;
                }
                transport.entityData.set(DESIGN, design.ordinal());
                var orientation = Direction.fromYRot(context.getRotation()).toYRot();
                transport.snapTo(pos.getX()+0.5, pos.getY(), pos.getZ()+0.5, orientation, 0);
                var appearance = FurnitureAppearance.placementProperties(context, design.kind());
                var style = appearance.get(design.kind().style);
                var color = appearance.get(FurnitureAppearance.COLOR);
                transport.setAppearance(style == null || style >= design.kind().styles.size() ? 0 : style,
                    color == null ? FurnitureAppearance.Palette.ORIGINAL : color);
                var footprint = transport.footprint(transport.position(), orientation);
                if (!transport.wheelsFit(footprint) || !world.noCollision(transport) || !world.isUnobstructed(transport)
                    || !world.getEntities(transport, footprint, Entity::isAlive).isEmpty() || !world.addFreshEntity(transport)) {
                    return InteractionResult.FAIL;
                }
                context.getItemInHand().consume(1, player);
            }
            return InteractionResult.SUCCESS;
        }
    }
}
