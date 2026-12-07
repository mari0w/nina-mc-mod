package com.ninamc;

import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.DismountHelper;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.BlockItemStateProperties;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.SupportType;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;

final class PlaygroundSlide extends Entity {
    private static final FurnitureAppearance.Kind KIND = FurnitureAppearance.Kind.PLAYGROUND_SLIDE;
    private static final ResourceKey<EntityType<?>> ENTITY_KEY =
        ResourceKey.create(Registries.ENTITY_TYPE, Platform.id("playground_slide"));
    private static final ResourceKey<Item> ITEM_KEY = ResourceKey.create(Registries.ITEM, Platform.id("playground_slide"));
    private static final EntityDataAccessor<Integer> STYLE = SynchedEntityData.defineId(PlaygroundSlide.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> COLOR = SynchedEntityData.defineId(PlaygroundSlide.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> PROGRESS = SynchedEntityData.defineId(PlaygroundSlide.class, EntityDataSerializers.INT);

    static final EntityType<PlaygroundSlide> TYPE = EntityType.Builder.of(PlaygroundSlide::new, MobCategory.MISC)
        .sized(1.3F, 3.0F).clientTrackingRange(6).updateInterval(1).noSummon().build(ENTITY_KEY);
    static final Item ITEM = new SlideItem(new Item.Properties().setId(ITEM_KEY));

    private PlaygroundSlide(EntityType<? extends PlaygroundSlide> type, Level level) {
        super(type, level);
        noPhysics = true;
        setNoGravity(true);
        blocksBuilding = true;
    }

    static void register() {
        Registry.register(BuiltInRegistries.ENTITY_TYPE, ENTITY_KEY, TYPE);
        Registry.register(BuiltInRegistries.ITEM, ITEM_KEY, ITEM);
        var tab = ResourceKey.create(Registries.CREATIVE_MODE_TAB, Platform.minecraftId("functional_blocks"));
        CreativeModeTabEvents.modifyOutputEvent(tab).register(output -> output.accept(ITEM));
    }

    @Override
    public InteractionResult interact(Player player, InteractionHand hand, Vec3 hit) {
        if (hand != InteractionHand.MAIN_HAND || !isAlive() || player.isSpectator()) {
            return InteractionResult.PASS;
        }
        if (player instanceof ServerPlayer rider && canInteract(rider)) {
            if (rider.isShiftKeyDown()) {
                FurnitureAppearance.openSlide(rider, this);
            } else if (isVehicle()) {
                message(rider, "occupied");
            } else if (!rider.isPassenger() && !rider.isSleeping()) {
                if (!pathClear(rider)) {
                    message(rider, "blocked");
                } else {
                    entityData.set(PROGRESS, 0);
                    if (rider.startRiding(this, true, true)) {
                        message(rider, "riding");
                    }
                }
            }
        }
        return InteractionResult.SUCCESS;
    }

    private boolean canInteract(ServerPlayer player) {
        return level() == player.level() && isAlive() && player.isAlive() && !player.isSpectator()
            && player.isWithinEntityInteractionRange(this, 0.0) && level().mayInteract(player, blockPosition());
    }

    boolean canCustomize(ServerPlayer player) {
        return !isVehicle() && canInteract(player);
    }

    boolean applyAppearance(ServerPlayer player, int style, FurnitureAppearance.Palette color) {
        if (!canCustomize(player)) {
            return false;
        }
        if (style != style() && !fits(player.level(), player, path(style))) {
            message(player, "blocked");
            return false;
        }
        setAppearance(style, color);
        return true;
    }

    private static void message(ServerPlayer player, String key) {
        player.sendOverlayMessage(Component.translatable("nina_mc_mod.playground_slide." + key));
    }

    @Override
    public boolean skipAttackInteraction(Entity attacker) {
        if (attacker instanceof ServerPlayer player && player.isShiftKeyDown() && player.getMainHandItem().isEmpty()
            && canCustomize(player) && level() instanceof ServerLevel world) {
            var item = getPickResult();
            player.getInventory().add(item);
            if (!item.isEmpty()) {
                spawnAtLocation(world, item);
            }
            discard();
        }
        return true;
    }

    @Override
    public ItemStack getPickResult() {
        return appearanceStack(style(), palette());
    }

    @Override
    public boolean isPickable() {
        return isAlive();
    }

    @Override
    public boolean hurtServer(ServerLevel world, DamageSource damage, float amount) {
        return false;
    }

    @Override
    protected boolean canAddPassenger(Entity passenger) {
        return passenger instanceof Player && !isVehicle();
    }

    @Override
    public void tick() {
        super.tick();
        if (!(level() instanceof ServerLevel world)) {
            return;
        }
        if (tickCount % 20 == 0 && !hasFloor(world, path())) {
            ejectPassengers();
            if (Platform.blockDropsEnabled(world)) {
                spawnAtLocation(world, getPickResult());
            }
            discard();
            return;
        }
        if (!(getFirstPassenger() instanceof ServerPlayer rider)) {
            return;
        }
        int next = progress() + 1;
        var feet = riderPosition(path().at(next));
        var clearance = rider.getBoundingBox().move(feet.subtract(rider.position()));
        if (next > path().duration() || !world.getWorldBorder().isWithinBounds(clearance)
            || !world.noBlockCollision(rider, clearance)) {
            rider.stopRiding();
        } else {
            entityData.set(PROGRESS, next);
        }
        rider.resetFallDistance();
    }

    private boolean pathClear(ServerPlayer rider) {
        if (!hasFloor(level(), path()) || safeExit(rider) == null) {
            return false;
        }
        for (int step = 0; step <= path().duration(); step += 3) {
            var feet = riderPosition(path().at(step));
            var bounds = rider.getBoundingBox().move(feet.subtract(rider.position()));
            if (!level().getWorldBorder().isWithinBounds(bounds) || !level().noBlockCollision(rider, bounds)) {
                return false;
            }
        }
        return true;
    }

    private Vec3 riderPosition(SlidePath.Point point) {
        return position().relative(Direction.fromYRot(getYRot()), point.forward()).add(0, point.feet(), 0);
    }

    @Override
    public Vec3 getPassengerRidingPosition(Entity passenger) {
        return riderPosition(path().at(progress())).add(passenger.getVehicleAttachmentPoint(this));
    }

    private Vec3 safeExit(LivingEntity passenger) {
        var front = Direction.fromYRot(getYRot());
        var exit = BlockPos.containing(position().relative(front, path().depthScale * 1.36 + 0.65));
        return DismountHelper.findSafeDismountLocation(passenger.getType(), level(), exit, true);
    }

    @Override
    public Vec3 getDismountLocationForPassenger(LivingEntity passenger) {
        boolean finished = progress() >= path().duration();
        var front = Direction.fromYRot(getYRot());
        if (finished) {
            var exit = safeExit(passenger);
            if (exit != null) {
                return exit;
            }
        }
        var ground = BlockPos.containing(passenger.getX(), getY(), passenger.getZ());
        for (var side : new Direction[]{front.getClockWise(), front.getCounterClockWise(), front.getOpposite()}) {
            var candidate = DismountHelper.findSafeDismountLocation(passenger.getType(), level(), ground.relative(side), true);
            if (candidate != null) {
                return candidate;
            }
        }
        var exit = safeExit(passenger);
        return exit == null ? super.getDismountLocationForPassenger(passenger) : exit;
    }

    private int progress() {
        return entityData.get(PROGRESS);
    }

    boolean sliding() {
        return path().at(progress()).sliding();
    }

    float climbCycle(float partialTick) {
        return (progress() + partialTick) * 0.65F;
    }

    double seatRenderOffset() {
        var point = path().at(progress());
        return point.sliding() ? Math.min(0, point.deck() - SlidePath.SEAT_HEIGHT) : 0;
    }

    private AABB frameBounds(Vec3 at, SlidePath path) {
        boolean forwardAlongX = Direction.fromYRot(getYRot()).getAxis() == Direction.Axis.X;
        double halfDepth = 1.38 * path.depthScale;
        double x = forwardAlongX ? halfDepth : 0.67;
        double z = forwardAlongX ? 0.67 : halfDepth;
        return new AABB(at.x - x, at.y, at.z - z, at.x + x, at.y + path.heightScale * 1.93, at.z + z);
    }

    @Override
    protected AABB makeBoundingBox(Vec3 at) {
        return frameBounds(at, entityData == null ? SlidePath.INDOOR : path());
    }

    @Override
    public void setYRot(float yaw) {
        var previous = Direction.fromYRot(getYRot()).getAxis();
        super.setYRot(yaw);
        if (entityData != null && Direction.fromYRot(yaw).getAxis() != previous) {
            setBoundingBox(makeBoundingBox(position()));
        }
    }

    private boolean hasFloor(Level level, SlidePath path) {
        var front = Direction.fromYRot(getYRot());
        for (double step : new double[]{-1.14, 0, 1.25}) {
            var pos = BlockPos.containing(position().relative(front, step * path.depthScale).add(0, -0.01, 0));
            if (level.isLoaded(pos) && !level.getBlockState(pos).isFaceSturdy(level, pos, Direction.UP, SupportType.CENTER)) {
                return false;
            }
        }
        return true;
    }

    private boolean fits(ServerLevel world, ServerPlayer player, SlidePath path) {
        var frame = frameBounds(position(), path).deflate(1.0E-5);
        if (!world.getWorldBorder().isWithinBounds(frame) || !hasFloor(world, path)
            || !world.noBlockCollision(this, frame) || !world.isUnobstructed(this, Shapes.create(frame))) {
            return false;
        }
        for (var cell : BlockPos.betweenClosed(BlockPos.containing(frame.minX, frame.minY, frame.minZ),
                BlockPos.containing(frame.maxX, frame.maxY, frame.maxZ))) {
            if (!world.isInWorldBounds(cell) || !world.isLoaded(cell) || !world.mayInteract(player, cell)
                || !world.getFluidState(cell).isEmpty()) {
                return false;
            }
        }
        return world.getEntitiesOfClass(PlaygroundSlide.class, frame.inflate(2),
            slide -> slide != this && slide.getBoundingBox().intersects(frame)).isEmpty();
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (key.equals(STYLE)) {
            setBoundingBox(makeBoundingBox(position()));
        }
    }

    int style() {
        return entityData.get(STYLE);
    }

    SlidePath path() {
        return path(style());
    }

    private static SlidePath path(int style) {
        return style == 0 ? SlidePath.INDOOR : SlidePath.GARDEN;
    }

    FurnitureAppearance.Palette palette() {
        return FurnitureAppearance.Palette.byIndex(entityData.get(COLOR));
    }

    private void setAppearance(int style, FurnitureAppearance.Palette color) {
        entityData.set(STYLE, style);
        entityData.set(COLOR, color.ordinal());
    }

    static ItemStack appearanceStack(int style, FurnitureAppearance.Palette color) {
        var stack = new ItemStack(ITEM);
        stack.set(DataComponents.BLOCK_STATE, BlockItemStateProperties.EMPTY.with(KIND.style, style)
            .with(FurnitureAppearance.COLOR, color));
        return stack;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(STYLE, 0);
        builder.define(COLOR, FurnitureAppearance.Palette.ORIGINAL.ordinal());
        builder.define(PROGRESS, 0);
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        int style = input.getIntOr("style", 0);
        var color = FurnitureAppearance.COLOR.getValue(input.getStringOr("color", "")).orElse(FurnitureAppearance.Palette.ORIGINAL);
        setAppearance(style >= 0 && style < KIND.styles.size() ? style : 0, color);
        entityData.set(PROGRESS, Math.clamp(input.getIntOr("progress", 0), 0, path().duration()));
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        output.putInt("style", style());
        output.putString("color", palette().id);
        if (isVehicle()) {
            output.putInt("progress", progress());
        }
    }

    private static final class SlideItem extends Item {
        private SlideItem(Properties properties) {
            super(properties);
        }

        @Override
        public InteractionResult useOn(UseOnContext context) {
            if (context.getClickedFace() != Direction.UP) {
                return InteractionResult.PASS;
            }
            if (context.getLevel() instanceof ServerLevel world && context.getPlayer() instanceof ServerPlayer player) {
                var slide = TYPE.create(world, EntitySpawnReason.TRIGGERED);
                if (slide == null) {
                    return InteractionResult.FAIL;
                }
                var base = context.getClickedPos().above();
                var facing = Direction.fromYRot(context.getRotation()).getOpposite();
                slide.snapTo(base.getX() + 0.5, base.getY(), base.getZ() + 0.5, facing.toYRot(), 0);
                var appearance = FurnitureAppearance.placementProperties(context, KIND);
                var style = appearance.get(KIND.style);
                var color = appearance.get(FurnitureAppearance.COLOR);
                slide.setAppearance(style == null ? 0 : style, color == null ? FurnitureAppearance.Palette.ORIGINAL : color);
                if (!slide.fits(world, player, slide.path()) || !world.addFreshEntity(slide)) {
                    message(player, "blocked");
                    return InteractionResult.FAIL;
                }
                context.getItemInHand().consume(1, player);
            }
            return InteractionResult.SUCCESS;
        }
    }
}
