package com.ninamc;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.UUID;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentTarget;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

final class XiaobaiCompanion {
    private static final int FOLLOW_SWITCH_TICKS = 30 * 20;
    private static final int FOLLOW_WALK_RANGE = 18;
    private static final long LONG_ABSENCE = 5 * 60 * 20;
    private static final AttachmentType<UUID> COMPANION_ID = AttachmentRegistry.create(
        Platform.id("xiaobai_companion_id"), builder -> builder.persistent(UUIDUtil.CODEC));
    private static final AttachmentType<LegacyHome> LEGACY_HOME = AttachmentRegistry.create(
        Platform.id("xiaobai_home"), builder -> builder.persistent(LegacyHome.CODEC));
    private static final AttachmentType<Long> LAST_SEEN = AttachmentRegistry.create(
        Platform.id("xiaobai_last_seen"), builder -> builder.persistent(Codec.LONG));
    private static final XiaobaiCompanion INSTANCE = new XiaobaiCompanion();

    private final XiaobaiMeals meals = new XiaobaiMeals();
    private final XiaobaiFetch fetch = new XiaobaiFetch();
    private XiaobaiDog dog;
    private UUID following;
    private long nextFollowSwitch;

    static void register() {
        XiaobaiDog.register();
        XiaobaiBall.register();
        XiaobaiBed.register();
        XiaobaiBowls.register();
        ServerTickEvents.END_SERVER_TICK.register(INSTANCE::tick);
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> INSTANCE.reset());
    }

    static boolean isReadyForThrow(ServerLevel level, ServerPlayer player) {
        var dog = INSTANCE.dogIn(level);
        return !INSTANCE.fetch.isActive() && dog != null && !dog.isEating()
            && dog.isLookingAtThrower(player) && canWatchPlayer(dog, player);
    }

    static void offerBall(ServerPlayer player, ServerLevel level, XiaobaiBall ball) {
        INSTANCE.fetch.offer(player, ball, level.getServer().getTickCount());
    }

    private void tick(MinecraftServer server) {
        long now = server.getTickCount();
        if (now % 5 != 0) {
            return;
        }
        if (dog != null && (dog.isRemoved() || dog.level().isOutsideBuildHeight(dog.blockPosition()))) {
            pauseActivities();
            dog.discard();
            dog = null;
        }

        ServerPlayer player = chooseFollowPlayer(server, now);
        if (player == null) {
            pauseActivities();
            return;
        }
        if (!player.onGround()) {
            return;
        }

        if (dog != null && dog.level() instanceof ServerLevel currentLevel && dogIn(currentLevel) != null) {
            if (fetch.tick(currentLevel, dog, now) || watchForThrow(currentLevel, dog)) {
                meals.interrupt(dog);
                return;
            }
            if (now % 20 == 0 && dog.attentionTarget() == null && !meals.active()) {
                greetNearby(currentLevel, dog);
            }
            var attention = dog.attentionTarget();
            if (isGroundedPlayer(attention) && attention.level() == currentLevel) {
                player = attention;
            }
        }
        keepCompany(player, now);
    }

    private void pauseActivities() {
        fetch.cancel(dog);
        meals.interrupt(dog);
        if (dog != null) {
            dog.stopAttention();
            dog.getNavigation().stop();
        }
    }

    private void keepCompany(ServerPlayer player, long now) {
        ServerLevel level = (ServerLevel) player.level();
        XiaobaiDog local = dogIn(level);
        double distanceSquared = local == null ? Double.POSITIVE_INFINITY : local.distanceToSqr(player);
        if (local != null && local.attentionTarget() == null && distanceSquared <= 64.0
            && (meals.active() || now % 20 == 0) && meals.tick(level, local.blockPosition(), local, now)) {
            return;
        }
        meals.interrupt(dog);

        if (distanceSquared > FOLLOW_WALK_RANGE * FOLLOW_WALK_RANGE) {
            arriveNearPlayer(level, player, local, now);
            return;
        }
        var navigation = local.getNavigation();
        if (distanceSquared <= 2.56) {
            navigation.stop();
            return;
        }
        BlockPos target = navigation.getTargetPos();
        if (now % 10 != 0 || !navigation.isDone() && target != null
            && player.distanceToSqr(Vec3.atBottomCenterOf(target)) <= 3.61) {
            return;
        }
        for (BlockPos landing : XiaobaiLanding.followSpots(level, player, local)) {
            if (walkTo(landing, local.isExcited() ? 1.43 : 1.22)) {
                return;
            }
        }
        if (distanceSquared > 64.0) {
            arriveNearPlayer(level, player, local, now);
        }
    }

    private void arriveNearPlayer(ServerLevel level, ServerPlayer player, XiaobaiDog local, long now) {
        if (now % 10 != 0) {
            return;
        }
        BlockPos landing = XiaobaiLanding.nearPlayer(level, player, local);
        if (landing != null) {
            place(level, Vec3.atBottomCenterOf(landing));
        }
    }

    private ServerPlayer chooseFollowPlayer(MinecraftServer server, long now) {
        var playerList = server.getPlayerList();
        ServerPlayer current = following == null ? null : playerList.getPlayer(following);
        if (canStayWith(current) && now < nextFollowSwitch) {
            return current;
        }

        var candidates = playerList.getPlayers().stream()
            .filter(player -> player != current && isGroundedPlayer(player)).toList();
        if (candidates.isEmpty() && !isGroundedPlayer(current)) {
            following = null;
            return null;
        }
        var random = server.overworld().getRandom();
        ServerPlayer next = candidates.isEmpty() ? current : candidates.get(random.nextInt(candidates.size()));
        following = next.getUUID();
        nextFollowSwitch = now + FOLLOW_SWITCH_TICKS + random.nextInt(FOLLOW_SWITCH_TICKS + 1);
        return next;
    }

    static boolean canStayWith(ServerPlayer player) {
        return player != null && player.isAlive() && !player.isRemoved() && !player.isSpectator()
            && !player.getAbilities().flying && !player.isFallFlying();
    }

    private static boolean isGroundedPlayer(ServerPlayer player) {
        return canStayWith(player) && player.onGround();
    }

    private static void greetNearby(ServerLevel level, XiaobaiDog local) {
        if (!local.canGreet()) {
            return;
        }

        ServerPlayer reunion = null;
        ServerPlayer nearest = null;
        long longest = LONG_ABSENCE - 1;
        double closest = 64.0;
        long now = level.getGameTime();
        for (var player : level.players()) {
            double distance = player.distanceToSqr(local);
            if (!isGroundedPlayer(player) || distance > 64.0 || !local.hasLineOfSight(player)) {
                continue;
            }
            var data = (AttachmentTarget) player;
            Long previous = data.getAttached(LAST_SEEN);
            if (previous != null && now - previous > longest) {
                longest = now - previous;
                reunion = player;
            }
            if (previous == null || now < previous || now - previous >= 100) {
                data.setAttached(LAST_SEEN, now);
            }
            if (distance < closest && local.isWatchedBy(player)) {
                closest = distance;
                nearest = player;
            }
        }
        if (reunion != null) {
            local.greet(reunion, true);
        } else if (nearest != null) {
            local.greet(nearest, false);
        }
    }

    private static boolean watchForThrow(ServerLevel level, XiaobaiDog local) {
        if (local.isEating()) {
            return false;
        }
        var watching = local.waitingForThrowFrom();
        if (watching != null) {
            if (canWatchPlayer(local, watching)) {
                if (XiaobaiBall.isHeldBy(watching)) {
                    local.waitForThrowFrom(watching);
                }
                return true;
            }
            local.stopAttention();
        }
        ServerPlayer closest = null;
        double distance = 81.0;
        for (var player : level.players()) {
            double toDog = local.distanceToSqr(player);
            if (toDog < distance && XiaobaiBall.isHeldBy(player) && canWatchPlayer(local, player)) {
                distance = toDog;
                closest = player;
            }
        }
        if (closest == null) {
            return false;
        }
        local.waitForThrowFrom(closest);
        return true;
    }

    private static boolean canWatchPlayer(XiaobaiDog local, ServerPlayer player) {
        return isGroundedPlayer(player) && player.level() == local.level()
            && local.distanceToSqr(player) <= 81.0 && local.hasLineOfSight(player);
    }

    private XiaobaiDog dogIn(ServerLevel level) {
        return dog != null && !dog.isRemoved() && dog.level() == level && level.isPositionEntityTicking(dog.blockPosition())
            ? dog : null;
    }

    private boolean walkTo(BlockPos position, double speed) {
        var navigation = dog.getNavigation();
        if (!navigation.isDone() && position.equals(navigation.getTargetPos())) {
            return true;
        }
        var path = navigation.createPath(position, 0);
        return path != null && path.canReach() && navigation.moveTo(path, speed);
    }

    private void place(ServerLevel level, Vec3 feet) {
        if (dogIn(level) != null) {
            dog.getNavigation().stop();
            dog.setDeltaMovement(Vec3.ZERO);
            dog.teleportTo(feet.x, feet.y, feet.z);
            return;
        }
        if (dog != null) {
            dog.discard();
            dog = null;
        }
        XiaobaiDog arriving = new XiaobaiDog(XiaobaiDog.TYPE, level);
        arriving.setUUID(companionId(level.getServer().overworld()));
        arriving.setPos(feet);
        if (level.addFreshEntity(arriving)) {
            dog = arriving;
        }
    }

    private static UUID companionId(ServerLevel world) {
        AttachmentTarget data = (AttachmentTarget) world;
        UUID id = data.getAttached(COMPANION_ID);
        if (id == null) {
            LegacyHome legacy = data.getAttached(LEGACY_HOME);
            id = legacy == null ? UUID.randomUUID() : legacy.id();
            data.setAttached(COMPANION_ID, id);
        }
        return id;
    }

    private void reset() {
        fetch.cancel(dog);
        meals.reset();
        dog = null;
        following = null;
        nextFollowSwitch = 0;
    }

    record LegacyHome(UUID id, BlockPos bed, float health) {
        static final Codec<LegacyHome> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            UUIDUtil.CODEC.fieldOf("id").forGetter(LegacyHome::id),
            BlockPos.CODEC.fieldOf("bed").forGetter(LegacyHome::bed),
            Codec.floatRange(1.0F, XiaobaiDog.FULL_HEALTH)
                .optionalFieldOf("health", XiaobaiDog.FULL_HEALTH).forGetter(LegacyHome::health)
        ).apply(instance, LegacyHome::new));
    }
}
