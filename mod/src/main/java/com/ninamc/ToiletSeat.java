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
import net.minecraft.world.entity.vehicle.DismountHelper;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

final class ToiletSeat extends Entity {
    private static final ResourceKey<EntityType<?>> KEY =
        ResourceKey.create(Registries.ENTITY_TYPE, Platform.id("toilet_seat"));
    static final EntityType<ToiletSeat> TYPE = EntityType.Builder.of(ToiletSeat::new, MobCategory.MISC).sized(0.0F, 0.0F)
            .clientTrackingRange(4).noSummon().build(KEY);

    private ToiletSeat(EntityType<? extends ToiletSeat> type, Level level) {
        super(type, level);
        setNoGravity(true);
        noPhysics = true;
    }

    static void register() {
        Registry.register(BuiltInRegistries.ENTITY_TYPE, KEY, TYPE);
    }

    static void sit(ServerLevel level, BlockPos pos, Direction facing, ServerPlayer player) {
        if (player.isPassenger() || !level.getEntitiesOfClass(ToiletSeat.class, new AABB(pos), Entity::isVehicle).isEmpty()) {
            return;
        }
        var seat = TYPE.create(level, EntitySpawnReason.TRIGGERED);
        if (seat == null) {
            return;
        }
        seat.snapTo(pos.getX() + 0.5 + facing.getStepX() * 0.15, pos.getY() + 0.55,
            pos.getZ() + 0.5 + facing.getStepZ() * 0.15, facing.toYRot(), 0);
        if (level.addFreshEntity(seat) && !player.startRiding(seat, true, true)) {
            seat.discard();
        }
    }

    @Override
    public void tick() {
        super.tick();
        if (!level().isClientSide() && (!isVehicle() || !level().getBlockState(blockPosition()).is(Toilet.BLOCK))) {
            ejectPassengers();
            discard();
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
