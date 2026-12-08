package com.ninamc;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.vehicle.DismountHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

final class CtSeat extends Entity {
    private static final ResourceKey<EntityType<?>> KEY = ResourceKey.create(Registries.ENTITY_TYPE, Platform.id("ct_seat"));
    static final EntityType<CtSeat> TYPE = EntityType.Builder.of(CtSeat::new, MobCategory.MISC).sized(0, 0)
        .clientTrackingRange(4).updateInterval(1).noSummon().build(KEY);
    private static final EntityDataAccessor<Integer> GESTURE = SynchedEntityData.defineId(CtSeat.class, EntityDataSerializers.INT);
    private BlockPos root;
    private ItemStack pendingFilm = ItemStack.EMPTY;

    private CtSeat(EntityType<CtSeat> type, Level level) {
        super(type, level);
        setNoGravity(true);
        noPhysics = true;
    }

    static void register() {
        Registry.register(BuiltInRegistries.ENTITY_TYPE, KEY, TYPE);
    }

    static CtSeat at(ServerLevel world, BlockPos root) {
        for (var seat : world.getEntitiesOfClass(CtSeat.class, new AABB(root).inflate(3), e -> root.equals(e.root))) {
            if (seat.patient() != null) {
                return seat;
            }
        }
        return null;
    }

    static void mount(ServerLevel world, BlockPos root, Direction facing, ServerPlayer player) {
        if (player.isPassenger() || !player.isAlive() || player.isSleeping() || at(world, root) != null) {
            return;
        }
        var seat = TYPE.create(world, EntitySpawnReason.TRIGGERED);
        if (seat == null) {
            return;
        }
        seat.root = root.immutable();
        seat.snapTo(position(root, facing, 0), facing.toYRot(), 0);
        if (world.addFreshEntity(seat)) {
            if (player.startRiding(seat, true, true)) {
                seat.positionRider(player);
                player.sendOverlayMessage(Component.translatable("nina_mc_mod.ct.lying"));
            } else {
                seat.discard();
            }
        }
    }

    private static Vec3 position(BlockPos root, Direction facing, double slide) {
        return Vec3.atBottomCenterOf(root).relative(facing.getOpposite(), 0.49 + slide).add(0, 0.635, 0);
    }

    void moveWithBed(Direction facing, double slide) {
        var next = position(root, facing, slide);
        if (!position().equals(next)) {
            setPos(next);
            var player = patient();
            if (player != null) {
                positionRider(player);
            }
        }
    }

    ServerPlayer patient() {
        return getFirstPassenger() instanceof ServerPlayer player && player.isAlive() && !player.isSpectator()
            ? player : null;
    }

    CtFilm.Gesture gesture() {
        return CtFilm.Gesture.byIndex(entityData.get(GESTURE));
    }

    void nextGesture(ServerPlayer player) {
        if (!scanning()) {
            var next = gesture().next();
            entityData.set(GESTURE, next.ordinal());
            player.sendOverlayMessage(Component.translatable("nina_mc_mod.ct.pose_selected",
                Component.translatable("nina_mc_mod.ct.pose." + next.id)));
        }
    }

    boolean scanning() {
        return !pendingFilm.isEmpty();
    }

    void startScan() {
        var player = patient();
        if (player != null) {
            pendingFilm = CtFilm.photograph(player, gesture());
        }
    }

    boolean finishScan() {
        var player = patient();
        if (!scanning() || player == null) {
            return false;
        }
        var film = pendingFilm;
        pendingFilm = ItemStack.EMPTY;
        CtFilm.give(player, film);
        player.sendOverlayMessage(Component.translatable("nina_mc_mod.ct.photo_ready"));
        return true;
    }

    void cancelScan() {
        var player = patient();
        if (scanning() && player != null) {
            player.sendOverlayMessage(Component.translatable("nina_mc_mod.ct.blocked"));
        }
        pendingFilm = ItemStack.EMPTY;
    }

    @Override
    public void tick() {
        super.tick();
        if (level() instanceof ServerLevel world) {
            if (patient() == null || root == null || !HospitalAssembly.isScannerRoot(world, root)) {
                if (root != null && scanning()) {
                    HospitalAssembly.returnAfterAbandonedScan(world, root);
                }
                ejectPassengers();
                discard();
            } else {
                HospitalAssembly.alignPatient(world, root, this);
            }
        }
    }

    @Override
    protected boolean canAddPassenger(Entity entity) {
        return entity instanceof ServerPlayer && !isVehicle();
    }

    @Override
    public Vec3 getPassengerRidingPosition(Entity passenger) {
        return position().add(passenger.getVehicleAttachmentPoint(this));
    }

    @Override
    public Vec3 getDismountLocationForPassenger(LivingEntity passenger) {
        var facing = Direction.fromYRot(getYRot());
        if (root != null) {
            for (var center : new BlockPos[]{blockPosition(), root, root.relative(facing)}) {
                for (var side : new Direction[]{facing.getClockWise(), facing.getCounterClockWise(), facing}) {
                    var exit = DismountHelper.findSafeDismountLocation(passenger.getType(), level(), center.relative(side), true);
                    if (exit != null) {
                        return exit;
                    }
                }
            }
        }
        return super.getDismountLocationForPassenger(passenger);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(GESTURE, CtFilm.Gesture.REST.ordinal());
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        root = input.read("scanner", BlockPos.CODEC).orElse(null);
        entityData.set(GESTURE, CtFilm.Gesture.byIndex(input.getIntOr("gesture", 0)).ordinal());
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        if (root != null) {
            output.store("scanner", BlockPos.CODEC, root);
        }
        output.putInt("gesture", gesture().ordinal());
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        return false;
    }
}
