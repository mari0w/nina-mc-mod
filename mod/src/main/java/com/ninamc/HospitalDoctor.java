package com.ninamc;

import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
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
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

final class HospitalDoctor extends PathfinderMob {
    private static final String STYLE_KEY = "hospital_doctor_style";
    private static final EntityDataAccessor<Integer> STYLE =
        SynchedEntityData.defineId(HospitalDoctor.class, EntityDataSerializers.INT);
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
        return place(level, position, yaw, Style.CLASSIC);
    }

    private static boolean place(ServerLevel level, Vec3 position, float yaw, Style style) {
        var doctor = TYPE.create(level, EntitySpawnReason.TRIGGERED);
        if (doctor == null) {
            return false;
        }
        doctor.setStyle(style);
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
        if (player instanceof ServerPlayer viewer && canInteract(viewer)) {
            if (viewer.isShiftKeyDown() && canManage(viewer)) {
                HospitalVisit.open(viewer, this, HospitalVisit.APPEARANCE);
            } else {
                HospitalRecovery.consult(viewer, this, false);
            }
        }
        return InteractionResult.SUCCESS;
    }

    void choose(ServerPlayer player, int action) {
        if (!canInteract(player)) {
            return;
        }
        if (action == HospitalVisit.START_TREATMENT) {
            HospitalRecovery.consult(player, this, true);
        } else if (canManage(player)) {
            if (action == HospitalVisit.PICK_UP) {
                var item = new ItemStack(ITEM);
                var appearance = style();
                CustomData.update(DataComponents.CUSTOM_DATA, item, tag -> tag.putString(STYLE_KEY, appearance.id));
                item.set(DataComponents.ITEM_MODEL, Platform.id("hospital_" + appearance.id));
                if (!player.getInventory().add(item)) {
                    spawnAtLocation(player.level(), item);
                }
                discard();
            } else if (action >= 0 && action < Style.values().length) {
                setStyle(Style.values()[action]);
            }
        }
    }

    private boolean canInteract(ServerPlayer player) {
        return isAlive() && player.isAlive() && !player.isSpectator() && player.level() == level()
            && player.isWithinEntityInteractionRange(this, 0) && player.hasLineOfSight(this);
    }

    private boolean canManage(ServerPlayer player) {
        return player.mayBuild() && level().mayInteract(player, blockPosition()) && !HospitalRecovery.isPatient(player);
    }

    Style style() {
        return Style.byIndex(entityData.get(STYLE));
    }

    private void setStyle(Style style) {
        entityData.set(STYLE, style.ordinal());
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(STYLE, Style.CLASSIC.ordinal());
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        setStyle(Style.byId(input.getStringOr(STYLE_KEY, Style.CLASSIC.id)));
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putString(STYLE_KEY, style().id);
    }

    enum Style {
        CLASSIC("doctor"),
        IVORY("doctor_ivory"),
        TEAL("doctor_teal"),
        NAVY("doctor_navy");

        final String id;

        Style(String id) {
            this.id = id;
        }

        static Style byIndex(int index) {
            var styles = values();
            return index >= 0 && index < styles.length ? styles[index] : CLASSIC;
        }

        static Style byId(String id) {
            for (var style : values()) {
                if (style.id.equals(id)) {
                    return style;
                }
            }
            return CLASSIC;
        }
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
                var data = context.getItemInHand().getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY);
                var style = Style.byId(data.copyTag().getStringOr(STYLE_KEY, Style.CLASSIC.id));
                if (!place(serverLevel, Vec3.atBottomCenterOf(pos), player.getDirection().getOpposite().toYRot(), style)) {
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
