package com.ninamc;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonParseException;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.io.IOException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

record TownProfile(List<Area> areas) {
    private static final Codec<TownProfile> CODEC = Area.CODEC.listOf().fieldOf("areas").codec().xmap(TownProfile::new, TownProfile::areas);

    TownProfile {
        areas = List.copyOf(areas);
        if (areas.isEmpty() || areas.size() > 8 || areas.stream().map(Area::name).distinct().count() != areas.size()) {
            throw new IllegalArgumentException("Invalid town areas");
        }
    }

    static TownProfile read(ResourceManager resources, Identifier id) throws IOException {
        var file = Identifier.fromNamespaceAndPath(id.getNamespace(), "town_profiles/" + id.getPath() + ".json");
        try (var reader = resources.openAsReader(file)) {
            return CODEC.parse(JsonOps.INSTANCE, new Gson().fromJson(reader, JsonElement.class))
                .getOrThrow(IllegalArgumentException::new);
        } catch (JsonParseException error) {
            throw new IllegalArgumentException("Invalid town profile " + id, error);
        }
    }

    enum Activity {
        PASS,
        ENTRY,
        LOOK,
        ORDER,
        PICKUP,
        REST,
        RECEPTION,
        WAIT,
        WORK;

        private static final Codec<Activity> CODEC = Codec.STRING
            .xmap(name -> valueOf(name.toUpperCase(Locale.ROOT)), value -> value.name().toLowerCase(Locale.ROOT));

        boolean destination() {
            return this != PASS;
        }

        int stay(RandomSource random) {
            return switch (this) {
                case PASS, ENTRY -> 25 + random.nextInt(65);
                case LOOK -> 45 + random.nextInt(130);
                case ORDER, RECEPTION -> 50 + random.nextInt(90);
                case PICKUP -> 35 + random.nextInt(70);
                case REST -> 105 + random.nextInt(220);
                case WAIT -> 85 + random.nextInt(170);
                case WORK -> 50 + random.nextInt(135);
            };
        }
    }

    record Anchor(BlockPos position, Identifier block) {
        private static final Codec<Anchor> CODEC = RecordCodecBuilder.create(
            instance -> instance.group(
                    BlockPos.CODEC.fieldOf("pos").forGetter(Anchor::position), Identifier.CODEC.fieldOf("block").forGetter(Anchor::block)
                )
                .apply(instance, Anchor::new)
        );
    }

    static final class Area {
        private static final Codec<Area> CODEC = RecordCodecBuilder.create(
            instance -> instance.group(
                    Codec.STRING.fieldOf("name").forGetter(area -> area.name),
                    Vec3.CODEC.fieldOf("center").forGetter(area -> area.center),
                    Anchor.CODEC.fieldOf("anchor").forGetter(area -> area.anchor),
                    Codec.intRange(1, 8).fieldOf("walkers").forGetter(area -> area.walkers),
                    Role.CODEC.listOf(1, 8).fieldOf("roles").forGetter(area -> area.roles),
                    Stop.CODEC.listOf(2, 100).fieldOf("stops").forGetter(area -> area.stops),
                    Edge.CODEC.listOf(1, 180).fieldOf("edges").forGetter(area -> area.edges),
                    Station.CODEC.listOf(0, 16).fieldOf("stations").forGetter(area -> area.stations)
                )
                .apply(instance, Area::new)
        );
        final String name;
        final Vec3 center;
        final Anchor anchor;
        final int walkers;
        final List<Role> roles;
        final List<Stop> stops;
        final List<Edge> edges;
        final List<Station> stations;
        final List<Stop> entrances;
        final List<Stop> destinations;
        private final Map<String, Stop> stopsById = new LinkedHashMap<>();
        private final Map<Stop, List<Stop>> neighbors = new LinkedHashMap<>();

        Area(
            String name,
            Vec3 center,
            Anchor anchor,
            int walkers,
            List<Role> roles,
            List<Stop> stops,
            List<Edge> edges,
            List<Station> stations
        ) {
            this.name = name;
            this.center = center;
            this.anchor = anchor;
            this.walkers = walkers;
            this.roles = List.copyOf(roles);
            this.stops = List.copyOf(stops);
            this.edges = List.copyOf(edges);
            this.stations = List.copyOf(stations);
            this.entrances = stops.stream().filter(stop -> stop.activity == Activity.ENTRY).toList();
            this.destinations = stops.stream().filter(stop -> stop.activity.destination()).toList();
            if (!name.isBlank()
                && !entrances.isEmpty()
                && destinations.size() > entrances.size()
                && !roles.stream().anyMatch(Role::stationary)) {
                for (Stop stop : stops) {
                    if (stopsById.putIfAbsent(stop.id, stop) != null) {
                        throw new IllegalArgumentException("Duplicate town stop " + stop.id);
                    }

                    neighbors.put(stop, new ArrayList<>());
                }

                for (Edge edge : edges) {
                    Stop a = stopsById.get(edge.from);
                    Stop b = stopsById.get(edge.to);
                    if (a == null
                        || b == null
                        || a.equals(b)
                        || a.position.distanceToSqr(b.position) > 400.0
                        || Math.abs(a.position.y - b.position.y) > 0.01
                        || neighbors.get(a).contains(b)) {
                        throw new IllegalArgumentException("Invalid town edge " + edge);
                    }

                    neighbors.get(a).add(b);
                    neighbors.get(b).add(a);
                }

                if (routes(entrances.getFirst(), (a, b) -> true).size() != stops.size()) {
                    throw new IllegalArgumentException("Disconnected town routes in " + name);
                }
            } else {
                throw new IllegalArgumentException("Missing destinations or roaming roles in " + name);
            }
        }

        String name() {
            return name;
        }

        Map<Stop, Stop> routes(Stop source, EdgeAccess access) {
            return routes(source, access, 0);
        }

        Map<Stop, Stop> routes(Stop source, EdgeAccess access, int choice) {
            HashMap<Stop, Stop> previous = new HashMap<>();
            ArrayDeque<Stop> pending = new ArrayDeque<>();
            previous.put(source, source);
            pending.add(source);

            while (!pending.isEmpty()) {
                Stop current = pending.remove();
                List<Stop> links = neighbors.get(current);
                int start = links.isEmpty() ? 0 : Math.floorMod(choice, links.size());

                for (int index = 0; index < links.size(); index++) {
                    Stop next = links.get((start + index) % links.size());
                    if (!previous.containsKey(next) && access.canUse(current, next)) {
                        previous.put(next, current);
                        pending.add(next);
                    }
                }
            }

            return previous;
        }

        List<Stop> path(Stop source, Stop target, Map<Stop, Stop> previous) {
            ArrayList<Stop> path = new ArrayList<>();
            Stop step = target;

            while (!step.equals(source)) {
                path.add(step);
                step = previous.get(step);
            }

            Collections.reverse(path);
            return path;
        }

        Stop select(
            RandomSource random,
            Role role,
            int temperament,
            Stop current,
            List<Stop> recent,
            Map<Stop, Stop> reachable,
            Predicate<Stop> available
        ) {
            ArrayList<Stop> stops = new ArrayList<>();
            ArrayList<Integer> weights = new ArrayList<>();
            int sum = 0;

            for (Stop stop : destinations) {
                if (!stop.equals(current) && reachable.containsKey(stop) && available.test(stop)) {
                    int weight = interest(role, temperament, current, stop);
                    double distance = stop.position.distanceToSqr(current.position);
                    weight *= distance <= 100.0 ? 3 : (distance <= 400.0 ? 2 : 1);
                    if (recent.contains(stop)) {
                        weight /= 4;
                    }

                    if (weight > 0) {
                        stops.add(stop);
                        weights.add(weight);
                        sum += weight;
                    }
                }
            }

            if (sum == 0) {
                return null;
            } else {
                int roll = random.nextInt(sum);

                for (int index = 0; index < stops.size(); index++) {
                    roll -= weights.get(index);
                    if (roll < 0) {
                        return stops.get(index);
                    }
                }

                return null;
            }
        }
    }

    record Edge(String from, String to) {
        private static final Codec<Edge> CODEC = Codec.STRING
            .listOf(2, 2)
            .xmap(nodes -> new Edge(nodes.getFirst(), nodes.getLast()), edge -> List.of(edge.from, edge.to));
    }

    @FunctionalInterface
    interface EdgeAccess {
        boolean canUse(Stop from, Stop to);
    }

    enum Role {
        TEA,
        CAFE,
        TOYS,
        RECEPTION,
        SHOPPER,
        VISITOR,
        NURSE;

        private static final Codec<Role> CODEC = Codec.STRING
            .xmap(name -> valueOf(name.toUpperCase(Locale.ROOT)), value -> value.name().toLowerCase(Locale.ROOT));

        boolean clerk() {
            return this == TEA || this == CAFE || this == TOYS;
        }

        boolean stationary() {
            return clerk() || this == RECEPTION;
        }

        String translation() {
            return "nina_mc_mod.town.role." + name().toLowerCase(Locale.ROOT);
        }
    }

    record Station(Stop stop, Role role) {
        private static final Codec<Station> CODEC = RecordCodecBuilder.create(
            instance -> instance.group(
                    Stop.CODEC.fieldOf("stop").forGetter(Station::stop),
                    Role.CODEC.fieldOf("role").forGetter(Station::role)
                )
                .apply(instance, Station::new)
        );

        Station {
            if (!role.stationary()) {
                throw new IllegalArgumentException("A station requires a service role");
            }
        }
    }

    record Stop(String id, Vec3 position, Activity activity, String venue, float yaw, double seatHeight, Vec3 seatOffset) {
        private static final Codec<Stop> CODEC = RecordCodecBuilder.create(
            instance -> instance.group(
                    Codec.STRING.fieldOf("id").forGetter(Stop::id),
                    Vec3.CODEC.fieldOf("pos").forGetter(Stop::position),
                    Activity.CODEC.optionalFieldOf("activity", Activity.PASS).forGetter(Stop::activity),
                    Codec.STRING.optionalFieldOf("venue", "").forGetter(Stop::venue),
                    Codec.FLOAT.optionalFieldOf("yaw", 0.0F).forGetter(Stop::yaw),
                    Codec.doubleRange(0.0, 0.85).optionalFieldOf("seat_height", 0.0).forGetter(Stop::seatHeight),
                    Vec3.CODEC.optionalFieldOf("seat_offset", Vec3.ZERO).forGetter(Stop::seatOffset)
                )
                .apply(instance, Stop::new)
        );

        Stop {
            if (id.isBlank() || !Double.isFinite(position.x) || !Double.isFinite(position.y)
                || !Double.isFinite(position.z) || !Float.isFinite(yaw)
                || !Double.isFinite(seatOffset.lengthSqr()) || seatOffset.lengthSqr() > 1.21) {
                throw new IllegalArgumentException("Invalid town stop");
            }
        }
    }

    private static int interest(Role role, int temperament, Stop current, Stop next) {
        return switch (role) {
            case SHOPPER -> switch (next.activity) {
                case LOOK -> temperament == 0 ? 10 : 5;
                case ORDER -> temperament == 1 ? 9 : 3;
                case PICKUP -> current.activity == Activity.ORDER && !current.venue.isEmpty()
                    && current.venue.equals(next.venue) ? 12 : 0;
                case REST -> temperament == 2 || current.activity == Activity.PICKUP ? 9 : 3;
                case ENTRY -> 2;
                default -> 0;
            };
            case VISITOR -> switch (next.activity) {
                case RECEPTION -> current.activity == Activity.ENTRY ? 11 : 3;
                case WAIT -> current.activity == Activity.RECEPTION || temperament == 2 ? 12 : 5;
                case LOOK -> 3;
                case ENTRY -> 2;
                default -> 0;
            };
            case NURSE -> switch (next.activity) {
                case WORK -> 10;
                case RECEPTION -> 3;
                case LOOK -> 2;
                default -> 0;
            };
            default -> 0;
        };
    }
}
