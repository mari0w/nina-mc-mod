package com.ninamc;

import com.mojang.serialization.Codec;
import java.io.IOException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.IdentifierArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.Permissions;
import net.minecraft.util.RandomSource;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

final class TownLife {
    private static final Identifier DANNY = Platform.id("danny");
    private static final int MAX_WALKERS = 8;
    private static final int MAX_STAFF = 20;
    private static final int ROUTE_DECISIONS_PER_TICK = 2;
    private static final int REFRESH_INTERVAL = 10;
    private static final double WAKE_RANGE_SQUARED = 36 * 36;
    private static final double SLEEP_RANGE_SQUARED = 48 * 48;
    private static final Map<MinecraftServer, Session> SESSIONS = new IdentityHashMap<>();

    private TownLife() {}

    static void register() {
        TownNpc.register();
        CommandRegistrationCallback.EVENT.register((dispatcher, context, selection) -> dispatcher.register(
            Commands.literal("nina_town").requires(source -> source.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER))
                .then(Commands.literal("enable").executes(request -> enable(request.getSource(), DANNY))
                    .then(Commands.argument("profile", IdentifierArgument.id()).executes(
                        request -> enable(request.getSource(), IdentifierArgument.getId(request, "profile")))))
                .then(Commands.literal("disable").executes(request -> disable(request.getSource())))
                .then(Commands.literal("status").executes(request -> status(request.getSource())))
                .then(Commands.literal("audit").executes(request -> audit(request.getSource())))));
        ServerLifecycleEvents.SERVER_STARTED.register(TownLife::load);
        ServerLifecycleEvents.END_DATA_PACK_RELOAD.register((server, resources, success) -> {
            if (success) {
                load(server);
            }
        });
        ServerLifecycleEvents.SERVER_STOPPING.register(TownLife::close);
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            Session session = SESSIONS.get(server);
            if (session != null) {
                session.tick(server.overworld());
            }
        });
    }

    private static int enable(CommandSourceStack source, Identifier id) {
        MinecraftServer server = source.getServer();

        try {
            TownProfile profile = TownProfile.read(server.getResourceManager(), id);
            install(server, profile);
            data(server).set(id.toString());
            source.sendSuccess(() -> Component.translatable("nina_mc_mod.town.enabled", id.toString()), true);
            return 1;
        } catch (IllegalArgumentException | IOException error) {
            source.sendFailure(Component.translatable("nina_mc_mod.town.profile_error", id.toString()));
            NinaMod.LOGGER.warn("Could not load town profile {}", id, error);
            return 0;
        }
    }

    private static int disable(CommandSourceStack source) {
        close(source.getServer());
        data(source.getServer()).set("");
        source.sendSuccess(() -> Component.translatable("nina_mc_mod.town.disabled"), true);
        return 1;
    }

    private static int status(CommandSourceStack source) {
        Session session = SESSIONS.get(source.getServer());
        if (session == null) {
            source.sendSuccess(() -> Component.translatable("nina_mc_mod.town.disabled"), false);
            return 0;
        } else {
            for (AreaRuntime area : session.areas) {
                long walking = area.walkers.stream().filter(walker -> walker.next != null).count();
                source.sendSuccess(
                    () -> Component.literal(
                        area.area.name()
                            + ": "
                            + area.staff.size()
                            + " staff, "
                            + area.walkers.size()
                            + " visitors, "
                            + walking
                            + " moving, "
                            + area.visits
                            + " visits"
                    ),
                    false
                );
            }

            return 1;
        }
    }

    private static int audit(CommandSourceStack source) {
        Session session = SESSIONS.get(source.getServer());
        if (session == null) {
            return status(source);
        } else {
            ServerLevel level = source.getServer().overworld();

            for (AreaRuntime state : session.areas) {
                TownProfile.Area area = state.area;
                if (!state.anchorPresent(level)) {
                    source.sendSuccess(() -> Component.literal(area.name() + ": landmark unavailable or not loaded"), false);
                } else {
                    HashMap<String, TownProfile.Stop> byId = new HashMap<>();
                    area.stops.forEach(stop -> byId.put(stop.id(), stop));
                    int clear = 0;

                    for (TownProfile.Edge edge : area.edges) {
                        TownProfile.Stop a = byId.get(edge.from());
                        TownProfile.Stop b = byId.get(edge.to());
                        if (passable(level, a.position(), b.position())) {
                            clear++;
                        } else {
                            source.sendSuccess(() -> Component.literal(area.name() + ": blocked " + a.id() + " → " + b.id()), false);
                        }
                    }

                    int tested = clear;
                    source.sendSuccess(() -> Component.literal(area.name() + ": " + tested + "/" + area.edges.size() + " paths clear"), false);
                }
            }

            return 1;
        }
    }

    private static boolean passable(ServerLevel level, Vec3 from, Vec3 to) {
        int steps = Math.max(1, (int)Math.ceil(from.distanceTo(to) * 4.0));

        for (int i = 0; i <= steps; i++) {
            Vec3 pos = from.lerp(to, (double)i / steps);
            BlockPos cell = BlockPos.containing(pos);
            if (!level.hasChunkAt(cell)
                || !hasFloor(level, cell)
                || !level.noBlockCollision(null, new AABB(pos.x - 0.28, pos.y + 0.001, pos.z - 0.28, pos.x + 0.28, pos.y + 1.79, pos.z + 0.28))) {
                return false;
            }
        }

        return true;
    }

    private static boolean hasFloor(ServerLevel level, BlockPos pos) {
        BlockPos floor = pos.below();
        return !level.getBlockState(floor).getCollisionShape(level, floor).isEmpty() && level.getFluidState(pos).isEmpty();
    }

    private static void load(MinecraftServer server) {
        String profile = data(server).profile;
        if (!profile.isEmpty()) {
            try {
                install(server, TownProfile.read(server.getResourceManager(), Identifier.parse(profile)));
            } catch (IllegalArgumentException | IOException error) {
                NinaMod.LOGGER.warn("Could not resume town profile {}", profile, error);
            }
        }
    }

    private static void install(MinecraftServer server, TownProfile profile) {
        close(server);
        SESSIONS.put(server, new Session(profile));
    }

    private static void close(MinecraftServer server) {
        Session session = SESSIONS.remove(server);
        if (session != null) {
            session.areas.forEach(AreaRuntime::clear);
        }
    }

    private static WorldData data(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(WorldData.TYPE);
    }

    private static final class AreaRuntime {
        private final TownProfile.Area area;
        private final Map<TownProfile.Station, TownNpc> staff = new LinkedHashMap<>();
        private final List<Walker> walkers = new ArrayList<>();
        private final Map<TownProfile.Stop, Walker> reservations = new HashMap<>();
        private final Map<TownProfile.Edge, Long> closedEdges = new HashMap<>();
        private List<ServerPlayer> players = List.of();
        private long spawnAt;
        private long nextDensityChange;
        private int population;
        private long visits;

        AreaRuntime(TownProfile.Area area) {
            this.area = area;
            this.population = area.walkers;
        }

        boolean anchorPresent(ServerLevel level) {
            BlockPos pos = area.anchor.position();
            return level.hasChunkAt(pos) && BuiltInRegistries.BLOCK.getKey(level.getBlockState(pos).getBlock()).equals(area.anchor.block());
        }

        void refresh(ServerLevel level, int capacity, int staffCapacity, long now) {
            players = level.players().stream().filter(player -> player.isAlive() && near(player, area.center, 50 * 50)).toList();
            if (players.isEmpty() || !anchorPresent(level)) {
                clear();
                return;
            }

            for (var iterator = walkers.iterator(); iterator.hasNext();) {
                var walker = iterator.next();
                if (walker.actor.isRemoved() || !near(walker.actor.position(), SLEEP_RANGE_SQUARED)) {
                    walker.actor.discard();
                    release(walker);
                    iterator.remove();
                }
            }
            for (var iterator = staff.values().iterator(); iterator.hasNext();) {
                var clerk = iterator.next();
                if (clerk.isRemoved() || !near(clerk.position(), SLEEP_RANGE_SQUARED)) {
                    clerk.discard();
                    iterator.remove();
                }
            }
            if (staffCapacity > 0) {
                for (var station : area.stations) {
                    if (staff.containsKey(station) || !near(station.stop().position(), WAKE_RANGE_SQUARED)) continue;
                    var actor = TownNpc.spawn(level, station.stop(), station.role(), 0);
                    if (actor != null) {
                        staff.put(station, actor);
                        if (--staffCapacity == 0) break;
                    }
                }
            }
            if (now >= nextDensityChange) {
                var random = level.getRandom();
                population = area.walkers - random.nextInt(Math.min(3, area.walkers));
                nextDensityChange = now + 420 + random.nextInt(520);
            }
            if (capacity > 0 && walkers.size() < population && now >= spawnAt) {
                spawnAt = now + 24 + level.getRandom().nextInt(46);
                recruit(level, now);
            }
            closedEdges.values().removeIf(until -> until <= now);
        }

        private void recruit(ServerLevel level, long now) {
            var random = level.getRandom();
            int first = random.nextInt(area.entrances.size());
            for (int i = 0; i < area.entrances.size(); i++) {
                var entry = area.entrances.get((first + i) % area.entrances.size());
                if (!near(entry.position(), WAKE_RANGE_SQUARED) || reservations.containsKey(entry)
                    || near(entry.position(), 16)
                    || walkers.stream().anyMatch(walker -> walker.actor.distanceToSqr(entry.position()) < 2)) continue;
                var role = area.roles.stream().filter(option -> walkers.stream().noneMatch(walker -> walker.role == option))
                    .findFirst().orElseGet(() -> area.roles.get(walkers.size() % area.roles.size()));
                int look = random.nextInt(TownOutfit.variantCount(role));
                var actor = TownNpc.spawn(level, entry, role, look);
                if (actor != null) {
                    walkers.add(new Walker(actor, role, entry, random, now));
                    return;
                }
            }
        }

        int tick(ServerLevel level, long now, int routeBudget) {
            if (players.isEmpty()) return routeBudget;
            for (var walker : walkers) {
                if (walker.actor.isRemoved()) continue;
                if (walker.next != null) {
                    advance(level, walker, now);
                } else if (now >= walker.waitUntil && routeBudget > 0) {
                    routeBudget--;
                    chooseNext(level, walker, now);
                } else {
                    if ((now + walker.actor.getId() * 11L) % 43 == 0) ambientLook(walker, now);
                    walker.actor.rotateToward(walker.lookYaw, 9);
                }
            }
            if (now % 10 == 0) {
                for (var entry : staff.entrySet()) {
                    var clerk = entry.getValue();
                    if (clerk.isRemoved()) continue;
                    var visitor = players.stream().filter(player -> !player.isSpectator() && clerk.distanceToSqr(player) < 14)
                        .min(Comparator.comparingDouble(clerk::distanceToSqr));
                    if (visitor.isPresent()) clerk.glanceAt(visitor.get().position());
                    else clerk.rotateToward(entry.getKey().stop().yaw(), 9);
                }
            }
            return routeBudget;
        }

        private void chooseNext(ServerLevel level, Walker walker, long now) {
            var random = walker.actor.getRandom();
            if (!stand(walker, level)) {
                walker.waitUntil = now + 25;
                return;
            }
            release(walker);
            var routes = area.routes(walker.current, (a, b) -> !closedEdges.containsKey(edge(a, b)), random.nextInt());
            var target = area.select(random, walker.role, walker.temperament, walker.current, List.copyOf(walker.recent),
                routes, stop -> !reservations.containsKey(stop) && near(stop.position(), SLEEP_RANGE_SQUARED));
            if (target == null) {
                walker.waitUntil = now + 32 + random.nextInt(55);
                return;
            }
            walker.target = target;
            reservations.put(target, walker);
            walker.route.addAll(area.path(walker.current, target, routes));
            walker.next = walker.route.removeFirst();
        }

        private void advance(ServerLevel level, Walker walker, long now) {
            var actor = walker.actor;
            var offset = walker.next.position().subtract(actor.position());
            double remaining = offset.horizontalDistance();
            if (remaining <= .045) {
                walker.current = walker.next;
                walker.next = walker.route.pollFirst();
                if (walker.next == null) arrive(walker, level, now);
                return;
            }
            if (now < walker.yieldUntil) return;
            double step = Math.min(walker.speed, remaining);
            var delta = new Vec3(offset.x * step / remaining, 0, offset.z * step / remaining);
            var next = actor.position().add(delta);
            var pos = BlockPos.containing(next);
            if (!level.hasChunkAt(pos) || !hasFloor(level, pos)) {
                blocked(walker, now);
                return;
            }
            if (players.stream().anyMatch(player -> !player.isSpectator() && player.distanceToSqr(next) < .72 * .72)) {
                walker.yieldUntil = now + 6;
                if (++walker.yields > 6) blocked(walker, now);
                return;
            }
            var before = actor.position();
            actor.stride(delta);
            if (actor.position().distanceToSqr(before) < .0001) {
                if (++walker.stuck >= 7) blocked(walker, now);
            } else {
                walker.yields = 0;
                walker.stuck = 0;
            }
        }

        private void blocked(Walker walker, long now) {
            if (!walker.current.equals(walker.next)) {
                closedEdges.put(edge(walker.current, walker.next), now + 110L);
            }

            release(walker);
            walker.route.clear();
            walker.next = walker.actor.distanceToSqr(walker.current.position()) <= 0.0025 ? null : walker.current;
            walker.waitUntil = now + 28L;
            walker.yieldUntil = now + 14L;
            walker.yields = 0;
            walker.stuck = 0;
        }

        private void arrive(Walker walker, ServerLevel level, long now) {
            TownProfile.Stop stop = walker.current;
            RandomSource random = walker.actor.getRandom();
            if (walker.target == null) {
                walker.waitUntil = now + 26L + random.nextInt(28);
            } else {
                visits++;
                walker.recent.addFirst(stop);
                if (walker.recent.size() > 3) {
                    walker.recent.removeLast();
                }

                walker.lookYaw = stop.yaw();
                if (stop.activity() == TownProfile.Activity.REST && stop.seatHeight() > 0.0) {
                    Vec3 seat = stop.position().add(stop.seatOffset());
                    BlockPos support = BlockPos.containing(seat);
                    if (level.hasChunkAt(support) && !level.getBlockState(support).isAir()) {
                        walker.actor.setPos(seat.add(0.0, stop.seatHeight(), 0.0));
                        walker.actor.seated(true);
                    }
                }

                if (stop.activity() == TownProfile.Activity.ORDER || stop.activity() == TownProfile.Activity.PICKUP) {
                    staff
                        .values()
                        .stream()
                        .filter(actor -> actor.distanceToSqr(walker.actor) < 10.0)
                        .min(Comparator.comparingDouble(walker.actor::distanceToSqr))
                        .ifPresent(actor -> {
                            actor.glanceAt(walker.actor.position());
                            if (random.nextBoolean()) {
                                actor.gesture();
                            }
                        });
                    if (random.nextInt(3) != 0) {
                        walker.actor.gesture();
                    }
                }

                walker.waitUntil = now + stop.activity().stay(random);
            }
        }

        private void ambientLook(Walker walker, long now) {
            RandomSource random = walker.actor.getRandom();
            float look = walker.current.yaw() + (float)Math.sin(now * 0.026 + walker.temperament * 2.7) * 22.0F;
            walker.lookYaw = look;
            if (walker.current.activity() == TownProfile.Activity.LOOK && random.nextInt(6) == 0) {
                walker.actor.gesture();
            }
        }

        private boolean stand(Walker walker, ServerLevel level) {
            if (!walker.actor.seated()) {
                return true;
            } else {
                Vec3 pos = walker.current.position();
                AABB standingBox = walker.actor.getBoundingBox().move(pos.subtract(walker.actor.position()));
                if (level.hasChunkAt(BlockPos.containing(pos))
                    && level.noBlockCollision(walker.actor, standingBox)
                    && players.stream().noneMatch(player -> !player.isSpectator() && player.distanceToSqr(pos) < 0.8 * 0.8)) {
                    walker.actor.setPos(pos);
                    walker.actor.seated(false);
                    return true;
                } else {
                    return false;
                }
            }
        }

        private void release(Walker walker) {
            if (walker.target != null) {
                reservations.remove(walker.target, walker);
                walker.target = null;
            }
        }

        private boolean near(Vec3 point, double squaredRange) {
            return players.stream().anyMatch(player -> near(player, point, squaredRange));
        }

        private static boolean near(ServerPlayer player, Vec3 pos, double squaredRange) {
            return player.distanceToSqr(pos) <= squaredRange;
        }

        private static TownProfile.Edge edge(TownProfile.Stop a, TownProfile.Stop b) {
            return a.id().compareTo(b.id()) < 0 ? new TownProfile.Edge(a.id(), b.id()) : new TownProfile.Edge(b.id(), a.id());
        }

        void clear() {
            staff.values().forEach(TownNpc::discard);
            walkers.forEach(walker -> walker.actor.discard());
            staff.clear();
            walkers.clear();
            reservations.clear();
            closedEdges.clear();
        }
    }

    private static final class Session {
        private final List<AreaRuntime> areas;
        private long refreshAt;

        Session(TownProfile profile) {
            this.areas = profile.areas().stream().map(AreaRuntime::new).toList();
        }

        void tick(ServerLevel level) {
            long now = level.getGameTime();
            if (now >= refreshAt) {
                this.refreshAt = now + REFRESH_INTERVAL;
                int capacity = MAX_WALKERS - areas.stream().mapToInt(area -> area.walkers.size()).sum();
                int staffCapacity = MAX_STAFF - areas.stream().mapToInt(area -> area.staff.size()).sum();

                for (AreaRuntime area : areas) {
                    int oldWalkers = area.walkers.size();
                    int oldStaff = area.staff.size();
                    area.refresh(level, capacity, staffCapacity, now);
                    capacity += oldWalkers - area.walkers.size();
                    staffCapacity += oldStaff - area.staff.size();
                }
            }

            int routeBudget = ROUTE_DECISIONS_PER_TICK;

            for (AreaRuntime area : areas) {
                routeBudget = area.tick(level, now, routeBudget);
            }
        }
    }

    private static final class Walker {
        private final TownNpc actor;
        private final TownProfile.Role role;
        private final int temperament;
        private final double speed;
        private final ArrayDeque<TownProfile.Stop> recent = new ArrayDeque<>();
        private final ArrayDeque<TownProfile.Stop> route = new ArrayDeque<>();
        private TownProfile.Stop current;
        private TownProfile.Stop target;
        private TownProfile.Stop next;
        private long waitUntil;
        private long yieldUntil;
        private float lookYaw;
        private int yields;
        private int stuck;

        Walker(TownNpc actor, TownProfile.Role role, TownProfile.Stop entry, RandomSource random, long now) {
            this.actor = actor;
            this.role = role;
            this.current = entry;
            this.lookYaw = entry.yaw();
            this.temperament = random.nextInt(3);
            this.speed = 0.075 + random.nextDouble() * 0.035;
            this.waitUntil = now + 18L + random.nextInt(50);
        }
    }

    private static final class WorldData extends SavedData {
        private static final SavedDataType<WorldData> TYPE = new SavedDataType<>(
            Platform.id("town_life"),
            () -> new WorldData(DANNY.toString()),
            Codec.STRING.fieldOf("profile").codec().xmap(WorldData::new, data -> data.profile),
            DataFixTypes.SAVED_DATA_COMMAND_STORAGE
        );
        private String profile;

        WorldData(String profile) {
            this.profile = profile;
        }

        void set(String value) {
            this.profile = value;
            setDirty();
        }
    }
}
