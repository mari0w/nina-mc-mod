package com.ninamc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.serialization.JsonOps;
import java.util.HashSet;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

final class XiaobaiLogicTest {
    @Test
    void prefersToArriveOnTheSameLevelAwayFromTheAttacker() {
        var offsets = XiaobaiLanding.rescueOffsets(new Vec3(5, 0, 0), new Vec3(1, 0, 0));
        assertEquals(new BlockPos(-2, 0, 0), offsets.getFirst());
    }

    @Test
    void prefersToArriveBehindThePlayerIfTheThreatIsOverhead() {
        var offsets = XiaobaiLanding.rescueOffsets(new Vec3(0, 6, 0), new Vec3(0, 0, -1));
        assertEquals(new BlockPos(0, 0, 2), offsets.getFirst());
        assertEquals(offsets.size(), new HashSet<>(offsets).size());
        assertTrue(offsets.stream().allMatch(offset -> {
            int radiusSquared = offset.getX() * offset.getX() + offset.getZ() * offset.getZ();
            return radiusSquared >= 4 && radiusSquared <= 16 && Math.abs(offset.getY()) <= 1;
        }));
    }

    @Test
    void restoresTheSameCompanionAndHomeCoordinatesFromSavedData() {
        var home = new XiaobaiCompanion.Home(
            UUID.fromString("48323aaa-4cde-438d-9dd7-1d96d1b466e0"), new BlockPos(-35, 67, 180), 1.0F);
        var saved = XiaobaiCompanion.Home.CODEC.encodeStart(JsonOps.INSTANCE, home).getOrThrow();
        assertEquals(home, XiaobaiCompanion.Home.CODEC.parse(JsonOps.INSTANCE, saved).getOrThrow());
        saved.getAsJsonObject().remove("health");
        assertEquals(20.0F, XiaobaiCompanion.Home.CODEC.parse(JsonOps.INSTANCE, saved).getOrThrow().health());
    }
}
