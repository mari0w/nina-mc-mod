package com.ninamc;

import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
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
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.SupportType;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;

final class GardenSwing extends Entity {
    private static final FurnitureAppearance.Kind KIND = FurnitureAppearance.Kind.GARDEN_SWING;
    private static final ResourceKey<EntityType<?>> ENTITY_KEY = ResourceKey.create(Registries.ENTITY_TYPE, Platform.id("garden_swing"));
    private static final ResourceKey<Item> ITEM_KEY = ResourceKey.create(Registries.ITEM, Platform.id("garden_swing"));
    private static final EntityDataAccessor<Integer> STYLE = SynchedEntityData.defineId(GardenSwing.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> COLOR = SynchedEntityData.defineId(GardenSwing.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> ANGLE = SynchedEntityData.defineId(GardenSwing.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Integer> LAYOUT = SynchedEntityData.defineId(GardenSwing.class, EntityDataSerializers.INT);
    static final double BASE_PIVOT_HEIGHT = 2.0;
    static final double SEAT_HEIGHT = 0.65;
    private static final double FRAME_HALF = 0.925;
    private static final double SEAT_HALF_WIDTH = 0.53;
    private static final double SEAT_HALF_DEPTH = 0.55;
    private static final double SEAT_BELOW = 0.36;
    private static final String LAYOUT_KEY = "swing_layout";
    static final Layout DEFAULT_LAYOUT = new Layout(2, 2, 24);
    private static final float PHASE_STEP = (float) (Math.TAU / 48.0);
    private static final double FOOT_SPREAD = 0.82;
    private static final double FOOT_DEPTH = 0.75;

    static final EntityType<GardenSwing> TYPE = EntityType.Builder.of(GardenSwing::new, MobCategory.MISC)
        .sized(1.85F, 2.14F).clientTrackingRange(6).updateInterval(1).noSummon().build(ENTITY_KEY);
    static final Item ITEM = new SwingItem(new Item.Properties().setId(ITEM_KEY));

    private Layout layout = DEFAULT_LAYOUT;
    private float phase;
    private float amplitude;
    private float previousAngle;
    private float receivedAngle;
    private int lastAngleTick;

    private GardenSwing(EntityType<? extends GardenSwing> type, Level level) {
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
    public InteractionResult interact(Player player, InteractionHand hand, Vec3 relativeHit) {
        if (hand != InteractionHand.MAIN_HAND || !isAlive() || player.isSpectator()) {
            return InteractionResult.PASS;
        }
        if (player instanceof ServerPlayer viewer && canInteract(viewer)) {
            if (viewer.isShiftKeyDown()) {
                FurnitureAppearance.openSwing(viewer, this);
            } else if (isVehicle() && !hasPassenger(viewer)) {
                viewer.sendOverlayMessage(Component.translatable("nina_mc_mod.garden_swing.occupied"));
            } else if (!viewer.isPassenger() && !viewer.isSleeping()
                && level().noBlockCollision(this, travelBounds(layout))) {
                resetMotion();
                if (viewer.startRiding(this, true, true)) {
                    viewer.sendOverlayMessage(Component.translatable("nina_mc_mod.garden_swing.seated"));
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

    @Override
    public boolean skipAttackInteraction(Entity attacker) {
        if (attacker instanceof ServerPlayer player && player.isShiftKeyDown() && player.getMainHandItem().isEmpty()
            && canCustomize(player) && level() instanceof ServerLevel world) {
            var item = recoveredStack();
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
        return recoveredStack();
    }

    @Override
    public boolean isPickable() {
        return isAlive();
    }

    @Override
    protected boolean canAddPassenger(Entity passenger) {
        return passenger instanceof Player && !isVehicle();
    }

    @Override
    public void tick() {
        super.tick();
        if (!(level() instanceof ServerLevel world)) {
            if (tickCount > lastAngleTick + 1) {
                previousAngle = receivedAngle;
            }
            return;
        }
        if (tickCount % 20 == 0 && !hasFloor(world, layout)) {
            ejectPassengers();
            if (Platform.blockDropsEnabled(world)) {
                spawnAtLocation(world, recoveredStack());
            }
            discard();
            return;
        }

        var rider = getFirstPassenger();
        float angle = entityData.get(ANGLE);
        if (rider == null && amplitude == 0 && angle == 0) {
            return;
        }
        amplitude = rider == null ? Math.max(0, amplitude - 0.75F) : Math.min(layout.arc(), amplitude + 1.25F);
        phase = (phase + PHASE_STEP) % (float) Math.TAU;
        float nextAngle = amplitude * Mth.sin(phase);
        if (nextAngle == angle) {
            return;
        }
        var sweep = seatBounds(angle, rider != null).minmax(seatBounds(nextAngle, rider != null));
        if (world.noBlockCollision(this, sweep)) {
            entityData.set(ANGLE, nextAngle);
        }
    }

    private void resetMotion() {
        phase = 0;
        amplitude = 0;
        entityData.set(ANGLE, 0.0F);
    }

    private AABB seatBounds(float degrees, boolean occupied) {
        var seat = seatPosition(degrees);
        return orientedBox(seat, SEAT_HALF_WIDTH * layout.widthScale(), SEAT_HALF_DEPTH, -SEAT_BELOW, occupied ? 1.3 : 0.65);
    }

    private Vec3 seatPosition(float degrees) {
        double radians = Math.toRadians(degrees);
        double length = layout.ropeLength();
        return position().add(Vec3.directionFromRotation(0, getYRot()).scale(length * Math.sin(radians)))
            .add(0, layout.height() - length * Math.cos(radians), 0);
    }

    private AABB orientedBox(Vec3 center, double halfWidth, double halfDepth, double bottom, double top) {
        boolean forwardAlongX = Direction.fromYRot(getYRot()).getAxis() == Direction.Axis.X;
        double x = forwardAlongX ? halfDepth : halfWidth;
        double z = forwardAlongX ? halfWidth : halfDepth;
        return new AABB(center.x - x, center.y + bottom, center.z - z, center.x + x, center.y + top, center.z + z);
    }

    private AABB frameBounds(Vec3 at, Layout size) {
        return orientedBox(at, FRAME_HALF * size.widthScale(), FRAME_HALF, 0, size.height());
    }

    private AABB travelBounds(Layout size) {
        double radians = Math.toRadians(size.arc());
        double length = size.ropeLength();
        return orientedBox(position(), SEAT_HALF_WIDTH * size.widthScale(), SEAT_HALF_DEPTH + length * Math.sin(radians),
            SEAT_HEIGHT - SEAT_BELOW, size.height());
    }

    @Override
    protected AABB makeBoundingBox(Vec3 at) {
        return frameBounds(at, layout == null ? DEFAULT_LAYOUT : layout);
    }

    @Override
    public void setYRot(float yaw) {
        var previousAxis = Direction.fromYRot(getYRot()).getAxis();
        super.setYRot(yaw);
        if (layout != null && Direction.fromYRot(yaw).getAxis() != previousAxis) {
            setBoundingBox(makeBoundingBox(position()));
        }
    }

    Layout layout() {
        return layout;
    }

    void setLayout(Layout size) {
        entityData.set(LAYOUT, size.encoded());
    }

    boolean applyLayout(ServerPlayer player, Layout size, int style, FurnitureAppearance.Palette color) {
        if (size == null || !canCustomize(player)) {
            return false;
        }
        if (!size.equals(layout)) {
            if (!fits((ServerLevel) level(), player, size)) {
                player.sendOverlayMessage(Component.translatable("nina_mc_mod.garden_swing.blocked"));
                return false;
            }
            resetMotion();
            setLayout(size);
        }
        setAppearance(style, color);
        return true;
    }

    private boolean fits(ServerLevel world, ServerPlayer player, Layout size) {
        var frame = frameBounds(position(), size).deflate(1.0E-5);
        var travel = travelBounds(size).deflate(1.0E-5);
        var area = frame.minmax(travel);
        if (!hasFloor(world, size) || !canPlace(world, player, area)
            || !world.noBlockCollision(this, frame) || !world.noBlockCollision(this, travel)
            || !world.isUnobstructed(this, Shapes.create(frame))) {
            return false;
        }
        return world.getEntitiesOfClass(GardenSwing.class, area.inflate(3),
            other -> other != this && (other.overlaps(frame) || other.overlaps(travel))).isEmpty();
    }

    private boolean overlaps(AABB bounds) {
        return getBoundingBox().intersects(bounds) || travelBounds(layout).intersects(bounds);
    }

    @Override
    public Vec3 getPassengerRidingPosition(Entity passenger) {
        // Player hips sit slightly above their vanilla vehicle attachment.
        return seatPosition(entityData.get(ANGLE)).add(0, -0.10, 0);
    }

    @Override
    public Vec3 getDismountLocationForPassenger(LivingEntity passenger) {
        var front = Direction.fromYRot(getYRot());
        for (var direction : new Direction[] {front.getClockWise(), front.getCounterClockWise(), front, front.getOpposite()}) {
            int first = direction.getAxis() == front.getAxis() ? 2 : layout.width() / 2 + 1;
            for (int distance = first; distance <= first + 1; distance++) {
                var pos = blockPosition().relative(direction, distance);
                var destination = DismountHelper.findSafeDismountLocation(passenger.getType(), level(), pos, true);
                if (destination != null) {
                    return destination;
                }
            }
        }
        return super.getDismountLocationForPassenger(passenger);
    }

    private boolean hasFloor(Level level, Layout size) {
        var front = Direction.fromYRot(getYRot());
        var side = front.getClockWise();
        var center = position().add(0, -0.01, 0);
        for (var lateral : new Direction[] {side, side.getOpposite()}) {
            var support = center.relative(lateral, FOOT_SPREAD * size.widthScale());
            for (var end : new Direction[] {front, front.getOpposite()}) {
                var foot = BlockPos.containing(support.relative(end, FOOT_DEPTH));
                if (level.isLoaded(foot)
                    && !level.getBlockState(foot).isFaceSturdy(level, foot, Direction.UP, SupportType.CENTER)) {
                    return false;
                }
            }
        }
        return true;
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (key.equals(LAYOUT)) {
            layout = Layout.decode(entityData.get(LAYOUT));
            setBoundingBox(makeBoundingBox(position()));
        } else if (key.equals(ANGLE) && level().isClientSide()) {
            previousAngle = receivedAngle;
            receivedAngle = entityData.get(ANGLE);
            lastAngleTick = tickCount;
        }
    }

    float renderedAngle(float partialTick) {
        return Mth.lerp(partialTick, previousAngle, receivedAngle);
    }

    int style() {
        return entityData.get(STYLE);
    }

    FurnitureAppearance.Palette palette() {
        return FurnitureAppearance.Palette.byIndex(entityData.get(COLOR));
    }

    void setAppearance(int style, FurnitureAppearance.Palette color) {
        entityData.set(STYLE, style);
        entityData.set(COLOR, color.ordinal());
    }

    static ItemStack appearanceStack(int style, FurnitureAppearance.Palette color) {
        var stack = new ItemStack(ITEM);
        stack.set(DataComponents.BLOCK_STATE, BlockItemStateProperties.EMPTY.with(KIND.style, style)
            .with(FurnitureAppearance.COLOR, color));
        return stack;
    }

    private ItemStack recoveredStack() {
        var stack = appearanceStack(style(), palette());
        var tag = new CompoundTag();
        tag.putInt(LAYOUT_KEY, layout.encoded());
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        return stack;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(STYLE, 0);
        builder.define(COLOR, FurnitureAppearance.Palette.ORIGINAL.ordinal());
        builder.define(ANGLE, 0.0F);
        builder.define(LAYOUT, DEFAULT_LAYOUT.encoded());
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        int style = input.getIntOr("style", 0);
        var color = FurnitureAppearance.COLOR.getValue(input.getStringOr("color", "")).orElse(FurnitureAppearance.Palette.ORIGINAL);
        setAppearance(style >= 0 && style < KIND.styles.size() ? style : 0, color);
        setLayout(Layout.decode(input.getIntOr(LAYOUT_KEY, DEFAULT_LAYOUT.encoded())));
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        output.putInt("style", style());
        output.putString("color", palette().id);
        output.putInt(LAYOUT_KEY, layout.encoded());
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        return false;
    }

    record Layout(int width, int height, int arc) {
        static boolean valid(int width, int height, int arc) {
            return width >= 2 && width <= 4 && height >= 2 && height <= 4 && arc >= 24 && arc <= 40;
        }

        static Layout fromMenu(int width, int heightAndArc) {
            int height = heightAndArc / 100;
            int arc = heightAndArc % 100;
            return valid(width, height, arc) ? new Layout(width, height, arc) : null;
        }

        static Layout decode(int value) {
            var settings = fromMenu(value / 1000, value % 1000);
            return settings == null ? DEFAULT_LAYOUT : settings;
        }

        int heightAndArc() {
            return height * 100 + arc;
        }

        int encoded() {
            return width * 1000 + heightAndArc();
        }

        double widthScale() {
            return width / 2.0;
        }

        double ropeLength() {
            return height - SEAT_HEIGHT;
        }
    }

    private static final class SwingItem extends Item {
        private SwingItem(Properties properties) {
            super(properties);
        }

        @Override
        public InteractionResult useOn(UseOnContext context) {
            if (context.getClickedFace() != Direction.UP) {
                return InteractionResult.PASS;
            }
            if (context.getLevel() instanceof ServerLevel world && context.getPlayer() instanceof ServerPlayer player) {
                var swing = TYPE.create(world, EntitySpawnReason.TRIGGERED);
                if (swing == null) {
                    return InteractionResult.FAIL;
                }
                var base = context.getClickedPos().above();
                var facing = Direction.fromYRot(context.getRotation()).getOpposite();
                swing.snapTo(base.getX() + 0.5, base.getY(), base.getZ() + 0.5, facing.toYRot(), 0);
                var data = context.getItemInHand().get(DataComponents.CUSTOM_DATA);
                var settings = data == null ? DEFAULT_LAYOUT
                    : Layout.decode(data.copyTag().getIntOr(LAYOUT_KEY, DEFAULT_LAYOUT.encoded()));
                if (!swing.fits(world, player, settings)) {
                    player.sendOverlayMessage(Component.translatable("nina_mc_mod.garden_swing.blocked"));
                    return InteractionResult.FAIL;
                }
                swing.setLayout(settings);
                var appearance = FurnitureAppearance.placementProperties(context, KIND);
                var style = appearance.get(KIND.style);
                var color = appearance.get(FurnitureAppearance.COLOR);
                swing.setAppearance(style == null ? 0 : style, color == null ? FurnitureAppearance.Palette.ORIGINAL : color);
                if (!world.addFreshEntity(swing)) {
                    return InteractionResult.FAIL;
                }
                context.getItemInHand().consume(1, player);
            }
            return InteractionResult.SUCCESS;
        }
    }

    private static boolean canPlace(ServerLevel world, ServerPlayer player, AABB bounds) {
        if (!world.getWorldBorder().isWithinBounds(bounds)) {
            return false;
        }
        var min = BlockPos.containing(bounds.minX, bounds.minY, bounds.minZ);
        var max = BlockPos.containing(bounds.maxX, bounds.maxY, bounds.maxZ);
        for (var cell : BlockPos.betweenClosed(min, max)) {
            if (!world.isInWorldBounds(cell) || !world.isLoaded(cell) || !world.mayInteract(player, cell)
                || !world.getFluidState(cell).isEmpty()) {
                return false;
            }
        }
        return true;
    }
}
