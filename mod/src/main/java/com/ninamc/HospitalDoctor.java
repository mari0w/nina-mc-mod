package com.ninamc;

import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

final class HospitalDoctor extends PathfinderMob {
    private static final ResourceKey<EntityType<?>> ENTITY_KEY =
        ResourceKey.create(Registries.ENTITY_TYPE, Platform.id("hospital_doctor"));
    private static final ResourceKey<Item> ITEM_KEY =
        ResourceKey.create(Registries.ITEM, Platform.id("hospital_doctor"));
    static final EntityType<HospitalDoctor> TYPE = EntityType.Builder.of(HospitalDoctor::new, MobCategory.MISC)
        .sized(0.60F, 1.86F).clientTrackingRange(8).build(ENTITY_KEY);
    private static final Item ITEM = new DoctorItem(new Item.Properties().setId(ITEM_KEY).stacksTo(1));

    private HospitalDoctor(EntityType<? extends HospitalDoctor> type, Level level) {
        super(type, level);
        setNoAi(true);
        setPersistenceRequired();
    }

    static void register() {
        Registry.register(BuiltInRegistries.ENTITY_TYPE, ENTITY_KEY, TYPE);
        FabricDefaultAttributeRegistry.register(TYPE, createMobAttributes());
        Registry.register(BuiltInRegistries.ITEM, ITEM_KEY, ITEM);
        var tab = ResourceKey.create(Registries.CREATIVE_MODE_TAB, Platform.minecraftId("functional_blocks"));
        CreativeModeTabEvents.modifyOutputEvent(tab).register(output -> output.accept(ITEM));
    }

    static boolean place(ServerLevel level, Vec3 position, float yaw) {
        var doctor = TYPE.create(level, EntitySpawnReason.TRIGGERED);
        if (doctor == null) {
            return false;
        }
        doctor.snapTo(position, yaw, 0);
        doctor.setYHeadRot(yaw);
        doctor.setYBodyRot(yaw);
        return level.getWorldBorder().isWithinBounds(doctor.blockPosition())
            && level.noCollision(doctor, doctor.getBoundingBox()) && level.addFreshEntity(doctor);
    }

    @Override
    public boolean isInvulnerableTo(ServerLevel level, DamageSource source) {
        return !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY) || super.isInvulnerableTo(level, source);
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND || player.isSpectator()) {
            return InteractionResult.PASS;
        }
        if (player instanceof ServerPlayer viewer && viewer.isWithinEntityInteractionRange(this, 0)) {
            if (viewer.isShiftKeyDown() && viewer.getMainHandItem().isEmpty() && viewer.mayBuild()
                && level().mayInteract(viewer, blockPosition()) && !HospitalRecovery.isPatient(viewer)) {
                var item = new ItemStack(ITEM);
                if (!viewer.getInventory().add(item)) {
                    spawnAtLocation(viewer.level(), item);
                }
                discard();
            } else {
                HospitalRecovery.consult(viewer, this);
            }
        }
        return InteractionResult.SUCCESS;
    }

    private static final class DoctorItem extends Item {
        private DoctorItem(Properties properties) {
            super(properties);
        }

        @Override
        public InteractionResult useOn(UseOnContext context) {
            var player = context.getPlayer();
            var pos = context.getClickedPos().relative(context.getClickedFace());
            var level = context.getLevel();
            if (player == null || !player.mayBuild() || !level.mayInteract(player, pos)
                || !player.mayUseItemAt(pos, context.getClickedFace(), context.getItemInHand())) {
                return InteractionResult.FAIL;
            }
            if (level instanceof ServerLevel serverLevel) {
                if (!place(serverLevel, Vec3.atBottomCenterOf(pos), player.getDirection().getOpposite().toYRot())) {
                    return InteractionResult.FAIL;
                }
                if (!player.hasInfiniteMaterials()) {
                    context.getItemInHand().shrink(1);
                }
            }
            return InteractionResult.SUCCESS;
        }
    }
}
