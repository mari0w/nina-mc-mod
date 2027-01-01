package com.ninamc;

import com.mojang.serialization.Codec;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentTarget;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.phys.Vec3;

final class Waystones {
    private static final int[] LANDING_HEIGHTS = {0, 1, -1};
    private static final AttachmentType<List<WaystoneData>> STONES = AttachmentRegistry.create(
        Platform.id("waystones"), builder -> builder.persistent(WaystoneData.CODEC.listOf()));
    private static final AttachmentType<Map<UUID, Integer>> VISITS = AttachmentRegistry.create(
        Platform.id("waystone_visits"), builder -> builder
            .persistent(Codec.unboundedMap(UUIDUtil.STRING_CODEC, Codec.INT)).copyOnDeath());
    private static final Map<UUID, Journey> PENDING = new HashMap<>();

    private Waystones() {
    }

    static void register() {
        WaystoneBlock.register();
        WaystoneEffects.register();
        Platform.clientboundPlay().register(WaystonePackets.Menu.TYPE, WaystonePackets.Menu.CODEC);
        Platform.serverboundPlay().register(WaystonePackets.Rename.TYPE, WaystonePackets.Rename.CODEC);
        Platform.serverboundPlay().register(WaystonePackets.Travel.TYPE, WaystonePackets.Travel.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(WaystonePackets.Rename.TYPE,
            (payload, context) -> rename(context.player(), payload));
        ServerPlayNetworking.registerGlobalReceiver(WaystonePackets.Travel.TYPE,
            (payload, context) -> travel(context.player(), payload));
        ServerTickEvents.END_SERVER_TICK.register(Waystones::tick);
        ServerLivingEntityEvents.AFTER_DAMAGE.register((victim, source, initial, damage, blocked) -> {
            if (victim instanceof ServerPlayer player && damage > 0 && !blocked
                && PENDING.remove(player.getUUID()) != null) {
                notice(player, "interrupted");
            }
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> PENDING.remove(handler.player.getUUID()));
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> PENDING.clear());
    }

    static void place(ServerLevel level, BlockPos pos) {
        var stones = stones(level);
        if (stones.size() < WaystoneData.MAX_STONES && at(stones, level, pos) == null) {
            var updated = new ArrayList<>(stones);
            updated.add(new WaystoneData(UUID.randomUUID(), level.dimension(), pos.immutable(), ""));
            stoneStorage(level).setAttached(STONES, List.copyOf(updated));
        }
    }

    static void remove(ServerLevel level, BlockPos pos) {
        var stones = stones(level);
        var removed = at(stones, level, pos);
        if (removed != null) {
            stoneStorage(level).setAttached(STONES,
                stones.stream().filter(stone -> !stone.id().equals(removed.id())).toList());
        }
    }

    static void open(ServerPlayer player, ServerLevel level, BlockPos pos) {
        boolean canRename = canRename(player, level, pos);
        WaystoneData origin = at(stones(level), level, pos);
        if (origin == null && canRename) {
            place(level, pos);
            origin = at(stones(level), level, pos);
        }
        if (origin == null) {
            if (canRename) {
                notice(player, "limit");
            }
            return;
        }
        if (ServerPlayNetworking.canSend(player, WaystonePackets.Menu.TYPE)) {
            ServerPlayNetworking.send(player,
                new WaystonePackets.Menu(origin, destinations(player, level, origin.id()), canRename));
        }
    }

    static List<WaystoneData> destinations(ServerPlayer player, ServerLevel level, UUID origin) {
        var available = stones(level).stream().filter(stone -> level.getServer().getLevel(stone.dimension()) != null).toList();
        return WaystoneData.ordered(available, origin, visits(player));
    }

    static List<WaystoneData> stones(ServerLevel level) {
        var stones = stoneStorage(level).getAttached(STONES);
        return stones == null ? List.of() : stones;
    }

    private static AttachmentTarget stoneStorage(ServerLevel level) {
        return (AttachmentTarget) level.getServer().overworld();
    }

    private static Map<UUID, Integer> visits(ServerPlayer player) {
        var visits = ((AttachmentTarget) player).getAttached(VISITS);
        return visits == null ? Map.of() : visits;
    }

    private static WaystoneData at(List<WaystoneData> stones, ServerLevel level, BlockPos pos) {
        return stones.stream().filter(stone -> stone.dimension().equals(level.dimension()) && stone.pos().equals(pos))
            .findFirst().orElse(null);
    }

    private static WaystoneData find(List<WaystoneData> stones, UUID id) {
        return stones.stream().filter(stone -> stone.id().equals(id)).findFirst().orElse(null);
    }

    private static boolean canRename(ServerPlayer player, ServerLevel level, BlockPos pos) {
        return player.mayBuild() && level.mayInteract(player, pos);
    }

    private static boolean validOrigin(ServerPlayer player, ServerLevel level, WaystoneData origin) {
        if (!player.isAlive() || player.isSpectator() || origin == null || !level.dimension().equals(origin.dimension())) {
            return false;
        }
        var pos = origin.pos();
        double reach = player.blockInteractionRange() + 1;
        return player.getEyePosition().distanceToSqr(Vec3.atCenterOf(pos)) <= reach * reach
            && level.isLoaded(pos) && level.getBlockState(pos).is(WaystoneBlock.BLOCK);
    }

    static void rename(ServerPlayer player, WaystonePackets.Rename message) {
        if (!(player.level() instanceof ServerLevel level)) {
            return;
        }
        var stones = stones(level);
        var origin = find(stones, message.origin());
        if (!validOrigin(player, level, origin) || !canRename(player, level, origin.pos())) {
            notice(player, "unavailable");
            return;
        }
        var updated = new WaystoneData(origin.id(), origin.dimension(), origin.pos(), WaystoneData.cleanName(message.name()));
        stoneStorage(level).setAttached(STONES,
            stones.stream().map(stone -> stone.id().equals(origin.id()) ? updated : stone).toList());
        open(player, level, origin.pos());
    }

    static void travel(ServerPlayer player, WaystonePackets.Travel message) {
        if (!(player.level() instanceof ServerLevel level) || PENDING.containsKey(player.getUUID())) {
            return;
        }
        var stones = stones(level);
        var origin = find(stones, message.origin());
        var target = find(stones, message.destination());
        if (!validOrigin(player, level, origin) || message.origin().equals(message.destination())
            || target == null || level.getServer().getLevel(target.dimension()) == null) {
            notice(player, "unavailable");
            return;
        }
        PENDING.put(player.getUUID(), new Journey(player, level, origin.id(), message.destination(), player.position(),
            level.getServer().getTickCount() + WaystoneEffects.CHARGE_TICKS));
        WaystoneEffects.charge(level, player, Vec3.atBottomCenterOf(origin.pos()), WaystoneEffects.CHARGE_TICKS);
    }

    private static void tick(MinecraftServer server) {
        var pending = PENDING.values().iterator();
        while (pending.hasNext()) {
            var journey = pending.next();
            var player = journey.player();
            var level = journey.level();
            var origin = find(stones(level), journey.origin());
            int remaining = journey.readyTick() - server.getTickCount();
            if (player.level() != level || player.position().distanceToSqr(journey.start()) > 0.04
                || !validOrigin(player, level, origin)) {
                pending.remove();
                if (player.isAlive()) {
                    notice(player, "interrupted");
                }
            } else if (remaining <= 0) {
                pending.remove();
                arrive(player, level, origin.pos(), journey.destination());
            } else if (remaining < WaystoneEffects.CHARGE_TICKS && remaining % WaystoneEffects.UPDATE_INTERVAL == 0) {
                WaystoneEffects.charge(level, player, Vec3.atBottomCenterOf(origin.pos()), remaining);
            }
        }
    }

    private static void arrive(ServerPlayer player, ServerLevel sourceLevel, BlockPos origin, UUID destination) {
        var stones = stones(sourceLevel);
        var target = find(stones, destination);
        var targetLevel = target == null ? null : sourceLevel.getServer().getLevel(target.dimension());
        if (targetLevel == null) {
            notice(player, "unavailable");
            return;
        }
        BlockState state = targetLevel.getBlockState(target.pos());
        if (!state.is(WaystoneBlock.BLOCK)) {
            remove(targetLevel, target.pos());
            notice(player, "unavailable");
            return;
        }
        Direction facing = state.getValue(HorizontalDirectionalBlock.FACING);
        Vec3 landing = findLanding(targetLevel, player, target.pos(), facing);
        if (landing == null) {
            notice(player, "blocked");
            return;
        }
        var post = sourceLevel == targetLevel ? TeleportTransition.DO_NOTHING : TeleportTransition.PLACE_PORTAL_TICKET;
        var transition = new TeleportTransition(targetLevel, landing, Vec3.ZERO, player.getYRot(), player.getXRot(), post);
        NinaWorlds.remember(player, targetLevel);
        if (player.teleport(transition) != null) {
            player.resetFallDistance();
            var visits = new HashMap<UUID, Integer>();
            var previous = visits(player);
            for (var stone : stones) {
                Integer count = previous.get(stone.id());
                if (count != null) {
                    visits.put(stone.id(), count);
                }
            }
            visits.merge(destination, 1, Integer::sum);
            ((AttachmentTarget) player).setAttached(VISITS, Map.copyOf(visits));
            WaystoneEffects.depart(sourceLevel, Vec3.atBottomCenterOf(origin));
            WaystoneEffects.arrive(targetLevel, landing);
            player.sendSystemMessage(Component.translatable("nina_mc_mod.waystone.arrived", target.title()), true);
        }
    }

    private static Vec3 findLanding(ServerLevel level, ServerPlayer player, BlockPos stone, Direction front) {
        var right = front.getClockWise();
        var left = front.getCounterClockWise();
        var back = front.getOpposite();
        var adjacent = List.of(stone.relative(front), stone.relative(right), stone.relative(left), stone.relative(back),
            stone.relative(front).relative(right), stone.relative(front).relative(left),
            stone.relative(back).relative(right), stone.relative(back).relative(left));
        for (int height : LANDING_HEIGHTS) {
            for (var position : adjacent) {
                var feet = position.offset(0, height, 0);
                var floor = feet.below();
                var head = feet.above();
                if (level.isOutsideBuildHeight(floor) || level.isOutsideBuildHeight(head)) {
                    continue;
                }
                var footing = level.getBlockState(floor);
                var center = Vec3.atBottomCenterOf(feet);
                var box = player.getDimensions(Pose.STANDING).makeBoundingBox(center);
                if (level.getWorldBorder().isWithinBounds(box) && footing.isFaceSturdy(level, floor, Direction.UP)
                    && !XiaobaiLanding.hazard(footing) && !XiaobaiLanding.hazard(level.getBlockState(feet))
                    && !XiaobaiLanding.hazard(level.getBlockState(head)) && level.noCollision(player, box)
                    && level.getEntities(player, box, entity -> !entity.isSpectator()).isEmpty()) {
                    return center;
                }
            }
        }
        return null;
    }

    private static void notice(ServerPlayer player, String message) {
        player.sendSystemMessage(Component.translatable("nina_mc_mod.waystone." + message), true);
    }

    private record Journey(ServerPlayer player, ServerLevel level, UUID origin, UUID destination, Vec3 start,
                           int readyTick) {
    }
}
