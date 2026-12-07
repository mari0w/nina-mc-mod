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
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

public final class XiaobaiDog extends PathfinderMob {
    static final float MIN_HEALTH = 1.0F;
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
    private int nextBreath;
    private int napUntil;
    private int sniffUntil;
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
            .add(Attributes.FOLLOW_RANGE, 24.0)
            .add(Attributes.ATTACK_DAMAGE, 3.0)
            .add(Attributes.ATTACK_KNOCKBACK, 1.0));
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
        goalSelector.addGoal(1, new MeleeAttackGoal(this, 1.18, true));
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

    void setResting(boolean resting) {
        if (!resting) {
            napUntil = 0;
        }
        if (isResting() == resting) {
            return;
        }
        entityData.set(RESTING, resting);
        if (resting) {
            stopAttention();
            stopSniffing();
            entityData.set(WAGGING, false);
            nextBreath = tickCount + 68;
            voice(XiaobaiSounds.SETTLE, 0.22F);
        } else {
            voice(XiaobaiSounds.WAKE, 0.36F);
        }
    }

    boolean isNapping() {
        return napUntil != 0;
    }

    void napHere() {
        getNavigation().stop();
        napUntil = tickCount + 100 + random.nextInt(101);
        setResting(true);
    }

    void restToHeal() {
        napUntil = 0;
        setResting(true);
    }

    public boolean isSniffing() {
        return entityData.get(SNIFFING);
    }

    void sniffGround() {
        getNavigation().stop();
        sniffUntil = tickCount + 25;
        entityData.set(SNIFFING, true);
        voice(XiaobaiSounds.SNIFF, 0.31F);
    }

    private void stopSniffing() {
        if (isSniffing()) {
            entityData.set(SNIFFING, false);
        }
    }

    public boolean isWagging() {
        return entityData.get(WAGGING);
    }

    boolean canGreet() {
        return tickCount >= nextGreeting && getTarget() == null && !isResting() && !isEating();
    }

    void greet(ServerPlayer player) {
        greet(player, false);
    }

    void greet(ServerPlayer player, boolean reunion) {
        nextGreeting = tickCount + 260;
        setResting(false);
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
        stopSniffing();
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
            setResting(false);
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
        if (level() instanceof ServerLevel) {
            if (isExcited() && tickCount >= nextHop && onGround() && !isInWater()
                && distanceToSqr(attention) <= 12.25) {
                jumpFromGround();
                nextHop = tickCount + 18 + random.nextInt(7);
            }
            if (isNapping() && tickCount >= napUntil) {
                setResting(false);
            }
            if (isSniffing() && tickCount >= sniffUntil) {
                stopSniffing();
            }
            if (isResting() && tickCount >= nextBreath) {
                nextBreath = tickCount + 88;
                voice(XiaobaiSounds.BREATH, 0.16F);
            }
        }
    }

    private void watchPlayer() {
        ServerPlayer player = attention;
        if (!player.isAlive() || player.isSpectator() || player.level() != level()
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
        setResting(false);
        stopAttention();
        stopSniffing();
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

    void callToGuard(Mob attacker) {
        setResting(false);
        stopAttention();
        stopSniffing();
        entityData.set(WAGGING, false);
        getNavigation().stop();
        setTarget(attacker);
        voice(XiaobaiSounds.GUARD, 0.63F);
    }

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (!player.getItemInHand(hand).isEmpty()) {
            return InteractionResult.PASS;
        }
        if (player instanceof ServerPlayer resident && level() instanceof ServerLevel level
            && !resident.isSpectator() && !fetching && getTarget() == null && getHealth() > MIN_HEALTH
            && (!isResting() || isNapping())) {
            setResting(false);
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
        if (source.getEntity() instanceof Player || getHealth() <= MIN_HEALTH
            || !super.hurtServer(level, source, amount)) {
            return false;
        }
        if (isNapping() && getHealth() > MIN_HEALTH) {
            setResting(false);
        }
        return true;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return XiaobaiSounds.HURT;
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return !isResting() && !isSniffing() && !isWagging() && !isEating() && getTarget() == null ? XiaobaiSounds.SNIFF : null;
    }

    @Override
    public int getAmbientSoundInterval() {
        return 480;
    }

    @Override
    public boolean doHurtTarget(ServerLevel level, Entity victim) {
        if (!super.doHurtTarget(level, victim)) {
            return false;
        }
        voice(XiaobaiSounds.BITE, 0.36F);
        return true;
    }

    private void voice(SoundEvent event, float volume) {
        playSound(event, volume, 0.96F + random.nextFloat() * 0.08F);
    }

    @Override
    public void setHealth(float health) {
        float previous = getHealth();
        super.setHealth(Math.max(MIN_HEALTH, health));
        if (previous != getHealth() && level() instanceof ServerLevel level) {
            XiaobaiCompanion.saveHealth(level, getUUID(), getHealth());
        }
    }

    @Override
    public void kill(ServerLevel level) {
        setHealth(MIN_HEALTH);
    }

    @Override
    public void die(DamageSource source) {
        setHealth(MIN_HEALTH);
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
