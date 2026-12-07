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
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.BlockItemStateProperties;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

final class HospitalDoctor extends PathfinderMob {
    static final int CELEBRATION_TICKS = 42;
    private static final FurnitureAppearance.Kind KIND = FurnitureAppearance.Kind.HOSPITAL_DOCTOR;
    private static final String STYLE_KEY = "hospital_doctor_style";
    private static final String COLOR_KEY = "hospital_doctor_color";
    private static final EntityDataAccessor<Integer> STYLE =
        SynchedEntityData.defineId(HospitalDoctor.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> COLOR =
        SynchedEntityData.defineId(HospitalDoctor.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Long> CELEBRATION_START =
        SynchedEntityData.defineId(HospitalDoctor.class, EntityDataSerializers.LONG);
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
        return place(level, position, yaw, 0, FurnitureAppearance.Palette.ORIGINAL);
    }

    private static boolean place(ServerLevel level, Vec3 position, float yaw, int style, FurnitureAppearance.Palette palette) {
        var doctor = TYPE.create(level, EntitySpawnReason.TRIGGERED);
        if (doctor == null) {
            return false;
        }
        doctor.setAppearance(style, palette);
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
                FurnitureAppearance.openDoctor(viewer, this);
            } else {
                HospitalRecovery.consult(viewer, this, false);
            }
        }
        return InteractionResult.SUCCESS;
    }

    void startTreatment(ServerPlayer player) {
        if (canInteract(player)) {
            HospitalRecovery.consult(player, this, true);
        }
    }

    @Override
    public boolean skipAttackInteraction(Entity attacker) {
        if (attacker instanceof ServerPlayer player && player.isShiftKeyDown()
            && player.getMainHandItem().isEmpty() && canCustomize(player)) {
            var item = appearanceStack();
            player.getInventory().add(item);
            if (!item.isEmpty()) {
                spawnAtLocation(player.level(), item);
            }
            discard();
        }
        return true;
    }

    private boolean canInteract(ServerPlayer player) {
        return isAlive() && player.isAlive() && !player.isSpectator() && player.level() == level()
            && player.isWithinEntityInteractionRange(this, 0) && player.hasLineOfSight(this);
    }

    private boolean canManage(ServerPlayer player) {
        return player.mayBuild() && level().mayInteract(player, blockPosition()) && !HospitalRecovery.isPatient(player);
    }

    boolean canCustomize(ServerPlayer player) {
        return canInteract(player) && canManage(player);
    }

    int style() {
        return entityData.get(STYLE);
    }

    FurnitureAppearance.Palette palette() {
        return FurnitureAppearance.Palette.byIndex(entityData.get(COLOR));
    }

    void setAppearance(int style, FurnitureAppearance.Palette palette) {
        entityData.set(STYLE, style);
        entityData.set(COLOR, palette.ordinal());
    }

    void celebrate() {
        entityData.set(CELEBRATION_START, level().getGameTime());
    }

    float celebrationAge(float partialTick) {
        long start = entityData.get(CELEBRATION_START);
        return start < 0 ? CELEBRATION_TICKS : Math.max(0, level().getGameTime() - start + partialTick);
    }

    private ItemStack appearanceStack() {
        var item = new ItemStack(ITEM);
        var palette = palette();
        var model = "hospital_" + KIND.styles.get(style());
        if (palette != FurnitureAppearance.Palette.ORIGINAL) {
            model += "/" + palette.id;
        }
        item.set(DataComponents.ITEM_MODEL, Platform.id(model));
        item.set(DataComponents.BLOCK_STATE, BlockItemStateProperties.EMPTY.with(KIND.style, style())
            .with(FurnitureAppearance.COLOR, palette));
        return item;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(STYLE, 0);
        builder.define(COLOR, FurnitureAppearance.Palette.ORIGINAL.ordinal());
        builder.define(CELEBRATION_START, -1L);
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        int style = styleIndex(input.getStringOr(STYLE_KEY, ""));
        var palette = FurnitureAppearance.Palette.byId(input.getStringOr(COLOR_KEY, ""));
        setAppearance(style, palette == null ? FurnitureAppearance.Palette.ORIGINAL : palette);
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putString(STYLE_KEY, KIND.styles.get(style()));
        output.putString(COLOR_KEY, palette().id);
    }

    private static int styleIndex(String id) {
        return Math.max(0, KIND.styles.indexOf(id));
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
                var legacy = data.copyTag().getString(STYLE_KEY);
                var appearance = FurnitureAppearance.placementProperties(context, KIND);
                var style = legacy.map(HospitalDoctor::styleIndex).orElseGet(() -> appearance.get(KIND.style));
                var palette = legacy.isPresent() ? FurnitureAppearance.Palette.ORIGINAL : appearance.get(FurnitureAppearance.COLOR);
                if (!place(serverLevel, Vec3.atBottomCenterOf(pos), player.getDirection().getOpposite().toYRot(),
                    style == null ? 0 : style, palette == null ? FurnitureAppearance.Palette.ORIGINAL : palette)) {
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
