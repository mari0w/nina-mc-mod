package com.ninamc;

import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.scores.criteria.ObjectiveCriteria;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult;

public final class CampusBall extends ItemEntity {
    public static final EntityType<CampusBall> BASKETBALL = registerType("campus_basketball");
    public static final EntityType<CampusBall> FOOTBALL = registerType("campus_football");
    private static final double GRAVITY = .048;
    private static final double RADIUS = .11;
    private static final double FLOOR_DAMPING = .85;
    private long lastKickTick = Long.MIN_VALUE;
    private int bounceSoundDelay;

    private static EntityType<CampusBall> registerType(String name) {
        var key = ResourceKey.create(Registries.ENTITY_TYPE, Platform.id(name));
        return Registry.register(BuiltInRegistries.ENTITY_TYPE, key,
            EntityType.Builder.of(CampusBall::new, MobCategory.MISC).sized((float) (RADIUS * 2), (float) (RADIUS * 2))
                .clientTrackingRange(6).updateInterval(2).build(key));
    }

    private CampusBall(EntityType<? extends ItemEntity> type, Level level) {
        super(type, level);
        setItem(new ItemStack(BuiltInRegistries.ITEM.getValue(Platform.id(itemName(type)))));
        setNeverPickUp();
        setUnlimitedLifetime();
    }

    static void register() {
        var basketball = registerItem(BASKETBALL);
        var football = registerItem(FOOTBALL);
        var tab = ResourceKey.create(Registries.CREATIVE_MODE_TAB, Platform.minecraftId("tools_and_utilities"));
        CreativeModeTabEvents.modifyOutputEvent(tab).register(out -> {
            out.accept(basketball);
            out.accept(football);
        });
        Platform.serverboundPlay().register(Kick.TYPE, Kick.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(Kick.TYPE, (request, context) -> {
            var player = context.player();
            var world = player.level();
            if (canPlay(player) && world.getEntity(request.entityId()) instanceof CampusBall ball && ball.isFootball()) {
                ball.kick(world, player);
            }
        });
    }

    private static Item registerItem(EntityType<CampusBall> type) {
        var key = ResourceKey.create(Registries.ITEM, Platform.id(itemName(type)));
        return Registry.register(BuiltInRegistries.ITEM, key, new BallItem(new Item.Properties().setId(key).stacksTo(1), type));
    }

    private static String itemName(EntityType<?> type) {
        return type == BASKETBALL ? "campus_basketball" : "campus_football";
    }

    private static boolean canPlay(Player player) {
        return player.isAlive() && !player.isSpectator() && !HospitalRecovery.isPatient(player);
    }

    private boolean isBasketball() {
        return getType() == BASKETBALL;
    }

    public boolean isFootball() {
        return getType() == FOOTBALL;
    }

    @Override
    public boolean isPickable() {
        return !isRemoved();
    }

    @Override
    public InteractionResult interact(Player player, InteractionHand hand, Vec3 hit) {
        if (!canPlay(player)) return InteractionResult.FAIL;
        if (level() instanceof ServerLevel world) {
            if (!player.mayInteract(world, blockPosition()) || isRemoved()
                || !player.getInventory().add(getItem().copy())) return InteractionResult.FAIL;
            world.playSound(null, blockPosition(), SoundEvents.ITEM_PICKUP, SoundSource.PLAYERS, .35F, 1.05F);
            discard();
        }
        return InteractionResult.SUCCESS;
    }

    private void kick(ServerLevel world, Player player) {
        long now = world.getGameTime();
        if (!player.mayInteract(world, blockPosition()) || (lastKickTick != Long.MIN_VALUE && now - lastKickTick < 6)) return;
        var eye = player.getEyePosition();
        var target = getBoundingBox().getCenter();
        if (eye.distanceToSqr(target) > 16 || world.clip(new ClipContext(eye, target, ClipContext.Block.COLLIDER,
            ClipContext.Fluid.NONE, player)).getType() != HitResult.Type.MISS) return;
        var forward = player.getLookAngle().multiply(1, 0, 1).normalize();
        if (forward.lengthSqr() < .01) return;
        lastKickTick = now;
        setThrower(player);
        setDeltaMovement(forward.scale(player.isSprinting() ? .94 : .66).add(0, .12, 0));
        world.playSound(null, blockPosition(), SoundEvents.WOOL_HIT, SoundSource.PLAYERS, .65F, .82F);
    }

    @Override
    protected double getDefaultGravity() {
        return GRAVITY;
    }

    @Override
    public void tick() {
        Vec3 before = position().add(0, RADIUS, 0);
        Vec3 velocity = getDeltaMovement();
        super.tick();
        if (!(level() instanceof ServerLevel world) || isRemoved()) return;
        if (bounceSoundDelay > 0) bounceSoundDelay--;
        var after = position().add(0, RADIUS, 0);
        if (getOwner() instanceof ServerPlayer owner && before.distanceToSqr(after) > .0004) {
            if (score(world, owner, before, after)) {
                setThrower(null);
                return;
            }
        }
        if (horizontalCollision && velocity.horizontalDistanceSqr() > .012) {
            var travel = after.subtract(before);
            double x = Math.abs(travel.x - velocity.x) > .01 ? -.60 * velocity.x : velocity.x;
            double z = Math.abs(travel.z - velocity.z) > .01 ? -.60 * velocity.z : velocity.z;
            setDeltaMovement(x, getDeltaMovement().y, z);
        } else if (onGround() && !isBasketball() && velocity.horizontalDistanceSqr() > .0006) {
            setDeltaMovement(velocity.x * FLOOR_DAMPING, getDeltaMovement().y, velocity.z * FLOOR_DAMPING);
        }
        if (onGround() && velocity.y < -.19) {
            var motion = getDeltaMovement();
            setDeltaMovement(motion.x, (GRAVITY - velocity.y) * (isBasketball() ? .62 : .28), motion.z);
            if (bounceSoundDelay == 0) {
                world.playSound(null, blockPosition(), SoundEvents.WOOL_HIT, SoundSource.PLAYERS, .55F, .90F);
                bounceSoundDelay = 5;
            }
        }
    }

    private boolean score(ServerLevel world, ServerPlayer player, Vec3 from, Vec3 to) {
        if (!canPlay(player) || player.level() != world || (isBasketball() && from.y <= to.y)) return false;
        Vec3 min = new Vec3(Math.min(from.x, to.x)-1, Math.min(from.y, to.y)-1, Math.min(from.z, to.z)-1);
        Vec3 max = new Vec3(Math.max(from.x, to.x)+1, Math.max(from.y, to.y)+2, Math.max(from.z, to.z)+1);
        for (BlockPos pos : BlockPos.betweenClosed(BlockPos.containing(min), BlockPos.containing(max))) {
            if (!world.isLoaded(pos)) continue;
            var state = world.getBlockState(pos);
            if (!state.is(ShopFixture.block("xiaobuwan_campus_sports"))) continue;
            var facing = state.getValue(HorizontalDirectionalBlock.FACING);
            int style = state.getValue(ShopFixture.STYLE);
            boolean hit = isBasketball() ? style == 3 && throughRim(from, to, rim(pos, facing))
                : style == 5 && throughGoal(world, pos, facing, from, to);
            if (hit) {
                recordScore(world, player);
                var velocity = getDeltaMovement();
                setDeltaMovement(isBasketball() ? velocity.multiply(.08, 1, .08) : velocity.scale(.22));
                world.playSound(null, pos, SoundEvents.NOTE_BLOCK_PLING.value(), SoundSource.PLAYERS, .8F, 1.3F);
                return true;
            }
        }
        return false;
    }

    private static Vec3 forward(Direction direction) {
        return new Vec3(direction.getStepX(), 0, direction.getStepZ());
    }

    private static Vec3 rim(BlockPos pos, Direction direction) {
        return Vec3.atBottomCenterOf(pos).add(forward(direction).scale(.24)).add(0, .422, 0);
    }

    private static boolean throughRim(Vec3 from, Vec3 to, Vec3 hoop) {
        if (from.y <= hoop.y || to.y > hoop.y) return false;
        var crossing = from.lerp(to, (from.y - hoop.y) / (from.y - to.y));
        return Math.abs(crossing.x-hoop.x) < .18 && Math.abs(crossing.z-hoop.z) < .17;
    }

    private static boolean throughGoal(ServerLevel world, BlockPos bar, Direction facing, Vec3 from, Vec3 to) {
        var lateral = facing.getClockWise();
        var side = forward(lateral);
        var mouth = Vec3.atBottomCenterOf(bar).add(forward(facing).scale(.05625));
        if (from.y < bar.getY()-1 || from.y > bar.getY()+.5) return false;
        double a = from.subtract(mouth).dot(forward(facing));
        double b = to.subtract(mouth).dot(forward(facing));
        if (a <= 0 || b > 0) return false;
        var crossing = from.lerp(to, a / (a-b));
        if (Math.abs(crossing.subtract(mouth).dot(side)) >= .81 || crossing.y >= bar.getY() - RADIUS) return false;
        return isGoalPost(world, bar.below().relative(lateral), facing)
            && isGoalPost(world, bar.below().relative(lateral.getOpposite()), facing);
    }

    private static boolean isGoalPost(ServerLevel world, BlockPos pos, Direction facing) {
        var state = world.getBlockState(pos);
        return state.is(ShopFixture.block("xiaobuwan_campus_sports")) && state.getValue(ShopFixture.STYLE) == 4
            && state.getValue(HorizontalDirectionalBlock.FACING) == facing;
    }

    private void recordScore(ServerLevel world, ServerPlayer player) {
        var key = isBasketball() ? "nina_baskets" : "nina_goals";
        var scoreKey = "message.nina_mc_mod." + key;
        var board = world.getScoreboard();
        var goal = board.getObjective(key);
        if (goal == null) goal = board.addObjective(key, ObjectiveCriteria.DUMMY, Component.translatable(scoreKey),
            ObjectiveCriteria.RenderType.INTEGER, false, null);
        var score = board.getOrCreatePlayerScore(player, goal);
        score.add(isBasketball() ? 2 : 1);
        player.sendOverlayMessage(Component.translatable(scoreKey + ".score", score.get()));
    }

    private static Vec3 shot(ServerLevel world, Vec3 origin, Vec3 look) {
        Vec3 target = null;
        double best = .963;
        for (BlockPos pos : BlockPos.betweenClosed(BlockPos.containing(origin.add(-10,-2,-10)),
                                                     BlockPos.containing(origin.add(10,5,10)))) {
            if (!world.isLoaded(pos)) continue;
            var state = world.getBlockState(pos);
            if (!state.is(ShopFixture.block("xiaobuwan_campus_sports")) || state.getValue(ShopFixture.STYLE) != 3) continue;
            var facing = state.getValue(HorizontalDirectionalBlock.FACING);
            var point = rim(pos, facing);
            if (origin.subtract(point).dot(forward(facing)) < .65) continue;
            var direction = point.subtract(origin);
            double dot = direction.normalize().dot(look);
            if (direction.horizontalDistance() > 1.3 && direction.horizontalDistance() <= 10 && dot > best) {
                best = dot;
                target = direction;
            }
        }
        if (target == null) return look.scale(.59).add(0,.25,0);
        int ticks = (int) Math.round(15 + target.horizontalDistance());
        double drag = Math.pow(.98, ticks);
        double travel = (1 - drag) / .02;
        double vertical = (target.y + GRAVITY * (ticks - travel) / .02) / travel + GRAVITY;
        return new Vec3(target.x/travel, vertical, target.z/travel);
    }

    private static final class BallItem extends Item {
        private final EntityType<CampusBall> type;

        BallItem(Properties properties, EntityType<CampusBall> type) {
            super(properties);
            this.type = type;
        }

        @Override
        public InteractionResult use(Level level, Player player, InteractionHand hand) {
            if (type != BASKETBALL || player.isShiftKeyDown()) return InteractionResult.PASS;
            if (!canPlay(player)) return InteractionResult.FAIL;
            if (level instanceof ServerLevel world) {
                var look = player.getLookAngle();
                var start = player.getEyePosition().add(look.scale(.34)).add(0,-.22,0);
                var ball = new CampusBall(type, world);
                ball.setPos(start);
                if (!world.noCollision(ball) || !player.mayInteract(world, ball.blockPosition())) return InteractionResult.FAIL;
                var stack = player.getItemInHand(hand);
                if (player.getCooldowns().isOnCooldown(stack)) return InteractionResult.FAIL;
                ball.setItem(stack.copyWithCount(1));
                ball.setThrower(player);
                ball.setDeltaMovement(shot(world, start.add(0,RADIUS,0), look));
                if (!world.addFreshEntity(ball)) return InteractionResult.FAIL;
                player.getCooldowns().addCooldown(stack, 8);
                stack.consume(1, player);
            }
            return InteractionResult.SUCCESS;
        }

        @Override
        public InteractionResult useOn(UseOnContext context) {
            var player = context.getPlayer();
            if (player == null || !canPlay(player)) return InteractionResult.FAIL;
            if (type == BASKETBALL && !player.isShiftKeyDown()) return InteractionResult.PASS;
            if (context.getClickedFace() != Direction.UP) return InteractionResult.FAIL;
            if (context.getLevel() instanceof ServerLevel world) {
                var hit = context.getClickLocation();
                var ball = new CampusBall(type, world);
                ball.setPos(hit.add(0,.015,0));
                if (!world.noCollision(ball) || !player.mayInteract(world, ball.blockPosition())) return InteractionResult.FAIL;
                var stack = context.getItemInHand();
                ball.setItem(stack.copyWithCount(1));
                if (!world.addFreshEntity(ball)) return InteractionResult.FAIL;
                stack.consume(1, player);
            }
            return InteractionResult.SUCCESS;
        }
    }

    public record Kick(int entityId) implements CustomPacketPayload {
        public static final Type<Kick> TYPE = new Type<>(Platform.id("kick_campus_football"));
        static final StreamCodec<RegistryFriendlyByteBuf, Kick> CODEC =
            StreamCodec.composite(ByteBufCodecs.VAR_INT, Kick::entityId, Kick::new);

        @Override
        public Type<Kick> type() {
            return TYPE;
        }
    }
}
