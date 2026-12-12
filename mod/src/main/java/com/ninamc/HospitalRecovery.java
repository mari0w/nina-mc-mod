package com.ninamc;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.HashMap;
import java.util.Comparator;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentTarget;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.player.AttackBlockCallback;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ProjectileWeaponItem;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public final class HospitalRecovery {
    private static final double LIMIT_SQUARED = 20 * 20;
    private static final int TICKS_PER_SECOND = 20;
    private static final int TREATMENT_DURATION = 30 * TICKS_PER_SECOND;
    private static final SoundEvent CELEBRATION = SoundEvent.createVariableRangeEvent(Platform.id("hospital.celebration"));
    private static final AttributeModifier LOW_HEALTH = new AttributeModifier(
        Platform.id("hospital_low_health"), -1, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
    private static final AttributeModifier SLOW_WALK = new AttributeModifier(
        Platform.id("hospital_slow_walk"), -0.85, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
    private static final AttachmentType<Patient> PATIENT = AttachmentRegistry.create(Platform.id("hospital_patient"),
        builder -> builder.persistent(Patient.CODEC).copyOnDeath());
    private static final AttachmentType<Boolean> BANDAGED = AttachmentRegistry.create(Platform.id("hospital_bandaged"),
        builder -> builder.syncWith(ByteBufCodecs.BOOL, AttachmentSyncPredicate.all()));
    private static final Map<UUID, Admission> PENDING_ADMISSIONS = new HashMap<>();
    private static final Map<ServerPlayer, Vec3> LAST_IN_RANGE = new WeakHashMap<>();
    private static final Map<ServerPlayer, Long> LAST_CALL = new WeakHashMap<>();

    private HospitalRecovery() {
    }

    static void register() {
        HospitalBeds.register();
        HospitalDoctor.register();
        HospitalVisit.register();
        Registry.register(BuiltInRegistries.SOUND_EVENT, CELEBRATION.location(), CELEBRATION);
        AttackBlockCallback.EVENT.register((player, level, hand, pos, face) -> attackResult(player));
        AttackEntityCallback.EVENT.register((player, level, hand, target, hit) -> attackResult(player));
        PlayerBlockBreakEvents.BEFORE.register((level, player, pos, state, blockEntity) -> !isPatient(player));
        UseItemCallback.EVENT.register((player, level, hand) -> {
            var item = player.getItemInHand(hand);
            return item.getItem() instanceof ProjectileWeaponItem || item.is(Items.TRIDENT)
                || item.has(DataComponents.KINETIC_WEAPON) ? attackResult(player) : InteractionResult.PASS;
        });
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((target, source, amount) ->
            !(source.getEntity() instanceof Player attacker && attacker != target && isPatient(attacker)));
        ServerPlayerEvents.COPY_FROM.register((oldPlayer, player, alive) -> {
            if (!alive) {
                // Save the death location before the vanilla respawn sends its teleport.
                PENDING_ADMISSIONS.put(player.getUUID(), new Admission(oldPlayer.level().dimension(), oldPlayer.position()));
            }
        });
        ServerPlayerEvents.AFTER_RESPAWN.register((oldPlayer, player, alive) -> {
            LAST_IN_RANGE.remove(oldPlayer);
            if (alive) {
                restore(player);
            } else {
                clear(player);
            }
        });
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> restore(handler.player));
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            LAST_IN_RANGE.remove(handler.player);
            PENDING_ADMISSIONS.remove(handler.player.getUUID());
        });
        ServerTickEvents.END_SERVER_TICK.register(HospitalRecovery::tick);
    }

    public static boolean isPatient(Entity entity) {
        return entity != null && ((AttachmentTarget) entity).getAttachedOrElse(BANDAGED, false);
    }

    private static InteractionResult attackResult(Player player) {
        return isPatient(player) ? InteractionResult.FAIL : InteractionResult.PASS;
    }

    public static boolean isClinicalRest(ServerPlayer player) {
        if (!player.isSleeping()) {
            return false;
        }
        var patient = patient(player);
        return (patient != null && patient.resting())
            || player.getSleepingPos().filter(pos -> FurnitureBed.isClinicalTable(player.level().getBlockState(pos))).isPresent();
    }

    static boolean callForCare(ServerPlayer player) {
        var level = player.level();
        long now = time(level);
        var previous = LAST_CALL.get(player);
        if (previous != null && now - previous < 40) {
            return false;
        }
        LAST_CALL.put(player, now);
        var patient = patient(player);
        if (patient == null) {
            notice(player, "call_staff_only_when_injured");
            return true;
        }
        if (patient.treatmentEndsAt() > 0) {
            notice(player, "call_treatment_active");
            return true;
        }
        if (!within(patient.bed(), level, player.position())) {
            notice(player, "doctor_outside");
            return true;
        }
        var room = new AABB(patient.bed().head()).inflate(Math.sqrt(LIMIT_SQUARED));
        var doctor = level.getEntitiesOfClass(HospitalDoctor.class, room,
                found -> found.isAlive() && within(patient.bed(), level, found.position())).stream()
            .min(Comparator.comparingDouble(found -> found.distanceToSqr(player))).orElse(null);
        if (doctor == null) {
            notice(player, "call_no_doctor");
        } else if (doctor.canInteract(player) && !patient.resting()) {
            consult(player, doctor, false);
        } else {
            BlockPos location = doctor.blockPosition();
            notice(player, "call_doctor_location", location.getX(), location.getY(), location.getZ());
        }
        return true;
    }

    static void consult(ServerPlayer player, HospitalDoctor doctor, boolean confirmed) {
        var patient = patient(player);
        if (patient == null || !player.isAlive()) {
            notice(player, "doctor_well");
            return;
        }
        if (patient.resting()) {
            notice(player, "leave_bed");
            return;
        }
        if (!within(patient.bed(), player.level(), doctor.position())
            || !within(patient.bed(), player.level(), player.position())) {
            notice(player, "doctor_outside");
            return;
        }
        if (patient.treatmentEndsAt() > 0) {
            return;
        }
        if (confirmed) {
            var started = new Patient(patient.bed(), false, time(player.level()) + TREATMENT_DURATION,
                Optional.of(doctor.getUUID()));
            player.setAttached(PATIENT, started);
            showProgress(player, TREATMENT_DURATION);
        } else {
            HospitalVisit.open(player, doctor);
        }
    }

    private static void restore(ServerPlayer player) {
        var patient = patient(player);
        if (patient == null) {
            return;
        }
        player.setAttached(BANDAGED, true);
        if (patient.resting() && player.getSleepingPos().filter(patient.bed().head()::equals).isEmpty()) {
            var level = player.level().getServer().getLevel(patient.bed().dimension());
            if (level == null || !HospitalBed.available(level, patient.bed().head()) || !lieDown(player, patient.bed())) {
                admit(player, player.level().dimension(), player.position());
            }
        } else if (!patient.resting()) {
            restrict(player);
        }
    }

    private static void admit(ServerPlayer player, ResourceKey<Level> dimension, Vec3 deathPosition) {
        var bed = HospitalBeds.nearest(player.level(), dimension, deathPosition);
        if (bed == null) {
            bed = HospitalBeds.emergency(player.level(), player.blockPosition());
        }
        if (bed == null || !lieDown(player, bed)) {
            clear(player);
            notice(player, "no_bed");
            return;
        }
        player.setAttached(PATIENT, new Patient(bed, true, 0, Optional.empty()));
        player.setAttached(BANDAGED, true);
        notice(player, "leave_bed");
    }

    private static boolean lieDown(ServerPlayer player, HospitalBeds.Location bed) {
        var level = player.level().getServer().getLevel(bed.dimension());
        if (level == null) {
            return false;
        }
        var pos = Vec3.atBottomCenterOf(bed.head());
        return player.teleportTo(level, pos.x, pos.y, pos.z, Set.of(), player.getYRot(), 0, true)
            && player.startSleeping(bed.head());
    }

    private static void tick(MinecraftServer server) {
        for (var player : server.getPlayerList().getPlayers()) {
            // By this tick, the connection points to the new player.
            var admission = PENDING_ADMISSIONS.remove(player.getUUID());
            if (admission != null && player.isAlive() && !player.isSpectator()) {
                admit(player, admission.dimension(), admission.position());
            }
            var patient = patient(player);
            if (patient != null && player.isAlive() && !player.isSpectator()) {
                tickPatient(player, patient);
            }
        }
    }

    private record Admission(ResourceKey<Level> dimension, Vec3 position) {
    }

    private static void tickPatient(ServerPlayer player, Patient patient) {
        var bed = patient.bed();
        var world = player.level();
        if (bed.dimension().equals(world.dimension()) && world.isLoaded(bed.head())
            && !HospitalBed.complete(world, bed.head())) {
            admit(player, world.dimension(), player.position());
            return;
        }
        if (patient.resting()) {
            if (player.isSleeping()) {
                return;
            }
            patient = new Patient(bed, false, 0, Optional.empty());
            player.setAttached(PATIENT, patient);
        }

        restrict(player);
        if (within(bed, world, player.position())) {
            LAST_IN_RANGE.put(player, player.position());
        } else if (!returnToBedRange(player, bed)) {
            return;
        }

        if (patient.treatmentEndsAt() > 0) {
            long remaining = patient.treatmentEndsAt() - time(player.level());
            if (remaining <= 0) {
                finish(player, patient);
            } else if (remaining % TICKS_PER_SECOND == 0) {
                showProgress(player, (int) remaining);
            }
        }
    }

    private static boolean within(HospitalBeds.Location bed, ServerLevel world, Vec3 pos) {
        return bed.dimension().equals(world.dimension()) && Vec3.atCenterOf(bed.head()).distanceToSqr(pos) <= LIMIT_SQUARED;
    }

    private static boolean returnToBedRange(ServerPlayer player, HospitalBeds.Location bed) {
        var level = player.level().getServer().getLevel(bed.dimension());
        if (level == null || !HospitalBed.complete(level, bed.head())) {
            admit(player, player.level().dimension(), player.position());
            return false;
        }
        var fallback = Vec3.atBottomCenterOf(bed.head().above());
        var target = LAST_IN_RANGE.getOrDefault(player, fallback);
        if (!level.noCollision(player, player.getBoundingBox().move(target.subtract(player.position())))) {
            target = fallback;
        }
        player.stopRiding();
        player.setDeltaMovement(Vec3.ZERO);
        player.teleportTo(level, target.x, target.y, target.z, Set.of(), player.getYRot(), player.getXRot(), true);
        player.resetFallDistance();
        notice(player, "boundary");
        return true;
    }

    private static void restrict(ServerPlayer player) {
        var health = player.getAttribute(Attributes.MAX_HEALTH);
        if (!health.hasModifier(LOW_HEALTH.id())) {
            health.addTransientModifier(LOW_HEALTH);
        }
        var speed = player.getAttribute(Attributes.MOVEMENT_SPEED);
        if (!speed.hasModifier(SLOW_WALK.id())) {
            speed.addTransientModifier(SLOW_WALK);
        }
        player.setHealth(1);
        player.setAbsorptionAmount(0);
    }

    private static void finish(ServerPlayer player, Patient patient) {
        clear(player);
        var harmful = player.getActiveEffects().stream().map(effect -> effect.getEffect())
            .filter(effect -> effect.value().getCategory() == MobEffectCategory.HARMFUL).toList();
        harmful.forEach(player::removeEffect);
        player.setHealth(player.getMaxHealth());
        player.sendOverlayMessage(Component.empty());

        var level = player.level();
        var soundPosition = player.blockPosition();
        if (patient.doctor().map(level::getEntity).orElse(null) instanceof HospitalDoctor doctor && doctor.isAlive()) {
            doctor.celebrate();
            soundPosition = doctor.blockPosition();
        }
        level.playSound(null, soundPosition, CELEBRATION, SoundSource.NEUTRAL, 0.7f, 1f);
    }

    private static void showProgress(ServerPlayer player, int remaining) {
        var segments = WaystoneEffects.progressSegments(TREATMENT_DURATION, remaining);
        int seconds = Math.ceilDiv(remaining, TICKS_PER_SECOND);
        player.sendOverlayMessage(Component.translatable("nina_mc_mod.hospital.treatment_progress",
            segments.get(0), segments.get(1), seconds));
    }

    private static void clear(ServerPlayer player) {
        LAST_IN_RANGE.remove(player);
        player.removeAttached(PATIENT);
        player.removeAttached(BANDAGED);
        player.getAttribute(Attributes.MAX_HEALTH).removeModifier(LOW_HEALTH.id());
        player.getAttribute(Attributes.MOVEMENT_SPEED).removeModifier(SLOW_WALK.id());
    }

    private static Patient patient(ServerPlayer player) {
        return player.getAttached(PATIENT);
    }

    private static long time(ServerLevel level) {
        return level.getServer().overworld().getGameTime();
    }

    private static void notice(ServerPlayer player, String message, Object... arguments) {
        player.sendOverlayMessage(Component.translatable("nina_mc_mod.hospital." + message, arguments));
    }

    record Patient(HospitalBeds.Location bed, boolean resting, long treatmentEndsAt, Optional<UUID> doctor) {
        private static final Codec<Patient> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            HospitalBeds.Location.CODEC.fieldOf("bed").forGetter(Patient::bed),
            Codec.BOOL.fieldOf("resting").forGetter(Patient::resting),
            Codec.LONG.fieldOf("treatment_ends_at").forGetter(Patient::treatmentEndsAt),
            UUIDUtil.CODEC.optionalFieldOf("doctor").forGetter(Patient::doctor)
        ).apply(instance, Patient::new));
    }
}
