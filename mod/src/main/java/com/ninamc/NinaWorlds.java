package com.ninamc;

import com.mojang.serialization.Codec;
import dev.wroud.mc.worlds.McWorld;
import dev.wroud.mc.worlds.manager.group.WorldKind;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentTarget;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.entity.event.v1.ServerEntityLevelChangeEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.Permissions;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.vehicle.DismountHelper;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.level.storage.LevelData;
import net.minecraft.world.phys.Vec3;

public final class NinaWorlds {
    private static final AttachmentType<List<NinaWorld>> WORLDS = AttachmentRegistry.create(
        Platform.id("worlds"), builder -> builder.persistent(NinaWorld.CODEC.listOf()));
    private static final AttachmentType<Map<String, WorldVisit>> VISITS = AttachmentRegistry.create(
        Platform.id("world_visits"), builder -> builder.persistent(Codec.unboundedMap(Codec.STRING, WorldVisit.CODEC)));
    private static final Set<UUID> TRAVELING = new HashSet<>();
    private static final Set<String> CREATING = new HashSet<>();

    private NinaWorlds() {
    }

    static void register() {
        Platform.serverboundPlay().register(WorldPackets.Open.TYPE, WorldPackets.Open.CODEC);
        Platform.serverboundPlay().register(WorldPackets.Create.TYPE, WorldPackets.Create.CODEC);
        Platform.serverboundPlay().register(WorldPackets.Enter.TYPE, WorldPackets.Enter.CODEC);
        Platform.clientboundPlay().register(WorldPackets.Menu.TYPE, WorldPackets.Menu.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(WorldPackets.Open.TYPE, (request, context) -> open(context.player()));
        ServerPlayNetworking.registerGlobalReceiver(WorldPackets.Create.TYPE, (request, context) -> create(context.player(), request));
        ServerPlayNetworking.registerGlobalReceiver(WorldPackets.Enter.TYPE, (request, context) -> enter(context.player(), request.id()));
        ServerEntityLevelChangeEvents.AFTER_PLAYER_CHANGE_LEVEL.register((player, from, to) -> {
            if (McWorld.groupOf(from).equals(McWorld.groupOf(to))) {
                arrive(player, from, to);
            }
        });
        McWorld.AFTER_SWITCH.register((old, player, from, to) -> arrive(player, old.level(), player.level()));
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            TRAVELING.clear();
            CREATING.clear();
        });
    }

    private static AttachmentTarget storage(MinecraftServer server) {
        return (AttachmentTarget) server.overworld();
    }

    static List<NinaWorld> worlds(MinecraftServer server) {
        return storage(server).getAttachedOrElse(WORLDS, List.of());
    }

    static NinaWorld find(MinecraftServer server, Identifier dimension) {
        if (NinaWorld.HOME.contains(dimension)) {
            return NinaWorld.HOME;
        }
        if (!dimension.getNamespace().equals("nina_worlds")) {
            return null;
        }
        return worlds(server).stream().filter(world -> world.contains(dimension)).findFirst().orElse(null);
    }

    static NinaWorld current(ServerLevel level) {
        return find(level.getServer(), level.dimension().identifier());
    }

    private static boolean canCreate(ServerPlayer player) {
        return player.level().getServer().isSingleplayerOwner(player.nameAndId())
            || player.permissions().hasPermission(Permissions.COMMANDS_ADMIN);
    }

    private static boolean available(ServerPlayer player) {
        return player.isAlive() && !player.isRemoved() && !player.isSpectator() && !player.isSleeping()
            && !player.isPassenger() && !player.isVehicle() && !HospitalRecovery.isPatient(player)
            && NightmareEscrow.get(player) == null && player.containerMenu == player.inventoryMenu
            && player.inventoryMenu.getCarried().isEmpty() && current(player.level()) != null;
    }

    private static void notice(ServerPlayer player, String key) {
        player.sendSystemMessage(Component.translatable("nina_mc_mod.worlds." + key), true);
    }

    private static void open(ServerPlayer player) {
        if (!available(player) || TRAVELING.contains(player.getUUID())) {
            notice(player, "unavailable");
            return;
        }
        var list = new ArrayList<NinaWorld>();
        list.add(NinaWorld.HOME);
        list.addAll(worlds(player.level().getServer()));
        ServerPlayNetworking.send(player, new WorldPackets.Menu(list, current(player.level()).id(), canCreate(player)));
    }

    static void create(ServerPlayer player, WorldPackets.Create request) {
        var server = player.level().getServer();
        String name = request.name().strip();
        if (!canCreate(player) || !available(player) || !NinaWorld.validName(name)
            || request.terrain() < 0 || request.terrain() >= NinaWorld.TERRAINS.size()
            || request.seed().length() > NinaWorld.SEED_LENGTH) {
            notice(player, "unavailable");
            return;
        }
        if (worlds(server).stream().anyMatch(world -> world.name().equalsIgnoreCase(name))
            || name.equals("原来的世界") || name.equalsIgnoreCase("Home") || CREATING.stream().anyMatch(name::equalsIgnoreCase)) {
            notice(player, "duplicate");
            return;
        }
        if (!TRAVELING.add(player.getUUID())) {
            notice(player, "unavailable");
            return;
        }
        CREATING.add(name);
        var world = new NinaWorld(UUID.randomUUID(), name, request.isolated(), request.creative(), request.nether(), request.end());
        long seed = WorldOptions.parseSeed(request.seed()).orElseGet(WorldOptions::randomSeed);
        var api = McWorld.of(server);
        notice(player, "creating");
        var source = player.level();
        CompletableFuture.completedFuture(world).thenCompose(value -> {
            var stages = new ArrayList<CompletableFuture<ServerLevel>>();
            var preset = NinaWorld.TERRAINS.get(request.terrain());
            stages.add(api.createWorld(world.mainId(), api.levelStem(preset, Level.OVERWORLD.identifier()), seed));
            if (world.nether()) {
                stages.add(api.createWorld(world.netherId(), api.levelStem(WorldPresets.NORMAL, Level.NETHER.identifier()), seed));
            }
            if (world.end()) {
                stages.add(api.createWorld(world.endId(), api.levelStem(WorldPresets.NORMAL, Level.END.identifier()), seed));
            }
            return CompletableFuture.allOf(stages.toArray(CompletableFuture[]::new));
        }).thenRunAsync(() -> {
            if (world.isolated()) {
                var group = api.createGroup(world.mainId());
                group.join(world.mainId(), true);
                if (world.nether()) {
                    group.join(world.netherId(), true);
                }
                if (world.end()) {
                    group.join(world.endId(), true);
                }
            }
            var updated = new ArrayList<>(worlds(server));
            updated.add(world);
            storage(server).setAttached(WORLDS, List.copyOf(updated));
        }, server).whenCompleteAsync((ignored, error) -> {
            CREATING.remove(name);
            TRAVELING.remove(player.getUUID());
            if (error != null) {
                NinaMod.LOGGER.error("Cannot create world {}", world.id(), error);
                notice(player, "failed");
            } else if (player.level() == source && available(player) && server.getPlayerList().getPlayer(player.getUUID()) == player) {
                enter(player, world.id());
            }
        }, server);
    }

    static void enter(ServerPlayer player, UUID id) {
        var source = player.level();
        var server = source.getServer();
        var target = id.equals(NinaWorld.HOME.id()) ? NinaWorld.HOME
            : worlds(server).stream().filter(world -> world.id().equals(id)).findFirst().orElse(null);
        if (target == null || !available(player) || current(source).equals(target) || !TRAVELING.add(player.getUUID())) {
            notice(player, "unavailable");
            return;
        }
        var visit = visit(player, target);
        var main = ResourceKey.create(Registries.DIMENSION, target.mainId());
        var destination = visit != null && target.contains(visit.dimension().identifier()) ? visit.dimension() : main;
        notice(player, "loading");
        ready(server, destination).thenComposeAsync(level -> {
            if (visit != null && level.dimension().equals(visit.dimension()) && safe(level, visit.pos(), player)) {
                return CompletableFuture.completedFuture(new TeleportTransition(level, visit.pos(), Vec3.ZERO,
                    visit.yaw(), visit.pitch(), TeleportTransition.PLACE_PORTAL_TICKET));
            }
            return ready(server, main).thenApply(spawn -> landing(spawn, player));
        }, server).thenAcceptAsync(transition -> {
            if (player.level() != source || !available(player) || server.getPlayerList().getPlayer(player.getUUID()) != player
                || transition == null || !safe(transition.newLevel(), transition.position(), player)) {
                notice(player, "unavailable");
                return;
            }
            remember(player, transition.newLevel());
            player.setPortalCooldown();
            if (player.teleport(transition) == null) {
                notice(player, "failed");
            } else {
                player.resetFallDistance();
            }
        }, server).whenCompleteAsync((ignored, error) -> {
            TRAVELING.remove(player.getUUID());
            if (error != null) {
                NinaMod.LOGGER.error("Cannot enter world {}", target.id(), error);
                notice(player, "failed");
            }
        }, server);
    }

    private static CompletableFuture<ServerLevel> ready(MinecraftServer server, ResourceKey<Level> dimension) {
        var level = server.getLevel(dimension);
        return level == null ? CompletableFuture.failedFuture(new IllegalStateException("Missing " + dimension))
            : McWorld.whenReady(level);
    }

    private static TeleportTransition landing(ServerLevel level, ServerPlayer player) {
        var spawn = McWorld.spawnTransition(level, player);
        if (safe(level, spawn.position(), player)) {
            return spawn;
        }
        var pos = surfaceNear(level, BlockPos.containing(spawn.position()), player);
        return pos == null ? null : new TeleportTransition(level, pos, Vec3.ZERO, spawn.yRot(), spawn.xRot(),
            TeleportTransition.PLACE_PORTAL_TICKET);
    }

    public static Vec3 bedLanding(ServerLevel level, BlockPos bed, ServerPlayer player) {
        for (var candidate : BlockPos.withinManhattan(bed, 8)) {
            var pos = DismountHelper.findSafeDismountLocation(player.getType(), level, candidate, true);
            if (pos != null && safe(level, pos, player)) {
                return pos;
            }
        }
        return surfaceNear(level, bed, player);
    }

    private static Vec3 surfaceNear(ServerLevel level, BlockPos origin, ServerPlayer player) {
        for (var column : BlockPos.spiralAround(origin, 12, Direction.EAST, Direction.SOUTH)) {
            var feet = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, column);
            var pos = Vec3.atBottomCenterOf(feet);
            if (safe(level, pos, player)) {
                return pos;
            }
        }
        return null;
    }

    private static boolean safe(ServerLevel level, Vec3 point, ServerPlayer player) {
        var pos = BlockPos.containing(point);
        var box = player.getDimensions(Pose.STANDING).makeBoundingBox(point);
        return !level.isOutsideBuildHeight(pos) && level.getWorldBorder().isWithinBounds(box)
            && level.noCollision(player, box) && !XiaobaiLanding.hazard(level.getBlockState(pos))
            && !XiaobaiLanding.hazard(level.getBlockState(pos.above()))
            && !XiaobaiLanding.hazard(level.getBlockState(pos.below()))
            && (level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), Direction.UP)
                || !level.noCollision(player, box.move(0, -0.1, 0)));
    }

    static void remember(ServerPlayer player, ServerLevel to) {
        var origin = current(player.level());
        if (origin == null || origin.equals(current(to))) {
            return;
        }
        var storage = storage(to.getServer());
        var visits = new HashMap<>(storage.getAttachedOrElse(VISITS, Map.of()));
        visits.put(player.getUUID() + "/" + origin.id(), WorldVisit.of(player));
        storage.setAttached(VISITS, Map.copyOf(visits));
    }

    private static WorldVisit visit(ServerPlayer player, NinaWorld world) {
        return storage(player.level().getServer()).getAttachedOrElse(VISITS, Map.of())
            .get(player.getUUID() + "/" + world.id());
    }

    private static void arrive(ServerPlayer player, ServerLevel from, ServerLevel to) {
        var origin = current(from);
        var world = current(to);
        if (origin == null || world == null || origin.equals(world)) {
            return;
        }
        var visit = visit(player, world);
        if (!world.isolated()) {
            player.setRespawnPosition(visit == null ? null : visit.respawn().orElse(null), false);
        }
        GameType mode = world.home() ? (visit == null ? to.getServer().getDefaultGameType() : visit.mode())
            : world.creative() ? GameType.CREATIVE : GameType.SURVIVAL;
        player.setGameMode(mode);
        player.resetFallDistance();
        player.sendSystemMessage(Component.translatable("nina_mc_mod.worlds.arrived", world.title()), true);
    }

    public static ResourceKey<Level> portal(ServerLevel source, WorldKind kind) {
        var world = current(source);
        if (world == null || world.home() || world.isolated()) {
            return null;
        }
        var target = kind == WorldKind.NETHER ? world.netherId() : kind == WorldKind.END ? world.endId() : world.mainId();
        return ResourceKey.create(Registries.DIMENSION, target);
    }

    public static LevelData.RespawnData respawn(ServerLevel level) {
        var world = current(level);
        if (world == null || world.isolated() || world.mainId().equals(level.dimension().identifier())) {
            return null;
        }
        return McWorld.of(level.getServer()).worldSpawn(world.mainId());
    }
}
