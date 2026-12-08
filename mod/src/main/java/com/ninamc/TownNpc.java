package com.ninamc;

import java.util.List;
import java.util.Optional;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.dialog.ActionButton;
import net.minecraft.server.dialog.CommonButtonData;
import net.minecraft.server.dialog.CommonDialogData;
import net.minecraft.server.dialog.DialogAction;
import net.minecraft.server.dialog.NoticeDialog;
import net.minecraft.server.dialog.body.PlainMessage;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.Merchant;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

final class TownNpc extends PathfinderMob implements Merchant {
    private static final EntityDataAccessor<Integer> LOOK = SynchedEntityData.defineId(TownNpc.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> SEATED = SynchedEntityData.defineId(TownNpc.class, EntityDataSerializers.BOOLEAN);
    private static final ResourceKey<EntityType<?>> KEY = ResourceKey.create(Registries.ENTITY_TYPE, Platform.id("town_resident"));
    static final EntityType<TownNpc> TYPE = EntityType.Builder.of(TownNpc::new, MobCategory.MISC).sized(0.6F, 1.8F).clientTrackingRange(6).noSave().build(KEY);
    private TownProfile.Role role = TownProfile.Role.SHOPPER;
    private MerchantOffers offers = new MerchantOffers();
    private Player tradingPlayer;
    private long lastGesture = -100L;

    private TownNpc(EntityType<? extends TownNpc> type, Level level) {
        super(type, level);
        setNoAi(true);
        setNoGravity(true);
        setPersistenceRequired();
    }

    static void register() {
        Registry.register(BuiltInRegistries.ENTITY_TYPE, KEY, TYPE);
        FabricDefaultAttributeRegistry.register(TYPE, createMobAttributes());
    }

    static TownNpc spawn(ServerLevel level, TownProfile.Stop stop, TownProfile.Role role, int look) {
        if (!level.hasChunkAt(BlockPos.containing(stop.position()))) return null;
        var actor = TYPE.create(level, EntitySpawnReason.TRIGGERED);
        if (actor == null) return null;
        actor.role = role;
        actor.entityData.set(LOOK, TownOutfit.select(role, look).ordinal());
        actor.setCustomName(Component.translatable(role.translation()));
        actor.snapTo(stop.position(), stop.yaw(), 0);
        actor.setYBodyRot(stop.yaw());
        actor.setYHeadRot(stop.yaw());
        actor.offers = stock(role);
        return level.noCollision(actor, actor.getBoundingBox()) && level.addFreshEntity(actor) ? actor : null;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(LOOK, TownOutfit.STREET_COAT.ordinal());
        data.define(SEATED, false);
    }

    int lookVariant() {
        return entityData.get(LOOK);
    }

    boolean seated() {
        return entityData.get(SEATED);
    }

    void seated(boolean seated) {
        entityData.set(SEATED, seated);
    }

    void stride(Vec3 step) {
        rotateToward((float)(Math.toDegrees(Math.atan2(step.z, step.x)) - 90.0), 12.0F);
        move(MoverType.SELF, step);
    }

    void rotateToward(float direction, float step) {
        float yaw = getYRot() + Mth.clamp(Mth.wrapDegrees(direction - getYRot()), -step, step);
        setYRot(yaw);
        setYBodyRot(yaw);
        setYHeadRot(yaw);
    }

    void glanceAt(Vec3 target) {
        Vec3 delta = target.subtract(position());
        if (delta.horizontalDistanceSqr() >= 0.01) {
            float yaw = (float)(Math.toDegrees(Math.atan2(delta.z, delta.x)) - 90.0);
            setYHeadRot(getYRot() + Mth.clamp(Mth.wrapDegrees(yaw - getYRot()), -60.0F, 60.0F));
        }
    }

    void gesture() {
        long now = level().getGameTime();
        if (now - lastGesture >= 30L) {
            this.lastGesture = now;
            swingForAttack(InteractionHand.MAIN_HAND);
        }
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
    public void push(Entity entity) {
    }

    @Override
    public boolean canCollideWith(Entity entity) {
        return false;
    }

    @Override
    public boolean canBeCollidedWith(Entity entity) {
        return false;
    }

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (hand == InteractionHand.MAIN_HAND && !player.isSpectator() && role.stationary()) {
            if (player instanceof ServerPlayer visitor && visitor.isWithinEntityInteractionRange(this, 0.0) && visitor.hasLineOfSight(this)) {
                glanceAt(visitor.position());
                gesture();
                if (role.clerk()) {
                    if (tradingPlayer != null && stillValid(tradingPlayer)) {
                        return InteractionResult.SUCCESS;
                    }

                    this.tradingPlayer = visitor;
                    openTradingScreen(visitor, Component.translatable(role.translation()), 1);
                } else {
                    NoticeDialog dialog = new NoticeDialog(
                        new CommonDialogData(
                            Component.translatable(role.translation()),
                            Optional.empty(),
                            true,
                            false,
                            DialogAction.CLOSE,
                            List.of(new PlainMessage(Component.translatable("nina_mc_mod.town.reception.directions"), 260)),
                            List.of()
                        ),
                        new ActionButton(new CommonButtonData(Component.translatable("gui.done"), Optional.empty(), 130), Optional.empty())
                    );
                    visitor.openDialog(Holder.direct(dialog));
                }
            }

            return InteractionResult.SUCCESS;
        } else {
            return InteractionResult.PASS;
        }
    }

    private static MerchantOffers stock(TownProfile.Role role) {
        MerchantOffers offers = new MerchantOffers();
        switch (role) {
            case TEA:
                ItemStack tea = new ItemStack(Items.HONEY_BOTTLE);
                tea.set(DataComponents.CUSTOM_NAME, Component.translatable("nina_mc_mod.town.tea"));
                offers.add(new MerchantOffer(new ItemCost(Items.EMERALD), tea, 12, 0, 0.0F));
                offers.add(offer(Items.COOKIE, 3));
                break;
            case CAFE:
                offers.add(offer(Items.COOKIE, 4));
                offers.add(offer(Items.PUMPKIN_PIE, 1));
                break;
            case TOYS:
                offers.add(offer(BuiltInRegistries.ITEM.getValue(Platform.id("xiaobai_fetch_ball")), 1));
                offers.add(offer(Items.FIREWORK_STAR, 1));
        }

        return offers;
    }

    private static MerchantOffer offer(Item item, int count) {
        return new MerchantOffer(new ItemCost(Items.EMERALD), new ItemStack(item, count), 12, 0, 0.0F);
    }

    @Override
    public void setTradingPlayer(Player player) {
        this.tradingPlayer = player;
    }

    @Override
    public Player getTradingPlayer() {
        return tradingPlayer;
    }

    @Override
    public MerchantOffers getOffers() {
        return offers;
    }

    @Override
    public void overrideOffers(MerchantOffers offers) {
        this.offers = offers;
    }

    @Override
    public void notifyTrade(MerchantOffer offer) {
        offer.increaseUses();
        gesture();
    }

    @Override
    public void notifyTradeUpdated(ItemStack stack) {
    }

    @Override
    public int getVillagerXp() {
        return 0;
    }

    @Override
    public void overrideXp(int xp) {
    }

    @Override
    public boolean showProgressBar() {
        return false;
    }

    @Override
    public SoundEvent getNotifyTradeSound() {
        return SoundEvents.VILLAGER_YES;
    }

    @Override
    public boolean isClientSide() {
        return level().isClientSide();
    }

    @Override
    public boolean stillValid(Player player) {
        return isAlive() && player == tradingPlayer && player.isAlive() && player.level() == level() && player.distanceToSqr(this) <= 36.0;
    }
}
