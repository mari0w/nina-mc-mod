package com.ninamc;

import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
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
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.level.Level;

public final class NightmareGuard extends PathfinderMob {
    private static final ResourceKey<EntityType<?>> KEY =
        ResourceKey.create(Registries.ENTITY_TYPE, Platform.id("nightmare_guard"));
    private static final ResourceKey<DamageType> STRIKE =
        ResourceKey.create(Registries.DAMAGE_TYPE, Platform.id("nightmare_strike"));
    static final EntityType<NightmareGuard> TYPE = EntityType.Builder.of(NightmareGuard::new, MobCategory.MISC)
        .sized(0.65F, 1.95F).clientTrackingRange(8).noSave().build(KEY);
    private static final EntityDataAccessor<Integer> STYLE =
        SynchedEntityData.defineId(NightmareGuard.class, EntityDataSerializers.INT);

    private NightmareGuard(EntityType<? extends NightmareGuard> type, Level level) {
        super(type, level);
        setPersistenceRequired();
    }

    static void register() {
        Registry.register(BuiltInRegistries.ENTITY_TYPE, KEY, TYPE);
        FabricDefaultAttributeRegistry.register(TYPE, attributes());
    }

    private static AttributeSupplier.Builder attributes() {
        return createMobAttributes().add(Attributes.MAX_HEALTH, 18).add(Attributes.MOVEMENT_SPEED, 0.24)
            .add(Attributes.ATTACK_DAMAGE, 3).add(Attributes.FOLLOW_RANGE, 40);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(1, new MeleeAttackGoal(this, 1.05, true));
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(STYLE, 0);
    }

    void prepare(int style, double health, double speed, double damage) {
        entityData.set(STYLE, style);
        getAttribute(Attributes.MAX_HEALTH).setBaseValue(health);
        getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(speed);
        getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(damage);
        setHealth((float) health);
        ItemStack sword = new ItemStack(Items.IRON_SWORD);
        sword.set(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY);
        sword.set(DataComponents.DAMAGE_TYPE, registryAccess().lookupOrThrow(Registries.DAMAGE_TYPE).getOrThrow(STRIKE));
        setItemSlot(EquipmentSlot.MAINHAND, sword);
        setDropChance(EquipmentSlot.MAINHAND, 0);
        setNoAi(true);
    }

    int style() {
        return entityData.get(STYLE);
    }

    @Override
    public boolean canAttack(LivingEntity target) {
        // The fight has its own difficulty, including on worlds set to Peaceful.
        return target instanceof ServerPlayer player && target.canBeSeenAsEnemy()
            && NightmareEscrow.get(player) != null;
    }

    @Override
    protected boolean shouldDropLoot(ServerLevel level) {
        return false;
    }

    @Override
    public boolean shouldDropExperience() {
        return false;
    }
}
