package com.ninamc;

import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.core.Registry;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

public final class XiaobaiDog extends PathfinderMob {
    static final float FULL_HEALTH = 20.0F;
    private static final EntityDataAccessor<Boolean> RESTING =
        SynchedEntityData.defineId(XiaobaiDog.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> WAGGING =
        SynchedEntityData.defineId(XiaobaiDog.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> SNIFFING =
        SynchedEntityData.defineId(XiaobaiDog.class, EntityDataSerializers.BOOLEAN);
    private static final ResourceKey<EntityType<?>> KEY = ResourceKey.create(Registries.ENTITY_TYPE, Platform.id("xiaobai"));
    public static final EntityType<XiaobaiDog> TYPE = Registry.register(BuiltInRegistries.ENTITY_TYPE, KEY,
        EntityType.Builder.of(XiaobaiDog::new, MobCategory.CREATURE).sized(0.56F, 0.66F)
            .noSummon().noSave().fireImmune().build(KEY));
    private static final EntityDataAccessor<Boolean> EATING =
        SynchedEntityData.defineId(XiaobaiDog.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> CARRYING_BALL =
        SynchedEntityData.defineId(XiaobaiDog.class, EntityDataSerializers.BOOLEAN);
    private int excitedUntil;
    private int nextHop;
    private int nextGreeting;
    private int nextPet;
    private ServerPlayer attention;
    private int attentionUntil;
    private boolean petted;
    private boolean fetching;
    private boolean waitingForBall;

    static void register() {
        XiaobaiSounds.register();
        FabricDefaultAttributeRegistry.register(TYPE, createMobAttributes()
            .add(Attributes.MAX_HEALTH, FULL_HEALTH)
            .add(Attributes.MOVEMENT_SPEED, 0.30)
            .add(Attributes.FOLLOW_RANGE, 24.0));
    }

    XiaobaiDog(EntityType<? extends PathfinderMob> type, Level level) {
        super(type, level);
        setPersistenceRequired();
        setCustomName(Component.literal("小白"));
        setCustomNameVisible(true);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(RESTING, false);
        builder.define(WAGGING, false);
        builder.define(SNIFFING, false);
        builder.define(EATING, false);
        builder.define(CARRYING_BALL, false);
    }

    public boolean isResting() {
        return entityData.get(RESTING);
    }

    public boolean isSniffing() {
        return entityData.get(SNIFFING);
    }

    public boolean isWagging() {
        return entityData.get(WAGGING);
    }

    boolean canGreet() {
        return tickCount >= nextGreeting && !isEating();
    }

    void greet(ServerPlayer player, boolean reunion) {
        nextGreeting = tickCount + 260;
        payAttention(player, false);
        if (reunion) {
            excitedUntil = tickCount + 155;
            attentionUntil = excitedUntil;
            nextHop = tickCount;
        }
        voice(XiaobaiSounds.GREET, reunion ? 0.68F : 0.56F);
    }

    boolean isExcited() {
        return attention != null && tickCount < excitedUntil;
    }

    public boolean isEating() {
        return entityData.get(EATING);
    }

    void startMeal(boolean drinking) {
        entityData.set(EATING, true);
        playSound((drinking ? SoundEvents.GENERIC_DRINK : SoundEvents.GENERIC_EAT).value(), 0.23F, 1.12F);
    }

    void endMeal() {
        if (isEating()) {
            entityData.set(EATING, false);
        }
    }

    private void payAttention(ServerPlayer player, boolean petting) {
        waitingForBall = false;
        if (attention != player || petting != petted) {
            getNavigation().stop();
        }
        attention = player;
        petted = petting;
        attentionUntil = tickCount + (petting ? 85 : 75);
        entityData.set(WAGGING, true);
    }

    ServerPlayer attentionTarget() {
        return attention;
    }

    void stopAttention() {
        if (attention == null) {
            return;
        }
        attention = null;
        excitedUntil = 0;
        petted = false;
        waitingForBall = false;
        entityData.set(WAGGING, false);
        getNavigation().stop();
    }

    boolean isWatchedBy(ServerPlayer player) {
        return player.getLookAngle().dot(getEyePosition().subtract(player.getEyePosition()).normalize()) > 0.73
            && getSensing().hasLineOfSight(player);
    }

    ServerPlayer waitingForThrowFrom() {
        return waitingForBall ? attention : null;
    }

    void waitForThrowFrom(ServerPlayer player) {
        if (waitingForThrowFrom() != player) {
            stopAttention();
            payAttention(player, false);
            waitingForBall = true;
        }
        attentionUntil = tickCount + 100;
    }

    boolean isLookingAtThrower(ServerPlayer player) {
        if (waitingForThrowFrom() != player) {
            return false;
        }
        var direction = player.position().subtract(position()).multiply(1, 0, 1);
        return direction.horizontalDistanceSqr() < 0.01
            || Vec3.directionFromRotation(0, getYHeadRot()).dot(direction.normalize()) > 0.8;
    }

    @Override
    public void tick() {
        if (attention != null) {
            watchPlayer();
        }
        super.tick();
        if (level() instanceof ServerLevel && isExcited() && tickCount >= nextHop && onGround() && !isInWater()
            && distanceToSqr(attention) <= 12.25) {
            jumpFromGround();
            nextHop = tickCount + 18 + random.nextInt(7);
        }
    }

    private void watchPlayer() {
        ServerPlayer player = attention;
        if (!XiaobaiCompanion.canStayWith(player) || player.level() != level()
            || !waitingForBall && distanceToSqr(player) > 81.0) {
            stopAttention();
            return;
        }
        if (petted && isWatchedBy(player)) {
            attentionUntil = tickCount + 85;
        }
        if (tickCount >= attentionUntil) {
            stopAttention();
            return;
        }
        if (getNavigation().isDone()) {
            float yaw = (float) Math.toDegrees(Math.atan2(player.getZ() - getZ(), player.getX() - getX())) - 90.0F;
            setYRot(Mth.approachDegrees(getYRot(), yaw, 12.0F));
            setYBodyRot(getYRot());
        }
        getLookControl().setLookAt(player, 45.0F, 40.0F);
    }

    void beginFetch() {
        fetching = true;
        stopAttention();
        getNavigation().stop();
        entityData.set(WAGGING, true);
    }

    public boolean isCarryingBall() {
        return entityData.get(CARRYING_BALL);
    }

    void setCarryingBall(boolean carrying) {
        entityData.set(CARRYING_BALL, carrying);
    }

    void endFetch() {
        fetching = false;
        getNavigation().stop();
        entityData.set(WAGGING, false);
    }

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (!player.getItemInHand(hand).isEmpty()) {
            return InteractionResult.PASS;
        }
        if (player instanceof ServerPlayer resident && level() instanceof ServerLevel level
            && XiaobaiCompanion.canStayWith(resident) && resident.onGround() && !fetching) {
            payAttention(resident, true);
            if (tickCount >= nextPet) {
                nextPet = tickCount + 26;
                voice(XiaobaiSounds.PET, 0.43F);
                level.sendParticles(ParticleTypes.HEART, getX(), getY() + 0.85, getZ(), 2, 0.2, 0.1, 0.2, 0.0);
            }
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    public boolean skipAttackInteraction(Entity attacker) {
        return attacker instanceof Player || super.skipAttackInteraction(attacker);
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        return false;
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return !isWagging() && !isEating() ? XiaobaiSounds.SNIFF : null;
    }

    @Override
    public int getAmbientSoundInterval() {
        return 480;
    }

    private void voice(SoundEvent event, float volume) {
        playSound(event, volume, 0.96F + random.nextFloat() * 0.08F);
    }

    @Override
    public void kill(ServerLevel level) {
    }

    @Override
    public void die(DamageSource source) {
    }

    @Override
    public boolean canUsePortal(boolean allowPassengers) {
        return false;
    }

    @Override
    public boolean canBeLeashed() {
        return false;
    }
}
