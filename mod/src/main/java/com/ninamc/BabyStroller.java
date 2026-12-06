package com.ninamc;

import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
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
import net.minecraft.network.codec.ByteBufCodecs;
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
import net.minecraft.world.entity.InterpolationHandler;
import net.minecraft.world.entity.LinearInterpolationHandler;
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
import net.minecraft.world.phys.Vec3;

final class BabyStroller extends Entity {
    private static final FurnitureAppearance.Kind KIND = FurnitureAppearance.Kind.BABY_STROLLER;
    private static final EntityDataAccessor<Integer> STYLE = SynchedEntityData.defineId(BabyStroller.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> COLOR = SynchedEntityData.defineId(BabyStroller.class, EntityDataSerializers.INT);
    private static final ResourceKey<EntityType<?>> ENTITY_KEY =
        ResourceKey.create(Registries.ENTITY_TYPE, Platform.id("baby_stroller"));
    private static final ResourceKey<Item> ITEM_KEY =
        ResourceKey.create(Registries.ITEM, Platform.id("baby_stroller"));
    private static final AttachmentType<BabyStroller> PUSHING =
        AttachmentRegistry.create(Platform.id("pushing_stroller"));
    private static final AttachmentType<Boolean> HOLDING_HANDLE = AttachmentRegistry.create(Platform.id("stroller_handle"),
        builder -> builder.syncWith(ByteBufCodecs.BOOL, AttachmentSyncPredicate.all()));
    private static final String MESSAGE = "nina_mc_mod.baby_stroller.";
    private static final double HANDLE_DISTANCE = 1.05;
    private static final double MAX_PUSH_DISTANCE = 2.5;
    private static final double PUSH_SPEED = 0.225;

    static final EntityType<BabyStroller> TYPE = EntityType.Builder.of(BabyStroller::new, MobCategory.MISC)
        .sized(0.88F, 1.25F).clientTrackingRange(6).updateInterval(1).build(ENTITY_KEY);
    static final Item ITEM = new StrollerItem(new Item.Properties().setId(ITEM_KEY).stacksTo(1));

    private ServerPlayer pusher;

    private BabyStroller(EntityType<? extends BabyStroller> type, Level level) {
        super(type, level);
        blocksBuilding = true;
    }

    static void register() {
        Registry.register(BuiltInRegistries.ENTITY_TYPE, ENTITY_KEY, TYPE);
        Registry.register(BuiltInRegistries.ITEM, ITEM_KEY, ITEM);
        var tab = ResourceKey.create(Registries.CREATIVE_MODE_TAB, Platform.minecraftId("functional_blocks"));
        CreativeModeTabEvents.modifyOutputEvent(tab).register(output -> output.accept(ITEM));
    }

    @Override
    public InteractionResult interact(Player player, InteractionHand hand, Vec3 relativeHit) {
        if (hand != InteractionHand.MAIN_HAND || player.isSpectator() || !isAlive()) {
            return InteractionResult.PASS;
        }
        if (player instanceof ServerPlayer viewer && level() instanceof ServerLevel world
            && world.mayInteract(viewer, blockPosition())) {
            if (pusher == viewer) {
                releaseHandle();
                viewer.sendSystemMessage(Component.translatable(MESSAGE + "released"), true);
            } else if (viewer.isShiftKeyDown()) {
                FurnitureAppearance.openStroller(viewer, this);
            } else if (Wardrobe.isBaby(viewer)) {
                board(viewer);
            } else if (pusher != null) {
                viewer.sendSystemMessage(Component.translatable(MESSAGE + "busy"), true);
            } else if (canPush(viewer)) {
                takeHandle(viewer);
                viewer.sendSystemMessage(Component.translatable(MESSAGE + "pushing"), true);
            } else {
                viewer.sendSystemMessage(Component.translatable(MESSAGE + "approach"), true);
            }
        }
        return InteractionResult.SUCCESS;
    }

    private void board(ServerPlayer baby) {
        if (!canAddPassenger(baby)) {
            baby.sendSystemMessage(Component.translatable(MESSAGE + "seat_taken"), true);
            return;
        }
        var seat = getPassengerRidingPosition(baby).subtract(baby.getVehicleAttachmentPoint(this));
        if (!baby.isPassenger() && !baby.isSleeping()
            && level().noBlockCollision(baby, baby.getDimensions(Pose.STANDING).makeBoundingBox(seat))
            && baby.startRiding(this, true, true)) {
            baby.sendSystemMessage(Component.translatable(MESSAGE + "seated"), true);
        }
    }

    private void collect(ServerLevel world, ServerPlayer player) {
        if (isVehicle() || pusher != null) {
            player.sendSystemMessage(Component.translatable(MESSAGE + "occupied"), true);
            return;
        }
        var item = appearanceStack(style(), palette());
        player.getInventory().add(item);
        if (!item.isEmpty()) {
            spawnAtLocation(world, item);
        }
        discard();
    }

    @Override
    public boolean skipAttackInteraction(Entity attacker) {
        if (attacker instanceof ServerPlayer player && player.isShiftKeyDown() && !Wardrobe.isBaby(player)
            && level() instanceof ServerLevel world && player.isAlive() && !player.isSpectator()
            && player.getMainHandItem().isEmpty() && player.isWithinEntityInteractionRange(this, 0.0)
            && world.mayInteract(player, blockPosition())) {
            collect(world, player);
        }
        return true;
    }

    boolean canCustomize(ServerPlayer player) {
        return isAlive() && pusher == null && player.level() == level() && player.isAlive()
            && !player.isSpectator()
            && player.isWithinEntityInteractionRange(this, 0.0)
            && level().mayInteract(player, blockPosition());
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
        stack.set(DataComponents.BLOCK_STATE, BlockItemStateProperties.EMPTY.with(KIND.style, style)
            .with(FurnitureAppearance.COLOR, color));
        return stack;
    }

    static boolean isHoldingHandle(Entity entity) {
        return ((AttachmentTarget) entity).getAttachedOrElse(HOLDING_HANDLE, false);
    }

    private void takeHandle(ServerPlayer player) {
        var target = (AttachmentTarget) player;
        var previous = target.getAttached(PUSHING);
        if (previous != null) {
            previous.releaseHandle();
        }
        target.setAttached(PUSHING, this);
        target.setAttached(HOLDING_HANDLE, true);
        pusher = player;
    }

    private void releaseHandle() {
        if (pusher == null) {
            return;
        }
        var target = (AttachmentTarget) pusher;
        if (target.getAttached(PUSHING) == this) {
            target.removeAttached(PUSHING);
            target.removeAttached(HOLDING_HANDLE);
        }
        pusher = null;
    }

    private boolean canPush(ServerPlayer player) {
        return player.level() == level() && player.isAlive() && !player.hasDisconnected() && !player.isSpectator()
            && !player.isPassenger() && !player.isSleeping() && !player.isShiftKeyDown()
            && !Wardrobe.isBaby(player) && player.distanceToSqr(this) <= MAX_PUSH_DISTANCE * MAX_PUSH_DISTANCE;
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide()) {
            getInterpolation().interpolate();
            return;
        }

        if (pusher != null && !canPush(pusher)) {
            releaseHandle();
        }
        for (var passenger : getPassengers()) {
            if (!canRideAsBaby(passenger)) {
                passenger.stopRiding();
            }
        }

        Vec3 movement = pusher == null ? Vec3.ZERO : towardHandle();
        applyGravity();
        double vertical = Math.max(-0.50, getDeltaMovement().y);
        move(MoverType.SELF, movement.add(0, vertical, 0));
        setDeltaMovement(0, onGround() || verticalCollision ? 0 : vertical * 0.98, 0);
    }

    private Vec3 towardHandle() {
        float yaw = pusher.getYRot();
        Vec3 forward = Vec3.directionFromRotation(0, yaw);
        Vec3 target = pusher.position().add(forward.scale(HANDLE_DISTANCE));
        var delta = new Vec3(target.x - getX(), 0, target.z - getZ());
        double length = delta.horizontalDistance();
        if (length < 0.035) {
            return Vec3.ZERO;
        }
        var step = delta.scale(Math.min(1, PUSH_SPEED / length));
        var candidate = position().add(step);
        if (!level().isLoaded(BlockPos.containing(candidate))
            || !level().getWorldBorder().isWithinBounds(getBoundingBox().move(step))) {
            return Vec3.ZERO;
        }
        setYRot(getYRot() + Mth.clamp(Mth.wrapDegrees(yaw - getYRot()), -14.0F, 14.0F));
        return step;
    }

    private static boolean canRideAsBaby(Entity passenger) {
        return passenger instanceof ServerPlayer player && player.isAlive() && !player.hasDisconnected()
            && !player.isSpectator() && Wardrobe.isBaby(player);
    }

    @Override
    protected boolean couldAcceptPassenger() {
        return !isVehicle();
    }

    @Override
    protected boolean canAddPassenger(Entity passenger) {
        return couldAcceptPassenger() && canRideAsBaby(passenger);
    }

    @Override
    public Vec3 getPassengerRidingPosition(Entity passenger) {
        // The player riding pose subtracts its own attachment height from this point.
        return position().add(Vec3.directionFromRotation(0, getYRot()).scale(0.14)).add(0, 0.75, 0);
    }

    @Override
    public Vec3 getDismountLocationForPassenger(LivingEntity passenger) {
        var facing = Direction.fromYRot(getYRot());
        for (var direction : new Direction[] {facing.getClockWise(), facing.getCounterClockWise(), facing, facing.getOpposite()}) {
            var pos = blockPosition().relative(direction);
            var destination = DismountHelper.findSafeDismountLocation(passenger.getType(), level(), pos, true);
            if (destination != null) {
                return destination;
            }
        }
        return super.getDismountLocationForPassenger(passenger);
    }

    @Override
    public void onRemoval(RemovalReason reason) {
        releaseHandle();
        super.onRemoval(reason);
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
    public float maxUpStep() {
        return 0.60F;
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
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(STYLE, 0);
        builder.define(COLOR, FurnitureAppearance.Palette.ORIGINAL.ordinal());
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

    private static final class StrollerItem extends Item {
        private StrollerItem(Properties properties) {
            super(properties);
        }

        @Override
        public InteractionResult useOn(UseOnContext context) {
            var ground = context.getClickedPos();
            var level = context.getLevel();
            var player = context.getPlayer();
            if (context.getClickedFace() != Direction.UP
                || !level.getBlockState(ground).isFaceSturdy(level, ground, Direction.UP, SupportType.CENTER)) {
                return InteractionResult.PASS;
            }

            var base = ground.above();
            if (!level.isInWorldBounds(base) || !level.getWorldBorder().isWithinBounds(base)
                || player != null && !level.mayInteract(player, base)) {
                return InteractionResult.FAIL;
            }
            if (level instanceof ServerLevel world) {
                var stroller = TYPE.create(world, EntitySpawnReason.TRIGGERED);
                if (stroller == null) {
                    return InteractionResult.FAIL;
                }
                float facing = Direction.fromYRot(context.getRotation()).toYRot();
                stroller.snapTo(base.getX() + 0.5, base.getY(), base.getZ() + 0.5, facing, 0);
                var appearance = context.getItemInHand().getOrDefault(DataComponents.BLOCK_STATE, BlockItemStateProperties.EMPTY);
                var style = appearance.get(KIND.style);
                var color = appearance.get(FurnitureAppearance.COLOR);
                stroller.setAppearance(style == null ? 0 : style, color == null ? FurnitureAppearance.Palette.ORIGINAL : color);
                if (!world.noCollision(stroller) || !world.isUnobstructed(stroller) || !world.addFreshEntity(stroller)) {
                    return InteractionResult.FAIL;
                }
                context.getItemInHand().consume(1, player);
            }
            return InteractionResult.SUCCESS;
        }
    }
}
