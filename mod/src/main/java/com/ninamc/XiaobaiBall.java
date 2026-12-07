package com.ninamc;

import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

public final class XiaobaiBall extends ItemEntity {
    private static final EntityDataAccessor<Boolean> CARRIED =
        SynchedEntityData.defineId(XiaobaiBall.class, EntityDataSerializers.BOOLEAN);
    private static final ResourceKey<EntityType<?>> KEY =
        ResourceKey.create(Registries.ENTITY_TYPE, Platform.id("xiaobai_fetch_ball"));
    private static final ResourceKey<Item> ITEM_KEY =
        ResourceKey.create(Registries.ITEM, Platform.id("xiaobai_fetch_ball"));
    public static final EntityType<XiaobaiBall> TYPE = Registry.register(BuiltInRegistries.ENTITY_TYPE, KEY,
        EntityType.Builder.of(XiaobaiBall::new, MobCategory.MISC).sized(0.25F, 0.25F)
            .clientTrackingRange(6).updateInterval(1).noSummon().build(KEY));
    private XiaobaiDog carrier;

    private XiaobaiBall(EntityType<? extends ItemEntity> type, Level level) {
        super(type, level);
    }

    static void register() {
        var item = Registry.register(BuiltInRegistries.ITEM, ITEM_KEY,
            new BallItem(new Item.Properties().setId(ITEM_KEY).stacksTo(1)));
        var tab = ResourceKey.create(Registries.CREATIVE_MODE_TAB, Platform.minecraftId("tools_and_utilities"));
        CreativeModeTabEvents.modifyOutputEvent(tab).register(output -> output.accept(item));
    }

    static Item item() {
        return BuiltInRegistries.ITEM.getValue(ITEM_KEY.identifier());
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(CARRIED, false);
    }

    public boolean isCarried() {
        return entityData.get(CARRIED);
    }

    boolean carriedBy(XiaobaiDog dog) {
        return carrier == dog && isCarried();
    }

    void carry(XiaobaiDog dog) {
        carrier = dog;
        entityData.set(CARRIED, true);
        dog.setCarryingBall(true);
        followCarrier();
    }

    void release() {
        if (carrier != null) {
            carrier.setCarryingBall(false);
        }
        carrier = null;
        entityData.set(CARRIED, false);
        setPickUpDelay(8);
    }

    void returnToPlayer(XiaobaiDog dog, ServerPlayer player) {
        release();
        setPos(dog.position().add(0, 0.08, 0));
        var toPlayer = player.position().subtract(dog.position()).multiply(1, 0, 1).normalize();
        setDeltaMovement(toPlayer.scale(0.16).add(0, 0.08, 0));
    }

    @Override
    public boolean isNoGravity() {
        return isCarried() || super.isNoGravity();
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        if (isCarried()) {
            output.discard("NoGravity");
        }
    }

    @Override
    public void tick() {
        if (carrier != null) {
            if (carrier.isRemoved() || carrier.level() != level() || carrier.getHealth() <= XiaobaiDog.MIN_HEALTH) {
                release();
            } else {
                followCarrier();
            }
        }
        super.tick();
    }

    private void followCarrier() {
        setPos(carrier.position().add(0, 0.30, 0));
        setDeltaMovement(Vec3.ZERO);
        setPickUpDelay(12);
    }

    private static final class BallItem extends Item {
        private BallItem(Properties properties) {
            super(properties);
        }

        @Override
        public InteractionResult use(Level level, Player player, InteractionHand hand) {
            if (!(player instanceof ServerPlayer thrower) || !(level instanceof ServerLevel world)) {
                return InteractionResult.SUCCESS;
            }
            if (thrower.isSpectator()) {
                return InteractionResult.PASS;
            }
            var stack = thrower.getItemInHand(hand);
            var look = thrower.getLookAngle();
            var ball = new XiaobaiBall(TYPE, world);
            ball.setItem(stack.copyWithCount(1));
            ball.setPos(thrower.getEyePosition().add(look.scale(0.25)).add(0, -0.17, 0));
            ball.setDeltaMovement(look.scale(0.93).add(0, 0.20, 0));
            ball.setThrower(thrower);
            ball.setPickUpDelay(15);
            if (!world.addFreshEntity(ball)) {
                return InteractionResult.FAIL;
            }
            thrower.getCooldowns().addCooldown(stack, 10);
            stack.consume(1, thrower);
            XiaobaiCompanion.offerBall(thrower, world, ball);
            return InteractionResult.SUCCESS_SERVER;
        }
    }
}
