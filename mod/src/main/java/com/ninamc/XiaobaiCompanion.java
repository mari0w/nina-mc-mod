package com.ninamc;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentTarget;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.phys.Vec3;

final class XiaobaiCompanion {
    private static final int GUARD_DURATION = 180;
    private static final int REQUEST_DURATION = GUARD_DURATION + 40;
    private static final int STAY_DURATION = 60;
    private static final int REST_DURATION = 200;
    private static final int GUARD_RANGE = 24;
    private static final int HOME_RANGE = 18;
    private static final int ROAM_RANGE = 10;
    private static final long LONG_ABSENCE = 5 * 60 * 20;
    private static final AttachmentType<Home> HOME = AttachmentRegistry.create(
        Platform.id("xiaobai_home"), builder -> builder.persistent(Home.CODEC));
    private static final AttachmentType<Long> LAST_SEEN = AttachmentRegistry.create(
        Platform.id("xiaobai_last_seen"), builder -> builder.persistent(Codec.LONG));
    private static final XiaobaiCompanion INSTANCE = new XiaobaiCompanion();

    private final Map<UUID, Distress> requests = new LinkedHashMap<>();
    private final XiaobaiMeals meals = new XiaobaiMeals();
    private final XiaobaiFetch fetch = new XiaobaiFetch();
    private XiaobaiDog dog;
    private Distress guarding;
    private long guardUntil;
    private long stayUntil;
    private long restUntil;
    private long nextWander;
    private int walksBeforeNap = 2;
    private boolean sniffAfterWalk;
    private boolean returning;

    static void register() {
        XiaobaiDog.register();
        XiaobaiBall.register();
        XiaobaiBed.register();
        XiaobaiBowls.register();
        ServerLivingEntityEvents.AFTER_DAMAGE.register(INSTANCE::afterDamage);
        ServerTickEvents.END_SERVER_TICK.register(INSTANCE::tick);
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> INSTANCE.reset());
    }

    static boolean isReadyForThrow(ServerLevel level, ServerPlayer player) {
        Home home = ((AttachmentTarget) level).getAttached(HOME);
        var dog = INSTANCE.dogIn(level);
        return home != null && !home.needsRest() && INSTANCE.guarding == null && !INSTANCE.fetch.isActive()
            && canWatchBall(home, dog) && dog.isLookingAtThrower(player) && canWatchPlayer(home, dog, player);
    }

    static void offerBall(ServerPlayer player, ServerLevel level, XiaobaiBall ball) {
        INSTANCE.fetch.offer(player, ball, level.getServer().getTickCount());
    }

    static void chooseHome(ServerPlayer resident, ServerLevel world, BlockPos bedPosition) {
        AttachmentTarget data = (AttachmentTarget) world;
        Home previous = data.getAttached(HOME);
        XiaobaiDog local = INSTANCE.dogIn(world);
        if (!XiaobaiLanding.cushionIsSafe(world, bedPosition, local)
            && XiaobaiLanding.nearHome(world, bedPosition, local) == null) {
            resident.sendSystemMessage(Component.translatable("nina_mc_mod.xiaobai.home_blocked"));
            return;
        }
        if (previous != null && previous.bed().equals(bedPosition)) {
            INSTANCE.returning = true;
            return;
        }
        INSTANCE.fetch.cancel(INSTANCE.dog);
        UUID id = previous == null ? UUID.randomUUID() : previous.id();
        float health = previous == null ? XiaobaiDog.FULL_HEALTH : previous.health();
        data.setAttached(HOME, new Home(id, bedPosition, health));
        INSTANCE.returning = true;
        resident.sendSystemMessage(Component.translatable(previous == null
            ? "nina_mc_mod.xiaobai.welcome" : "nina_mc_mod.xiaobai.home_moved"));
    }

    static void saveHealth(ServerLevel level, UUID id, float health) {
        AttachmentTarget data = (AttachmentTarget) level.getServer().overworld();
        Home home = data.getAttached(HOME);
        float savedHealth = Math.min(health, XiaobaiDog.FULL_HEALTH);
        if (home != null && home.id().equals(id) && home.health() != savedHealth) {
            data.setAttached(HOME, new Home(id, home.bed(), savedHealth));
        }
    }

    private void afterDamage(LivingEntity victim, DamageSource source, float initialDamage, float damage, boolean blocked) {
        if (damage <= 0.0F || blocked || !(victim instanceof ServerPlayer player)
            || !(player.level() instanceof ServerLevel level) || !(source.getEntity() instanceof Mob attacker)
            || !(attacker instanceof Enemy || attacker.getType().getCategory() == MobCategory.MONSTER)) {
            return;
        }
        Home home = ((AttachmentTarget) level.getServer().overworld()).getAttached(HOME);
        if (home == null || home.needsRest()) {
            return;
        }
        Distress distress = new Distress(player, attacker, level.getServer().getTickCount() + REQUEST_DURATION);
        if (distress.valid() && (guarding == null || guarding.player() != player || guarding.attacker() != attacker)) {
            requests.put(player.getUUID(), distress);
        }
    }

    private void tick(MinecraftServer server) {
        long now = server.getTickCount();
        if (now % 5 != 0) {
            return;
        }
        ServerLevel world = server.overworld();
        Home home = ((AttachmentTarget) world).getAttached(HOME);
        if (home == null) {
            return;
        }
        if (dog != null && (dog.isRemoved() || dog.isInLava() || dog.level().isOutsideBuildHeight(dog.blockPosition()))) {
            fetch.cancel(dog);
            meals.interrupt(dog);
            dog.discard();
            dog = null;
            if (!home.needsRest() && guarding != null && now < guardUntil && guarding.valid()) {
                requests.putIfAbsent(guarding.player().getUUID(), guarding);
            }
        }
        if (home.needsRest()) {
            fetch.cancel(dog);
            meals.interrupt(dog);
            recover(world, home, now);
            return;
        }
        if (dog != null && dog.isResting() && !dog.isNapping()) {
            dog.setResting(false);
        }
        restUntil = 0;
        if (guarding != null) {
            if (dog != null && now < guardUntil && guarding.valid() && guarding.player().level() == dog.level()) {
                return;
            }
            if (dog != null) {
                dog.setTarget(null);
                dog.getNavigation().stop();
            }
            guarding = null;
            stayUntil = now + STAY_DURATION;
        }
        if (answerRequests(home, now)) {
            return;
        }
        var atHome = dogIn(world);
        if (fetch.tick(world, home.bed(), atHome, now) || watchForThrow(world, home, atHome)) {
            meals.interrupt(atHome);
            return;
        }
        if (now % 20 == 0 && atHome != null && atHome.getTarget() == null
            && atHome.blockPosition().distSqr(home.bed()) <= HOME_RANGE * HOME_RANGE) {
            var returningPlayer = noticeReunion(world, home.bed(), atHome);
            if (returningPlayer != null) {
                meals.interrupt(atHome);
                atHome.greet(returningPlayer, true);
            }
        }
        if (keepCompany(world, home, now)) {
            return;
        }
        if (now >= stayUntil && (returning || meals.active() || now % 20 == 0)) {
            tendHome(world, home, now);
        }
    }

    private void recover(ServerLevel world, Home home, long now) {
        if (guarding != null && dog != null) {
            dog.setTarget(null);
            dog.getNavigation().stop();
        }
        guarding = null;
        requests.clear();
        stayUntil = 0;
        sniffAfterWalk = false;

        XiaobaiDog local = dogIn(world);
        BlockPos bed = home.bed();
        if (!world.isPositionEntityTicking(bed)) {
            if (dog != null) {
                dog.discard();
                dog = null;
            }
            restUntil = 0;
            return;
        }
        if (local != null && restUntil != 0 && local.isResting() && isOnCushion(world, bed, local)) {
            if (now >= restUntil) {
                restUntil = 0;
                returning = false;
                local.setResting(false);
                local.setHealth(local.getMaxHealth());
            }
            return;
        }
        restUntil = 0;
        if (local == null || local.distanceToSqr(Vec3.atBottomCenterOf(bed)) > HOME_RANGE * HOME_RANGE) {
            if (!placeAtHome(world, home, local)) {
                return;
            }
            local = dog;
        } else if (!isOnCushion(world, bed, local)) {
            local.setResting(false);
            if (walkIntoBed(world, bed, local) || walkNearBed(world, bed, local)) {
                return;
            }
        }
        if (isOnCushion(world, bed, local)) {
            local.getNavigation().stop();
            local.restToHeal();
            restUntil = now + REST_DURATION;
        }
    }

    private boolean answerRequests(Home home, long now) {
        var pending = requests.values().iterator();
        while (pending.hasNext()) {
            Distress request = pending.next();
            if (now >= request.expiresAt() || !request.valid()) {
                pending.remove();
                continue;
            }
            ServerPlayer player = request.player();
            ServerLevel level = (ServerLevel) player.level();
            fetch.cancel(dog);
            XiaobaiDog nearby = dogIn(level);
            if (nearby == null || nearby.distanceToSqr(player) > 64.0 || !nearby.getSensing().hasLineOfSight(player)) {
                BlockPos landing = XiaobaiLanding.nearPlayer(level, player, request.attacker().position(), nearby);
                if (landing == null || !place(home, level, landing)) {
                    continue;
                }
            }
            pending.remove();
            guarding = request;
            sniffAfterWalk = false;
            guardUntil = now + GUARD_DURATION;
            returning = true;
            meals.interrupt(dog);
            dog.callToGuard(request.attacker());
            return true;
        }
        return false;
    }

    private void tendHome(ServerLevel world, Home home, long now) {
        if (!world.isPositionEntityTicking(home.bed())) {
            if (returning && dog != null) {
                dog.discard();
                dog = null;
            }
            return;
        }
        XiaobaiDog atHome = dogIn(world);
        BlockPos bed = home.bed();
        if (atHome == null) {
            if (placeAtHome(world, home, null)) {
                finishHome(now);
            }
            return;
        }
        if (atHome.isNapping()) {
            if (returning || !canLieDown(world, bed, atHome) || interestedPlayer(world, home, atHome, 3.24) != null) {
                atHome.setResting(false);
            } else {
                return;
            }
        }
        boolean farFromHome = atHome.distanceToSqr(Vec3.atBottomCenterOf(bed)) > HOME_RANGE * HOME_RANGE;
        if (returning || farFromHome) {
            meals.interrupt(atHome);
            if (isOnCushion(world, bed, atHome)) {
                finishHome(now);
            } else if (!walkIntoBed(world, bed, atHome) && !walkNearBed(world, bed, atHome)) {
                if (farFromHome) {
                    placeAtHome(world, home, atHome);
                }
                finishHome(now);
            }
            return;
        }
        if (greetFamily(world, home, atHome) || meals.tick(world, bed, atHome, now)
            || atHome.isSniffing() || !atHome.getNavigation().isDone()) {
            return;
        }
        if (sniffAfterWalk) {
            sniffAfterWalk = false;
            if (canLieDown(world, bed, atHome)) {
                atHome.sniffGround();
                nextWander = now + 45;
            }
        } else if (now >= nextWander) {
            wanderNearHome(world, home, atHome, now);
        }
    }

    private boolean walkIntoBed(ServerLevel world, BlockPos bed, XiaobaiDog local) {
        if (!XiaobaiLanding.cushionIsSafe(world, bed, local)) {
            return false;
        }
        BlockPos opening = XiaobaiBed.opening(bed, world.getBlockState(bed));
        if (!local.blockPosition().equals(bed) && !XiaobaiLanding.isSafe(world, opening, local)) {
            return false;
        }
        if (local.blockPosition().equals(bed) || local.distanceToSqr(Vec3.atBottomCenterOf(opening)) < 0.49) {
            Vec3 cushion = XiaobaiBed.cushion(bed);
            local.getNavigation().stop();
            local.getMoveControl().setWantedPosition(cushion.x, cushion.y, cushion.z, 0.67);
            return true;
        }
        return walkTo(opening, 0.91);
    }

    private boolean walkNearBed(ServerLevel world, BlockPos bed, XiaobaiDog local) {
        BlockPos nearby = XiaobaiLanding.nearHome(world, bed, local);
        return nearby != null && local.distanceToSqr(Vec3.atBottomCenterOf(nearby)) > 1.0 && walkTo(nearby, 0.89);
    }

    private boolean placeAtHome(ServerLevel world, Home home, XiaobaiDog local) {
        BlockPos bed = home.bed();
        if (XiaobaiLanding.cushionIsSafe(world, bed, local) && place(home, world, XiaobaiBed.cushion(bed))) {
            float facing = XiaobaiBed.facing(world.getBlockState(bed));
            dog.setYRot(facing);
            dog.setYBodyRot(facing);
            dog.setYHeadRot(facing);
            return true;
        }
        BlockPos nearby = XiaobaiLanding.nearHome(world, bed, local);
        return nearby != null && place(home, world, nearby);
    }

    private static boolean isOnCushion(ServerLevel world, BlockPos bed, XiaobaiDog local) {
        Vec3 cushion = XiaobaiBed.cushion(bed);
        return local.blockPosition().equals(bed) && local.onGround() && Math.abs(local.getY() - cushion.y) < 0.04
            && local.distanceToSqr(cushion) <= 0.0081
            && XiaobaiLanding.cushionIsSafe(world, bed, local);
    }

    private static boolean canLieDown(ServerLevel world, BlockPos bed, XiaobaiDog local) {
        return local.onGround() && (isOnCushion(world, bed, local)
            || XiaobaiLanding.isSafe(world, local.blockPosition(), local));
    }

    private void finishHome(long now) {
        dog.getNavigation().stop();
        returning = false;
        sniffAfterWalk = false;
        nextWander = now + 100;
    }

    private static ServerPlayer noticeReunion(ServerLevel level, BlockPos home, XiaobaiDog dog) {
        ServerPlayer returning = null;
        long longest = LONG_ABSENCE - 1;
        long now = level.getGameTime();
        for (var player : level.players()) {
            if (!player.isAlive() || player.isSpectator() || player.distanceToSqr(dog) > 64
                || player.blockPosition().distSqr(home) > HOME_RANGE * HOME_RANGE
                || !dog.getSensing().hasLineOfSight(player)) {
                continue;
            }
            var data = (AttachmentTarget) player;
            Long previous = data.getAttached(LAST_SEEN);
            if (previous != null && now - previous > longest) {
                longest = now - previous;
                returning = player;
            }
            if (previous == null || now < previous || now - previous >= 100) {
                data.setAttached(LAST_SEEN, now);
            }
        }
        return returning;
    }

    private boolean greetFamily(ServerLevel world, Home home, XiaobaiDog atHome) {
        if (!atHome.canGreet() || atHome.blockPosition().equals(home.bed())) {
            return false;
        }
        ServerPlayer nearest = interestedPlayer(world, home, atHome, 64.0);
        if (nearest == null) {
            return false;
        }
        atHome.greet(nearest);
        return true;
    }

    private ServerPlayer interestedPlayer(ServerLevel world, Home home, XiaobaiDog atHome, double distance) {
        ServerPlayer nearest = null;
        for (ServerPlayer player : world.players()) {
            double toDog = atHome.distanceToSqr(player);
            if (player.isAlive() && !player.isSpectator() && toDog < distance
                && player.blockPosition().distSqr(home.bed()) <= HOME_RANGE * HOME_RANGE
                && atHome.isWatchedBy(player)) {
                nearest = player;
                distance = toDog;
            }
        }
        return nearest;
    }

    private boolean keepCompany(ServerLevel world, Home home, long now) {
        XiaobaiDog atHome = dogIn(world);
        ServerPlayer player = atHome == null ? null : atHome.attentionTarget();
        if (player == null) {
            return false;
        }
        if (player.blockPosition().distSqr(home.bed()) > HOME_RANGE * HOME_RANGE
            || atHome.blockPosition().distSqr(home.bed()) > HOME_RANGE * HOME_RANGE) {
            atHome.stopAttention();
            return false;
        }
        meals.interrupt(atHome);
        returning = false;
        sniffAfterWalk = false;
        nextWander = now + 22;
        var navigation = atHome.getNavigation();
        if (atHome.distanceToSqr(player) <= 2.56) {
            navigation.stop();
            return true;
        }
        BlockPos target = navigation.getTargetPos();
        if (now % 10 != 0 || !navigation.isDone() && target != null
            && player.distanceToSqr(Vec3.atBottomCenterOf(target)) <= 3.61) {
            return true;
        }
        for (BlockPos landing : XiaobaiLanding.greetingSpots(world, player, atHome, home.bed(), ROAM_RANGE)) {
            if (walkTo(landing, atHome.isExcited() ? 1.43 : 1.22)) {
                break;
            }
        }
        return true;
    }

    private static boolean watchForThrow(ServerLevel world, Home home, XiaobaiDog dog) {
        if (!canWatchBall(home, dog)) {
            return false;
        }
        var watching = dog.waitingForThrowFrom();
        if (watching != null) {
            if (canWatchPlayer(home, dog, watching)) {
                if (XiaobaiBall.isHeldBy(watching)) {
                    dog.waitForThrowFrom(watching);
                }
                return true;
            }
            dog.stopAttention();
        }
        ServerPlayer closest = null;
        double distance = Double.POSITIVE_INFINITY;
        for (var player : world.players()) {
            double toDog = dog.distanceToSqr(player);
            if (toDog < distance && XiaobaiBall.isHeldBy(player) && canWatchPlayer(home, dog, player)) {
                distance = toDog;
                closest = player;
            }
        }
        if (closest == null) {
            return false;
        }
        dog.waitForThrowFrom(closest);
        return true;
    }

    private static boolean canWatchBall(Home home, XiaobaiDog dog) {
        return dog != null && dog.getTarget() == null && !dog.isEating()
            && dog.blockPosition().distSqr(home.bed()) <= HOME_RANGE * HOME_RANGE;
    }

    private static boolean canWatchPlayer(Home home, XiaobaiDog dog, ServerPlayer player) {
        return player.isAlive() && !player.isSpectator() && !player.isRemoved() && player.level() == dog.level()
            && player.blockPosition().distSqr(home.bed()) <= HOME_RANGE * HOME_RANGE && dog.hasLineOfSight(player);
    }

    private void wanderNearHome(ServerLevel world, Home home, XiaobaiDog atHome, long now) {
        var random = atHome.getRandom();
        if (walksBeforeNap <= 0 && canLieDown(world, home.bed(), atHome)) {
            atHome.napHere();
            walksBeforeNap = 1 + random.nextInt(3);
            nextWander = now + 50;
            return;
        }
        walksBeforeNap--;
        nextWander = now + 75 + random.nextInt(65);
        for (int attempt = 0; attempt < 4; attempt++) {
            BlockPos around = home.bed().offset(random.nextInt(2 * ROAM_RANGE + 1) - ROAM_RANGE,
                0, random.nextInt(2 * ROAM_RANGE + 1) - ROAM_RANGE);
            BlockPos landing = XiaobaiLanding.nearHome(world, around, atHome);
            if (landing != null && landing.distSqr(home.bed()) <= ROAM_RANGE * ROAM_RANGE
                && atHome.distanceToSqr(Vec3.atBottomCenterOf(landing)) >= 4.0 && walkTo(landing, 0.76)) {
                sniffAfterWalk = true;
                return;
            }
        }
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

    private boolean place(Home home, ServerLevel level, BlockPos position) {
        return place(home, level, Vec3.atBottomCenterOf(position));
    }

    private boolean place(Home home, ServerLevel level, Vec3 feet) {
        if (dogIn(level) != null) {
            dog.getNavigation().stop();
            dog.setDeltaMovement(Vec3.ZERO);
            dog.teleportTo(feet.x, feet.y, feet.z);
            return true;
        }
        if (dog != null) {
            dog.discard();
            dog = null;
        }
        XiaobaiDog arriving = new XiaobaiDog(XiaobaiDog.TYPE, level);
        arriving.setUUID(home.id());
        arriving.setHealth(home.health());
        arriving.setPos(feet);
        if (!level.addFreshEntity(arriving)) {
            return false;
        }
        dog = arriving;
        return true;
    }

    private void reset() {
        fetch.cancel(dog);
        requests.clear();
        meals.reset();
        dog = null;
        guarding = null;
        guardUntil = 0;
        stayUntil = 0;
        restUntil = 0;
        nextWander = 0;
        walksBeforeNap = 2;
        sniffAfterWalk = false;
        returning = false;
    }

    record Home(UUID id, BlockPos bed, float health) {
        static final Codec<Home> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            UUIDUtil.CODEC.fieldOf("id").forGetter(Home::id),
            BlockPos.CODEC.fieldOf("bed").forGetter(Home::bed),
            Codec.floatRange(XiaobaiDog.MIN_HEALTH, XiaobaiDog.FULL_HEALTH)
                .optionalFieldOf("health", XiaobaiDog.FULL_HEALTH).forGetter(Home::health)
        ).apply(instance, Home::new));

        boolean needsRest() {
            return health <= XiaobaiDog.MIN_HEALTH;
        }
    }

    private record Distress(ServerPlayer player, Mob attacker, long expiresAt) {
        boolean valid() {
            return player.isAlive() && !player.isSpectator() && attacker.isAlive() && player.level() == attacker.level()
                && player.distanceToSqr(attacker) <= GUARD_RANGE * GUARD_RANGE;
        }
    }
}
