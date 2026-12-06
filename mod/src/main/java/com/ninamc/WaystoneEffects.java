package com.ninamc;

import java.util.List;
import net.minecraft.core.Registry;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;

final class WaystoneEffects {
    static final int CHARGE_TICKS = 40;
    static final int UPDATE_INTERVAL = 4;
    private static final int PROGRESS_STEPS = 10;
    private static final double TURN = Math.PI * 2;
    private static final DustParticleOptions JADE = new DustParticleOptions(0x49DFC4, 0.65F);
    private static final DustParticleOptions GLOW = new DustParticleOptions(0xAAFFF0, 0.74F);
    private static final SoundEvent CHARGE = SoundEvent.createVariableRangeEvent(Platform.id("waystone.charge"));
    private static final SoundEvent ARRIVE = SoundEvent.createVariableRangeEvent(Platform.id("waystone.arrive"));

    private WaystoneEffects() {
    }

    static void register() {
        for (SoundEvent sound : List.of(CHARGE, ARRIVE)) {
            Registry.register(BuiltInRegistries.SOUND_EVENT, sound.location(), sound);
        }
    }

    static void charge(ServerLevel level, ServerPlayer player, Vec3 stone, int remaining) {
        player.sendSystemMessage(progressMessage(remaining), true);
        int elapsed = CHARGE_TICKS - remaining;
        double progress = (double) elapsed / CHARGE_TICKS;
        double angle = TURN * progress * 1.65;
        double radius = 0.78 - progress * 0.27;
        for (int arm = 0; arm < 3; arm++) {
            double heading = angle + arm * TURN / 3;
            double elevation = 0.14 + progress * 1.16 + arm * 0.11;
            sparkle(level, arm == 0 ? GLOW : JADE, stone, heading, radius, elevation);
        }
        if (elapsed == 0 || elapsed == 12 || elapsed == 24 || elapsed == 32) {
            level.playSound(null, stone.x, stone.y, stone.z, CHARGE, SoundSource.BLOCKS,
                0.37F, 0.79F + elapsed * 0.012F);
        }
    }

    static void depart(ServerLevel level, Vec3 stone) {
        ring(level, stone, 0.59, 0.96, 10, JADE);
        level.sendParticles(GLOW, stone.x, stone.y + 1.05, stone.z, 8, 0.21, 0.23, 0.21, 0.035);
    }

    static void arrive(ServerLevel level, Vec3 feet) {
        ring(level, feet, 1.26, 0.16, 12, JADE);
        ring(level, feet, 1.04, 0.54, 8, GLOW);
        for (int i = 0; i < 6; i++) {
            sparkle(level, JADE, feet, TURN * (i + 0.5) / 6, 1.11, 0.68 + (i % 3) * 0.11);
        }
        level.playSound(null, feet.x, feet.y, feet.z, ARRIVE, SoundSource.BLOCKS, 0.72F, 1.0F);
    }

    static Component progressMessage(int remaining) {
        int tenths = (remaining + 1) / 2;
        var segments = progressSegments(CHARGE_TICKS, remaining);
        return Component.translatable("nina_mc_mod.waystone.charging", segments.get(0), segments.get(1),
            tenths / 10 + "." + tenths % 10).withColor(0xD2FFF2);
    }

    static List<Component> progressSegments(int duration, int remaining) {
        int filled = Math.clamp((duration - remaining) * PROGRESS_STEPS / duration, 0, PROGRESS_STEPS);
        return List.of(Component.literal("■".repeat(filled)).withColor(0x68F0CF),
            Component.literal("■".repeat(PROGRESS_STEPS - filled)).withColor(0x748784));
    }

    private static void ring(ServerLevel level, Vec3 center, double radius, double elevation, int count,
                             DustParticleOptions particle) {
        for (int i = 0; i < count; i++) {
            sparkle(level, particle, center, TURN * i / count, radius, elevation);
        }
    }

    private static void sparkle(ServerLevel level, DustParticleOptions particle, Vec3 center, double angle,
                                 double radius, double elevation) {
        level.sendParticles(particle, center.x + Math.cos(angle) * radius, center.y + elevation,
            center.z + Math.sin(angle) * radius, 1, 0, 0, 0, 0);
    }
}
