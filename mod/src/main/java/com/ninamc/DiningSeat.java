package com.ninamc;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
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
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.vehicle.DismountHelper;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

final class DiningSeat extends Entity {
    private static final ResourceKey<EntityType<?>> KEY =
        ResourceKey.create(Registries.ENTITY_TYPE, Platform.id("dining_seat"));
    // Minecraft permits players to mount only serializable entity types.
    static final EntityType<DiningSeat> TYPE = EntityType.Builder.of(DiningSeat::new, MobCategory.MISC).sized(0.0F, 0.0F)
            .clientTrackingRange(4).noSummon().build(KEY);

    private DiningSeat(EntityType<? extends DiningSeat> type, Level level) {
        super(type, level);
        setNoGravity(true);
        noPhysics = true;
    }

    static void register() {
        Registry.register(BuiltInRegistries.ENTITY_TYPE, KEY, TYPE);
    }

    static boolean occupied(ServerLevel level, BlockPos pos) {
        return !level.getEntitiesOfClass(DiningSeat.class, new AABB(pos), Entity::isVehicle).isEmpty();
    }

    static void sit(ServerLevel level, BlockPos pos, Direction facing, ServerPlayer player, double height, double forward) {
        var seatPosition = Vec3.atBottomCenterOf(pos).add(0, height, 0).relative(facing, forward);
        if (player.isPassenger() || !player.isAlive() || player.isSleeping()
            || occupied(level, pos)
            || !level.noCollision(player, player.getDimensions(Pose.STANDING).makeBoundingBox(seatPosition))) {
            return;
        }
        var seat = TYPE.create(level, EntitySpawnReason.TRIGGERED);
        if (seat == null) {
            return;
        }
        seat.snapTo(seatPosition.x, seatPosition.y, seatPosition.z, facing.toYRot(), 0);
        if (level.addFreshEntity(seat) && !player.startRiding(seat, true, true)) {
            seat.discard();
        }
    }

    @Override
    public void tick() {
        super.tick();
        if (!level().isClientSide()) {
            var state = level().getBlockState(blockPosition());
            boolean chair = state.is(DiningStool.BLOCK) || ModernSofa.hasSeat(state)
                || state.getBlock() instanceof ShopFixture fixture && fixture.hasSeat();
            if (!isVehicle() || !chair) {
                ejectPassengers();
                discard();
            }
        }
    }

    @Override
    public Vec3 getDismountLocationForPassenger(LivingEntity passenger) {
        var facing = Direction.fromYRot(getYRot());
        var pos = blockPosition();
        for (var direction : new Direction[] {facing, facing.getClockWise(), facing.getCounterClockWise(), facing.getOpposite()}) {
            var destination = DismountHelper.findSafeDismountLocation(passenger.getType(), level(), pos.relative(direction), true);
            if (destination != null) {
                return destination;
            }
        }
        return Vec3.atBottomCenterOf(pos.above());
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        return false;
    }
}
