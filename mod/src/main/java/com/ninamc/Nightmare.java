package com.ninamc;

import com.mojang.serialization.Codec;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentTarget;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.network.protocol.game.ClientboundSoundEntityPacket;
import net.minecraft.network.protocol.game.ClientboundStopSoundPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.BossEvent;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.phys.Vec3;

final class Nightmare {
    static final ResourceKey<Level> LEVEL = ResourceKey.create(Registries.DIMENSION, Platform.id("nightmare"));
    static final int REWARD = 16;
    private static final int MUSIC_TICKS = 640;
    private static final int ENTRY_TICKS = 24;
    private static final int COUNTDOWN_TICKS = 60;
    private static final int DREAM_CHANCE = 7;
    private static final int ARENA_CENTER = 1024;
    private static final int TICKS_PER_DAY = 24000;
    private static final int COLUMNS = 11;
    private static final int TARGET_CHECK_INTERVAL = 10;
    private static final AttachmentType<Long> LAST_ROLL_DAY =
        AttachmentRegistry.create(Platform.id("nightmare_roll_day"), builder -> builder.persistent(Codec.LONG));
    private static final SoundSource SOUND = SoundSource.MUSIC;
    private static final Map<MinecraftServer, Encounter> ENCOUNTERS = new HashMap<>();
    private static Holder<SoundEvent> entrance;
    private static Holder<SoundEvent> battle;
    private static Holder<SoundEvent> victory;

    private Nightmare() {
    }

    static void register() {
        NightmareGuard.register();
        entrance = sound("entrance");
        battle = sound("battle");
        victory = sound("victory");
        ServerTickEvents.END_SERVER_TICK.register(Nightmare::tick);
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            Encounter encounter = ENCOUNTERS.get(server);
            if (encounter != null) {
                encounter.disconnect(handler.player);
            }
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(ENCOUNTERS::remove);
        UseBlockCallback.EVENT.register((player, level, hand, hit) ->
            level.dimension().equals(LEVEL) ? InteractionResult.FAIL : InteractionResult.PASS);
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((target, source, amount) -> {
            if (target instanceof NightmareGuard guard) {
                return source.getEntity() instanceof ServerPlayer player
                    && canFight(player, guard);
            }
            if (target instanceof ServerPlayer player && NightmareEscrow.get(player) != null) {
                return source.getEntity() instanceof NightmareGuard guard
                    && canFight(player, guard);
            }
            return true;
        });
        ServerLivingEntityEvents.ALLOW_DEATH.register((target, source, amount) -> {
            if (!(target instanceof ServerPlayer player) || NightmareEscrow.get(player) == null) {
                return true;
            }
            player.setHealth(1);
            Encounter encounter = ENCOUNTERS.get(player.level().getServer());
            if (encounter != null && encounter.isFighter(player)) {
                encounter.defeated.add(player.getUUID());
            }
            return false;
        });
    }

    private static boolean canFight(ServerPlayer player, NightmareGuard guard) {
        Encounter encounter = ENCOUNTERS.get(player.level().getServer());
        return encounter != null && encounter.canFight(player, guard);
    }

    private static Holder<SoundEvent> sound(String name) {
        var id = Platform.id("nightmare." + name);
        return Registry.registerForHolder(BuiltInRegistries.SOUND_EVENT, id, SoundEvent.createVariableRangeEvent(id));
    }

    private static void tick(MinecraftServer server) {
        var players = server.getPlayerList().getPlayers();
        Encounter encounter = ENCOUNTERS.get(server);
        for (ServerPlayer player : players) {
            if (NightmareEscrow.get(player) == null) {
                continue;
            }
            if (encounter == null || !encounter.party.contains(player.getUUID())) {
                wake(player);
            } else if (!encounter.isFighter(player)) {
                encounter.keepWatching(player);
            }
        }
        if (encounter != null) {
            encounter.tick(server);
            return;
        }
        for (ServerPlayer player : players) {
            if (player.isSleeping() && player.getSleepTimer() >= ENTRY_TICKS && canDream(player)) {
                var world = server.overworld();
                var data = (AttachmentTarget) world;
                long day = Math.floorDiv(world.getOverworldClockTime(), TICKS_PER_DAY);
                if (!Long.valueOf(day).equals(data.getAttached(LAST_ROLL_DAY))) {
                    data.setAttached(LAST_ROLL_DAY, day);
                    if (world.getRandom().nextInt(DREAM_CHANCE) == 0) {
                        begin(player);
                    }
                }
                return;
            }
        }
    }

    private static boolean canDream(ServerPlayer player) {
        var world = NinaWorlds.current(player.level());
        return player.isAlive() && NightmareEscrow.get(player) == null && !HospitalRecovery.isPatient(player)
            && (world == null || !world.isolated())
            && !player.level().dimension().equals(LEVEL) && !player.isCreative() && !player.isSpectator();
    }

    static boolean begin(ServerPlayer sleeper) {
        MinecraftServer server = sleeper.level().getServer();
        ServerLevel arena = server.getLevel(LEVEL);
        if (arena == null || !sleeper.isSleeping() || !canDream(sleeper) || ENCOUNTERS.containsKey(server)) {
            return false;
        }
        var world = NinaWorlds.current(sleeper.level());
        List<ServerPlayer> party = server.getPlayerList().getPlayers().stream().filter(Nightmare::canDream)
            .filter(player -> world == null ? player.level() == sleeper.level() : world.contains(player.level().dimension().identifier()))
            .toList();
        NightmareArena.build(arena, ARENA_CENTER);
        Encounter encounter = new Encounter(arena, party.size());
        if (!encounter.spawnGuards(party.size())) {
            encounter.close();
            return false;
        }

        Map<ServerPlayer, CompoundTag> inventories = new LinkedHashMap<>();
        for (ServerPlayer player : party) {
            if (player.isSleeping()) {
                player.stopSleepInBed(true, true);
            }
            player.closeContainer();
            CompoundTag inventory = NightmareEscrow.capture(player);
            if (inventory == null) {
                encounter.close();
                NinaMod.LOGGER.warn("Could not safely save inventory for nightmare player {}", player.getUUID());
                return false;
            }
            inventories.put(player, inventory);
        }

        ENCOUNTERS.put(server, encounter);
        int index = 0;
        for (var entry : inventories.entrySet()) {
            ServerPlayer player = entry.getKey();
            encounter.add(player);
            enter(player, entry.getValue(), arena, encounter.spawnPosition(index++));
        }
        return true;
    }

    private static void enter(ServerPlayer player, CompoundTag inventory, ServerLevel arena, Vec3 position) {
        ((NightmarePlayer) player).nina$setDreamEscrow(inventory);
        player.getInventory().clearContent();
        player.getInventory().setSelectedSlot(0);
        player.getInventory().setItem(0, new ItemStack(Items.IRON_SWORD));
        player.setGameMode(GameType.ADVENTURE);
        player.removeAllEffects();
        player.setAbsorptionAmount(0);
        player.setHealth(player.getMaxHealth());
        player.getFoodData().setFoodLevel(20);
        player.getFoodData().setSaturation(0);
        ((NightmareConnection) player.connection).nina$awaitDreamTerrain();
        teleport(player, arena, position, 180, 0);
        player.inventoryMenu.sendAllDataToRemote();
    }

    private static void wake(ServerPlayer player) {
        restore(player);
        title(player, Component.translatable("nightmare.nina_mc_mod.wake"), Component.empty(), 34);
    }

    private static void restore(ServerPlayer player) {
        var data = NightmareEscrow.read(player);
        var server = player.level().getServer();
        ServerLevel destination = data.read("level", Level.RESOURCE_KEY_CODEC).map(server::getLevel).orElse(null);
        Vec3 position = data.read("position", Vec3.CODEC).orElse(null);
        if (player.getCamera() != player) {
            player.setCamera(player);
        }
        if (destination != null && position != null && !destination.getBlockCollisions(player,
                player.getBoundingBox().move(position.subtract(player.position()))).iterator().hasNext()) {
            teleport(player, destination, position,
                data.getFloatOr("yaw", 0), data.getFloatOr("pitch", 0));
        } else {
            var respawn = player.findRespawnPositionAndUseSpawnBlock(false, TeleportTransition.DO_NOTHING);
            player.teleport(respawn);
        }
        NightmareEscrow.restore(player, data);
        player.connection.send(new ClientboundStopSoundPacket(battle.value().location(), SOUND));
        player.connection.send(new ClientboundStopSoundPacket(entrance.value().location(), SOUND));
    }

    private static void reward(ServerPlayer player) {
        player.giveExperiencePoints(REWARD);
        title(player, Component.translatable("nightmare.nina_mc_mod.victory"),
            Component.translatable("nightmare.nina_mc_mod.reward", REWARD), 64);
        play(player, victory);
    }

    private static void teleport(ServerPlayer player, ServerLevel level, Vec3 pos, float yaw, float pitch) {
        player.teleport(new TeleportTransition(level, pos, Vec3.ZERO, yaw, pitch, TeleportTransition.PLACE_PORTAL_TICKET));
    }

    private static void title(ServerPlayer player, Component title, Component subtitle, int duration) {
        player.connection.send(new ClientboundSetTitlesAnimationPacket(3, duration, 6));
        player.connection.send(new ClientboundSetSubtitleTextPacket(subtitle));
        player.connection.send(new ClientboundSetTitleTextPacket(title));
    }

    private static void play(ServerPlayer player, Holder<SoundEvent> sound) {
        player.connection.send(new ClientboundSoundEntityPacket(sound, SOUND, player, 0.75F, 1,
            player.getRandom().nextLong()));
    }

    private static final class Encounter {
        private final ServerLevel arena;
        private final List<NightmareGuard> guards = new ArrayList<>();
        private final Map<UUID, ServerPlayer> fighters = new LinkedHashMap<>();
        private final Map<UUID, ServerPlayer> spectators = new LinkedHashMap<>();
        private final Set<UUID> party = new LinkedHashSet<>();
        private final Set<UUID> defeated = new HashSet<>();
        private final ServerBossEvent bar;
        private final int opponentCount;
        private int age;
        private int remaining;

        private Encounter(ServerLevel arena, int opponentCount) {
            this.arena = arena;
            this.opponentCount = opponentCount;
            remaining = opponentCount;
            bar = new ServerBossEvent(UUID.randomUUID(), enemyCount(), BossEvent.BossBarColor.PURPLE,
                BossEvent.BossBarOverlay.PROGRESS);
        }

        private Component enemyCount() {
            return Component.translatable("nightmare.nina_mc_mod.enemies", remaining, opponentCount);
        }

        private void add(ServerPlayer player) {
            fighters.put(player.getUUID(), player);
            party.add(player.getUUID());
        }

        private boolean isFighter(ServerPlayer player) {
            return fighters.get(player.getUUID()) == player;
        }

        private void disconnect(ServerPlayer player) {
            if (fighters.remove(player.getUUID(), player) || spectators.remove(player.getUUID(), player)) {
                defeated.remove(player.getUUID());
                bar.removePlayer(player);
            }
        }

        private void keepWatching(ServerPlayer player) {
            boolean newSpectator = spectators.put(player.getUUID(), player) != player;
            if (!player.isSpectator()) {
                player.setGameMode(GameType.SPECTATOR);
            }
            if (outsideArena(player)) {
                player.setCamera(player);
                teleport(player, arena, at(0, 8).add(0, 4, 0), 180, 15);
            }
            if (newSpectator) {
                player.getInventory().clearContent();
                player.inventoryMenu.sendAllDataToRemote();
                title(player, Component.translatable("nightmare.nina_mc_mod.spectating"), Component.empty(), 36);
                if (age > 0) {
                    bar.addPlayer(player);
                }
            }
        }

        private Vec3 at(double x, double z) {
            return new Vec3(ARENA_CENTER + x + 0.5, NightmareArena.FLOOR + 1, z + 0.5);
        }

        private Vec3 spawnPosition(int index) {
            double x = index == 0 ? 0 : (index % COLUMNS + 1) / 2 * (index % COLUMNS % 2 == 0 ? -2.2 : 2.2);
            return at(x, 8 + (index / COLUMNS) % 6);
        }

        private void rift(Vec3 pos) {
            arena.sendParticles(ParticleTypes.REVERSE_PORTAL, pos.x, pos.y + 1, pos.z, 90, 1.6, 1.3, 0.35, 0.08);
        }

        private boolean spawnGuards(int count) {
            for (int index = 0; index < count; index++) {
                NightmareGuard guard = NightmareGuard.TYPE.create(arena, EntitySpawnReason.TRIGGERED);
                if (guard == null) {
                    return false;
                }
                int style = index % 3;
                switch (style) {
                    case 0 -> guard.prepare(style, 32, 0.25, 4.5);
                    case 1 -> guard.prepare(style, 36, 0.21, 5.0);
                    case 2 -> guard.prepare(style, 28, 0.29, 4.0);
                }
                Vec3 pos = spawnPosition(index);
                guard.snapTo(pos.x, pos.y, -pos.z + 1, 0, 0);
                guards.add(guard);
                if (!arena.addFreshEntity(guard)) {
                    return false;
                }
            }
            return true;
        }

        private boolean canFight(ServerPlayer player, NightmareGuard guard) {
            return age >= COUNTDOWN_TICKS && player.level() == arena && isFighter(player)
                && !defeated.contains(player.getUUID()) && !guard.isNoAi() && guards.contains(guard);
        }

        private boolean outsideArena(ServerPlayer player) {
            return player.level() != arena || !player.isAlive()
                || Math.abs(player.getX() - ARENA_CENTER - 0.5) >= NightmareArena.HALF_WIDTH
                || Math.abs(player.getZ() - 0.5) >= NightmareArena.HALF_LENGTH
                || player.getY() < NightmareArena.FLOOR || player.getY() >= NightmareArena.FLOOR + 11;
        }

        private void tick(MinecraftServer server) {
            var iterator = fighters.values().iterator();
            while (iterator.hasNext()) {
                ServerPlayer player = iterator.next();
                if (defeated.remove(player.getUUID()) || outsideArena(player)) {
                    iterator.remove();
                    keepWatching(player);
                }
            }
            if (fighters.isEmpty()) {
                finish(server, false);
                return;
            }
            if (age == 0) {
                if (fighters.values().stream().anyMatch(player -> !player.connection.hasClientLoaded())) {
                    return;
                }
                for (ServerPlayer player : fighters.values()) {
                    bar.addPlayer(player);
                    player.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 16, 0, false, false, false));
                    play(player, entrance);
                }
                spectators.values().forEach(bar::addPlayer);
                rift(at(0, 11));
            }
            if (age < COUNTDOWN_TICKS) {
                if (age % 20 == 0) {
                    for (ServerPlayer player : fighters.values()) {
                        title(player, Component.translatable("nightmare.nina_mc_mod.entry"),
                            Component.literal(Integer.toString(3 - age / 20)), 22);
                    }
                    rift(at(0, -9));
                }
                age++;
                return;
            }
            if (age == COUNTDOWN_TICKS) {
                for (ServerPlayer player : fighters.values()) {
                    title(player, Component.translatable("nightmare.nina_mc_mod.fight"), Component.empty(), 16);
                }
            }
            if ((age - COUNTDOWN_TICKS) % MUSIC_TICKS == 0) {
                fighters.values().forEach(player -> play(player, battle));
                spectators.values().forEach(player -> play(player, battle));
            }
            int alive = (int) guards.stream().filter(NightmareGuard::isAlive).count();
            if (alive == 0) {
                finish(server, true);
                return;
            }
            if (alive != remaining) {
                remaining = alive;
                bar.setName(enemyCount());
                bar.setProgress(alive / (float) opponentCount);
            }
            if ((age - COUNTDOWN_TICKS) % TARGET_CHECK_INTERVAL == 0) {
                assignTargets();
            }
            age++;
        }

        private void assignTargets() {
            Set<ServerPlayer> assigned = new HashSet<>();
            for (NightmareGuard guard : guards) {
                if (guard.isAlive() && guard.getTarget() instanceof ServerPlayer player && isFighter(player)) {
                    assigned.add(player);
                }
            }
            for (NightmareGuard guard : guards) {
                if (!guard.isAlive() || guard.getTarget() instanceof ServerPlayer player && isFighter(player)) {
                    continue;
                }
                ServerPlayer closest = null;
                double distance = Double.MAX_VALUE;
                for (ServerPlayer fighter : fighters.values()) {
                    double score = guard.distanceToSqr(fighter) + (assigned.contains(fighter) ? 4096 : 0);
                    if (score < distance) {
                        closest = fighter;
                        distance = score;
                    }
                }
                guard.setNoAi(false);
                guard.setTarget(closest);
                assigned.add(closest);
            }
        }

        private void finish(MinecraftServer server, boolean won) {
            ENCOUNTERS.remove(server);
            // Detach cameras before vanilla teleports the spectators of a player who changes dimensions.
            spectators.values().forEach(player -> player.setCamera(player));
            close();
            for (UUID uuid : party) {
                ServerPlayer player = server.getPlayerList().getPlayer(uuid);
                if (player == null || NightmareEscrow.get(player) == null) {
                    continue;
                }
                if (won) {
                    restore(player);
                    reward(player);
                } else {
                    wake(player);
                }
            }
        }

        private void close() {
            bar.removeAllPlayers();
            for (NightmareGuard guard : guards) {
                if (!guard.isRemoved()) {
                    guard.discard();
                }
            }
        }
    }
}
