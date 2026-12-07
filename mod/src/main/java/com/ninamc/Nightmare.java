package com.ninamc;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.Registry;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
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
import net.minecraft.util.Unit;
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
    static final int REWARD = 1200;
    private static final int MUSIC_TICKS = 640;
    private static final int ENTRY_TICKS = 24;
    private static final int COUNTDOWN_TICKS = 60;
    private static final int DREAM_CHANCE = 7;
    private static final int ARENA_SPACING = 1024;
    private static final SoundSource SOUND = SoundSource.MUSIC;
    private static final Map<UUID, Duel> DUELS = new HashMap<>();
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
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> discard(handler.player));
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> DUELS.clear());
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
            Duel duel = DUELS.get(player.getUUID());
            if (duel != null) {
                duel.defeated = true;
            }
            return false;
        });
    }

    private static boolean canFight(ServerPlayer player, NightmareGuard guard) {
        Duel duel = DUELS.get(player.getUUID());
        return duel != null && duel.canFight(guard);
    }

    private static Holder<SoundEvent> sound(String name) {
        var id = Platform.id("nightmare." + name);
        return Registry.registerForHolder(BuiltInRegistries.SOUND_EVENT, id, SoundEvent.createVariableRangeEvent(id));
    }

    private static void tick(MinecraftServer server) {
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            Duel duel = DUELS.get(player.getUUID());
            if (duel != null) {
                duel.tick(player);
            } else if (NightmareEscrow.get(player) != null) {
                finish(player, false);
            } else if (player.isSleeping() && player.getSleepTimer() == ENTRY_TICKS
                       && canDream(player) && player.getRandom().nextInt(DREAM_CHANCE) == 0) {
                begin(player);
            }
        }
    }

    private static boolean canDream(ServerPlayer player) {
        return !HospitalRecovery.isPatient(player) && !player.level().dimension().equals(LEVEL)
            && !player.isCreative() && !player.isSpectator();
    }

    static boolean begin(ServerPlayer player) {
        ServerLevel arena = player.level().getServer().getLevel(LEVEL);
        if (arena == null || !player.isSleeping() || !canDream(player)
            || NightmareEscrow.get(player) != null || DUELS.containsKey(player.getUUID())) {
            return false;
        }
        int slot = 1;
        while (arenaInUse(slot * ARENA_SPACING)) {
            slot++;
        }
        int center = slot * ARENA_SPACING;
        NightmareArena.build(arena, center);
        Duel duel = new Duel(arena, center);
        if (!duel.spawnGuards()) {
            duel.close();
            return false;
        }

        player.stopSleepInBed(true, true);
        player.closeContainer();
        if (!NightmareEscrow.capture(player)) {
            duel.close();
            NinaMod.LOGGER.warn("Could not safely save inventory for nightmare player {}", player.getUUID());
            return false;
        }
        DUELS.put(player.getUUID(), duel);
        player.getInventory().clearContent();
        ItemStack sword = new ItemStack(Items.DIAMOND_SWORD);
        sword.set(DataComponents.UNBREAKABLE, Unit.INSTANCE);
        player.getInventory().setSelectedSlot(0);
        player.getInventory().setItem(0, sword);
        player.setGameMode(GameType.ADVENTURE);
        player.removeAllEffects();
        player.setAbsorptionAmount(0);
        player.setHealth(player.getMaxHealth());
        player.getFoodData().setFoodLevel(20);
        player.getFoodData().setSaturation(0);
        ((NightmareConnection) player.connection).nina$awaitDreamTerrain();
        teleport(player, arena, duel.at(0, 10), 180, 0);
        player.inventoryMenu.sendAllDataToRemote();
        player.connection.send(new ClientboundStopSoundPacket(null, SOUND));
        return true;
    }

    private static boolean arenaInUse(int center) {
        return DUELS.values().stream().anyMatch(duel -> duel.center == center);
    }

    private static void discard(ServerPlayer player) {
        Duel duel = DUELS.remove(player.getUUID());
        if (duel != null) {
            duel.close();
        }
    }

    private static void finish(ServerPlayer player, boolean won) {
        discard(player);
        var data = NightmareEscrow.read(player);
        var server = player.level().getServer();
        ServerLevel destination = data.read("level", Level.RESOURCE_KEY_CODEC).map(server::getLevel).orElse(null);
        Vec3 position = data.read("position", Vec3.CODEC).orElse(null);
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
        if (won) {
            player.giveExperiencePoints(REWARD);
            title(player, Component.translatable("nightmare.nina_mc_mod.victory"),
                Component.translatable("nightmare.nina_mc_mod.reward", REWARD), 64);
            play(player, victory);
        } else {
            title(player, Component.translatable("nightmare.nina_mc_mod.wake"), Component.empty(), 34);
        }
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

    private static final class Duel {
        private final ServerLevel arena;
        private final int center;
        private final NightmareGuard[] guards = new NightmareGuard[3];
        private final ServerBossEvent bar = new ServerBossEvent(
            UUID.randomUUID(), Component.translatable("nightmare.nina_mc_mod.enemies", 3), BossEvent.BossBarColor.PURPLE,
            BossEvent.BossBarOverlay.PROGRESS);
        private int age;
        private int remaining = 3;
        private boolean defeated;

        private Duel(ServerLevel arena, int center) {
            this.arena = arena;
            this.center = center;
        }

        private Vec3 at(double x, double z) {
            return new Vec3(center + x + 0.5, NightmareArena.FLOOR + 1, z + 0.5);
        }

        private void rift(Vec3 pos) {
            arena.sendParticles(ParticleTypes.REVERSE_PORTAL, pos.x, pos.y + 1, pos.z, 90, 1.6, 1.3, 0.35, 0.08);
        }

        private boolean spawnGuards() {
            return spawn(0, at(-5, -9), 16, 0.26, 3.5)
                && spawn(1, at(0, -12), 23, 0.20, 4.5)
                && spawn(2, at(5, -9), 17, 0.29, 3);
        }

        private boolean spawn(int index, Vec3 pos, double health, double speed, double damage) {
            NightmareGuard guard = NightmareGuard.TYPE.create(arena, EntitySpawnReason.TRIGGERED);
            if (guard == null) {
                return false;
            }
            guard.prepare(index, health, speed, damage);
            guard.snapTo(pos, 0, 0);
            guards[index] = guard;
            return arena.addFreshEntity(guard);
        }

        private boolean canFight(NightmareGuard guard) {
            return !defeated && !guard.isNoAi() && age >= COUNTDOWN_TICKS
                && (guards[0] == guard || guards[1] == guard || guards[2] == guard);
        }

        private void tick(ServerPlayer player) {
            if (defeated || player.level() != arena || !player.isAlive()
                || Math.abs(player.getX() - center - 0.5) >= NightmareArena.HALF_WIDTH
                || Math.abs(player.getZ() - 0.5) >= NightmareArena.HALF_LENGTH
                || player.getY() < NightmareArena.FLOOR || player.getY() >= NightmareArena.FLOOR + 11) {
                finish(player, false);
                return;
            }
            if (age == 0) {
                if (!player.connection.hasClientLoaded()) {
                    return;
                }
                bar.addPlayer(player);
                player.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 16, 0, false, false, false));
                title(player, Component.translatable("nightmare.nina_mc_mod.entry"), Component.literal("3"), 22);
                play(player, entrance);
                rift(at(0, 11));
                rift(at(0, -12));
            }
            age++;
            if (age < COUNTDOWN_TICKS) {
                if (age % 20 == 0) {
                    title(player, Component.translatable("nightmare.nina_mc_mod.entry"),
                        Component.literal(Integer.toString(3 - age / 20)), 22);
                    rift(at(0, -12));
                }
                return;
            }
            if (age == COUNTDOWN_TICKS) {
                title(player, Component.translatable("nightmare.nina_mc_mod.fight"), Component.empty(), 16);
            }
            if ((age - COUNTDOWN_TICKS) % MUSIC_TICKS == 0) {
                play(player, battle);
            }
            int alive = 0;
            for (NightmareGuard guard : guards) {
                if (guard.isAlive()) {
                    alive++;
                }
            }
            if (alive == 0) {
                finish(player, true);
                return;
            }
            if (alive != remaining) {
                remaining = alive;
                bar.setName(Component.translatable("nightmare.nina_mc_mod.enemies", alive));
                bar.setProgress(alive / 3F);
            }
            if (age == COUNTDOWN_TICKS) {
                engage(guards[0], player);
            }
            if (age >= COUNTDOWN_TICKS + 35) {
                engage(guards[1], player);
            }
            if (alive < 3) {
                engage(guards[2], player);
            }
        }

        private void engage(NightmareGuard guard, ServerPlayer player) {
            if (guard.isAlive() && guard.isNoAi()) {
                guard.setNoAi(false);
                guard.setTarget(player);
            }
        }

        private void close() {
            bar.removeAllPlayers();
            for (NightmareGuard guard : guards) {
                if (guard != null && !guard.isRemoved()) {
                    guard.discard();
                }
            }
        }
    }
}
