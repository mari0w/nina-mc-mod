package com.ninamc;

import com.mojang.serialization.Codec;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentTarget;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;

final class MountParking {
    private final AttachmentType<Boolean> waitWhenEmpty = AttachmentRegistry.create(
        Platform.id("park_ridden_mount"), builder -> builder.persistent(Codec.BOOL));

    void dismount(Entity vehicle, Entity passenger) {
        if (!(vehicle instanceof Mob mount) || !(passenger instanceof ServerPlayer)
            || !(mount.level() instanceof ServerLevel) || !mount.isAlive() || !Platform.isTamedMount(mount)) {
            return;
        }

        ((AttachmentTarget) mount).setAttached(waitWhenEmpty, true);
        mount.setPersistenceRequired();
        if (!mount.isVehicle() && !mount.isLeashed()) {
            mount.getNavigation().stop();
            mount.setDeltaMovement(0, mount.getDeltaMovement().y, 0);
        }
    }

    boolean stopWandering(Mob mount) {
        if (mount.isVehicle() || mount.isLeashed() || !Platform.isTamedMount(mount)
            || !Boolean.TRUE.equals(((AttachmentTarget) mount).getAttached(waitWhenEmpty))) {
            return false;
        }

        mount.getNavigation().stop();
        mount.setSpeed(0);
        mount.setXxa(0);
        mount.setZza(0);
        mount.setJumping(false);
        return true;
    }
}
