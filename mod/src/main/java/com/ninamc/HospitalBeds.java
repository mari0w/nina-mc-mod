package com.ninamc;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.attachment.v1.AttachmentTarget;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

final class HospitalBeds {
    private static final AttachmentType<List<Location>> LOCATIONS = AttachmentRegistry.create(
        Platform.id("hospital_beds"), builder -> builder.persistent(Location.CODEC.listOf()));

    private HospitalBeds() {
    }

    static void register() {
        // Initialize LOCATIONS before Fabric reads the overworld's saved attachments.
        HospitalBed.register();
    }

    static void record(ServerLevel level, BlockPos head) {
        var storage = storage(level);
        var locations = storage.getAttachedOrElse(LOCATIONS, List.of());
        var location = new Location(level.dimension(), head.immutable());
        if (!locations.contains(location)) {
            var updated = new ArrayList<>(locations);
            updated.add(location);
            storage.setAttached(LOCATIONS, List.copyOf(updated));
        }
    }

    static void remove(ServerLevel level, BlockPos head) {
        var storage = storage(level);
        var locations = storage.getAttachedOrElse(LOCATIONS, List.of());
        var location = new Location(level.dimension(), head);
        if (locations.contains(location)) {
            storage.setAttached(LOCATIONS, locations.stream().filter(existing -> !existing.equals(location)).toList());
        }
    }

    static Location nearest(ServerLevel reference, ResourceKey<Level> deathDimension, Vec3 deathPosition) {
        var locations = storage(reference).getAttachedOrElse(LOCATIONS, List.of());
        var world = NinaWorlds.current(reference);
        var ordered = locations.stream()
            .filter(bed -> world == null ? bed.dimension().equals(deathDimension) : world.contains(bed.dimension().identifier()))
            .sorted(Comparator.comparing((Location bed) -> !bed.dimension().equals(deathDimension))
                .thenComparingDouble(bed -> deathPosition.distanceToSqr(Vec3.atCenterOf(bed.head()))))
            .toList();
        for (var bed : ordered) {
            var level = reference.getServer().getLevel(bed.dimension());
            if (level != null && HospitalBed.available(level, bed.head())) {
                return bed;
            }
        }
        return null;
    }

    // Existing worlds can admit the first patient before anyone has built a hospital.
    static Location emergency(ServerLevel level, BlockPos origin) {
        for (var foot : BlockPos.withinManhattan(origin, 10)) {
            if (foot.distManhattan(origin) < 2 || Math.abs(foot.getY() - origin.getY()) > 4 || !clear(level, foot)) {
                continue;
            }
            for (Direction direction : Direction.Plane.HORIZONTAL) {
                var head = foot.relative(direction);
                var doctor = foot.relative(direction.getClockWise(), 2);
                if (clear(level, head) && clear(level, doctor)) {
                    var bed = HospitalBed.BLOCK.defaultBlockState().setValue(HospitalBed.FACING, direction);
                    level.setBlock(foot, bed.setValue(HospitalBed.PART, BedPart.FOOT), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
                    level.setBlock(head, bed.setValue(HospitalBed.PART, BedPart.HEAD), Block.UPDATE_ALL);
                    if (HospitalBed.complete(level, head)) {
                        HospitalDoctor.place(level, Vec3.atBottomCenterOf(doctor), direction.getCounterClockWise().toYRot());
                        return new Location(level.dimension(), head.immutable());
                    }
                }
            }
        }
        return null;
    }

    private static boolean clear(ServerLevel level, BlockPos pos) {
        return level.isInWorldBounds(pos.below()) && level.isInWorldBounds(pos.above())
            && level.getWorldBorder().isWithinBounds(pos) && level.getBlockState(pos).isAir()
            && level.getBlockState(pos.above()).isAir()
            && level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), Direction.UP)
            && level.getEntities(null, new AABB(pos).expandTowards(0, 1, 0)).isEmpty();
    }

    private static AttachmentTarget storage(ServerLevel level) {
        return (AttachmentTarget) level.getServer().overworld();
    }

    record Location(ResourceKey<Level> dimension, BlockPos head) {
        static final Codec<Location> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Level.RESOURCE_KEY_CODEC.fieldOf("dimension").forGetter(Location::dimension),
            BlockPos.CODEC.fieldOf("head").forGetter(Location::head)
        ).apply(instance, Location::new));
    }
}
